package eu.belgium.valeriya.book.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import kotlin.math.roundToInt

data class CsvTable(val header: List<String>, val rows: List<List<String>>)

/** What a CSV column can be mapped to, with the column names that are recognised automatically. */
enum class CsvField(val label: String, vararg val aliases: String) {
    TITLE("Title *", "title", "book title", "name", "album", "titel", "titre"),
    CREATOR("Author / creator", "author", "authors", "author(s)", "creator", "artist", "developer", "studio", "auteur", "autor"),
    YEAR("Year", "year", "publication year", "year published", "published", "published date", "publication date", "publish date", "date published", "release date", "original publication year"),
    TYPE("Media type", "media type", "type", "mediatype", "category type"),
    STATUS("Status", "status", "read status", "reading status", "exclusive shelf", "state", "read"),
    FINISHED("Finished on", "finished reading on", "finished reading", "finished on", "finished", "date finished", "finish date", "end date", "read end", "reading ended", "date read", "last date read"),
    STARTED("Started on", "started reading on", "started reading", "started on", "started", "date started", "start date", "read start", "reading started"),
    PAGES_READ("Pages read / progress", "pages read", "read pages", "current page", "progress", "reading progress"),
    PAGES("Total pages", "pages", "page count", "number of pages", "total pages", "pagecount"),
    TAGS("Tags", "tags", "tag", "labels", "bookshelves", "genres", "genre", "category", "categories"),
    SHELF("Shelf (added as a tag)", "shelf", "shelves", "bookshelf", "collection"),
    RATING("Rating", "rating", "my rating", "personal rating", "user rating", "rate", "stars", "star rating"),
    COVER("Cover image URL", "cover", "cover url", "cover image url", "image", "image url", "cover image", "thumbnail", "coverurl", "cover path"),
    ISBN("ISBN / barcode", "isbn13", "isbn-13", "isbn 13", "isbn", "isbn10", "isbn-10", "isbn/uid", "barcode", "ean"),
    NOTE("Note", "note", "notes", "short note", "my note", "private notes", "comments", "comment", "review", "my review"),
    SERIES("Series", "series", "series name", "series title"),
    VOLUME("Volume in the series", "volume", "series number", "series volume", "volume number", "number in series", "series index"),
    LENT_TO("Lent to", "lent to", "loaned to", "lent", "lent to name"),
    BORROWED_FROM("Borrowed from", "borrowed from", "borrowed", "borrowed from name"),
    LOAN_DATE("Lent / borrowed on", "lent on", "lent date", "loaned on", "borrowed on", "borrowed date", "loan date", "date lent", "date loaned"),
    LOAN_RETURNED("Loan returned on", "returned on", "returned", "return date", "date returned", "lent returned on"),
}

data class CsvOptions(
    val mapping: Map<CsvField, Int>,
    val defaultType: MediaType = MediaType.BOOK,
    /** "Fawcett, Heather" -> "Heather Fawcett" */
    val flipNames: Boolean = false,
)

object Csv {

    /** Decodes UTF-8 / UTF-16 with a byte order mark, plain UTF-8, or old Windows exports. */
    fun decode(bytes: ByteArray): String {
        fun startsWith(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
        val text = when {
            startsWith(0xFF, 0xFE) -> String(bytes, Charsets.UTF_16LE)
            startsWith(0xFE, 0xFF) -> String(bytes, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                String(bytes, Charset.forName("windows-1252"))
            }
        }
        return text.removePrefix("\uFEFF")
    }

    /** @throws IllegalArgumentException when there is no header plus at least one row. */
    fun parse(text: String): CsvTable {
        // Excel writes an optional "sep=;" line first.
        val sep = Regex("\\Asep=(.)\\r?\\n", RegexOption.IGNORE_CASE).find(text)
        val body = if (sep != null) text.substring(sep.range.last + 1) else text
        val delimiter = sep?.groupValues?.get(1)?.single() ?: detectDelimiter(body)
        val records = split(body, delimiter).filter { r -> r.any { it.isNotBlank() } }
        require(records.size >= 2) { "This CSV file has no rows to import." }
        val width = records.maxOf { it.size }
        val header = List(width) { i ->
            records[0].getOrNull(i)?.trim()?.ifEmpty { null } ?: "Column ${i + 1}"
        }
        return CsvTable(header, records.drop(1))
    }

    private fun detectDelimiter(text: String): Char {
        val counts = mutableMapOf(',' to 0, ';' to 0, '\t' to 0, '|' to 0)
        var quoted = false
        for (c in text) {
            if (c == '"') quoted = !quoted
            else if (!quoted && c == '\n') break
            else if (!quoted && c in counts) counts[c] = counts.getValue(c) + 1
        }
        return counts.maxBy { it.value }.key
    }

    private fun split(text: String, delimiter: Char): List<List<String>> {
        val records = mutableListOf<List<String>>()
        var record = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { record.add(cell.toString()); cell.setLength(0) }
        fun endRecord() { endCell(); records.add(record); record = mutableListOf() }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                // A quote only opens a quoted cell at its start; 7" single is just text.
                c == '"' && cell.isEmpty() -> quoted = true
                c == delimiter -> endCell()
                c == '\r' && text.getOrNull(i + 1) == '\n' -> Unit
                c == '\n' || c == '\r' -> endRecord()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || record.isNotEmpty()) endRecord()
        return records
    }

