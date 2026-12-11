package app.transcriber

import android.content.Context
import androidx.annotation.StringRes

/** Languages offered for the recording (whisper language codes). */
enum class SpeechLanguage(val code: String, @StringRes val label: Int, val prompt: String? = null) {
    AUTO("auto", R.string.lang_auto),
    DE("de", R.string.lang_de),
    FR("fr", R.string.lang_fr),
    EN("en", R.string.lang_en),
    LB("lb", R.string.lang_lb),
    // Steers whisper towards simplified characters for Mandarin.
    ZH("zh", R.string.lang_zh, "以下是普通话的句子。"),
    HI("hi", R.string.lang_hi),
    ES("es", R.string.lang_es),
    AR("ar", R.string.lang_ar),
    BN("bn", R.string.lang_bn),
    PT("pt", R.string.lang_pt),
    RU("ru", R.string.lang_ru),
    UR("ur", R.string.lang_ur);

    companion object {
        val DEFAULT = AUTO
        fun fromCode(code: String?): SpeechLanguage = values().firstOrNull { it.code == code } ?: DEFAULT
    }
}

/** Languages of the user interface. [endonym] is the name in the language itself. */
enum class UiLanguage(val tag: String, val endonym: String, @StringRes val label: Int) {
    DE("de", "Deutsch", R.string.lang_de),
    EN("en", "English", R.string.lang_en),
    ZH("zh-CN", "中文（普通话）", R.string.lang_zh),
    HI("hi", "हिन्दी", R.string.lang_hi),
    ES("es", "Español", R.string.lang_es),
    FR("fr", "Français", R.string.lang_fr),
    AR("ar", "العربية الفصحى", R.string.lang_ar),
    BN("bn", "বাংলা", R.string.lang_bn),
    PT("pt", "Português", R.string.lang_pt),
    RU("ru", "Русский", R.string.lang_ru),
    UR("ur", "اردو", R.string.lang_ur);

    /**
     * "Endonym – name in the current UI language" (only the endonym for the current language).
     * The endonym is isolated (FSI…PDI) so right-to-left names keep their place in the line.
     */
    fun displayName(ctx: Context, current: UiLanguage): String {
        val local = ctx.getString(label)
        val own = "\u2068$endonym\u2069"
        return if (local == endonym || this == current) own else "$own – $local"
    }

    companion object {
        fun fromTag(tag: String?): UiLanguage? = values().firstOrNull { it.tag.equals(tag, ignoreCase = true) }
    }
}
