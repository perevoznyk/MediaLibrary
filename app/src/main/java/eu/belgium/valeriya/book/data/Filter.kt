package eu.belgium.valeriya.book.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class LibraryTab(val label: String, val type: MediaType?) {
    ALL("All", null), BOOKS("Books", MediaType.BOOK), GAMES("Games", MediaType.GAME), CDS("CDs", MediaType.CD), LOANS("Loans", null)
}

enum class RatingFilter(val label: String, private val range: ClosedFloatingPointRange<Float>) {
    UNRATED("Not rated", 0f..0f),
    FROM_2("2 ★ and up", 2f..5f),
    FROM_3("3 ★ and up", 3f..5f),
    FROM_4("4 ★ and up", 4f..5f),
    FROM_4_5("4.5 ★ and up", 4.5f..5f);

    fun matches(rating: Float) = rating in range
}

/**
 * The choices of the filter screen, remembered between sessions. An item must fit every kind of choice that
 * is made; within one kind any of the choices will do, except for tags with [matchAllTags].
 * Authors and series are stored as [seriesKey], so different spellings count as the same name.
 */
@Serializable
data class ItemFilter(
    val authors: Set<String> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val matchAllTags: Boolean = false,
    val series: Set<String> = emptySet(),
    val statuses: Set<Status> = emptySet(),
    val rating: RatingFilter? = null,
) {
    /** How many kinds of choices are made. */
    val count get() = listOf(authors, tagIds, series, statuses).count { it.isNotEmpty() } + (if (rating != null) 1 else 0)

    /** Leaves out authors, tags and series that no item has any more: they would hide everything. */
    fun knownIn(items: List<ItemWithTags>): ItemFilter {
        if (count == 0) return this
        return copy(
            authors = authors intersect items.flatMapTo(HashSet()) { it.item.authorKeys },
            tagIds = tagIds intersect items.flatMapTo(HashSet()) { entry -> entry.tags.map { it.id } },
            series = series intersect items.mapTo(HashSet()) { seriesKey(it.item.series) },
        )
    }

    fun matches(entry: ItemWithTags): Boolean {
        val item = entry.item
        return (authors.isEmpty() || item.authorKeys.any(authors::contains)) &&
            (tagIds.isEmpty() || entry.tags.map { it.id }.let { if (matchAllTags) it.containsAll(tagIds) else it.any(tagIds::contains) }) &&
            (series.isEmpty() || seriesKey(item.series) in series) &&
            (statuses.isEmpty() || item.status in statuses) &&
            (rating == null || rating.matches(item.rating))
    }

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Anything unreadable means no filter. */
        fun parse(text: String?): ItemFilter = try {
            text?.let { json.decodeFromString<ItemFilter>(it) } ?: ItemFilter()
        } catch (_: IllegalArgumentException) {
            ItemFilter()
        }
    }
}

data class LibraryFilter(val tab: LibraryTab = LibraryTab.ALL, val query: String = "", val choices: ItemFilter = ItemFilter())

/** Loans show active loans only; the filter choices do not apply there. */
fun filterItems(items: List<ItemWithTags>, filter: LibraryFilter): List<ItemWithTags> {
    val words = filter.query.lowercase().split(' ').filter(String::isNotBlank)
    val choices = filter.choices.knownIn(items)
    return items.filter { entry ->
        val item = entry.item
        val inTab = when (filter.tab) {
            LibraryTab.LOANS -> item.isLent || item.ownership == Ownership.BORROWED
            else -> !item.isArchived && (filter.tab.type == null || item.type == filter.tab.type) && choices.matches(entry)
        }
        inTab && (words.isEmpty() || entry.searchText().let { text -> words.all(text::contains) })
    }
}

data class FilterOption(val key: String, val label: String, val color: Int? = null)

class FilterOptions(
    val authors: List<FilterOption>,
    val tags: List<FilterOption>,
    val series: List<FilterOption>,
    val statuses: List<Pair<Status, String>>,
)

/** Everything there is to choose from in these items. */
fun filterOptions(items: List<ItemWithTags>): FilterOptions {
    fun names(names: List<String>) = names.map { FilterOption(seriesKey(it), it) }.filter { it.key.isNotEmpty() }.distinctBy { it.key }
    return FilterOptions(
        authors = names(items.flatMap { it.item.authors }).sortedBy { fold(familyName(it.label)) },
        tags = items.flatMap { it.tags }.distinctBy { it.id }.sortedBy { fold(it.name) }.map { FilterOption(it.id, it.name, it.color) },
        series = names(items.map { it.item.series }).sortedBy { fold(it.label) },
        // One status can have several names: a game is played, a CD is listened to.
        statuses = items.map { it.item }.groupBy { it.status }.toList().sortedBy { statusOrder.indexOf(it.first) }
            .map { (status, found) -> status to found.map { status.label(it.type, it.ownership) }.distinct().sorted().joinToString(" / ") },
    )
}

val Item.authors: List<String> get() = creator.split(',').map(String::trim).filter(String::isNotEmpty)
private val Item.authorKeys get() = authors.map(::seriesKey)

private fun ItemWithTags.searchText(): String = buildString {
    with(item) {
        listOf(title, creator, year?.toString().orEmpty(), isbn, note, loanPerson, series, status.label(type, ownership))
            .forEach { append(it).append('\n') }
    }
    tags.forEach { append(it.name).append('\n') }
}.lowercase()
