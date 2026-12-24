package eu.belgium.valeriya.book.data

/** What a PDF report contains. */
sealed interface ReportRequest {
    val title: String

    data object AllItems : ReportRequest { override val title = "All items" }

    /** An empty selection means every group. */
    data class ByGroup(val types: Set<MediaType> = emptySet()) : ReportRequest { override val title = "Items per group" }

    /** An empty selection means every tag, followed by the items without one. */
    data class ByTag(val tagIds: Set<String> = emptySet()) : ReportRequest { override val title = "Items per tag" }

    data class SingleItem(val entry: ItemWithTags) : ReportRequest { override val title get() = entry.item.title }

    val fileName: String
        get() = title.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(60).ifEmpty { "report" } + ".pdf"
}

data class ReportSection(val title: String?, val color: Int?, val entries: List<ItemWithTags>)

/** Shows the same items as the All tab, so borrowed items that went back are left out. */
fun reportSections(request: ReportRequest, all: List<ItemWithTags>): List<ReportSection> {
    val entries = all.filter { !it.item.isArchived }.sortedBy { it.item.title.lowercase() }
    return when (request) {
        is ReportRequest.AllItems -> listOf(ReportSection(null, null, entries))
        is ReportRequest.ByGroup -> MediaType.entries.filter { request.types.isEmpty() || it in request.types }
            .map { type -> ReportSection(type.plural, null, entries.filter { it.item.type == type }) }
        is ReportRequest.ByTag -> {
            val tags = entries.flatMap { it.tags }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
                .filter { request.tagIds.isEmpty() || it.id in request.tagIds }
            val sections = tags.map { tag -> ReportSection(tag.name, tag.color, entries.filter { e -> e.tags.any { it.id == tag.id } }) }
            if (request.tagIds.isEmpty()) sections + ReportSection("Without tag", null, entries.filter { it.tags.isEmpty() }) else sections
        }
        is ReportRequest.SingleItem -> listOf(ReportSection(null, null, listOf(request.entry)))
    }.filter { it.entries.isNotEmpty() }
}
