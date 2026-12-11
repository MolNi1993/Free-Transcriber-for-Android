package app.transcriber

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.transcriber.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : BaseActivity() {

    private lateinit var b: ActivityMainBinding

    private var audioUri: Uri? = null
    private var audioName: String = ""
    private var resultText: String = ""
    private var resultSource: String = ""
    private var restoringOptions = false

    private val models = ModelType.values().toList()
    private val speechLanguages = SpeechLanguage.values().toList()

    private val openMedia =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
                audioUri = uri
                audioName = queryName(uri)
                Inputs.saveFile(this, uri, audioName)
                RunLog.i("ui", "File chosen: '$audioName'")
                showFile()
                b.status.text = getString(R.string.status_file_chosen)
            }
        }

    private val createTxt =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) writeOut(uri, isPdf = false)
        }

    private val createPdf =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            if (uri != null) writeOut(uri, isPdf = true)
        }

    private val reqNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        RunLog.i("ui", "Notification permission granted=$granted")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Lang.needsFirstStartPicker(this)) {
            startActivity(Intent(this, LanguageActivity::class.java))
            finish()
            return
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        applyInsets(b.root)
        setupToolbar()

        b.modelSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            models.map { getString(it.label) })
        b.langSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            speechLanguages.map { getString(it.label) })
        restoreInputs()

        val saveOpts = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = saveOptions()
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        b.modelSpinner.onItemSelectedListener = saveOpts
        b.langSpinner.onItemSelectedListener = saveOpts
        b.tsCheck.setOnCheckedChangeListener { _, _ -> saveOptions() }
        b.speakerCheck.setOnCheckedChangeListener { _, _ -> saveOptions() }

        b.pickButton.setOnClickListener { openMedia.launch(arrayOf("audio/*", "video/*")) }
        b.downloadButton.setOnClickListener {
            ensureNotifPermission()
            startWork(TranscriptionService.ACTION_DOWNLOAD)
        }
        b.transcribeButton.setOnClickListener {
            if (audioUri == null) { toast(getString(R.string.toast_pick_first)); return@setOnClickListener }
            ensureNotifPermission()
            clearResult()
            startWork(TranscriptionService.ACTION_TRANSCRIBE)
        }
        b.cancelButton.setOnClickListener { cancelWork() }
        b.batteryButton.setOnClickListener { openBatterySettings() }
        b.saveTxtButton.setOnClickListener {
            if (resultText.isBlank()) { toast(getString(R.string.toast_no_result)); return@setOnClickListener }
            createTxt.launch(suggestName(".txt"))
        }
        b.savePdfButton.setOnClickListener {
            if (resultText.isBlank()) { toast(getString(R.string.toast_no_result)); return@setOnClickListener }
            createPdf.launch(suggestName(".pdf"))
        }
        b.resetButton.setOnClickListener { confirmReset() }
        b.exitButton.setOnClickListener { exitApp() }

        setExportEnabled(false)
        b.status.text = getString(R.string.status_ready)
        val st = TranscriptionState.state.value
        if (st !is TState.Running && st !is TState.Done) restoreSavedResult()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                TranscriptionState.state.collect { render(it) }
            }
        }
        // ticks the elapsed / remaining time while a job runs
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    (TranscriptionState.state.value as? TState.Running)?.let { showTimes(it) }
                    delay(1000)
                }
            }
        }
        RunLog.i("ui", "Main screen created (UI language ${Lang.current(this).tag})")
    }

    override fun onResume() {
        super.onResume()
        if (::b.isInitialized) {
            getSystemService(NotificationManager::class.java)?.cancel(TranscriptionService.DONE_NOTIF_ID)
            invalidateOptionsMenu()
        }
    }

    // ---- toolbar menu ----

    private fun setupToolbar() {
        b.toolbar.inflateMenu(R.menu.main_menu)
        b.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); true }
                R.id.action_logs -> { startActivity(Intent(this, LogsActivity::class.java)); true }
                R.id.action_log_now -> {
                    val on = !RunLog.manual()
                    RunLog.setManual(on)
                    item.isChecked = on
                    true
                }
                else -> false
            }
        }
    }

    override fun invalidateOptionsMenu() {
        super.invalidateOptionsMenu()
        if (::b.isInitialized) b.toolbar.menu.findItem(R.id.action_log_now)?.isChecked = RunLog.manual()
    }

    // ---- state rendering ----

    private fun render(s: TState) {
        when (s) {
            is TState.Idle -> {
                setBusy(false)
                b.progressBox.visibility = View.GONE
            }
            is TState.Running -> {
                setBusy(true)
                b.progressBox.visibility = View.VISIBLE
                if (s.percent in 0..100) {
                    b.progress.isIndeterminate = false
                    b.progress.progress = s.percent
                } else {
                    b.progress.isIndeterminate = true
                }
                b.progressMessage.text = s.message.resolve(this)
                b.status.text = s.message.resolve(this)
                showTimes(s)
            }
            is TState.Done -> {
                setBusy(false)
                b.progressBox.visibility = View.GONE
                showResult(s.text, Inputs.load(this).name)
                b.status.text = when (s.reason) {
                    EndReason.COMPLETE -> getString(R.string.st_done, s.segmentCount, TimeFmt.duration(s.durationMs))
                    EndReason.CANCELLED -> getString(R.string.st_cancelled_partial, s.segmentCount)
                    EndReason.TIME_LIMIT -> getString(R.string.st_time_limit, s.segmentCount)
                }
            }
            is TState.Stopped -> {
                setBusy(false)
                b.progressBox.visibility = View.GONE
                b.status.text = s.message.resolve(this)
            }
            is TState.Info -> {
                setBusy(false)
                b.progressBox.visibility = View.GONE
                b.status.text = s.message.resolve(this)
            }
            is TState.Error -> {
                setBusy(false)
                b.progressBox.visibility = View.GONE
                b.status.text = s.message.resolve(this)
            }
        }
    }

    private fun showTimes(s: TState.Running) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = TimeFmt.duration(now - s.startedAt)
        b.progressTimes.text = if (s.percent in 0..100) {
            val remaining = if (s.expectedEnd > 0) TimeFmt.duration(s.expectedEnd - now)
                            else getString(R.string.remaining_unknown)
            getString(R.string.progress_detail, s.percent, elapsed, remaining)
        } else {
            getString(R.string.progress_elapsed_only, elapsed)
        }
    }

    private fun showResult(text: String, source: String) {
        resultText = text
        resultSource = source
        b.result.text = text
        setExportEnabled(text.isNotBlank())
    }

    private fun clearResult() {
        resultText = ""
        resultSource = ""
        b.result.text = ""
        setExportEnabled(false)
    }

    private fun restoreSavedResult() {
        val saved = ResultStore.load(this) ?: return
        showResult(saved.text, saved.sourceName)
        b.status.text = getString(R.string.st_restored, saved.sourceName.ifBlank { "–" })
    }

    // ---- inputs ----

    private fun restoreInputs() {
        restoringOptions = true
        val v = Inputs.load(this)
        audioUri = v.uri
        audioName = v.name
        b.modelSpinner.setSelection(models.indexOf(v.model))
        b.langSpinner.setSelection(speechLanguages.indexOf(v.language))
        b.tsCheck.isChecked = v.timestamps
        b.speakerCheck.isChecked = v.speakers
        showFile()
        restoringOptions = false
    }

    private fun saveOptions() {
        if (restoringOptions) return
        Inputs.saveOptions(this, selectedModel(), selectedLanguage(), b.tsCheck.isChecked, b.speakerCheck.isChecked)
    }

    private fun showFile() {
        b.fileName.text = if (audioUri != null) audioName else getString(R.string.no_file)
    }

    private fun selectedModel() = models[b.modelSpinner.selectedItemPosition.coerceIn(0, models.size - 1)]
    private fun selectedLanguage() = speechLanguages[b.langSpinner.selectedItemPosition.coerceIn(0, speechLanguages.size - 1)]

    // ---- actions ----

    private fun startWork(action: String) {
        val model = selectedModel()
        val lang = selectedLanguage()
        RunLog.i("ui", "Start ${action.substringAfterLast('.')}: model=${model.id}, language=${lang.code}")
        val i = Intent(this, TranscriptionService::class.java).apply {
            this.action = action
            putExtra(TranscriptionService.EX_MODEL, model.id)
            putExtra(TranscriptionService.EX_LANG, lang.code)
            putExtra(TranscriptionService.EX_TS, b.tsCheck.isChecked)
            putExtra(TranscriptionService.EX_SPK, b.speakerCheck.isChecked)
            putExtra(TranscriptionService.EX_NAME, audioName)
            audioUri?.let { putExtra(TranscriptionService.EX_URI, it.toString()) }
        }
        ContextCompat.startForegroundService(this, i)
    }

    private fun cancelWork() {
        RunLog.i("ui", "Cancel tapped")
        startService(Intent(this, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_CANCEL
        })
    }

    private fun confirmReset() {
        if (resultText.isBlank()) { doReset(); return }
        AlertDialog.Builder(this)
            .setTitle(R.string.reset_confirm_title)
            .setMessage(R.string.reset_confirm_msg)
            .setPositiveButton(R.string.btn_reset) { _, _ -> doReset() }
            .setNegativeButton(R.string.dialog_back, null)
            .show()
    }

    private fun doReset() {
        RunLog.i("ui", "Inputs reset")
        Inputs.reset(this)
        ResultStore.clear(this)
        if (TranscriptionState.state.value !is TState.Running) TranscriptionState.set(TState.Idle)
        restoreInputs()
        clearResult()
        b.status.text = getString(R.string.status_ready)
        b.scroll.smoothScrollTo(0, 0)
        toast(getString(R.string.toast_reset_done))
    }

    private fun exitApp() {
        if (!TranscriptionState.isRunning) {
            RunLog.i("ui", "Exit")
            finishAndRemoveTask()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.exit_title)
            .setMessage(R.string.exit_running_msg)
            .setPositiveButton(R.string.exit_keep_running) { _, _ ->
                RunLog.i("ui", "Exit, job keeps running in the background")
                finishAndRemoveTask()
            }
            .setNegativeButton(R.string.exit_cancel_job) { _, _ ->
                RunLog.i("ui", "Exit, job cancelled")
                cancelWork()
                finishAndRemoveTask()
            }
            .setNeutralButton(R.string.dialog_back, null)
            .show()
    }

    private fun ensureNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            reqNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @SuppressLint("BatteryLife")
    private fun openBatterySettings() {
        val pm = getSystemService(PowerManager::class.java)
        val intents = buildList {
            if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
                add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
            add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        for (i in intents) {
            try { startActivity(i); return } catch (_: Exception) {}
        }
        toast(getString(R.string.toast_settings_failed))
    }

    private fun writeOut(uri: Uri, isPdf: Boolean) {
        val text = resultText
        val title = resultSource.ifBlank { getString(R.string.pdf_untitled) }
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openOutputStream(uri)?.use { os ->
                        if (isPdf) {
                            val unicode = PdfExport.write(os, text, title)
                            RunLog.i("export", "PDF written (${if (unicode) "system fonts" else "Helvetica"}), ${text.length} characters")
                        } else {
                            Exporter.writeTxt(os, text)
                            RunLog.i("export", "TXT written, ${text.length} characters")
                        }
                    } ?: throw IllegalStateException("no output stream")
                    null
                } catch (e: Exception) {
                    RunLog.e("export", "Saving failed", e)
                    e.message ?: e.javaClass.simpleName
                }
            }
            if (error == null) toast(getString(if (isPdf) R.string.toast_pdf_saved else R.string.toast_txt_saved))
            else toast(getString(R.string.toast_save_failed, error))
        }
    }

    private fun suggestName(ext: String): String {
        val base = resultSource.substringBeforeLast('.').ifBlank { getString(R.string.pdf_untitled) }
        return "$base$ext"
    }

    private fun queryName(uri: Uri): String {
        var name = "audio"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) name = c.getString(0)
            }
        } catch (_: Exception) {}
        return name
    }

    private fun setBusy(busy: Boolean) {
        b.pickButton.isEnabled = !busy
        b.downloadButton.isEnabled = !busy
        b.transcribeButton.isEnabled = !busy
        b.modelSpinner.isEnabled = !busy
        b.langSpinner.isEnabled = !busy
        b.tsCheck.isEnabled = !busy
        b.speakerCheck.isEnabled = !busy
        b.resetButton.isEnabled = !busy
        b.cancelButton.visibility = if (busy) View.VISIBLE else View.GONE
        if (busy) setExportEnabled(false) else setExportEnabled(resultText.isNotBlank())
    }

    private fun setExportEnabled(enabled: Boolean) {
        b.saveTxtButton.isEnabled = enabled
        b.savePdfButton.isEnabled = enabled
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
