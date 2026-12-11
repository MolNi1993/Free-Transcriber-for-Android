package app.transcriber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pure logic: debug-log rules, time estimates, text building and the Helvetica PDF. */
class LogicTest {

    private val h = 60 * 60 * 1000L
    private val m = 60 * 1000L

    @Test fun logActiveFirst24Hours() {
        val first = 1_000_000L
        // second start 23 h after installation, 10 min after process start: still install window
        assertEquals(LogPolicy.Reason.INSTALL_WINDOW,
            LogPolicy.reason(first + 23 * h, first, first + 23 * h - 10 * m, 1, false))
        // 25 h after installation, 30 s after start: start window (default 1 min)
        assertEquals(LogPolicy.Reason.START_WINDOW,
            LogPolicy.reason(first + 25 * h, first, first + 25 * h - 30_000, 1, false))
        // 25 h after installation, 2 min after start: off
        assertEquals(LogPolicy.Reason.NONE,
            LogPolicy.reason(first + 25 * h, first, first + 25 * h - 2 * m, 1, false))
    }

    @Test fun logCustomPeriodManualAndPermanent() {
        val first = 0L
        val start = 100 * h
        assertTrue(LogPolicy.isActive(start + 14 * m, first, start, 15, false))
        assertFalse(LogPolicy.isActive(start + 16 * m, first, start, 15, false))
        assertEquals(LogPolicy.Reason.MANUAL, LogPolicy.reason(start + 99 * h, first, start, 1, true))
        assertEquals(LogPolicy.Reason.PERMANENT, LogPolicy.reason(start + 99 * h, first, start, LogPolicy.PERMANENT, false))
        assertEquals(5 * m, LogPolicy.remainingMs(start + 10 * m, first, start, 15, false))
    }

    @Test fun logMinutesInput() {
        assertEquals(1, LogPolicy.parseMinutes(" 1 "))
        assertEquals(99_999, LogPolicy.parseMinutes("99999"))
        assertNull(LogPolicy.parseMinutes("0"))
        assertNull(LogPolicy.parseMinutes("100000"))
        assertNull(LogPolicy.parseMinutes("abc"))
        assertEquals(LogPolicy.MAX_MINUTES, LogPolicy.normalize(1_000_000))
        assertEquals(LogPolicy.PERMANENT, LogPolicy.normalize(LogPolicy.PERMANENT))
    }

    @Test fun durationFormat() {
        assertEquals("0:00:00", TimeFmt.duration(-5))
        assertEquals("0:01:05", TimeFmt.duration(65_000))
        assertEquals("6:00:00", TimeFmt.duration(6 * h))
    }

    @Test fun etaNeedsDataThenConverges() {
        val e = EtaEstimator()
        e.reset(0)
        assertEquals(-1L, e.update(10, 1_000))            // too early
        // constant speed: 10 % per 10 s -> 90 s left at 10 %
        assertEquals(100_000L, e.update(10, 10_000))
        val end = e.update(50, 50_000)
        assertTrue("estimate stays near 100 s, was $end", end in 95_000L..105_000L)
        assertEquals(60_000L, e.update(100, 60_000))
    }

    private val labels = listOf("Speaker A", "Speaker B")

    @Test fun textWithTimestampsAndSpeakers() {
        val segs = listOf(
            Segment("Hello.", 0, 1_000),
            Segment("How are you?", 1_200, 2_000),
            Segment("", 2_000, 2_100),
            Segment("Fine, thanks.", 4_000, 5_500)
        )
        assertEquals("Hello.\nHow are you?\nFine, thanks.", Exporter.buildText(segs, false, false, labels))
        assertEquals(
            "[00:00:00 - 00:00:01] Speaker A: Hello.\n" +
            "[00:00:01 - 00:00:02] Speaker A: How are you?\n" +
            "[00:00:04 - 00:00:05] Speaker B: Fine, thanks.",
            Exporter.buildText(segs, true, true, labels))
    }

    @Test fun winAnsiDetection() {
        assertTrue(Exporter.isWinAnsi("Grüße, Œuvre – 50 € „quoted“\nnext line"))
        assertFalse(Exporter.isWinAnsi("Привет"))
        assertFalse(Exporter.isWinAnsi("你好"))
        assertFalse(Exporter.isWinAnsi("مرحبا"))
        assertFalse(Exporter.isWinAnsi("नमस्ते"))
        assertFalse(Exporter.isWinAnsi("a\tb"))
    }

    @Test fun wrapKeepsEveryLineInsideTheMargins() {
        val text = ("Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor " +
                "invidunt ut labore et dolore magna aliquyam erat. ").repeat(20) +
                "\nEinsehrlangeswortohnejedeleerstellesodassesaufmehrerezeilenverteiltwerdenmussweilesnichtpasst" +
                "undnochvielweiterundweiterbisesgarantiertzulangistfuereinezeile"
        val maxW = 515f
        val lines = Exporter.wrap(text, 11f, maxW)
        assertTrue(lines.size > 20)
        for (l in lines) assertTrue("too wide: $l", Exporter.widthPt(l, 11f) <= maxW)
        // nothing is lost
        assertEquals(text.replace(" ", "").replace("\n", ""), lines.joinToString("").replace(" ", ""))
    }

    @Test fun helveticaPdfIsWritten() {
        val text = buildString {
            append("[00:00:00 - 00:00:05] Sprecher A: Grüße aus der Straße – Œuvre, naïve Café, 50 € (Klammern) \\ Backslash.\n")
            repeat(120) { append("Zeile ${it + 1}: Äpfel, Öl und Übermut; ça va très bien, ¿qué tal? ¡Olé!\n") }
        }
        val dir = File(System.getProperty("pdf.out.dir") ?: "build/pdf-test").apply { mkdirs() }
        val out = File(dir, "helvetica.pdf")
        out.outputStream().use { Exporter.writeHelveticaPdf(it, text, "Interview (Test) – Café.mp3") }
        File(dir, "helvetica.expected.txt").writeText(text, Charsets.UTF_8)
        val head = out.readBytes().copyOfRange(0, 8).toString(Charsets.ISO_8859_1)
        assertEquals("%PDF-1.4", head)
        assertTrue(out.length() > 5_000)
    }
}
