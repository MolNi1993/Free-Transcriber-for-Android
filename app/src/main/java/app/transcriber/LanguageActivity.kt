package app.transcriber

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RadioButton
import app.transcriber.databinding.ActivityLanguageBinding

/**
 * First-start screen of the GitHub edition: choose the UI language (English is
 * preselected). Can be changed later in the settings.
 */
class LanguageActivity : BaseActivity() {

    private lateinit var b: ActivityLanguageBinding
    private var selected: UiLanguage = UiLanguage.EN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityLanguageBinding.inflate(layoutInflater)
        setContentView(b.root)
        applyInsets(b.root)

        selected = savedInstanceState?.getString("sel")?.let { UiLanguage.fromTag(it) } ?: Lang.current(this)
        for (lang in UiLanguage.values()) {
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = lang.displayName(this@LanguageActivity, Lang.current(this@LanguageActivity))
                textDirection = View.TEXT_DIRECTION_LOCALE
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                minHeight = (48 * resources.displayMetrics.density).toInt()
                tag = lang
            }
            b.group.addView(rb)
            if (lang == selected) rb.isChecked = true
        }
        b.group.setOnCheckedChangeListener { group, checkedId ->
            val lang = group.findViewById<RadioButton>(checkedId)?.tag as? UiLanguage ?: return@setOnCheckedChangeListener
            if (lang == selected) return@setOnCheckedChangeListener
            selected = lang
            // preview: show this screen in the selected language (not yet confirmed)
            Lang.set(this, lang, chosen = false)
            recreate()
        }
        b.continueButton.setOnClickListener {
            Lang.set(this, selected)
            RunLog.i("ui", "First-start language chosen: ${selected.tag}")
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("sel", selected.tag)
    }
}
