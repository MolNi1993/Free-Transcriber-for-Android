package app.transcriber

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

object Exporter {

    private const val SPEAKER_GAP_MS = 1200L

    /**
     * Joins whisper segments into the final text.
     * @param speakerLabels labels used alternately when a pause longer than 1.2 s occurs
     */
    fun buildText(
        segments: List<Segment>,
        withTimestamps: Boolean,
        withSpeakers: Boolean,
        speakerLabels: List<String>
    ): String {
        val sb = StringBuilder()
        var speakerIdx = 0
        var prevT1 = -1L
        for (seg in segments) {
            if (seg.text.isEmpty()) { prevT1 = seg.t1Ms; continue }
            if (withSpeakers && prevT1 >= 0 && seg.t0Ms - prevT1 > SPEAKER_GAP_MS) {
                speakerIdx = (speakerIdx + 1) % speakerLabels.size
            }
            if (withTimestamps) {
                sb.append('[').append(fmt(seg.t0Ms)).append(" - ").append(fmt(seg.t1Ms)).append("] ")
            }
            if (withSpeakers) sb.append(speakerLabels[speakerIdx]).append(": ")
            sb.append(seg.text).append('\n')
            prevT1 = seg.t1Ms
        }
        return sb.toString().trimEnd('\n')
    }

    private fun fmt(ms: Long): String {
        val totalSec = ms / 1000
        return String.format(Locale.ROOT, "%02d:%02d:%02d", totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
    }

    fun writeTxt(os: OutputStream, text: String) {
        // UTF-8 with BOM so Windows tools also detect the encoding correctly
        os.write(0xEF); os.write(0xBB); os.write(0xBF)
        os.write(text.toByteArray(Charsets.UTF_8))
        os.flush()
    }

    /** True if every character can be written with the PDF Standard-14 fonts (WinAnsi). */
    fun isWinAnsi(s: String): Boolean {
        val enc = Charset.forName("windows-1252").newEncoder()
        for (ch in s) {
            if (ch == '\n') continue
            if (ch < ' ' || !enc.canEncode(ch)) return false
        }
        return true
    }

    // ---------------------------------------------------------------------
    //  PDF for Latin text: hand-written with the Standard-14 font Helvetica and
    //  WinAnsi encoding, so the text layer extracts and reflows correctly in every
    //  reader (e.g. reading mode in Xodo). Text in other scripts uses UnicodePdf.
    // ---------------------------------------------------------------------

    private const val PAGE_W = 595f    // A4 in pt
    private const val PAGE_H = 842f
    private const val MARGIN = 40f
    private const val FS = 11f         // body font size (pt)
    private const val LH = 15.4f       // line height
    private const val TITLE_FS = 15f

    /** Text width in pt using the exact Helvetica metrics. */
    fun widthPt(s: String, size: Float, bold: Boolean = false): Float {
        val w = if (bold) HelveticaWidths.BOLD else HelveticaWidths.REGULAR
        var sum = 0
        for (b in encodeWinAnsi(s)) sum += w[b.toInt() and 0xFF]
        return sum * size / 1000f
    }

    /** Wraps the text into lines that fit [maxWidth] (pt) in Helvetica [size]. */
    fun wrap(text: String, size: Float, maxWidth: Float, bold: Boolean = false): List<String> {
        val lines = ArrayList<String>()
        for (raw in text.split("\n")) {
            if (raw.isEmpty()) lines.add("") else wrapLine(raw, size, maxWidth, bold, lines)
        }
        return lines
    }

    fun writeHelveticaPdf(os: OutputStream, text: String, title: String) {
        val contentW = PAGE_W - 2 * MARGIN
        val lines = wrap(text, FS, contentW)
        val titleLines = wrap(title, TITLE_FS, contentW, bold = true)

        val pageStreams = ArrayList<ByteArray>()
        var cur = ByteArrayOutputStream()
        var y = PAGE_H - MARGIN

        fun begin() { cur = ByteArrayOutputStream(); cur.a("BT\n") }
        fun end() { cur.a("ET\n"); pageStreams.add(cur.toByteArray()) }
        fun line(font: String, size: Float, s: String) {
            cur.a("/$font ${num(size)} Tf\n")
            cur.a("1 0 0 1 ${num(MARGIN)} ${num(y)} Tm\n")
            cur.a("(")
            cur.write(escape(encodeWinAnsi(s)))
            cur.a(") Tj\n")
        }

        begin()
        y -= TITLE_FS
        for (t in titleLines) { line("F2", TITLE_FS, t); y -= TITLE_FS * 1.3f }
        y -= LH * 0.9f
        for (ln in lines) {
            if (y < MARGIN) { end(); begin(); y = PAGE_H - MARGIN - FS }
            if (ln.isNotEmpty()) line("F1", FS, ln)
            y -= LH
        }
        end()
        writePdfFile(os, pageStreams, title)
    }

    private fun writePdfFile(os: OutputStream, pageStreams: List<ByteArray>, title: String) {
        val n = pageStreams.size
        // object numbering: 1 catalog, 2 pages, 3 F1, 4 F2, 5 info,
        // then per page: content = 6+2i, page = 7+2i
        val totalObjs = 5 + 2 * n
        val offsets = LongArray(totalObjs + 1)
        val pdf = ByteArrayOutputStream()

        fun obj(num: Int, body: ByteArray) {
            offsets[num] = pdf.size().toLong()
            pdf.a("$num 0 obj\n"); pdf.write(body); pdf.a("\nendobj\n")
        }

        pdf.a("%PDF-1.4\n")
        pdf.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte()))
        pdf.a("\n")

