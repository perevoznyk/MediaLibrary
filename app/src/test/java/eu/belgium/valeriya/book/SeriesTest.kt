package eu.belgium.valeriya.book

import eu.belgium.valeriya.book.data.Backup
import eu.belgium.valeriya.book.data.BackupItem
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.LibrarySort
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.Status
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.fillSeries
import eu.belgium.valeriya.book.data.findSeries
import eu.belgium.valeriya.book.data.seriesText
import eu.belgium.valeriya.book.data.sortItems
import eu.belgium.valeriya.book.data.suggestNext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeriesTest {
    private val today = LocalDate.of(2026, 6, 1)

    private fun book(title: String, status: Status = Status.TO_READ, rating: Float = 0f, series: String = "", volume: Float? = null, author: String = "", vararg tags: Tag) =
        ItemWithTags(Item(title = title, creator = author, status = status, rating = rating, series = series, volume = volume, createdAt = title.hashCode().toLong()), tags.toList())

    private fun titles(entries: List<ItemWithTags>) = entries.map { it.item.title }

    @Test fun readsTheSeriesFromTitleOrNote() {
        assertEquals("Spy x Family" to 10f, findSeries("Spy x Family, Vol. 10", "Series: SPY×FAMILY, volume 10"))
        assertEquals("Raven" to 2f, findSeries("Raven (Light Novel) Vol. 2", ""))
        assertEquals("Black Butler" to 3f, findSeries("Black Butler, Tome 3", ""))
        assertEquals("Les Carnets de l'apothicaire" to 1f, findSeries("Les Carnets de l'apothicaire T01 à 3 euros", ""))
        assertEquals("The Empyrean" to 3f, findSeries("Onyx Storm (Fourth Wing #3)", "Series: The Empyrean, volume 3\nPublisher: X"))
        assertEquals("Dune" to 1f, findSeries("Dune (Dune, #1)", ""))
        assertEquals("Saga" to null, findSeries("A title", "Series: Saga"))
        for (title in listOf("1984", "Catch-22", "Fahrenheit 451", "Terminator T1000", "Ocean's 11", "Revolver 3")) assertNull(title, findSeries(title, ""))
    }

    @Test fun oneSpellingPerSeriesAndExistingValuesStay() {
        val items = fillSeries(
            listOf(Item(title = "ÉTOILE, Tome 2"), Item(title = "Étoile, Tome 1"), Item(title = "X, Vol. 1", series = "Mine"), Item(title = "Y, Vol. 1", type = MediaType.CD)),
            known = listOf("Etoile"),
        )
        assertEquals(listOf("Etoile, volume 2", "Etoile, volume 1", "Mine", ""), items.map { it.seriesText })
    }

    @Test fun olderBackupsGetTheirSeries() {
        fun series(version: Int) = Backup.parse(Backup(Backup.APP, version, listOf(BackupItem(Item(title = "X, Vol. 2")))).toJson()).items.single().item.series
        assertEquals("X", series(1))
        assertEquals("", series(2))
    }

    @Test fun sortsWithEmptyValuesLast() {
        val a = book("Vol 10", Status.FINISHED, 4f, "S", 10f, "Ryōsuke Takeuchi", Tag("1", "zebra", 0), Tag("2", "apple", 0))
        val b = book("Vol 9", Status.TO_READ, 4f, "S", 9f, "Ryosuke Takeuchi", Tag("3", "Banana", 0))
        val c = book("Alone", Status.READING, 5f, author = "Zoë Adams, Bob Young")
        val d = book("Nobody", Status.WISHLIST).let { it.copy(item = it.item.copy(year = 1999)) }
        val all = listOf(d, a, b, c)
        fun sorted(sort: LibrarySort) = titles(sortItems(all, sort))
        assertEquals(titles(all), sorted(LibrarySort.NEWEST))
        assertEquals(listOf("Alone", "Vol 9", "Vol 10", "Nobody"), sorted(LibrarySort.AUTHOR))
        assertEquals(listOf("Vol 10", "Vol 9", "Alone", "Nobody"), sorted(LibrarySort.TAG))
        assertEquals("Nobody", sorted(LibrarySort.YEAR).first())
        assertEquals(listOf("Alone", "Vol 9", "Vol 10", "Nobody"), sorted(LibrarySort.STATUS))
        assertEquals(listOf("Alone", "Vol 9", "Vol 10", "Nobody"), sorted(LibrarySort.RATING))
    }

    @Test fun theNextVolumeComesFirst() {
        val all = listOf(
            book("S1", Status.FINISHED, 1f, "S", 1f), book("S2", Status.READING, 0f, "S", 2f),
            book("S4", series = "s", volume = 4f), book("S3", series = "S", volume = 3f),
            book("Loved author", author = "A"), book("Old", Status.FINISHED, 5f, author = "A"),
        )
        val found = suggestNext(all, today).books
        assertEquals("S3", found.first().entry.item.title)
        assertTrue(found.first().reasons.single().contains("you are reading volume 2 of S"))
        assertEquals("only one volume per series", listOf("S3", "Loved author"), found.map { it.entry.item.title })
    }

    @Test fun saysWhenThereIsNoNextVolume() {
        val found = suggestNext(listOf(book("S1", series = "S", volume = 1f), book("S2", Status.READING, 0f, "S", 2f)), today)
        assertEquals(emptyList<String>(), found.books.map { it.entry.item.title })
        assertEquals("S, volume 2", found.seriesWithoutNext.single().seriesText)
    }

    @Test fun ratingsDecideAndUnavailableBooksAreLeftOut() {
        val cosy = Tag("1", "cosy", 0)
        val war = Tag("2", "war", 0)
        val lent = book("Lent", author = "Good").let { it.copy(item = it.item.copy(lentOut = true)) }
        val all = listOf(
            book("G1", Status.FINISHED, 5f, author = "Good"), book("B1", Status.FINISHED, 1f, author = "Bad"),
            book("T1", Status.FINISHED, 4.5f, "", null, "", cosy), book("T2", Status.FINISHED, 1.5f, "", null, "", war),
            book("Bad 2", author = "Bad"), book("War", "", war), book("Neutral"), book("Cosy", "", cosy), book("Good 2", author = "Good"),
            lent, book("Wish", Status.WISHLIST, author = "Good"),
        )
        assertEquals(listOf("Good 2", "Cosy", "Neutral", "War", "Bad 2"), suggestNext(all, today).books.map { it.entry.item.title })
        assertEquals(1, suggestNext(listOf(book("Only")), today).books.size)
        assertEquals(0, suggestNext(emptyList(), today).books.size)
    }

    private fun book(title: String, author: String, tag: Tag) = book(title, Status.TO_READ, 0f, "", null, author, tag)
}
