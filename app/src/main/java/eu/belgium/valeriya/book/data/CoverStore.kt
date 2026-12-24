package eu.belgium.valeriya.book.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Android blocks plain http, and cover hosts all serve https as well. */
fun secureUrl(url: String): String = url.trim().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

/** Addresses of the user's own photos. They live only in the [CoverStore] and in backups. */
const val OWN_PHOTO = "photo:"

val Item.hasOwnPhoto get() = coverUrl.startsWith(OWN_PHOTO)

/** Keeps the covers of library items on the phone for good, unlike a cache that may be cleared at any time. */
class CoverStore(private val dir: File, private val http: OkHttpClient) {

    private fun fileFor(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(secureUrl(url).toByteArray())
        return File(dir, hash.joinToString("") { "%02x".format(it) })
    }

    fun find(url: String): File? = if (url.isBlank()) null else fileFor(url).takeIf { it.isFile }

    /** Returns the stored cover, downloading it first when needed. */
    suspend fun fetch(url: String): File = find(url) ?: runInterruptible(Dispatchers.IO) {
        val address = secureUrl(url).toHttpUrlOrNull() ?: throw IOException("Not a web address: $url")
        http.newCall(Request.Builder().url(address).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("The cover server answered with error ${response.code}.")
            val bytes = response.body.bytes()
            if (imageExtension(bytes) == null) throw IOException("This address is not an image.")
            store(url) { it.writeBytes(bytes) }
        }
    }

    /** Makes sure all covers are stored and returns how many could not be downloaded. */
    suspend fun fetchAll(urls: Collection<String>, onProgress: (done: Int, total: Int) -> Unit): Int = coroutineScope {
        val missing = urls.filter { it.isNotBlank() }.distinctBy(::secureUrl).filter { find(it) == null }
        val gate = Semaphore(4)
        var done = 0
        var failed = 0
        missing.map { url ->
            launch {
                val ok = gate.withPermit {
                    try { fetch(url); true } catch (_: IOException) { false }
                }
                synchronized(gate) { done++; if (!ok) failed++ }
                onProgress(done, missing.size)
            }
        }.forEach { it.join() }
        failed
    }

    fun add(url: String, source: File) { store(url) { source.copyTo(it, overwrite = true) } }

    /**
     * Deletes covers that no item uses any more. Recent files are spared: a photo that was just taken
     * belongs to an item that is not saved yet.
     */
    fun prune(usedUrls: Collection<String>, olderThan: Long = System.currentTimeMillis() - ONE_DAY) {
        val keep = usedUrls.filter { it.isNotBlank() }.mapTo(HashSet()) { fileFor(it).name }
        dir.listFiles().orEmpty()
            // A file that is being replaced at this moment has no date (0) and is not old.
            .filter { it.name !in keep && it.lastModified() in 1 until olderThan }
            .forEach { it.delete() }
    }

    /** Writes next to the target and renames, so a half-written cover is never visible. */
    private fun store(url: String, write: (File) -> Unit): File {
        dir.mkdirs()
        val target = fileFor(url)
        val temp = File.createTempFile("cover", ".tmp", dir)
        try {
            write(temp)
            if (!temp.renameTo(target)) throw IOException("The cover could not be stored.")
        } finally {
            temp.delete()
        }
        return target
    }

    private companion object {
        const val ONE_DAY = 24 * 60 * 60 * 1000L
    }
}

/** Recognises the image formats Android can show by their first bytes; null means it is not an image. */
fun imageExtension(bytes: ByteArray): String? {
    fun ascii(from: Int, text: String) =
        bytes.size >= from + text.length && text.indices.all { bytes[from + it] == text[it].code.toByte() }
    return when {
        bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpg"
        ascii(1, "PNG") -> "png"
        ascii(0, "GIF8") -> "gif"
        ascii(0, "RIFF") && ascii(8, "WEBP") -> "webp"
        ascii(4, "ftypavif") -> "avif"
        ascii(4, "ftyphei") || ascii(4, "ftypmif1") -> "heic"
        else -> null
    }
}
