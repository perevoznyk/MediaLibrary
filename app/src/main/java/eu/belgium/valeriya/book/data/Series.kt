package eu.belgium.valeriya.book.data

import java.text.Normalizer

/** Lower case without accents, for comparing names. */
fun fold(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** The same series may be written with other capitals, accents or punctuation. */
fun seriesKey(name: String): String = fold(name).filter(Char::isLetterOrDigit)

/** "3" rather than "3.0", but "3.5" stays. */
fun volumeText(volume: Float): String = if (volume % 1f == 0f) volume.toInt().toString() else volume.toString()

fun parseVolume(text: String): Float? = text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..9999f }

/** For example "Spy x Family, volume 3"; empty without a series. */
val Item.seriesText: String
    get() = if (series.isBlank()) "" else series + volume?.let { ", volume ${volumeText(it)}" }.orEmpty()

private const val NUMBER = "(\\d{1,3}(?:\\.\\d)?)(?!\\d)"

/** "Name, Vol. 3", "Name Tome 3" or the French "Name T03" */
private val volumeInTitle = Regex("^(.+?)[\\s,:-]+(?:(?i:vol(?:ume)?|tome|deel|band|том)\\.?\\s*|T)$NUMBER")

/** The line that the converted Bookshelf export has in its notes. */
private val lineInNote = Regex("^Series: (.+?)(?:, volume $NUMBER)?\\s*$", RegexOption.MULTILINE)

/** "Title (Name, #3)" */
private val numberInTitle = Regex("\\(([^()]+?),?\\s*#$NUMBER[^)]*\\)")

/**
 * Reads the series from the title or the note, or returns null. A volume in the title goes first: notes
 * may name one series in several languages.
 */
fun findSeries(title: String, note: String): Pair<String, Float?>? {
    val match = volumeInTitle.find(title) ?: lineInNote.find(note) ?: numberInTitle.find(title) ?: return null
    // "Name (Light Novel)" and "Name" are the same series.
    val name = match.groupValues[1].replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()
    return if (name.isEmpty()) null else name to match.groupValues[2].toFloatOrNull()
}

/** Fills in the series of books that have none, using one spelling per series; [known] spellings go first. */
fun fillSeries(items: List<Item>, known: Collection<String> = emptyList()): List<Item> {
    val spelling = HashMap<String, String>()
    (known + items.map { it.series }).filter(String::isNotBlank).forEach { spelling.putIfAbsent(seriesKey(it), it) }
    return items.map { item ->
        if (item.type != MediaType.BOOK || item.series.isNotBlank()) return@map item
        val (name, volume) = findSeries(item.title, item.note) ?: return@map item
        item.copy(series = spelling.getOrPut(seriesKey(name)) { name }, volume = volume)
    }
}
