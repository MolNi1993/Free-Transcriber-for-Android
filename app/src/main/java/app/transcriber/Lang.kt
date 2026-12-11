package app.transcriber

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Language of the user interface. Stored in the app's own preferences and applied by
 * wrapping the base context of every activity and of the service, so the choice is
 * independent of the system language.
 */
object Lang {
    private const val PREFS = "ui"
    private const val KEY_LANG = "ui_language"
    private const val KEY_CHOSEN = "ui_language_chosen"

    fun current(ctx: Context): UiLanguage {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return UiLanguage.fromTag(p.getString(KEY_LANG, null))
            ?: UiLanguage.fromTag(BuildConfig.DEFAULT_LANGUAGE)
            ?: UiLanguage.DE
    }

    fun set(ctx: Context, lang: UiLanguage, chosen: Boolean = true) {
        val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LANG, lang.tag)
        if (chosen) e.putBoolean(KEY_CHOSEN, true)
        e.commit()
    }

    /** True once a language was picked explicitly (GitHub edition: first-start screen). */
    fun wasChosen(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CHOSEN, false)

    fun needsFirstStartPicker(ctx: Context): Boolean =
        BuildConfig.LANGUAGE_PICKER_ON_FIRST_START && !wasChosen(ctx)

    fun locale(lang: UiLanguage): Locale = Locale.forLanguageTag(lang.tag)

    fun wrap(base: Context): Context {
        val loc = locale(current(base))
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        cfg.setLayoutDirection(loc)
        return base.createConfigurationContext(cfg)
    }
}
