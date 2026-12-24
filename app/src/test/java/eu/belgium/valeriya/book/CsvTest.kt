package eu.belgium.valeriya.book

import eu.belgium.valeriya.book.data.Csv
import eu.belgium.valeriya.book.data.CsvField
import eu.belgium.valeriya.book.data.CsvOptions
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.Status
import eu.belgium.valeriya.book.data.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvTest {
    private fun import(text: String, flip: Boolean = false): List<Pair<Item, List<String>>> {
        val table = Csv.parse(text)
        return Csv.convert(table, CsvOptions(Csv.guessMapping(table.header), flipNames = flip))
    }

    @Test fun quotedCellsKeepSeparatorsQuotesAndLineBreaks() {
        val table = Csv.parse("Title,Note\r\n\"A, \"\"B\"\"\",\"one\ntwo\"\r\n7\" single,x\r\n")
        assertEquals(listOf(listOf("A, \"B\"", "one\ntwo"), listOf("7\" single", "x")), table.rows)
    }

    @Test fun detectsSemicolonsAndExcelSeparatorLine() {
        assertEquals(listOf("Title", "Author"), Csv.parse("Title;Author\nA;B, C").header)
        assertEquals(listOf("Title", "Author"), Csv.parse("sep=;\r\nTitle;Author\r\nA;B").header)
    }

    @Test fun decodesByteOrderMarksAndOldWindowsFiles() {
        assertEquals("Titel é", Csv.decode("\uFEFFTitel é".toByteArray()))
        assertEquals("Titel é", Csv.decode(byteArrayOf(-1, -2) + "Titel é".toByteArray(Charsets.UTF_16LE)))
        assertEquals("Titel é", Csv.decode("Titel é".toByteArray(Charsets.ISO_8859_1)))
    }

    @Test fun importsAReadingListWithoutStatusColumn() {
        val items = import(
            """
            Title,Author,Published date,Pages,Pages read,Started reading on,Finished reading on,Shelf,Tags,Rating,Lent to,Lent on
            Kleine Zaches genannt Zinnober,"Hoffmann, E.T.A.",1819,138,138,,2026-03-04,My books,"classic, german",4.5,,
            Agnes Aubert's Mystical Cat Shelter,"Fawcett, Heather",2026-02-17,368,0,,,My books,,,Anna,2026-05-01
            Silent Reading,Priest,2026-02-10,449,100,,,My books,,,,
            """.trimIndent(),
            flip = true,
        )
        val (zaches, tags) = items[0]
        assertEquals("E.T.A. Hoffmann", zaches.creator)
        assertEquals(1819, zaches.year)
        assertEquals(Status.FINISHED, zaches.status)
        assertEquals(LocalDate.of(2026, 3, 4), zaches.finishedOn)
        assertEquals(4.5f, zaches.rating)
        assertEquals(listOf("classic", "german", "My books"), tags)

        val cat = items[1].first
        assertEquals(Status.TO_READ, cat.status)
        assertTrue(cat.isLent)
        assertEquals("Anna", cat.loanPerson)
        assertEquals(LocalDate.of(2026, 5, 1), cat.loanDate)

        assertEquals("Priest", items[2].first.creator)
        assertEquals(Status.READING, items[2].first.status)
        assertTrue("file order is kept", items[0].first.createdAt > items[1].first.createdAt)
    }

    @Test fun returnedLoansAreNotActive() {
        val items = import("Title,Lent to,Borrowed from,Returned on\nA,Tom,,2026-01-02\nB,,Eva,2026-01-02\nC,,Eva,\n").map { it.first }
        assertFalse(items[0].isLent)
        assertTrue(items[1].isArchived)
        assertTrue(items[2].isBorrowed)
    }

    @Test fun ratingScalesAreNormalised() {
        assertEquals(listOf(4f, 5f), import("Title,Rating\nA,8\nB,10").map { it.first.rating })
        assertEquals(listOf(4.5f, 2f), import("Title,Rating\nA,\"4,5\"\nB,4/10").map { it.first.rating })
    }

    @Test fun mediaTypeColumnPicksTheMatchingStatuses() {
        val items = import("Title,Type,Status\nZelda,Video game,Finished\nOK Computer,CD,Reading\nDune,Book,Wishlist").map { it.first }
        assertEquals(listOf(MediaType.GAME, MediaType.CD, MediaType.BOOK), items.map { it.type })
        assertEquals(listOf(Status.COMPLETED, Status.PLAYING, Status.WISHLIST), items.map { it.status })
    }

    @Test fun datesAreDayFirst() {
        val expected = LocalDate.of(2026, 3, 4)
        for (text in listOf("2026-03-04", "04/03/2026", "4.3.2026", "Mar 4, 2026", "4 March 2026", "2026-03-04 10:30:00")) {
            assertEquals(text, expected, Csv.parseDate(text))
        }
        assertEquals(LocalDate.of(2026, 3, 25), Csv.parseDate("03/25/2026"))
        assertEquals(null, Csv.parseDate("someday"))
    }

    @Test fun recognisesLastFirstNames() {
        val table = Csv.parse("Title,Author\nA,\"Fawcett, Heather\"\nB,\"Seo, Dongwon\"\nC,Priest")
        assertTrue(Csv.looksFlipped(table, Csv.guessMapping(table.header)[CsvField.CREATOR]))
        assertFalse(Csv.looksFlipped(table, null))
    }

    @Test fun emptyFilesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { Csv.parse("") }
        assertThrows(IllegalArgumentException::class.java) { Csv.parse("Title,Author\n") }
    }

    @Test fun exportCanBeImportedAgain() {
        val day = LocalDate.of(2026, 3, 1)
        val items = listOf(
            Item(title = "Say \"hi\", twice", creator = "Heather Fawcett, Ann B", year = 2024, status = Status.FINISHED, finishedOn = day, rating = 4.5f,
                isbn = "9780340960196", note = "=1+1\nline; two", series = "S", volume = 1.5f, coverUrl = "https://example.com/a.jpg"),
            Item(title = "'-quoted", creator = "=X", lentOut = true, loanPerson = "Anna", loanDate = day, note = "- a list"),
            Item(title = "Back", ownership = Ownership.BORROWED, loanDate = day, gaveBackOn = day),
            Item(title = "Game", type = MediaType.GAME, status = Status.PLAYING, rating = 0.5f),
            Item(title = "Диск", type = MediaType.CD, status = Status.WISHLIST),
            Item(title = "Photo", coverUrl = "photo:1", status = Status.READING),
        )
        val tag = Tag(name = "x", color = 1)
        val text = Csv.export(items.map { ItemWithTags(it, if (it === items[0]) listOf(tag.copy(name = "a"), tag.copy(name = "b c")) else emptyList()) })
        val table = Csv.parse(Csv.decode(text.toByteArray()))
        val mapping = Csv.guessMapping(table.header)
        assertEquals("every column is recognised", table.header.size, mapping.size)
        val back = Csv.convert(table, CsvOptions(mapping, flipNames = Csv.looksFlipped(table, mapping[CsvField.CREATOR])))
        assertEquals(listOf("a", "b c"), back[0].second)
        items.zip(back).forEach { (before, after) ->
            assertEquals(before.copy(coverUrl = if (before.title == "Photo") "" else before.coverUrl), after.first.copy(id = before.id, createdAt = before.createdAt))
        }
    }
}
