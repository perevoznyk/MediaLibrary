package eu.belgium.valeriya.book

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemQr
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ItemQrTest {
    private val item = Item(
        type = MediaType.CD, title = "Ōkami \uD83D\uDC3A", creator = "Полина", year = 2020, isbn = "724384960650", note = "Line 1\nLine 2",
        coverUrl = "https://example.com/a.jpg", status = Status.COMPLETED, rating = 4f, lentOut = true, loanPerson = "Anna",
    )

    /** Draws the code and reads it back like a camera would. */
    private fun scan(text: String): String {
        val matrix = ItemQr.matrix(text)
        val size = matrix.width * 4
        val pixels = IntArray(size * size) { i -> if (matrix[i % size / 4, i / size / 4]) 0xFF000000.toInt() else -1 }
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels)))
        return QRCodeReader().decode(image, mapOf(DecodeHintType.PURE_BARCODE to true)).text
    }

    @Test fun factsTravelAndPersonalDataStaysHome() {
        val received = ItemQr.decode(scan(ItemQr.encode(item, includeNote = true).text))
        val expected = Item(
            id = received.id, createdAt = received.createdAt, type = item.type, title = item.title, creator = item.creator,
            year = item.year, isbn = item.isbn, coverUrl = item.coverUrl, note = item.note, status = Status.OWNED, ownership = Ownership.MINE,
        )
        assertEquals(expected, received)
        assertFalse(received.id == item.id)
        assertEquals("", ItemQr.decode(ItemQr.encode(item, includeNote = false).text).note)
    }

    @Test fun longNotesAreShortenedToAScannableCode() {
        val long = item.copy(note = (1..2000).joinToString(" ") { "word$it" }, coverUrl = "photo:123")
        val code = ItemQr.encode(long, includeNote = true)
        assertTrue(code.noteShortened)
        assertTrue(code.text.length <= 450)
        val received = ItemQr.decode(scan(code.text))
        assertTrue(received.note.length > 100 && long.note.startsWith(received.note.removeSuffix("…")))
        assertEquals("own photos cannot travel", "", received.coverUrl)
    }

    @Test fun foreignAndDamagedCodesAreRefused() {
        val good = ItemQr.encode(item, true).text
        val bomb = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.DeflaterOutputStream(out, java.util.zip.Deflater(9, true)).use { it.write(ByteArray(5_000_000)) }
        }.toByteArray()
        val codes = listOf(
            "https://example.com", "", "MYLIBRARY1:", "MYLIBRARY1:!!", "MYLIBRARY2:abc", good.dropLast(12),
            "MYLIBRARY1:" + Base64.getUrlEncoder().encodeToString(bomb),
        )
        for (code in codes) assertThrows(code.take(40), IllegalArgumentException::class.java) { ItemQr.decode(code) }
    }
}
