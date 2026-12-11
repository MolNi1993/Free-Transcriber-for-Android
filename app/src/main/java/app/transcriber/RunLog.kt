package app.transcriber

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Debug log written as UTF-8 .txt files in the app's private storage (folder "logs").
 * One file per app start ("session_…") and one per job ("job_…"). Lines are in English so
 * logs stay comparable whatever the UI language is. Nothing leaves the device unless the
 * user shares or saves a file.
 */
object RunLog {
    private const val PREFS = "debug_log"
    private const val KEY_FIRST_START = "first_start"
    private const val KEY_MINUTES = "minutes_after_start"
    private const val KEY_MANUAL = "manual"
    private const val DIR = "logs"
    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
    private const val MAX_FILES = 100

    private lateinit var app: Context
    val processStart: Long = System.currentTimeMillis()

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "debug-log").apply { isDaemon = true } }
    private var sessionFile: File? = null          // only touched on the io thread
    @Volatile private var jobFile: File? = null

    private fun stamp(pattern: String, t: Long) = SimpleDateFormat(pattern, Locale.ROOT).format(Date(t))

    fun init(ctx: Context) {
        app = ctx.applicationContext
        io.execute { sessionFile = null }
        val p = prefs()
        if (p.getLong(KEY_FIRST_START, 0L) == 0L) p.edit().putLong(KEY_FIRST_START, processStart).apply()
        io.execute { cleanup() }
        if (isActive()) i("app", "Process started")
    }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun firstStart(): Long = prefs().getLong(KEY_FIRST_START, processStart)
    fun minutes(): Int = LogPolicy.normalize(prefs().getInt(KEY_MINUTES, LogPolicy.DEFAULT_MINUTES))
    fun setMinutes(m: Int) {
        prefs().edit().putInt(KEY_MINUTES, LogPolicy.normalize(m)).apply()
        i("settings", "Log period after start set to ${if (m == LogPolicy.PERMANENT) "permanent" else "$m min"}")
    }
    fun manual(): Boolean = prefs().getBoolean(KEY_MANUAL, false)
    fun setManual(on: Boolean) {
        if (!on) i("settings", "Manual logging switched off")
        prefs().edit().putBoolean(KEY_MANUAL, on).apply()
        if (on) i("settings", "Manual logging switched on")
    }

    fun reason(now: Long = System.currentTimeMillis()) =
        LogPolicy.reason(now, firstStart(), processStart, minutes(), manual())
    fun remainingMs(now: Long = System.currentTimeMillis()) =
        LogPolicy.remainingMs(now, firstStart(), processStart, minutes(), manual())
    fun isActive(): Boolean = ::app.isInitialized && reason() != LogPolicy.Reason.NONE

    // ---- writing ----

    fun i(tag: String, msg: String) = write(tag, msg, null, toJob = false)
    fun e(tag: String, msg: String, t: Throwable? = null) = write(tag, "ERROR: $msg", t, toJob = false)

    /** Job lines go to the open job file (if any), otherwise to the session file. */
    fun job(tag: String, msg: String) = write(tag, msg, null, toJob = true)
    fun jobError(tag: String, msg: String, t: Throwable? = null) = write(tag, "ERROR: $msg", t, toJob = true)

    /** Opens a job file if logging is active now; the job is then logged until [endJob]. */
    fun beginJob(kind: String): Boolean {
        if (!isActive()) return false
        val now = System.currentTimeMillis()
        val f = File(dir(), "job_${stamp("yyyy-MM-dd_HH-mm-ss", now)}_$kind.txt")
        io.execute {
            try { f.writeText(header("job ($kind)", now), Charsets.UTF_8) } catch (_: Exception) {}
        }
        jobFile = f
        i("job", "Job '$kind' started, details in ${f.name}")
        return true
    }

    fun endJob() {
        val f = jobFile ?: return
        job("job", "Job log closed")
        jobFile = null
        i("job", "Job finished (${f.name})")
    }

    private fun write(tag: String, msg: String, t: Throwable?, toJob: Boolean) {
        if (!::app.isInitialized) return
        val jf = if (toJob) jobFile else null
        if (jf == null && !isActive()) return
        val now = System.currentTimeMillis()
        val sb = StringBuilder()
        sb.append(stamp("yyyy-MM-dd HH:mm:ss.SSS", now)).append(" [").append(tag).append("] ").append(msg).append('\n')
        if (t != null) {
            val sw = StringWriter(); t.printStackTrace(PrintWriter(sw))
            sb.append(sw.toString().trimEnd()).append('\n')
        }
        val line = sb.toString()
        io.execute {
            try {
                val target = jf ?: sessionTarget(now)
                target.appendText(line, Charsets.UTF_8)
            } catch (_: Exception) {}
        }
    }

    private fun sessionTarget(now: Long): File {
        sessionFile?.let { return it }
        val f = File(dir(), "session_${stamp("yyyy-MM-dd_HH-mm-ss", processStart)}.txt")
        if (!f.exists()) f.writeText(header("session", now), Charsets.UTF_8)
        sessionFile = f
        return f
    }

    /** Waits briefly until queued lines are written (used before a crash ends the process). */
    fun flush(timeoutMs: Long = 1500) {
        try { io.submit {}.get(timeoutMs, TimeUnit.MILLISECONDS) } catch (_: Exception) {}
    }

    private fun header(kind: String, now: Long): String {
        val pi = try { app.packageManager.getPackageInfo(app.packageName, 0) } catch (_: Exception) { null }
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val tz = TimeZone.getDefault()
        val offsetMin = tz.getOffset(now) / 60000
        val rem = remainingMs(now)
        return buildString {
            append("=== ").append(app.getString(R.string.app_name)).append(" – debug log (").append(kind).append(") ===\n")
            append("Created:      ").append(stamp("yyyy-MM-dd HH:mm:ss", now))
                .append(String.format(Locale.ROOT, " (UTC%+03d:%02d)", offsetMin / 60, Math.abs(offsetMin % 60))).append('\n')
            append("App:          version ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE)
                .append("), edition ").append(BuildConfig.VARIANT).append(", id ").append(app.packageName).append('\n')
            append("Installed:    first ").append(pi?.firstInstallTime?.let { stamp("yyyy-MM-dd HH:mm", it) } ?: "?")
                .append(", updated ").append(pi?.lastUpdateTime?.let { stamp("yyyy-MM-dd HH:mm", it) } ?: "?").append('\n')
            append("Android:      ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
            append("Device:       ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", ABIs ").append(Build.SUPPORTED_ABIS.joinToString(",")).append('\n')
            append("CPU cores:    ").append(Runtime.getRuntime().availableProcessors())
                .append(", max heap ").append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append(" MB")
                .append(", RAM ").append(mem.totalMem / (1024 * 1024)).append(" MB (available ")
                .append(mem.availMem / (1024 * 1024)).append(" MB)\n")
            append("UI language:  ").append(Lang.current(app).tag).append('\n')
            append("Log rule:     ").append(reason(now)).append(if (rem > 0) ", ${rem / 60000} min left" else "")
                .append("; period after start ").append(if (minutes() == LogPolicy.PERMANENT) "permanent" else "${minutes()} min")
                .append("; manual ").append(manual()).append('\n')
            append("Process start: ").append(stamp("yyyy-MM-dd HH:mm:ss", processStart)).append('\n')
            append("==========================================================\n")
        }
    }

    // ---- files ----

    fun dir(): File = File(app.filesDir, DIR).apply { mkdirs() }

    fun files(): List<File> =
        (dir().listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.toList() ?: emptyList())
            .sortedByDescending { it.lastModified() }

    /** Deletes all log files except the one of a running job. Runs on the log thread. */
    fun deleteAll(): Int = try {
        io.submit<Int> {
            var n = 0
            val running = jobFile
            for (f in files()) if (f != running && f.delete()) n++
            sessionFile = null   // recreated with a new header on the next line
            n
        }.get(5, TimeUnit.SECONDS)
    } catch (_: Exception) { 0 }

    private fun cleanup() {
        val now = System.currentTimeMillis()
        val all = files()
        all.filter { now - it.lastModified() > MAX_AGE_MS }.forEach { it.delete() }
        files().drop(MAX_FILES).forEach { it.delete() }
    }
}
