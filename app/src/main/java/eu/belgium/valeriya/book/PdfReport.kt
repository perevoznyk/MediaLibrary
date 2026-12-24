package eu.belgium.valeriya.book

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.ReportRequest
import eu.belgium.valeriya.book.data.ReportSection
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.display
import eu.belgium.valeriya.book.data.loanText
import eu.belgium.valeriya.book.data.ratingText
import eu.belgium.valeriya.book.data.seriesText
import java.io.File
import java.io.OutputStream
import java.time.LocalDate

/** Draws a report on A4 pages. All sizes are in points (1/72 inch). */
class PdfReport(private val findCover: (url: String) -> File?) {
    private val document = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var pageNumber = 0
    private var y = 0f
    private val canvas: Canvas get() = page!!.canvas
    private val covers = HashMap<String, Bitmap?>()

    private val h1 = text(20f, INK, bold = true)
    private val h2 = text(14f, ACCENT, bold = true)
    private val strong = text(10.5f, INK, bold = true)
    private val body = text(10.5f, INK)
    private val small = text(9f, GREY)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val image = Paint(Paint.FILTER_BITMAP_FLAG)

    fun write(request: ReportRequest, sections: List<ReportSection>, out: OutputStream) {
        try {
            newPage()
            if (request is ReportRequest.SingleItem) drawItem(request.entry) else drawList(request.title, sections)
            finishPage()
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    // --- Lists -----------------------------------------------------------------------------

    private fun drawList(title: String, sections: List<ReportSection>) {
        lines(title, h1, LEFT, WIDTH)
        val count = sections.flatMap { it.entries }.distinctBy { it.item.id }.size
        lines("${plural(count)} · ${LocalDate.now().display()}", small, LEFT, WIDTH)
        y += 14f
        for (section in sections) {
            section.title?.let { heading(it, section) }
            section.entries.forEach(::row)
            y += 10f
        }
    }

    private fun heading(title: String, section: ReportSection) {
        // Never leave a heading alone at the bottom of a page.
        ensure(h2.lineHeight + 8f + ROW_COVER_H + 12f)
        var x = LEFT
        section.color?.let {
            fill.color = it
            canvas.drawCircle(LEFT + 5f, y + h2.lineHeight / 2, 5f, fill)
            x += 16f
        }
        lines("$title (${section.entries.size})", h2, x, RIGHT - x, maxLines = 1)
        y += 6f
    }

    private fun row(entry: ItemWithTags) {
        val item = entry.item
        val x = LEFT + ROW_COVER_W + 12f
        val width = RIGHT - x
        val parts = buildList {
            add(wrap(item.title, strong, width, 2) to strong)
            fun add(text: String, paint: Paint, max: Int = 1) { if (text.isNotBlank()) add(wrap(text, paint, width, max) to paint) }
            add(joined(item.creator, item.year?.toString()), body)
            add(item.seriesText, small)
            add(
                joined(
                    item.type.label,
                    item.status.label(item.type, item.ownership),
                    item.finishedOn?.let { "finished ${it.display()}" },
                    item.ratingText,
                ),
                small,
            )
            add(item.loanText, small)
            add(entry.tags.names.let { if (it.isEmpty()) "" else "Tags: $it" }, small)
            add(item.note, small, 2)
        }
        val height = maxOf(ROW_COVER_H, parts.sumOf { (l, p) -> (l.size * p.lineHeight).toDouble() }.toFloat())
        ensure(height + 12f)
        val top = y
        drawCover(item, LEFT, top, ROW_COVER_W, ROW_COVER_H)
        for ((lines, paint) in parts) for (line in lines) drawLine(line, paint, x)
        y = top + height + 6f
        fill.color = LINE
        canvas.drawRect(x, y, RIGHT, y + 0.5f, fill)
        y += 6f
    }

    // --- One item ----------------------------------------------------------------------------

    private fun drawItem(entry: ItemWithTags) {
        val item = entry.item
        val top = y
        val coverW = 150f
        val coverH = 225f
        drawCover(item, LEFT, top, coverW, coverH)
        val x = LEFT + coverW + 20f
        lines(item.title, h1, x, RIGHT - x, maxLines = 6)
        lines(item.creator, body, x, RIGHT - x, maxLines = 3)
        y += 10f
        listOf(
            "Type" to item.type.label,
            "Series" to item.seriesText,
            "Year" to item.year?.toString().orEmpty(),
            "Status" to item.status.label(item.type, item.ownership),
            "Finished on" to item.finishedOn?.display().orEmpty(),
            "Rating" to item.ratingText,
            "Ownership" to item.ownership.label,
            "Loan" to item.loanText,
            "Tags" to entry.tags.names,
            (if (item.type == MediaType.BOOK) "ISBN" else "Barcode") to item.isbn,
        ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
            val rowTop = y
            canvas.drawText(label, x, rowTop - small.ascent() + 1.5f, small)
            lines(value, body, x + 70f, RIGHT - x - 70f, maxLines = 5)
            y += 4f
        }
        y = maxOf(y, top + coverH) + 20f
        if (item.note.isNotBlank()) {
            ensure(h2.lineHeight + 4f + body.lineHeight)
            lines("Note", h2, LEFT, WIDTH)
            y += 4f
            lines(item.note, body, LEFT, WIDTH)
        }
    }

    // --- Pages, text and images ----------------------------------------------------------------

    private fun newPage() {
        page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++pageNumber).create())
        y = TOP
    }

