package eu.belgium.valeriya.book.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow

class Suggestion(val entry: ItemWithTags, val reasons: List<String>)

class Suggestions(
    val books: List<Suggestion>,
    /** Books being read that belong to a series without a next volume to read. */
    val seriesWithoutNext: List<Item>,
)

/**
 * Chooses from the To Read list. The next volume of a series that is being read always comes first. The
 * others are scored by how the reader rated the same series, author and tags; recent books count more.
 */
fun suggestNext(all: List<ItemWithTags>, today: LocalDate = LocalDate.now(), limit: Int = 5): Suggestions {
    val books = all.filter { it.item.type == MediaType.BOOK }
    val rated = books.filter { it.item.status == Status.FINISHED && it.item.rating > 0 }
    val average = if (rated.isEmpty()) 0.0 else rated.map { it.item.rating.toDouble() }.average()

    /** Counts up to double for a book finished today, and half of that extra after half a year. */
    fun weight(item: Item): Double {
        val days = item.finishedOn?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) } ?: return 1.0
        return 1 + 0.5.pow(days / 180.0)
    }

    /** How much better or worse than average the books were rated; careful when there are only a few. */
    fun liking(entries: List<ItemWithTags>): Double =
        entries.sumOf { weight(it.item) * (it.item.rating - average) } / (entries.sumOf { weight(it.item) } + 1)

    fun authors(item: Item) = item.creator.split(',').map(::seriesKey).filter(String::isNotEmpty).toSet()
    val byAuthor = rated.flatMap { e -> authors(e.item).map { it to e } }.groupBy({ it.first }, { it.second })
    val byTag = rated.flatMap { e -> e.tags.map { it.id to e } }.groupBy({ it.first }, { it.second })
    val bySeries = books.filter { it.item.series.isNotBlank() }.groupBy { seriesKey(it.item.series) }

    class Candidate(val entry: ItemWithTags, val score: Double, val reasons: List<String>)

    fun candidate(entry: ItemWithTags, seriesScore: Double = 0.0, seriesReasons: List<String> = emptyList()): Candidate {
        val item = entry.item
        val reasons = seriesReasons.toMutableList()
        var score = seriesScore
        authors(item).mapNotNull { byAuthor[it] }.maxByOrNull(::liking)?.let { read ->
            val liking = liking(read)
            score += 1.5 * liking + 0.3
            // The series says the same thing about its author already.
            if (liking > 0 && seriesReasons.isEmpty()) {
                reasons += "You rated ${item.creator} ${"%.1f".format(read.map { it.item.rating }.average())} on average"
            }
        }
        val tags = entry.tags.mapNotNull { tag -> byTag[tag.id]?.let { tag to liking(it) } }
        if (tags.isNotEmpty()) {
            score += tags.map { it.second }.average()
            tags.filter { it.second > 0.1 }.maxByOrNull { it.second }?.let { reasons += "You like books tagged “${it.first.name}”" }
        }
        if (item.isBorrowed) {
            score += 0.3
            reasons += item.loanText
        }
        return Candidate(entry, score, reasons.ifEmpty { listOf("On your To Read list") })
    }

    fun unread(entry: ItemWithTags) = entry.item.status == Status.TO_READ && !entry.item.isArchived

    val seriesWithoutNext = mutableListOf<Item>()
    val candidates = books.filter { it.item.series.isBlank() && unread(it) && !it.item.isLent }.map { candidate(it) }.toMutableList()

    for (volumes in bySeries.values) {
        val reading = volumes.filter { it.item.status == Status.READING }.maxByOrNull { it.item.volume ?: 0f }?.item
        val finished = volumes.filter { it.item.status == Status.FINISHED }
        val last = reading ?: finished.maxByOrNull { it.item.volume ?: 0f }?.item
        val lastVolume = last?.volume
        val waiting = volumes.filter(::unread).sortedBy { it.item.volume ?: Float.MAX_VALUE }
        val following = waiting.firstOrNull { lastVolume == null || (it.item.volume ?: Float.MAX_VALUE) > lastVolume }
        // While reading, only a later volume is "next"; otherwise a volume that was skipped is fine too.
        val next = (following ?: waiting.firstOrNull().takeIf { reading == null })?.takeUnless { it.item.isLent }
        if (next == null) {
            reading?.let(seriesWithoutNext::add)
            continue
        }
        val volume = next.item.volume
        val reasons = mutableListOf<String>()
        var score = 0.0
        if (last != null) {
            val position = last.volume?.let { "volume ${volumeText(it)} of ${last.series}" } ?: last.series
            reasons += if (reading != null) {
                "Next in the series: you are reading $position"
            } else {
                "Next in the series: you finished $position" + if (last.rating > 0) " and rated it ${last.ratingText}" else ""
            }
            score = if (reading != null) 100.0 else 1 + 1.5 * liking(finished.filter { it.item.rating > 0 })
            val lastRead = finished.mapNotNull { it.item.finishedOn }.maxOrNull()
            if (lastRead != null && ChronoUnit.DAYS.between(lastRead, today) <= 90) score += 0.5
        }
        val expected = (lastVolume ?: 0f).toInt() + 1
        if (volume != null && volume > expected) {
            score -= 1
            reasons += "Volume $expected is not in your library".takeIf { volumes.none { it.item.volume == expected.toFloat() } }
                ?: "You have not read volume $expected"
        }
        candidates += candidate(next, score, reasons)
    }
    val best = candidates.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.entry.item.createdAt })
    return Suggestions(best.take(limit).map { Suggestion(it.entry, it.reasons) }, seriesWithoutNext)
}
