package eu.belgium.valeriya.book.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class LookupResult(
    val title: String,
    val creator: String,
    val year: Int?,
    val coverUrl: String,
    val isbn: String,
)

data class OpenLibraryWork(val key: String, val title: String, val creator: String, val coverUrl: String)

/** Books come from Open Library, CDs from MusicBrainz + Cover Art Archive. Neither needs an account. */
class LookupService(private val http: OkHttpClient) {

    suspend fun search(type: MediaType, query: String, creator: String): List<LookupResult> {
        val code = asCode(query)
        return when (type) {
            MediaType.BOOK -> {
                // The edition endpoint knows the exact title and cover of this printing.
                val edition = code?.let { parseOpenLibraryEdition(get(openLibraryEdition(it)), it) }.orEmpty()
                edition.ifEmpty {
                    parseOpenLibrarySearch(get(openLibrarySearch(code?.let { "isbn:$it" } ?: plain("$query $creator"))), code)
                }
            }
            MediaType.CD -> parseMusicBrainz(
                get(if (code != null) musicBrainz("barcode:$code", false) else musicBrainz("$query $creator".trim(), true)),
                code,
            )
            MediaType.GAME -> emptyList()
        }
    }

    /** Covers to choose from: this edition first, then the other editions, then similar books. */
    suspend fun bookCovers(isbn: String, title: String, creator: String): List<String> {
        val code = asCode(isbn)
        val edition = code?.let { parseOpenLibraryEdition(get(openLibraryEdition(it)), it) }.orEmpty().map { it.coverUrl }
        val byCode = code?.let { parseOpenLibraryWorks(get(openLibrarySearch("isbn:$it"))) }.orEmpty()
        val byTitle = if (title.isBlank()) emptyList() else parseOpenLibraryWorks(get(openLibrarySearch(plain("$title $creator"))))
        val work = (byCode + byTitle.filter { sameBook(title, creator, it) }).firstOrNull { it.key.isNotEmpty() }
        val editions = work?.let { parseEditionCovers(get("https://openlibrary.org${it.key}/editions.json?limit=100".toHttpUrl())) }.orEmpty()
        return (edition + byCode.map { it.coverUrl } + editions + byTitle.map { it.coverUrl })
            .filter { it.isNotEmpty() }.distinct().take(60)
    }

    /** The cover of exactly this book, or null. Used without anyone looking, so a doubtful match is no match. */
    suspend fun findCover(item: Item): String? {
        asCode(item.isbn)?.let { code ->
            parseOpenLibraryEdition(get(openLibraryEdition(code)), code).firstOrNull { it.coverUrl.isNotEmpty() }?.let { return it.coverUrl }
            parseOpenLibraryWorks(get(openLibrarySearch("isbn:$code"))).firstOrNull { it.coverUrl.isNotEmpty() }?.let { return it.coverUrl }
        }
        return parseOpenLibraryWorks(get(openLibrarySearch(plain("${withoutBrackets(item.title)} ${item.creator}"))))
            .firstOrNull { it.coverUrl.isNotEmpty() && sameBook(item.title, item.creator, it) }?.coverUrl
    }

