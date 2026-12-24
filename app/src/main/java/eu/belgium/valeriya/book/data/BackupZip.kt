package eu.belgium.valeriya.book.data

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup that was read but not applied yet. [covers] maps a cover address to its unpacked image. */
class LoadedBackup(val backup: Backup, val covers: Map<String, File>)

/** One zip file: library.json with all data, and covers/ with the image of every item. */
object BackupZip {
    private const val JSON = "library.json"
    private val coverName = Regex("covers/[A-Za-z0-9_-]+\\.[a-z]+")

    /** Returns the number of images written. */
    fun write(out: OutputStream, backup: Backup, findCover: (url: String) -> File?): Int {
        val names = LinkedHashMap<File, String>()
        val items = backup.items.map { entry ->
            val file = findCover(entry.item.coverUrl) ?: return@map entry
            val name = names.getOrPut(file) {
                val head = file.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
                "covers/${file.name}.${imageExtension(head) ?: "img"}"
            }
            entry.copy(cover = name)
        }
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON))
            zip.write(backup.copy(items = items).toJson().toByteArray())
            zip.closeEntry()
            for ((file, name) in names) {
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return names.size
    }

    /**
     * Unpacks a backup into [workDir]; a bare JSON backup is accepted too.
     * @throws IllegalArgumentException with a readable message when the file is not usable.
     */
    fun read(input: InputStream, workDir: File): LoadedBackup {
        val stream = input.buffered()
        stream.mark(2)
        val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        if (!isZip) return LoadedBackup(Backup.parse(stream.readBytes().decodeToString()), emptyMap())

        var json: String? = null
        val files = HashMap<String, File>()
        try {
            ZipInputStream(stream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == JSON) {
                        json = zip.readBytes().decodeToString()
                    } else if (coverName.matches(entry.name)) { // anything else, such as ../ paths, is ignored
                        val file = File(workDir, entry.name.removePrefix("covers/"))
                        file.outputStream().use { zip.copyTo(it) }
                        files[entry.name] = file
                    }
                }
            }
        } catch (e: ZipException) {
            throw IllegalArgumentException("This backup file is damaged.", e)
        } catch (e: java.io.EOFException) {
            throw IllegalArgumentException("This backup file is incomplete.", e)
        }
        val backup = Backup.parse(requireNotNull(json) { "This zip file is not a library backup." })
        val covers = backup.items.mapNotNull { entry ->
            val file = entry.cover?.let(files::get)
            if (file == null || entry.item.coverUrl.isBlank()) null else entry.item.coverUrl to file
        }.toMap()
        return LoadedBackup(backup, covers)
    }
}