    private fun finishPage() {
        val label = "$pageNumber"
        canvas.drawText(label, (PAGE_W - small.measureText(label)) / 2, PAGE_H - 24f, small)
        document.finishPage(page)
        page = null
    }

    private fun ensure(height: Float) {
        if (y + height > BOTTOM && y > TOP) { finishPage(); newPage() }
    }

    private fun lines(text: String, paint: Paint, x: Float, width: Float, maxLines: Int = Int.MAX_VALUE) {
        for (line in wrap(text, paint, width, maxLines)) {
            ensure(paint.lineHeight)
            drawLine(line, paint, x)
        }
    }

    private fun drawLine(line: String, paint: Paint, x: Float) {
        canvas.drawText(line, x, y - paint.ascent(), paint)
        y += paint.lineHeight
    }

    private fun wrap(text: String, paint: Paint, width: Float, maxLines: Int): List<String> {
        val result = mutableListOf<String>()
        for (paragraph in text.trim().lines()) {
            var line = ""
            for (word in paragraph.split(' ', '\t').filter(String::isNotEmpty)) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= width) { line = candidate; continue }
                if (line.isNotEmpty()) result += line
                line = word
                // A single word wider than the column, such as a web address, is cut.
                while (paint.measureText(line) > width) {
                    val fit = paint.breakText(line, true, width, null).coerceAtLeast(1)
                    val cut = if (fit > 1 && line[fit - 1].isHighSurrogate()) fit - 1 else fit
                    if (cut >= line.length) break
                    result += line.take(cut)
                    line = line.drop(cut)
                }
            }
            result += line
            if (result.size > maxLines) break
        }
        if (result.size <= maxLines) return result
        var last = result[maxLines - 1]
        while (last.isNotEmpty() && paint.measureText("$last…") > width) last = last.dropLast(1)
        return result.take(maxLines - 1) + "${last.trimEnd()}…"
    }

    private fun drawCover(item: Item, x: Float, top: Float, width: Float, height: Float) {
        val target = RectF(x, top, x + width, top + height)
        val bitmap = covers.getOrPut(item.id) { findCover(item.coverUrl)?.let { decode(it, (width * 3).toInt(), (height * 3).toInt()) } }
        if (bitmap == null) {
            fill.color = PLACEHOLDER
            canvas.drawRect(target, fill)
            val label = item.type.label
            canvas.drawText(label, x + (width - small.measureText(label)) / 2, top + height / 2 + 3f, small)
            return
        }
        // Centre crop to the shape of the frame.
        val scale = maxOf(width / bitmap.width, height / bitmap.height)
        val w = (width / scale).toInt().coerceIn(1, bitmap.width)
        val h = (height / scale).toInt().coerceIn(1, bitmap.height)
        val left = (bitmap.width - w) / 2
        val upper = (bitmap.height - h) / 2
        canvas.drawBitmap(bitmap, Rect(left, upper, left + w, upper + h), target, image)
    }

    /** Loads a cover no larger than needed for print, so hundreds of them fit in memory. */
    private fun decode(file: File, width: Int, height: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        var sample = 1
        while (options.outWidth / (sample * 2) >= width && options.outHeight / (sample * 2) >= height) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        options.inPreferredConfig = Bitmap.Config.RGB_565
        return BitmapFactory.decodeFile(file.path, options)
    }

    private fun text(size: Float, ink: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = ink
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private val Paint.lineHeight get() = (descent() - ascent()) * 1.1f
    private val List<Tag>.names get() = joinToString { it.name }
    private fun joined(vararg parts: String?) = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")
    private fun plural(count: Int) = if (count == 1) "1 item" else "$count items"

    private companion object {
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val LEFT = 40f
        const val RIGHT = PAGE_W - 40f
        const val WIDTH = RIGHT - LEFT
        const val TOP = 40f
        const val BOTTOM = PAGE_H - 48f
        const val ROW_COVER_W = 40f
        const val ROW_COVER_H = 60f
        const val INK = 0xFF1C1B1B.toInt()
        const val GREY = 0xFF666060.toInt()
        const val ACCENT = 0xFFA83A41.toInt()
        const val LINE = 0xFFDDD5D4.toInt()
        const val PLACEHOLDER = 0xFFEDE4E3.toInt()
    }
}