    private suspend fun get(url: HttpUrl): String = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        http.newCall(request).execute().use { response ->
            if (response.code == 503 || response.code == 429) throw IOException("The service is busy, try again in a moment.")
            if (!response.isSuccessful) throw IOException("The service answered with error ${response.code}.")
            response.body.string()
        }
    }

    companion object {
        /** MusicBrainz rejects clients without a descriptive user agent. */
        const val USER_AGENT = "MediaLibraryAndroid/1.0"

        private fun openLibraryEdition(isbn: String) = "https://openlibrary.org/api/books".toHttpUrl().newBuilder()
            .addQueryParameter("bibkeys", "ISBN:$isbn")
            .addQueryParameter("format", "json")
            .addQueryParameter("jscmd", "data").build()

        private fun openLibrarySearch(q: String) = "https://openlibrary.org/search.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("fields", "key,title,author_name,first_publish_year,cover_i")
            .addQueryParameter("limit", "15").build()

        private fun musicBrainz(q: String, plain: Boolean) = "https://musicbrainz.org/ws/2/release".toHttpUrl().newBuilder()
            .addQueryParameter("query", q)
            // dismax = treat the query as plain words instead of Lucene syntax
            .apply { if (plain) addQueryParameter("dismax", "true") }
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", "25").build()

        /** Returns the bare code if the text looks like an ISBN-10/13 or a UPC/EAN barcode. */
        fun asCode(text: String): String? = text.filterNot { it == '-' || it.isWhitespace() }.uppercase()
            .takeIf { it.matches(Regex("\\d{9}[\\dX]|\\d{12,13}")) }

        /** The same book has an ISBN-10 and an ISBN-13; this makes them comparable. Other codes stay as they are. */
        fun normalCode(text: String): String? {
            val code = asCode(text) ?: return null
            return when (code.length) {
                10 -> {
                    val body = "978" + code.take(9)
                    val sum = body.mapIndexed { i, c -> c.digitToInt() * (if (i % 2 == 0) 1 else 3) }.sum()
                    body + (10 - sum % 10) % 10
                }
                12 -> "0$code" // UPC is EAN-13 with a leading zero
                else -> code
            }
        }

        fun isIsbn(code: String) = normalCode(code)?.let { it.startsWith("978") || it.startsWith("979") } == true

        /** Punctuation has a special meaning in Open Library's search, so leave it out. */
        private fun plain(text: String) = text.replace(Regex("[^\\p{L}\\p{M}\\p{N}'&]+"), " ").trim()

        private fun withoutBrackets(text: String) = text.replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), " ")

        /** Same title, volume number included, and at least one author name in common. */
        fun sameBook(title: String, creator: String, work: OpenLibraryWork): Boolean {
            fun key(text: String) = fold(text).filter(Char::isLetterOrDigit)
            fun names(text: String) = fold(text).split(Regex("[^\\p{L}]+")).filter { it.length > 2 }.toSet()
            val wanted = setOf(key(title), key(withoutBrackets(title))) - ""
            val found = setOf(key(work.title), key(withoutBrackets(work.title)))
            return wanted.any(found::contains) && names(creator).any(names(work.creator)::contains)
        }

        fun parseOpenLibraryWorks(body: String): List<OpenLibraryWork> =
            Json.parseToJsonElement(body)["docs"].list.map { doc ->
                OpenLibraryWork(
                    key = doc["key"].text?.takeIf { it.matches(Regex("/works/OL\\d+W")) }.orEmpty(),
                    title = doc["title"].text.orEmpty(),
                    creator = doc["author_name"].list.mapNotNull { it.text }.joinToString(", "),
                    coverUrl = coverById(doc["cover_i"].text),
                )
            }

        fun parseEditionCovers(body: String): List<String> =
            Json.parseToJsonElement(body)["entries"].list
                .mapNotNull { it["covers"].list.firstNotNullOfOrNull { id -> coverById(id.text).ifEmpty { null } } }

        /** Open Library writes -1 for a removed cover. */
        private fun coverById(id: String?) =
            id?.toLongOrNull()?.takeIf { it > 0 }?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" }.orEmpty()

        private val yearRegex = Regex("\\b(1[4-9]|20)\\d\\d\\b")

        fun parseOpenLibraryEdition(body: String, isbn: String): List<LookupResult> =
            (Json.parseToJsonElement(body) as? JsonObject)?.values.orEmpty().mapNotNull { book ->
                LookupResult(
                    title = book["title"].text ?: return@mapNotNull null,
                    creator = book["authors"].list.mapNotNull { it["name"].text }.joinToString(", "),
                    year = book["publish_date"].text?.let { yearRegex.find(it)?.value?.toInt() },
                    coverUrl = book["cover"]["large"].text ?: book["cover"]["medium"].text ?: "",
                    isbn = isbn,
                )
            }

        fun parseOpenLibrarySearch(body: String, isbn: String?): List<LookupResult> =
            Json.parseToJsonElement(body)["docs"].list.mapNotNull { doc ->
                LookupResult(
                    title = doc["title"].text ?: return@mapNotNull null,
                    creator = doc["author_name"].list.take(3).mapNotNull { it.text }.joinToString(", "),
                    year = doc["first_publish_year"].text?.toIntOrNull(),
                    coverUrl = coverById(doc["cover_i"].text),
                    isbn = isbn.orEmpty(),
                )
            }

        fun parseMusicBrainz(body: String, barcode: String?): List<LookupResult> =
            Json.parseToJsonElement(body)["releases"].list.mapNotNull { release ->
                val group = release["release-group"]["id"].text
                LookupResult(
                    title = release["title"].text ?: return@mapNotNull null,
                    creator = release["artist-credit"].list.joinToString("") {
                        (it["name"].text ?: it["artist"]["name"].text).orEmpty() + it["joinphrase"].text.orEmpty()
                    },
                    year = release["date"].text?.take(4)?.toIntOrNull(),
                    coverUrl = group?.let { "https://coverartarchive.org/release-group/$it/front-500" } ?: "",
                    isbn = barcode.orEmpty(),
                )
                // The same album is listed once per country and pressing.
            }.distinctBy { it.title.lowercase() to it.creator.lowercase() }

        private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
        private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        private val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray).orEmpty()
    }
}
