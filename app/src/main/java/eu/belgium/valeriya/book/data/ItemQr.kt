package eu.belgium.valeriya.book.data

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

class ItemQrCode(val text: String, val noteShortened: Boolean)

/**
 * Hands an item to another phone as a QR code. Only facts about the item are included; status, rating,
 * tags and loans belong to the owner. The names are short because every character makes the code denser.
 */
object ItemQr {
    private const val PREFIX = "MYLIBRARY1:"
    private val anyVersion = Regex("MYLIBRARY\\d+:.*", RegexOption.DOT_MATCHES_ALL)

    /** Longer codes have smaller squares: at 450 most camera frames are readable, at 900 less than half. */
    private const val COMFORTABLE_LENGTH = 450
    private const val MAX_UNPACKED = 64 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Shared(
        @SerialName("k") val type: MediaType,
        @SerialName("t") val title: String,
        @SerialName("c") val creator: String = "",
        @SerialName("y") val year: Int? = null,
        @SerialName("i") val isbn: String = "",
        @SerialName("u") val coverUrl: String = "",
        @SerialName("n") val note: String = "",
        @SerialName("s") val series: String = "",
        @SerialName("v") val volume: Float? = null,
    )

    fun isItem(code: String) = anyVersion.matches(code)

    fun encode(item: Item, includeNote: Boolean): ItemQrCode {
        val bare = Shared(
            type = item.type,
            title = item.title.trim().take(300),
            creator = item.creator.trim().take(200),
            year = item.year,
            isbn = item.isbn.trim().take(40),
            coverUrl = item.coverUrl.trim().takeIf { isWebAddress(it) && it.length <= 300 }.orEmpty(),
            series = item.series.trim().take(200),
            volume = item.volume,
        )
        val note = if (includeNote) item.note.trim() else ""
        if (note.isEmpty()) return ItemQrCode(pack(bare), false)
        val full = pack(bare.copy(note = note))
        if (full.length <= COMFORTABLE_LENGTH) return ItemQrCode(full, false)
        // Find the longest beginning of the note that still fits.
        var fits = 0
        var tooLong = note.length
        while (tooLong - fits > 1) {
            val middle = (fits + tooLong) / 2
            if (pack(bare.copy(note = shorten(note, middle))).length <= COMFORTABLE_LENGTH) fits = middle else tooLong = middle
        }
        return ItemQrCode(pack(if (fits == 0) bare else bare.copy(note = shorten(note, fits))), true)
    }

    /** @throws IllegalArgumentException with a readable message; the code may come from anywhere. */
    fun decode(code: String): Item {
        require(isItem(code)) { "This QR code is not from this app." }
        require(code.startsWith(PREFIX)) { "This QR code was made by a newer version of the app." }
        val shared = try {
            json.decodeFromString<Shared>(unpack(code.removePrefix(PREFIX)))
        } catch (e: IllegalArgumentException) { // also malformed Base64 and JSON
            throw IllegalArgumentException("This QR code could not be read.", e)
        } catch (e: DataFormatException) {
            throw IllegalArgumentException("This QR code could not be read.", e)
        }
        require(shared.title.isNotBlank()) { "This QR code could not be read." }
        return Item(
            type = shared.type,
            status = shared.type.statuses.first(),
            title = shared.title,
            creator = shared.creator,
            year = shared.year?.takeIf { it in 0..9999 },
            isbn = shared.isbn,
            coverUrl = shared.coverUrl.takeIf(::isWebAddress).orEmpty(),
            note = shared.note,
            series = shared.series,
            volume = shared.volume?.takeIf { it in 0f..9999f },
        )
    }

    /** The black and white squares, including the white border that scanners need. */
    fun matrix(text: String): BitMatrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 4),
    )

    private fun isWebAddress(url: String) = url.startsWith("https://", true) || url.startsWith("http://", true)

    private fun shorten(note: String, length: Int): String {
        val cut = note.take(length)
        return (if (cut.last().isHighSurrogate()) cut.dropLast(1) else cut).trimEnd() + "…"
    }

    private fun pack(shared: Shared): String {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        val out = ByteArrayOutputStream()
        try {
            deflater.setInput(json.encodeToString(shared).toByteArray())
            deflater.finish()
            val buffer = ByteArray(1024)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        } finally {
            deflater.end()
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    private fun unpack(text: String): String {
        val inflater = Inflater(true)
        val out = ByteArrayOutputStream()
        try {
            inflater.setInput(Base64.getUrlDecoder().decode(text))
            val buffer = ByteArray(1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                // No progress means the data is cut off; the limit stops a tiny code from filling the memory.
                require(count > 0 || inflater.finished()) { "incomplete" }
                out.write(buffer, 0, count)
                require(out.size() <= MAX_UNPACKED) { "too large" }
            }
        } finally {
            inflater.end()
        }
        return out.toString("UTF-8")
    }
}