    /** Matches column names against the known aliases; each column is used at most once. */
    fun guessMapping(header: List<String>): Map<CsvField, Int> {
        val names = header.map { it.lowercase().replace('_', ' ').replace(Regex("\\s+"), " ").trim() }
        val used = mutableSetOf<Int>()
        return buildMap {
            for (field in CsvField.entries) {
                val column = field.aliases.firstNotNullOfOrNull { alias ->
                    names.indices.firstOrNull { it !in used && names[it] == alias }
                } ?: continue
                used += column
                put(field, column)
            }
        }
    }

    /** True when at least half of the authors are written as "Last, First". */
    fun looksFlipped(table: CsvTable, column: Int?): Boolean {
        val values = table.rows.mapNotNull { it.getOrNull(column ?: return false)?.trim()?.ifEmpty { null } }
        return values.isNotEmpty() && values.count { v -> v.substringBefore(';').count { it == ',' } == 1 } * 2 >= values.size
    }

    /** Turns rows into items with tag names. Rows without a title are skipped. */
    fun convert(table: CsvTable, options: CsvOptions, now: Long = System.currentTimeMillis()): List<Pair<Item, List<String>>> {
        fun List<String>.cell(field: CsvField): String =
            options.mapping[field]?.let { getOrNull(it) }?.trim().orEmpty()
                // Undo what export does.
                .let { if (it.startsWith('\'') && looksLikeFormula(it.drop(1))) it.drop(1) else it }

        val ratings = table.rows.map { number(it.cell(CsvField.RATING).substringBefore('/')) ?: 0f }
        val maxRating = ratings.maxOrNull() ?: 0f
        val columnScale = if (maxRating <= 5f) 5f else if (maxRating <= 10f) 10f else 100f

        val entries = table.rows.mapIndexedNotNull { index, row ->
            val title = row.cell(CsvField.TITLE)
            if (title.isEmpty()) return@mapIndexedNotNull null
            val type = parseType(row.cell(CsvField.TYPE)) ?: options.defaultType
            val finished = parseDate(row.cell(CsvField.FINISHED))
            val lentTo = row.cell(CsvField.LENT_TO).takeUnless(::isNo).orEmpty()
            val borrowedFrom = row.cell(CsvField.BORROWED_FROM).takeUnless(::isNo).orEmpty()
            val returned = row.cell(CsvField.LOAN_RETURNED).let { it.isNotEmpty() && !isNo(it) }
            val returnedOn = parseDate(row.cell(CsvField.LOAN_RETURNED))
            val loanDate = parseDate(row.cell(CsvField.LOAN_DATE))
            val borrowed = borrowedFrom.isNotEmpty()
            val scale = number(row.cell(CsvField.RATING).substringAfter('/', ""))?.takeIf { it > 0 } ?: columnScale

            val item = Item(
                type = type,
                title = title,
                creator = row.cell(CsvField.CREATOR).let { if (options.flipNames) flipNames(it) else it.split(';').map(String::trim).filter(String::isNotEmpty).joinToString(", ") },
                year = Regex("(?<!\\d)\\d{4}(?!\\d)").find(row.cell(CsvField.YEAR))?.value?.toInt(),
                status = (parseStatus(row.cell(CsvField.STATUS)) ?: when {
                    finished != null -> Status.FINISHED
                    else -> progressStatus(row.cell(CsvField.PAGES_READ), row.cell(CsvField.PAGES))
                        ?: if (row.cell(CsvField.STARTED).isNotEmpty()) Status.READING else Status.TO_READ
                }).forType(type),
                rating = (ratings[index] / scale * 10).roundToInt().coerceIn(0, 10) / 2f,
                coverUrl = row.cell(CsvField.COVER).takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty(),
                note = row.cell(CsvField.NOTE),
                series = row.cell(CsvField.SERIES),
                volume = parseVolume(row.cell(CsvField.VOLUME)),
                // Goodreads and Excel wrap numbers as ="978..."
                isbn = row.cell(CsvField.ISBN).trim('=', '"', '\''),
                finishedOn = finished,
                ownership = if (borrowed) Ownership.BORROWED else Ownership.MINE,
                lentOut = lentTo.isNotEmpty() && !returned,
                loanPerson = (if (borrowed) borrowedFrom else lentTo).takeUnless(::isYes).orEmpty(),
                loanDate = loanDate,
                gaveBackOn = if (borrowed && returned) returnedOn ?: loanDate ?: LocalDate.now() else null,
                // Keep the file's order: the library shows the newest first.
                createdAt = now - index,
            ).normalized()
            val tags = row.cell(CsvField.TAGS).split(',', ';', '|') + row.cell(CsvField.SHELF)
            item to tags.map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
        }
        return fillSeries(entries.map { it.first }).zip(entries) { item, (_, tags) -> item to tags }
    }

