package app.transcriber

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Keeps the last transcription on disk so it survives the end of the process (e.g. when
 * Android closes the app after a long run in the background).
 */
object ResultStore {
    private const val PREFS = "result"
    private const val FILE = "last_result.txt"

    class Saved(val text: String, val sourceName: String, val segments: Int, val reason: EndReason)

    fun save(ctx: Context, text: String, sourceName: String, segments: Int, reason: EndReason) {
        File(ctx.filesDir, FILE).writeText(text, Charsets.UTF_8)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("source", sourceName).putInt("segments", segments).putString("reason", reason.name)
            .apply()
    }

    fun load(ctx: Context): Saved? {
        val f = File(ctx.filesDir, FILE)
        if (!f.exists()) return null
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val reason = try { EndReason.valueOf(p.getString("reason", null) ?: "COMPLETE") } catch (_: Exception) { EndReason.COMPLETE }
        return try {
            Saved(f.readText(Charsets.UTF_8), p.getString("source", "") ?: "", p.getInt("segments", 0), reason)
        } catch (_: Exception) { null }
    }

    fun clear(ctx: Context) {
        File(ctx.filesDir, FILE).delete()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

/** The inputs on the main screen; kept across restarts until reset. */
object Inputs {
    private const val PREFS = "inputs"

    class Values(
        val uri: Uri?,
        val name: String,
        val model: ModelType,
        val language: SpeechLanguage,
        val timestamps: Boolean,
        val speakers: Boolean
    )

    fun load(ctx: Context): Values {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Values(
            p.getString("uri", null)?.let { Uri.parse(it) },
            p.getString("name", "") ?: "",
            ModelType.fromId(p.getString("model", null)),
            SpeechLanguage.fromCode(p.getString("language", null)),
            p.getBoolean("timestamps", false),
            p.getBoolean("speakers", false)
        )
    }

    fun saveFile(ctx: Context, uri: Uri?, name: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("uri", uri?.toString()).putString("name", name).apply()
    }

    fun saveOptions(ctx: Context, model: ModelType, language: SpeechLanguage, timestamps: Boolean, speakers: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("model", model.id).putString("language", language.code)
            .putBoolean("timestamps", timestamps).putBoolean("speakers", speakers).apply()
    }

    /** Resets file and options; the chosen model is kept (it is tied to the downloaded file). */
    fun reset(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val model = p.getString("model", null)
        p.edit().clear().apply()
        if (model != null) p.edit().putString("model", model).apply()
    }
}
