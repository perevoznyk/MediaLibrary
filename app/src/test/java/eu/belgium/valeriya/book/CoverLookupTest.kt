package eu.belgium.valeriya.book

import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.LookupService
import eu.belgium.valeriya.book.data.OpenLibraryWork
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverLookupTest {
    private fun cover(id: Int) = "https://covers.openlibrary.org/b/id/$id-L.jpg"

    /** A lookup service whose answers are chosen by the first matching piece of the address. */
    private fun service(vararg answers: Pair<String, String>) = LookupService(
        OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            val body = answers.firstOrNull { it.first in url }?.second ?: if ("/api/books" in url) "{}" else """{"docs":[]}"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build(),
    )

    private val dune = Item(title = "Dune (Dune, #1)", creator = "Frank Herbert", isbn = "9780340960196")

    @Test fun theEditionCoverWins() = runBlocking {
        val edition = """{"ISBN:9780340960196":{"title":"Dune","cover":{"large":"${cover(1)}"}}}"""
        assertEquals(cover(1), service("/api/books" to edition).findCover(dune))
    }

    @Test fun fallsBackToTheSameTitleAndAuthor() = runBlocking {
        val docs = """{"docs":[{"title":"Dune Messiah","author_name":["Frank Herbert"],"cover_i":5},
            {"title":"Dune","author_name":["Somebody Else"],"cover_i":6},{"title":"Dune","author_name":["Frank Herbert"],"cover_i":7}]}"""
        assertEquals(cover(7), service("q=Dune" to docs).findCover(dune))
        assertNull(service().findCover(dune))
    }

    @Test fun anotherVolumeIsNotTheSameBook() {
        fun same(title: String, found: String) = LookupService.sameBook(title, "Ryōsuke Takeuchi", OpenLibraryWork("", found, "Ryosuke Takeuchi", ""))
        assertTrue(same("Moriarty the Patriot, Vol. 1", "Moriarty the Patriot Vol. 1"))
        assertFalse(same("Moriarty the Patriot, Vol. 1", "Moriarty the Patriot, Vol. 11"))
        assertFalse(same("Moriarty the Patriot, Vol. 1", "Moriarty the Patriot"))
    }

    @Test fun offersAllEditionsToChooseFrom() = runBlocking {
        val docs = """{"docs":[{"key":"/works/OL1W","title":"Dune","author_name":["Frank Herbert"],"cover_i":7}]}"""
        val editions = """{"entries":[{"covers":[-1,8]},{"covers":[7]},{},{"covers":[9]}]}"""
        val found = service("editions.json" to editions, "isbn%3A" to docs, "q=Dune" to docs).bookCovers(dune.isbn, dune.title, dune.creator)
        assertEquals(listOf(cover(7), cover(8), cover(9)), found)
    }

    @Test fun codesOfTheSameBookMatch() {
        assertEquals("9780306406157", LookupService.normalCode("0-306-40615-2"))
        assertEquals("9780804429573", LookupService.normalCode("080442957X"))
        assertEquals("0724384960650", LookupService.normalCode("724384960650"))
        assertTrue(LookupService.isIsbn("9791032707913"))
        assertFalse(LookupService.isIsbn("724384960650"))
    }
}
