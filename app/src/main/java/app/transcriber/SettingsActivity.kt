package app.transcriber

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.RadioButton
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.transcriber.databinding.ActivitySettingsBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SettingsActivity : BaseActivity() {

    private lateinit var b: ActivitySettingsBinding

    /** Spinner entries: preset minutes, then (optional) the current custom value, "custom…", "permanent". */
    private val periodValues = ArrayList<Int>()
    private val CUSTOM = -2
    private var ignoreSpinner = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        applyInsets(b.root)
        b.toolbar.setNavigationOnClickListener { finish() }

        setupLanguages()
        setupLog()
        b.version.text = getString(R.string.settings_version, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { showLogStatus(); delay(1000) }
            }
        }
    }

    // ---- UI language (collapsed list) ----

    private fun setupLanguages() {
        val current = Lang.current(this)
        b.langCurrent.text = label(current)
        b.langCurrent.textDirection = View.TEXT_DIRECTION_LOCALE
        b.langCurrent.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        for (lang in UiLanguage.values()) {
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = label(lang)
                textDirection = View.TEXT_DIRECTION_LOCALE
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                minHeight = (48 * resources.displayMetrics.density).toInt()
                isChecked = lang == current
                tag = lang
            }
            b.langGroup.addView(rb)
        }
        b.langHeader.setOnClickListener { setLanguageListVisible(b.langGroup.visibility != View.VISIBLE) }
        setLanguageListVisible(false)
        b.langGroup.setOnCheckedChangeListener { group, checkedId ->
            val lang = group.findViewById<RadioButton>(checkedId)?.tag as? UiLanguage ?: return@setOnCheckedChangeListener
            if (lang == Lang.current(this)) return@setOnCheckedChangeListener
            RunLog.i("settings", "UI language changed to ${lang.tag}")
            Lang.set(this, lang)
            recreate()
        }
    }

    private fun setLanguageListVisible(visible: Boolean) {
        b.langGroup.visibility = if (visible) View.VISIBLE else View.GONE
        b.langArrow.text = if (visible) "▴" else "▾"
    }

    private fun label(lang: UiLanguage): String = lang.displayName(this, Lang.current(this))

    // ---- debug log ----

    private fun setupLog() {
        b.logInstant.isChecked = RunLog.manual()
        b.logInstant.setOnCheckedChangeListener { _, on -> RunLog.setManual(on); showLogStatus() }
        fillPeriodSpinner()
        b.logPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (ignoreSpinner) return
                val value = periodValues[pos]
                if (value == CUSTOM) askCustomMinutes() else if (value != RunLog.minutes()) {
                    RunLog.setMinutes(value); fillPeriodSpinner(); showLogStatus()
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        b.logShow.setOnClickListener { startActivity(Intent(this, LogsActivity::class.java)) }
        b.logDelete.setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage(R.string.log_delete_confirm)
                .setPositiveButton(R.string.log_delete_all) { _, _ ->
                    val n = RunLog.deleteAll()
                    Toast.makeText(this, getString(R.string.log_deleted, n), Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton(R.string.dialog_back, null)
                .show()
        }
        showLogStatus()
    }

    private fun fillPeriodSpinner() {
        val current = RunLog.minutes()
        periodValues.clear()
        LogPolicy.PRESETS.forEach { periodValues.add(it) }
        if (current != LogPolicy.PERMANENT && current !in LogPolicy.PRESETS) periodValues.add(current)
        periodValues.add(CUSTOM)
        periodValues.add(LogPolicy.PERMANENT)
        val labels = periodValues.map {
            when (it) {
                CUSTOM -> getString(R.string.log_custom)
                LogPolicy.PERMANENT -> getString(R.string.log_permanent)
                else -> getString(R.string.log_minutes, it)
            }
        }
        ignoreSpinner = true
        b.logPeriod.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        b.logPeriod.setSelection(periodValues.indexOf(current).coerceAtLeast(0), false)
        b.logPeriod.post { ignoreSpinner = false }
    }

    private fun askCustomMinutes() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            val m = RunLog.minutes()
            if (m != LogPolicy.PERMANENT) setText(m.toString())
            setSelection(text.length)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle(R.string.log_custom_title)
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val v = LogPolicy.parseMinutes(input.text.toString())
                if (v == null) Toast.makeText(this, R.string.log_custom_invalid, Toast.LENGTH_LONG).show()
                else RunLog.setMinutes(v)
                fillPeriodSpinner(); showLogStatus()
            }
            .setNegativeButton(R.string.dialog_back) { _, _ -> fillPeriodSpinner() }
            .setOnCancelListener { fillPeriodSpinner() }
            .show()
    }

    private fun showLogStatus() {
        val rem = RunLog.remainingMs()
        b.logStatus.text = when (RunLog.reason()) {
            LogPolicy.Reason.MANUAL -> getString(R.string.log_status_manual)
            LogPolicy.Reason.PERMANENT -> getString(R.string.log_status_permanent)
            LogPolicy.Reason.INSTALL_WINDOW -> getString(R.string.log_status_install, TimeFmt.duration(rem))
            LogPolicy.Reason.START_WINDOW -> getString(R.string.log_status_start, TimeFmt.duration(rem))
            LogPolicy.Reason.NONE -> getString(R.string.log_status_off)
        }
    }
}
