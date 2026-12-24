package eu.belgium.valeriya.book.data

data class LibraryStats(
    val finishedBooks: Int,
    val ownedTotal: Int,
    val ownedByType: List<Pair<String, Int>>,
    val byStatus: List<Pair<String, Int>>,
    val topTags: List<Pair<Tag, Int>>,
    val lentOut: Int,
    val borrowed: Int,
)

fun computeStats(all: List<ItemWithTags>, year: Int): LibraryStats {
    val items = all.map { it.item }
    val mine = items.filter { it.ownership == Ownership.MINE }
    val owned = mine.filter { it.isOwned }
    return LibraryStats(
        // Borrowed books count here, given back or not: they were still read.
        finishedBooks = items.count {
            it.type == MediaType.BOOK && it.status == Status.FINISHED && it.finishedOn?.year == year
        },
        ownedTotal = owned.size,
        ownedByType = MediaType.entries.map { t -> t.plural to owned.count { it.type == t } },
        byStatus = MediaType.entries.flatMap { t -> t.statuses.map { t to it } }
            .groupBy({ (t, s) -> s.label(t) }, { (t, s) -> mine.count { it.type == t && it.status == s } })
            .map { (label, counts) -> label to counts.sum() }
            .filter { it.second > 0 }
            .sortedBy { it.first == Status.WISHLIST.label(MediaType.BOOK) },
        topTags = all.filter { it.item.ownership == Ownership.MINE }
            .flatMap { it.tags }.groupingBy { it }.eachCount().toList()
            .sortedWith(compareByDescending<Pair<Tag, Int>> { it.second }.thenBy { it.first.name.lowercase() })
            .take(8),
        lentOut = items.count { it.isLent },
        borrowed = items.count { it.isBorrowed },
    )
}