    /** Spreadsheets would run a cell that starts like this as a formula. */
    private fun looksLikeFormula(text: String) = text.removePrefix("'").firstOrNull()?.let { it in "=+-@" } == true

    /**
     * Writes all items in a form that [parse] and [convert] understand, and that spreadsheets open.
     * Own cover photos cannot be part of a text file.
     */
    fun export(items: List<ItemWithTags>): String {
        val columns: List<Pair<String, (ItemWithTags) -> String>> = listOf(
            "Title" to { it.item.title },
            // A comma could be read as "Last, First" when importing.
            "Author" to { entry -> entry.item.authors.joinToString("; ") },
            "Year" to { it.item.year?.toString().orEmpty() },
            "Media type" to { it.item.type.label },
            "Status" to { it.item.status.label(it.item.type, it.item.ownership) },
            "Finished on" to { it.item.finishedOn?.toString().orEmpty() },
            "Rating" to { entry -> entry.item.rating.takeIf { it > 0 }?.let { "$it/5" }.orEmpty() },
            "Series" to { it.item.series },
            "Volume" to { it.item.volume?.let(::volumeText).orEmpty() },
            "Tags" to { entry -> entry.tags.joinToString("; ") { it.name } },
            "ISBN" to { it.item.isbn },
            "Lent to" to { if (it.item.isLent) it.item.loanPerson.ifBlank { "yes" } else "" },
            "Borrowed from" to { if (it.item.ownership == Ownership.BORROWED) it.item.loanPerson.ifBlank { "yes" } else "" },
            "Loan date" to { it.item.loanDate?.toString().orEmpty() },
            "Returned on" to { it.item.gaveBackOn?.toString().orEmpty() },
            "Cover URL" to { if (it.item.hasOwnPhoto) "" else it.item.coverUrl },
            "Note" to { it.item.note },
        )
        fun cell(text: String): String {
            val safe = if (looksLikeFormula(text)) "'$text" else text
            return if (safe.any { it in ",;\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
        }
        val rows = listOf(columns.map { it.first }) + items.map { entry -> columns.map { (_, value) -> cell(value(entry)) } }
        // The byte order mark tells Excel that this is UTF-8.
        return rows.joinToString("\r\n", prefix = "\uFEFF", postfix = "\r\n") { it.joinToString(",") }
    }

    private fun isNo(s: String) = s.lowercase() in setOf("no", "false", "0", "-", "n/a")
    private fun isYes(s: String) = s.lowercase() in setOf("yes", "true", "1", "x")

    private fun number(s: String): Float? = s.trim().removeSuffix("%").trim().replace(',', '.').toFloatOrNull()

    private fun flipNames(names: String) = names.split(';').joinToString(", ") { name ->
        val parts = name.split(',').map(String::trim)
        if (parts.size == 2 && parts.all(String::isNotEmpty)) "${parts[1]} ${parts[0]}" else name.trim()
    }

    private fun progressStatus(readText: String, totalText: String): Status? {
        val read = number(readText.substringBefore('/')) ?: return null
        val total = if (readText.trim().endsWith('%')) 100f
        else number(readText.substringAfter('/', "")) ?: number(totalText) ?: 0f
        return when {
            read <= 0 -> null
            total > 0 && read >= total -> Status.FINISHED
            else -> Status.READING
        }
    }

    private fun parseStatus(text: String): Status? =
        when (text.lowercase().replace(Regex("[-_\\s]+"), " ").trim()) {
            "to read", "unread", "not read", "want to read", "tbr", "not started", "owned", "false", "no" -> Status.TO_READ
            "reading", "currently reading", "in progress", "started", "playing", "listening" -> Status.READING
            "read", "finished", "completed", "complete", "done", "true", "yes" -> Status.FINISHED
            "wishlist", "wish list", "wanted", "to buy" -> Status.WISHLIST
            else -> null
        }

    private fun parseType(text: String): MediaType? {
        val t = text.lowercase()
        return when {
            "game" in t -> MediaType.GAME
            t == "cd" || t == "cds" || "music" in t || "album" in t || "audio cd" in t -> MediaType.CD
            "book" in t -> MediaType.BOOK
            else -> null
        }
    }

    private val dateFormats = listOf(
        "uuuu-M-d", "uuuu/M/d", "uuuu.M.d",
        // Day first, as written in Belgium; month first only when the other cannot be right.
        "d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "M/d/uuuu",
        "d MMM uuuu", "d MMMM uuuu", "MMM d, uuuu", "MMMM d, uuuu",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT) }

    fun parseDate(text: String): LocalDate? {
        // Drop a time of day: "2026-02-10T12:00" or "2026-02-10 12:00:00"
        val s = text.trim().replace(Regex("[T ]\\d{1,2}:\\d{2}.*$"), "")
        if (s.isEmpty()) return null
        return dateFormats.firstNotNullOfOrNull { format ->
            try { LocalDate.parse(s, format) } catch (_: DateTimeParseException) { null }
        }
    }
}
