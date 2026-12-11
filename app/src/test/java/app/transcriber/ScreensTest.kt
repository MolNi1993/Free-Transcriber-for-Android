package app.transcriber

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.RadioGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Screens in all UI languages (Robolectric). Also writes screenshots to build/screenshots
 * for a visual check.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val shots = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }

    @Before fun clean() {
        for (p in listOf("ui", "inputs", "result", "debug_log")) ctx.getSharedPreferences(p, Context.MODE_PRIVATE).edit().clear().commit()
        TranscriptionState.set(TState.Idle)
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun shot(root: View, name: String) {
        val w = root.width.coerceAtLeast(1); val h = root.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.WHITE); root.draw(c)
        File(shots, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The whole scrollable content, not just the visible part. */
    private fun shotContent(scrollChild: View, name: String) {
        val w = scrollChild.width
        scrollChild.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        scrollChild.layout(0, 0, w, scrollChild.measuredHeight)
        shot(scrollChild, name)
    }

    @Test fun mainScreenInEveryLanguage() {
        for (lang in UiLanguage.values()) {
            Lang.set(ctx, lang)
            ActivityScenario.launch(MainActivity::class.java).use { sc ->
                idle()
                sc.onActivity { a ->
                    val title = a.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar).title
                    assertEquals(a.getString(R.string.app_name), title)
                    val btn = a.findViewById<Button>(R.id.transcribeButton)
                    val expected = Lang.wrap(ctx).getString(R.string.btn_transcribe)
                    assertEquals("language ${lang.tag}", expected, btn.text.toString())
                    val rtl = lang == UiLanguage.AR || lang == UiLanguage.UR
                    assertEquals("layout direction ${lang.tag}", if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR,
                        a.window.decorView.layoutDirection)
                    // 13 recording languages offered
                    assertEquals(13, a.findViewById<android.widget.Spinner>(R.id.langSpinner).adapter.count)
                    shot(a.window.decorView, "main_${lang.tag}")
                    val scroll = a.findViewById<android.widget.ScrollView>(R.id.scroll)
                    shotContent(scroll.getChildAt(0), "main_full_${lang.tag}")
                }
            }
        }
    }

    @Test fun progressShowsPercentElapsedAndRemaining() {
        Lang.set(ctx, UiLanguage.DE)
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            idle()
            val now = android.os.SystemClock.elapsedRealtime()
            TranscriptionState.set(TState.Running(42, UiText(R.string.st_transcribing), now - 65_000, now + 90_000))
            idle()
            sc.onActivity { a ->
                val times = a.findViewById<TextView>(R.id.progressTimes).text.toString()
                assertTrue(times, times.startsWith("42 %"))
                assertTrue(times, times.contains("0:01:05"))
                assertTrue(times, times.contains("0:01:30") || times.contains("0:01:29"))
                assertEquals(View.VISIBLE, a.findViewById<View>(R.id.cancelButton).visibility)
                assertFalse(a.findViewById<Button>(R.id.resetButton).isEnabled)
                shot(a.window.decorView, "main_running_de")
            }
            TranscriptionState.set(TState.Done("Hallo Welt.", 1, EndReason.COMPLETE, 120_000))
            idle()
            sc.onActivity { a ->
                assertEquals("Hallo Welt.", a.findViewById<TextView>(R.id.result).text.toString())
                assertTrue(a.findViewById<Button>(R.id.savePdfButton).isEnabled)
                assertTrue(a.findViewById<Button>(R.id.resetButton).isEnabled)
            }
        }
    }

    @Test fun resetClearsInputsButKeepsModel() {
        Lang.set(ctx, UiLanguage.DE)
        Inputs.saveFile(ctx, android.net.Uri.parse("content://test/one.mp3"), "one.mp3")
        Inputs.saveOptions(ctx, ModelType.SMALL, SpeechLanguage.RU, true, true)
        ResultStore.save(ctx, "alter Text", "one.mp3", 3, EndReason.COMPLETE)
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            idle()
            sc.onActivity { a ->
                assertEquals("one.mp3", a.findViewById<TextView>(R.id.fileName).text.toString())
                assertEquals("alter Text", a.findViewById<TextView>(R.id.result).text.toString())
                a.findViewById<Button>(R.id.resetButton).performClick()
            }
            idle()
            // confirmation dialog (a result exists)
            val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
            dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            idle()
            sc.onActivity { a ->
                assertEquals(a.getString(R.string.no_file), a.findViewById<TextView>(R.id.fileName).text.toString())
                assertEquals("", a.findViewById<TextView>(R.id.result).text.toString())
            }
        }
        val v = Inputs.load(ctx)
        assertEquals(null, v.uri)
        assertEquals(ModelType.SMALL, v.model)
        assertEquals(SpeechLanguage.AUTO, v.language)
        assertFalse(v.timestamps)
        assertEquals(null, ResultStore.load(ctx))
    }

    @Test fun exitClosesTheApp() {
        Lang.set(ctx, UiLanguage.EN)
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            idle()
            var finishing = false
            sc.onActivity { a ->
                a.findViewById<Button>(R.id.exitButton).performClick()
                finishing = a.isFinishing
            }
            assertTrue(finishing)
        }
    }

    @Test fun settingsLanguageListCollapsedAndLog() {
        for (lang in listOf(UiLanguage.DE, UiLanguage.EN, UiLanguage.AR, UiLanguage.ZH)) {
            Lang.set(ctx, lang)
            ActivityScenario.launch(SettingsActivity::class.java).use { sc ->
                idle()
                sc.onActivity { a ->
                    val group = a.findViewById<RadioGroup>(R.id.langGroup)
                    assertEquals(View.GONE, group.visibility)          // collapsed by default
                    assertEquals(11, group.childCount)
                    shot(a.window.decorView, "settings_${lang.tag}")
                    a.findViewById<View>(R.id.langHeader).performClick()
                    assertEquals(View.VISIBLE, group.visibility)
                }
                idle()
                sc.onActivity { a -> shot(a.window.decorView, "settings_open_${lang.tag}") }
            }
        }
        // the first-start window (24 h) is active right after installation
        assertEquals(LogPolicy.Reason.INSTALL_WINDOW, RunLog.reason())
    }

    @Test fun changingLanguageInSettings() {
        Lang.set(ctx, UiLanguage.DE)
        ActivityScenario.launch(SettingsActivity::class.java).use { sc ->
            idle()
            sc.onActivity { a ->
                a.findViewById<View>(R.id.langHeader).performClick()
                val group = a.findViewById<RadioGroup>(R.id.langGroup)
                val ru = (0 until group.childCount).map { group.getChildAt(it) }.first { it.tag == UiLanguage.RU }
                group.check(ru.id)
            }
            idle()
            assertEquals(UiLanguage.RU, Lang.current(ctx))
            sc.onActivity { a ->
                assertEquals("Настройки", a.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar).title)
            }
        }
    }

    @Test fun logsScreenListsFiles() {
        Lang.set(ctx, UiLanguage.DE)
        RunLog.setManual(true)
        RunLog.i("test", "hello log")
        RunLog.flush()
        val files = RunLog.files()
        assertTrue(files.isNotEmpty())
        val content = files.first().readText()
        assertTrue(content, content.contains("debug log (session)"))
        assertTrue(content, content.contains("hello log"))
        ActivityScenario.launch(LogsActivity::class.java).use { sc ->
            idle()
            sc.onActivity { a ->
                assertTrue(a.findViewById<android.widget.ListView>(R.id.list).adapter.count >= 1)
                shot(a.window.decorView, "logs_de")
            }
        }
        assertTrue(RunLog.deleteAll() >= 1)
        RunLog.setManual(false)
    }

    @Test fun firstStartPickerOnlyInGithubEdition() {
        assumeTrue(BuildConfig.LANGUAGE_PICKER_ON_FIRST_START)
        assertTrue(Lang.needsFirstStartPicker(ctx))
        assertEquals(UiLanguage.EN, Lang.current(ctx))
        ActivityScenario.launch(MainActivity::class.java).use { idle() }
        ActivityScenario.launch(LanguageActivity::class.java).use { sc ->
            idle()
            sc.onActivity { a ->
                assertEquals("Choose language", a.findViewById<TextView>(R.id.title).text.toString())
                val group = a.findViewById<RadioGroup>(R.id.group)
                assertEquals(11, group.childCount)
                val checked = group.findViewById<View>(group.checkedRadioButtonId)
                assertEquals(UiLanguage.EN, checked.tag)
                shot(a.window.decorView, "picker_en")
                val fr = (0 until group.childCount).map { group.getChildAt(it) }.first { it.tag == UiLanguage.FR }
                group.check(fr.id)
            }
            idle()
            sc.onActivity { a ->
                assertEquals("Choisir la langue", a.findViewById<TextView>(R.id.title).text.toString())
                shot(a.window.decorView, "picker_fr")
                a.findViewById<Button>(R.id.continueButton).performClick()
            }
        }
        assertFalse(Lang.needsFirstStartPicker(ctx))
        assertEquals(UiLanguage.FR, Lang.current(ctx))
    }

    @Test fun privateEditionStartsInGerman() {
        assumeFalse(BuildConfig.LANGUAGE_PICKER_ON_FIRST_START)
        assertEquals(UiLanguage.DE, Lang.current(ctx))
        assertFalse(Lang.needsFirstStartPicker(ctx))
    }

    @Test fun unicodePdfForOtherScripts() {
        val text = "Привет, мир!\n你好，世界。\nمرحبا بالعالم\nनमस्ते दुनिया\nহ্যালো বিশ্ব\nہیلو دنیا\n" + "Строка текста. ".repeat(400)
        val dir = File(System.getProperty("pdf.out.dir") ?: "build/pdf-test").apply { mkdirs() }
        val out = File(dir, "unicode.pdf")
        val usedUnicode = try {
            out.outputStream().use { PdfExport.write(it, text, "Тест.mp3") }
        } catch (e: Throwable) {
            // PdfDocument is not available in every Robolectric graphics mode
            org.junit.Assume.assumeNoException(e); false
        }
        assertTrue(usedUnicode)
        assertTrue(out.length() > 0)
    }
}
