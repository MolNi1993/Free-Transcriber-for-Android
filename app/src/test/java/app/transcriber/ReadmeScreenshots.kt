package app.transcriber

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.RadioGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Screenshots for the README files. Only runs with
 *   ./gradlew testReleaseUnitTest -PreadmeScreenshots=true
 * Output: build/readme-shots/<lang>/<name>.png
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ReadmeScreenshots {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** Neutral sample transcript (fictional), one per README language. */
    private val samples = mapOf(
        UiLanguage.EN to listOf("Good morning and welcome to the project meeting.",
            "Today we look at the schedule for the next three months.", "Thank you. Let's start with the first milestone."),
        UiLanguage.DE to listOf("Guten Morgen und willkommen zur Projektbesprechung.",
            "Heute schauen wir uns den Zeitplan für die nächsten drei Monate an.", "Danke. Fangen wir mit dem ersten Meilenstein an."),
        UiLanguage.FR to listOf("Bonjour et bienvenue à la réunion de projet.",
            "Aujourd'hui, nous examinons le calendrier des trois prochains mois.", "Merci. Commençons par la première étape."),
        UiLanguage.RU to listOf("Доброе утро и добро пожаловать на совещание по проекту.",
            "Сегодня мы рассмотрим план на ближайшие три месяца.", "Спасибо. Начнём с первого этапа."),
        UiLanguage.ZH to listOf("早上好，欢迎参加项目会议。", "今天我们来看看未来三个月的时间安排。", "谢谢。我们先从第一个里程碑开始。"),
        UiLanguage.HI to listOf("सुप्रभात, प्रोजेक्ट मीटिंग में आपका स्वागत है।",
            "आज हम अगले तीन महीनों की समय-सारणी देखेंगे।", "धन्यवाद। चलिए पहले पड़ाव से शुरू करते हैं।"),
    )
    private val folder = mapOf(UiLanguage.EN to "en", UiLanguage.DE to "de", UiLanguage.FR to "fr",
        UiLanguage.RU to "ru", UiLanguage.ZH to "zh", UiLanguage.HI to "hi")

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun shot(root: View, lang: UiLanguage, name: String) {
        val base = File(System.getProperty("screenshots.dir") ?: "build/screenshots").absoluteFile.parentFile
        val dir = File(base, "readme-shots/${folder[lang]}").apply { mkdirs() }
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.WHITE); root.draw(c)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun reset() {
        for (p in listOf("ui", "inputs", "result", "debug_log")) ctx.getSharedPreferences(p, Context.MODE_PRIVATE).edit().clear().commit()
        TranscriptionState.set(TState.Idle)
    }

    @Test fun readmeScreenshots() {
        assumeTrue(System.getProperty("readme.screenshots") == "true")
        for (lang in samples.keys) {
            reset()
            Lang.set(ctx, lang)
            val res = Lang.wrap(ctx)
            Inputs.saveFile(ctx, Uri.parse("content://example/meeting.m4a"), "meeting.m4a")
            Inputs.saveOptions(ctx, ModelType.BASE, SpeechLanguage.AUTO, true, true)

            // 1) transcription running
            ActivityScenario.launch(MainActivity::class.java).use { sc ->
                idle()
                val now = SystemClock.elapsedRealtime()
                TranscriptionState.set(TState.Running(42, UiText(R.string.st_transcribing), now - 214_000, now + 296_000))
                idle()
                sc.onActivity { a -> shot(a.window.decorView, lang, "1-transcribing") }

                // 2) result
                val lines = samples.getValue(lang)
                val segs = listOf(Segment(lines[0], 0, 4_000), Segment(lines[1], 4_200, 9_000), Segment(lines[2], 11_000, 15_000))
                val labels = listOf(res.getString(R.string.speaker_label, "A"), res.getString(R.string.speaker_label, "B"))
                TranscriptionState.set(TState.Done(Exporter.buildText(segs, true, true, labels), 3, EndReason.COMPLETE, 512_000))
                idle()
                sc.onActivity { a ->
                    val scroll = a.findViewById<android.widget.ScrollView>(R.id.scroll)
                    scroll.scrollTo(0, a.findViewById<View>(R.id.transcribeButton).top - 40)
                }
                idle()
                sc.onActivity { a -> shot(a.window.decorView, lang, "2-result") }
            }

            // 3) settings with the language list open
            ActivityScenario.launch(SettingsActivity::class.java).use { sc ->
                idle()
                sc.onActivity { a -> a.findViewById<View>(R.id.langHeader).performClick() }
                idle()
                sc.onActivity { a -> shot(a.window.decorView, lang, "3-settings") }
            }

            // 4) language screen on first start
            reset()
            Lang.set(ctx, lang, chosen = false)
            ActivityScenario.launch(LanguageActivity::class.java).use { sc ->
                idle()
                sc.onActivity { a ->
                    check(a.findViewById<RadioGroup>(R.id.group).childCount == 11)
                    shot(a.window.decorView, lang, "4-first-start")
                }
            }
        }
    }
}
