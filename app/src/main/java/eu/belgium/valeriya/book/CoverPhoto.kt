package eu.belgium.valeriya.book

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException

/** Longest side of a stored photo, in pixels: sharp in the app and in a PDF, small in a backup. */
private const val MAX_SIDE = 1200

/** Reads a photo, turned the right way up, and writes a smaller JPEG to [target]. */
fun importPhoto(resolver: ContentResolver, source: Uri, target: File) {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > MAX_SIDE) {
            decoder.setTargetSize(
                (info.size.width * MAX_SIDE / longest).coerceAtLeast(1),
                (info.size.height * MAX_SIDE / longest).coerceAtLeast(1),
            )
        }
    }
    val written = target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    bitmap.recycle()
    if (!written) throw IOException("The photo could not be stored.")
}
