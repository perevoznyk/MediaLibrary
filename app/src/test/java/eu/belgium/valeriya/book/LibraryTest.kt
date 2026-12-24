package eu.belgium.valeriya.book

import eu.belgium.valeriya.book.data.Backup
import eu.belgium.valeriya.book.data.BackupItem
import eu.belgium.valeriya.book.data.Goal
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemFilter
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.RatingFilter
import eu.belgium.valeriya.book.data.filterOptions
import eu.belgium.valeriya.book.data.LookupService
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.Person
import eu.belgium.valeriya.book.data.Status
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.computeStats
import eu.belgium.valeriya.book.data.LibraryFilter
import eu.belgium.valeriya.book.data.LibraryTab
import eu.belgium.valeriya.book.data.filterItems
import eu.belgium.valeriya.book.data.shareText
import eu.belgium.valeriya.book.data.display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LibraryTest {
    private val today = LocalDate.of(2026, 6, 1)
    private val cosy = Tag("t1", "Cosy", 1)
    private val cats = Tag("t2", "Cats", 2)

    private val shelter = ItemWithTags(Item(title = "Mystical Cat Shelter", creator = "Heather Fawcett", lentOut = true, loanPerson = "Anna"), listOf(cosy, cats))
    private val bookshop = ItemWithTags(
        Item(title = "Moon Glow Bookshop", status = Status.FINISHED, finishedOn = today, ownership = Ownership.BORROWED), listOf(cosy),
    )
    private val archived = ItemWithTags(
        Item(title = "Returned", status = Status.FINISHED, finishedOn = today, ownership = Ownership.BORROWED, gaveBackOn = today), emptyList(),
    )
    private val game = ItemWithTags(Item(title = "Zelda", type = MediaType.GAME, status = Status.WISHLIST), emptyList())
    private val cd = ItemWithTags(Item(title = "OK Computer", type = MediaType.CD, status = Status.OWNED), emptyList())
    private val all = listOf(shelter, bookshop, archived, game, cd)

    @Test fun tabsAndArchive() {
        assertEquals(listOf(shelter, bookshop, game, cd), filterItems(all, LibraryFilter()))
        assertEquals(listOf(game), filterItems(all, LibraryFilter(LibraryTab.GAMES)))
        assertEquals(listOf(shelter, bookshop, archived), filterItems(all, LibraryFilter(LibraryTab.LOANS)))
    }

    @Test fun searchAndTagsCombine() {
        assertEquals(listOf(shelter), filterItems(all, LibraryFilter(query = "fawcett CAT ")))
        assertEquals(listOf(game), filterItems(all, LibraryFilter(query = "wishlist")))
        val both = setOf(cosy.id, cats.id)
        assertEquals(listOf(shelter), filterItems(all, LibraryFilter(choices = ItemFilter(tagIds = both, matchAllTags = true))))
        assertEquals(listOf(shelter, bookshop), filterItems(all, LibraryFilter(choices = ItemFilter(tagIds = both))))
    }

    @Test fun filterChoicesCombineAndSurviveARestart() {
        fun book(title: String, author: String, series: String, status: Status, rating: Float) =
            ItemWithTags(Item(title = title, creator = author, series = series, status = status, rating = rating), listOf(cosy))
        val a = book("A", "Ryōsuke Takeuchi, Hikaru Miyoshi", "Moriarty", Status.FINISHED, 4f)
        val b = book("B", "Ryosuke Takeuchi", "moriarty", Status.TO_READ, 0f)
        val c = book("C", "Émile Zola", "", Status.FINISHED, 4.5f)
        val items = listOf(a, b, c)
        fun found(choices: ItemFilter) = filterItems(items, LibraryFilter(choices = choices)).joinToString("") { it.item.title }
        val options = filterOptions(items)
        assertEquals(listOf("Hikaru Miyoshi", "Ryōsuke Takeuchi", "Émile Zola"), options.authors.map { it.label })
        assertEquals(listOf("Moriarty"), options.series.map { it.label })
        assertEquals(listOf("To Read", "Finished"), options.statuses.map { it.second })
        val takeuchi = ItemFilter(authors = setOf(options.authors[1].key))
        assertEquals("AB", found(takeuchi))
        assertEquals("AB", found(ItemFilter(series = setOf(options.series[0].key))))
        assertEquals("A", found(takeuchi.copy(statuses = setOf(Status.FINISHED))))
        assertEquals("C", found(ItemFilter(rating = RatingFilter.FROM_4_5)))
        assertEquals("B", found(ItemFilter(rating = RatingFilter.UNRATED)))
        assertEquals("a name nobody has any more is ignored", "ABC", found(ItemFilter(authors = setOf("gone"))))

        val all = ItemFilter(setOf("x"), setOf("t"), true, setOf("s"), setOf(Status.READING), RatingFilter.FROM_3)
        assertEquals(5, all.count)
        assertEquals(all, ItemFilter.parse(all.toJson()))
        for (text in listOf(null, "", "{", """{"rating":"FROM_9"}""")) assertEquals(ItemFilter(), ItemFilter.parse(text))
    }

    @Test fun statsLeaveOutBorrowedAndWishlistButCountBorrowedReads() {
        val stats = computeStats(all, 2026)
        assertEquals(2, stats.finishedBooks)
        assertEquals(2, stats.ownedTotal)
        assertEquals(listOf("Books" to 1, "Games" to 0, "CDs" to 1), stats.ownedByType)
        assertEquals(listOf("To Read" to 1, "Owned" to 1, "Wishlist" to 1), stats.byStatus)
        assertEquals(listOf(cats to 1, cosy to 1), stats.topTags)
        assertEquals(1 to 1, stats.lentOut to stats.borrowed)
        assertEquals(0, computeStats(all, 2025).finishedBooks)
    }

    @Test fun normalizeRemovesContradictions() {
        val lent = Item(title = " A ", lentOut = true, loanPerson = " Anna ").normalized(today)
        assertEquals("A", lent.title)
        assertEquals("Anna", lent.loanPerson)
        assertEquals(today, lent.loanDate)
        val home = lent.copy(lentOut = false).normalized(today)
        assertEquals("", home.loanPerson)
        assertNull(home.loanDate)
        assertFalse(lent.copy(status = Status.WISHLIST).normalized(today).lentOut)
        assertEquals(Status.TO_READ, lent.copy(ownership = Ownership.BORROWED, status = Status.WISHLIST).normalized(today).status)
    }

    @Test fun backupRoundTrip() {
        val item = shelter.item.copy(year = 2026, rating = 4.5f, finishedOn = today, loanDate = today)
        val backup = Backup(
            Backup.APP, Backup.VERSION, listOf(BackupItem(item, listOf("Cosy"))), listOf(cosy), listOf(Person("Anna", 5)), listOf(Goal(2026, 20)),
        )
        assertEquals(backup, Backup.parse(backup.toJson()))
    }

    @Test fun badBackupsAreRejected() {
        val valid = Backup(Backup.APP, Backup.VERSION, listOf(BackupItem(Item(id = "a", title = "x", finishedOn = today)))).toJson()
        for (text in listOf("", "[]", "{}", "not json", valid.replace(Backup.APP, "other"), valid.replace("2026-06-01", "2026-99-01"), valid.dropLast(5))) {
            assertThrows(text, IllegalArgumentException::class.java) { Backup.parse(text) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.parse(Backup(Backup.APP, Backup.VERSION + 1, emptyList()).toJson())
        }
    }

    @Test fun recognisesCodes() {
        assertEquals("9780356519128", LookupService.asCode("978-0-356-51912 8"))
        assertEquals("080442957X", LookupService.asCode("0-8044-2957-x"))
        assertNull(LookupService.asCode("1984"))
        assertNull(LookupService.asCode("Moon Glow"))
    }

    @Test fun parsesOpenLibrary() {
        val search = """{"docs":[{"title":"Dune","author_name":["Frank Herbert"],"first_publish_year":1965,"cover_i":42},{"title":"Bare"},{}]}"""
        val results = LookupService.parseOpenLibrarySearch(search, null)
        assertEquals(2, results.size)
        assertEquals("https://covers.openlibrary.org/b/id/42-L.jpg", results[0].coverUrl)
        assertEquals(1965, results[0].year)
        assertEquals("", results[1].creator)
        val edition = """{"ISBN:1":{"title":"Duin","authors":[{"name":"Frank Herbert"}],"publish_date":"March 3, 1974","cover":{"large":"L"}}}"""
        assertEquals(1974, LookupService.parseOpenLibraryEdition(edition, "1").single().year)
        assertTrue(LookupService.parseOpenLibraryEdition("{}", "1").isEmpty())
    }

    @Test fun parsesMusicBrainzAndMergesPressings() {
        val release = """{"title":"Album","date":"1981-10","artist-credit":[{"name":"Queen","joinphrase":" & "},{"artist":{"name":"Bowie"}}],"release-group":{"id":"rg"}}"""
        val result = LookupService.parseMusicBrainz("""{"releases":[$release,$release]}""", null).single()
        assertEquals("Queen & Bowie", result.creator)
        assertEquals(1981, result.year)
        assertEquals("https://coverartarchive.org/release-group/rg/front-500", result.coverUrl)
    }

    @Test fun sharedTextHasEverythingFilledIn() {
        val item = Item(
            title = "Dune", creator = "Frank Herbert", year = 1965, status = Status.FINISHED, finishedOn = today, rating = 4.5f,
            isbn = "9780340960196", lentOut = true, loanPerson = "Anna", loanDate = today, note = "Loved it\nTwice",
        )
        val date = today.display()
        assertEquals(
            "Dune\nFrank Herbert\n\nType: Book\nYear: 1965\nStatus: Finished\nFinished on: $date\nRating: 4.5 / 5\n" +
                "Loan: Lent to Anna since $date\nISBN: 9780340960196\n\nLoved it\nTwice",
            item.shareText(),
        )
        assertEquals("Zelda\n\nType: Game\nStatus: Owned", Item(title = "Zelda", type = MediaType.GAME, status = Status.OWNED).shareText())
    }
}