        obj(1, "<< /Type /Catalog /Pages 2 0 R >>".toByteArray(Charsets.ISO_8859_1))

        val kids = StringBuilder("<< /Type /Pages /Count $n /Kids [")
        for (i in 0 until n) kids.append("${7 + 2 * i} 0 R ")
        kids.append("] >>")
        obj(2, kids.toString().toByteArray(Charsets.ISO_8859_1))

        obj(3, ("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica " +
                "/Encoding /WinAnsiEncoding >>").toByteArray(Charsets.ISO_8859_1))
        obj(4, ("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold " +
                "/Encoding /WinAnsiEncoding >>").toByteArray(Charsets.ISO_8859_1))

        // document info: title only (no author, no producer details), as UTF-16BE text string
        val info = StringBuilder("<< /Title <FEFF")
        for (ch in title) info.append(String.format(Locale.ROOT, "%04X", ch.code))
        info.append("> >>")
        obj(5, info.toString().toByteArray(Charsets.ISO_8859_1))

        for (i in 0 until n) {
            val contentNum = 6 + 2 * i
            val pageNum = 7 + 2 * i
            val data = pageStreams[i]
            val body = ByteArrayOutputStream()
            body.a("<< /Length ${data.size} >>\nstream\n"); body.write(data); body.a("\nendstream")
            obj(contentNum, body.toByteArray())
            val page = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${num(PAGE_W)} ${num(PAGE_H)}] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentNum 0 R >>"
            obj(pageNum, page.toByteArray(Charsets.ISO_8859_1))
        }

        val xrefOff = pdf.size().toLong()
        val count = totalObjs + 1
        pdf.a("xref\n0 $count\n")
        pdf.a("0000000000 65535 f \n")
        for (num in 1..totalObjs) pdf.a(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[num]))
        pdf.a("trailer\n<< /Size $count /Root 1 0 R /Info 5 0 R >>\nstartxref\n$xrefOff\n%%EOF")

        pdf.writeTo(os)
        os.flush()
    }

    private fun num(v: Float): String = String.format(Locale.ROOT, "%.2f", v)

    private fun ByteArrayOutputStream.a(s: String) = write(s.toByteArray(Charsets.ISO_8859_1))

    private fun encodeWinAnsi(s: String): ByteArray {
        val enc = Charset.forName("windows-1252").newEncoder()
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .onMalformedInput(CodingErrorAction.REPLACE)
        val bb = enc.encode(CharBuffer.wrap(s))
        return ByteArray(bb.remaining()).also { bb.get(it) }
    }

    /** Escapes PDF string specials. */
    private fun escape(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(raw.size + 8)
        for (byte in raw) {
            val c = byte.toInt() and 0xFF
            if (c == '('.code || c == ')'.code || c == '\\'.code) out.write('\\'.code)
            out.write(c)
        }
        return out.toByteArray()
    }

    private fun wrapLine(line: String, size: Float, maxWidth: Float, bold: Boolean, out: ArrayList<String>) {
        val words = line.split(" ")
        var current = ""
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (widthPt(candidate, size, bold) <= maxWidth) {
                current = candidate
                continue
            }
            if (current.isNotEmpty()) out.add(current)
            if (widthPt(w, size, bold) <= maxWidth) {
                current = w
            } else {
                // a single word longer than the line: split by characters
                val chunk = StringBuilder()
                for (ch in w) {
                    if (widthPt(chunk.toString() + ch, size, bold) <= maxWidth) {
                        chunk.append(ch)
                    } else {
                        out.add(chunk.toString())
                        chunk.setLength(0); chunk.append(ch)
                    }
                }
                current = chunk.toString()
            }
        }
        out.add(current)
    }
}
