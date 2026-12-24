package eu.belgium.valeriya.book.data

import java.text.Collator

enum class LibrarySort(val label: String, val short: String) {
    NEWEST("Recently added", "Newest"),
    AUTHOR("Author", "Author"),
    TAG("Tag", "Tag"),
    YEAR("Publication date", "Published"),
    STATUS("Reading status", "Status"),
    RATING("Rating", "Rating"),
}

/** What is in progress comes first, wishes come last. */
internal val statusOrder = listOf(
    Status.READING, Status.PLAYING, Status.TO_READ, Status.OWNED, Status.FINISHED, Status.COMPLETED, Status.WISHLIST,
)

/** The family name of the first author: "Natsu Hyuuga, Itsuki Nanao" is sorted under Hyuuga. */
internal fun familyName(creator: String) = creator.substringBefore(',').trim().substringAfterLast(' ')

/** Expects the newest item first. Items without the sorted value go last. */
fun sortItems(items: List<ItemWithTags>, sort: LibrarySort): List<ItemWithTags> {
    if (sort == LibrarySort.NEWEST) return items
    // Ignores capitals and accents, so one author with two spellings stays together.
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    val text = Comparator<String?> { a, b ->
        val (first, second) = a.orEmpty() to b.orEmpty()
        when {
            first.isBlank() || second.isBlank() -> first.isBlank().compareTo(second.isBlank())
            else -> collator.compare(first, second)
        }
    }
    val primary: Comparator<ItemWithTags> = when (sort) {
        LibrarySort.AUTHOR -> compareBy<ItemWithTags, String?>(text) { familyName(it.item.creator) }.thenBy(text) { it.item.creator }
        LibrarySort.TAG -> compareBy(text) { it.firstTag?.name }
        LibrarySort.YEAR -> compareByDescending { it.item.year ?: Int.MIN_VALUE }
        LibrarySort.STATUS -> compareBy { statusOrder.indexOf(it.item.status) }
        LibrarySort.RATING -> compareByDescending { it.item.rating }
        LibrarySort.NEWEST -> error("handled above")
    }
    // Volumes of a series stay together, and volume 10 comes after volume 9.
    return items.sortedWith(
        primary.thenBy(text) { it.item.series.ifBlank { it.item.title } }
            .thenBy { it.item.volume ?: Float.MAX_VALUE }
            .thenBy(text) { it.item.title },
    )
}

/** An item with several tags is sorted under the first one in the alphabet. */
val ItemWithTags.firstTag: Tag? get() = tags.minByOrNull { it.name.lowercase() }
