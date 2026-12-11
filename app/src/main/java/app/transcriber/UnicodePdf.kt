package app.transcriber

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.OutputStream

/** Chooses the PDF writer: Helvetica for Latin text, [UnicodePdf] for everything else. */
object PdfExport {
    /** @return true if the Unicode writer (system fonts) was used */
    fun write(os: OutputStream, text: String, title: String): Boolean {
        return if (Exporter.isWinAnsi(text) && Exporter.isWinAnsi(title)) {
            Exporter.writeHelveticaPdf(os, text, title); false
        } else {
            UnicodePdf.write(os, text, title); true
        }
    }
}

/**
 * PDF for text in scripts outside WinAnsi (Chinese, Hindi, Arabic, Bengali, Russian,
 * Urdu …). Android's text engine lays out the text with the system fonts, so complex
 * scripts are shaped correctly and right-to-left paragraphs are aligned to the right.
 * The fonts are embedded by Android; the TXT export remains the most reliable form
 * for further processing.
 */
object UnicodePdf {
    private const val PAGE_W = 595   // A4 in pt
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val FS = 11f
    private const val TITLE_FS = 15f

    fun write(os: OutputStream, text: String, title: String) {
        val width = (PAGE_W - 2 * MARGIN).toInt()
        val titlePaint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = TITLE_FS; typeface = Typeface.DEFAULT_BOLD
        }
        val bodyPaint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = FS }
        val titleLayout = layout(title, titlePaint, width)
        val body = layout(text, bodyPaint, width)

        val doc = PdfDocument()
        try {
            var line = 0
            var pageNo = 1
            do {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                val c = page.canvas
                var top = MARGIN
                if (pageNo == 1) {
                    c.save(); c.translate(MARGIN, top); titleLayout.draw(c); c.restore()
                    top += titleLayout.height + FS * 1.4f
                }
                val avail = PAGE_H - MARGIN - top
                if (line < body.lineCount) {
                    val startY = body.getLineTop(line)
                    var end = line
                    while (end < body.lineCount && body.getLineBottom(end) - startY <= avail) end++
                    if (end == line) end = line + 1   // a single line taller than the page
                    val endY = body.getLineBottom(end - 1)
                    c.save()
                    c.translate(MARGIN, top - startY)
                    c.clipRect(0f, startY.toFloat(), width.toFloat(), endY.toFloat())
                    body.draw(c)
                    c.restore()
                    line = end
                }
                doc.finishPage(page)
                pageNo++
            } while (line < body.lineCount)
            doc.writeTo(os)
            os.flush()
        } finally {
            doc.close()
        }
    }

    private fun layout(s: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, 1.2f)
            .setIncludePad(true)
            .build()
}
