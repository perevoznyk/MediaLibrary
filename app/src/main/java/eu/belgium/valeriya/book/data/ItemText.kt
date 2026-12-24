package eu.belgium.valeriya.book.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun LocalDate.display(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** Empty when the item is not rated. */
val Item.ratingText: String
    get() = if (rating > 0) "${if (rating % 1f == 0f) rating.toInt() else rating} / 5" else ""

/** Empty when the item is neither lent out nor borrowed. */
val Item.loanText: String
    get() {
        val person = loanPerson.ifBlank { "someone" }
        return when {
            isLent -> "Lent to $person"
            ownership == Ownership.BORROWED -> "Borrowed from $person"
            else -> return ""
        } + loanDate?.let { " since ${it.display()}" }.orEmpty() + gaveBackOn?.let { ", gave back ${it.display()}" }.orEmpty()
    }

/** The item as plain text for other apps. Tags are left out on purpose. */
fun Item.shareText(): String {
    val details = listOf(
        "Type" to type.label,
        "Series" to seriesText,
        "Year" to year?.toString().orEmpty(),
        "Status" to status.label(type, ownership),
        "Finished on" to finishedOn?.display().orEmpty(),
        "Rating" to ratingText,
        "Loan" to loanText,
        (if (type == MediaType.BOOK) "ISBN" else "Barcode") to isbn,
    ).filter { it.second.isNotBlank() }.joinToString("\n") { (label, value) -> "$label: $value" }
    val heading = listOf(title, creator).filter(String::isNotBlank).joinToString("\n")
    return listOf(heading, details, note).filter(String::isNotBlank).joinToString("\n\n")
}
