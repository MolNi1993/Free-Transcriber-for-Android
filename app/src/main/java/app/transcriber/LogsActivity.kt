package app.transcriber

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import app.transcriber.databinding.ActivityLogsBinding
import java.io.File
import java.util.Date

/** Lists the debug logs; each can be viewed, shared or saved to a chosen place. */
class LogsActivity : BaseActivity() {

    private lateinit var b: ActivityLogsBinding
    private var files: List<File> = emptyList()
    private var pendingSave: File? = null

    private val saveAs = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val f = pendingSave ?: return@registerForActivityResult
        if (uri != null) save(f, uri)
        pendingSave = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityLogsBinding.inflate(layoutInflater)
        setContentView(b.root)
        applyInsets(b.root)
        b.toolbar.setNavigationOnClickListener { finish() }
        b.list.setOnItemClickListener { _, _, pos, _ -> show(files[pos]) }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        RunLog.flush()
        files = RunLog.files()
        val df = DateFormat.getMediumDateFormat(this)
        val tf = DateFormat.getTimeFormat(this)
        val rows = files.map {
            val d = Date(it.lastModified())
            "${it.name}\n${df.format(d)} ${tf.format(d)} · ${Formatter.formatShortFileSize(this, it.length())}"
        }
        b.list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        b.empty.visibility = if (files.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun show(f: File) {
        RunLog.flush()
        val max = 200 * 1024
        val text = try {
            val all = f.readText(Charsets.UTF_8)
            if (all.length > max) all.takeLast(max) + "\n\n" + getString(R.string.logs_truncated) else all
        } catch (e: Exception) { e.toString() }
        val tv = TextView(this).apply {
            this.text = text
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextIsSelectable(true)
            textDirection = View.TEXT_DIRECTION_LTR
            val p = (12 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        val scroll = ScrollView(this).apply { addView(tv) }
        AlertDialog.Builder(this)
            .setTitle(f.name)
            .setView(scroll)
            .setPositiveButton(R.string.logs_share) { _, _ -> share(f) }
            .setNeutralButton(R.string.logs_save) { _, _ -> pendingSave = f; saveAs.launch(f.name) }
            .setNegativeButton(R.string.logs_close, null)
            .show()
    }

    private fun share(f: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.logs", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, f.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.logs_share)))
    }

    private fun save(f: File, target: Uri) {
        try {
            contentResolver.openOutputStream(target)?.use { os -> f.inputStream().use { it.copyTo(os) } }
            Toast.makeText(this, R.string.logs_saved, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.toast_save_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }
}
