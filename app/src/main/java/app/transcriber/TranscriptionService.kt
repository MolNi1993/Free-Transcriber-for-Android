package app.transcriber

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground service that downloads models and runs transcriptions, so the work continues
 * in the background and with the screen off. A run ends after at most 6 hours (Android's
 * limit for this kind of service); a partial result is kept in that case.
 */
class TranscriptionService : Service() {

    companion object {
        const val ACTION_TRANSCRIBE = "app.transcriber.TRANSCRIBE"
        const val ACTION_DOWNLOAD = "app.transcriber.DOWNLOAD"
        const val ACTION_CANCEL = "app.transcriber.CANCEL"

        const val EX_URI = "uri"
        const val EX_NAME = "name"
        const val EX_LANG = "lang"
        const val EX_MODEL = "model"
        const val EX_TS = "timestamps"
        const val EX_SPK = "speakers"

        const val CHANNEL_ID = "transcription"
        const val NOTIF_ID = 1001
        const val DONE_NOTIF_ID = 1002

        /** Android 15+ limits dataSync / mediaProcessing services to 6 hours. */
        const val MAX_RUN_MS = 6L * 60 * 60 * 1000
        private const val CHUNK_SECONDS = 10 * 60
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var job: Job? = null
    private var watchdog: Job? = null
    @Volatile private var stopReason: EndReason? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val transcriber = Transcriber()

    private var startedAt = 0L        // elapsedRealtime
    private var startedWall = 0L      // wall clock, for the notification chronometer
    private val eta = EtaEstimator()
    private var lastNotifyAt = 0L
    private var lastNotifyPct = Int.MIN_VALUE
    private var lastMessage: UiText = UiText(R.string.st_preparing)

    // collected segments, also used for partial results
    private val segments = ArrayList<Segment>()
    private var isTranscribeJob = false
    private var withTs = false
    private var withSpk = false
    private var sourceName = ""

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_CANCEL) {
            RunLog.job("service", "Cancel requested by user")
            requestStop(EndReason.CANCELLED)
            if (job == null) stopSelf()
            return START_NOT_STICKY
        }
        if (action != ACTION_TRANSCRIBE && action != ACTION_DOWNLOAD) {
            if (job == null) stopSelf()
            return START_NOT_STICKY
        }
        if (job != null) {
            // Already working (or still cleaning up): keep the foreground promise of
            // startForegroundService() and ignore the request.
            startAsForeground(buildNotification(lastMessage, -1, -1), isTranscribeJob)
            RunLog.job("service", "Ignored second start request while a job is running")
            return START_NOT_STICKY
        }

        stopReason = null
        segments.clear()
        isTranscribeJob = action == ACTION_TRANSCRIBE
        startedAt = SystemClock.elapsedRealtime()
        startedWall = System.currentTimeMillis()
        lastNotifyPct = Int.MIN_VALUE
        lastMessage = UiText(R.string.st_preparing)
        getSystemService(NotificationManager::class.java)?.cancel(DONE_NOTIF_ID)
        startAsForeground(buildNotification(lastMessage, -1, -1), isTranscribeJob)
        acquireWakeLock()

        val model = ModelType.fromId(intent.getStringExtra(EX_MODEL))
        RunLog.beginJob(if (isTranscribeJob) "transcribe" else "download")
        RunLog.job("service", "Start: action=${if (isTranscribeJob) "transcribe" else "download"}, model=${model.id}")
        publish(lastMessage, -1)

        watchdog = scope.launch {
            delay(MAX_RUN_MS)
            RunLog.job("service", "6-hour limit reached (app watchdog)")
            requestStop(EndReason.TIME_LIMIT)
        }
        job = scope.launch {
            try {
                if (isTranscribeJob) runTranscribe(intent, model) else runDownload(model)
            } catch (e: CancellationException) {
                finishStopped()
            } catch (e: InterruptedException) {
                finishStopped()
            } catch (oom: OutOfMemoryError) {
                RunLog.jobError("service", "Out of memory", oom)
                TranscriptionState.set(TState.Error(UiText(R.string.err_oom)))
            } catch (e: UserException) {
                if (stopReason != null) finishStopped() else {
                    RunLog.jobError("service", "Stopped with message ${resources.getResourceEntryName(e.text.res)}", e)
                    TranscriptionState.set(TState.Error(e.text))
                }
            } catch (e: Exception) {
                if (stopReason != null) finishStopped() else {
                    RunLog.jobError("service", "Unexpected error", e)
                    TranscriptionState.set(TState.Error(UiText(R.string.err_generic, e.message ?: e.javaClass.simpleName)))
                }
            } finally {
                watchdog?.cancel()
                transcriber.release()
                releaseWakeLock()
                RunLog.job("service", "Job ended after ${TimeFmt.duration(SystemClock.elapsedRealtime() - startedAt)}")
                RunLog.endJob()
                ServiceCompat.stopForeground(this@TranscriptionService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                postFinalNotification()
                job = null
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** Stops the running job as fast as possible; a partial result is kept. */
    private fun requestStop(reason: EndReason) {
        if (job == null) return
        if (stopReason == null) stopReason = reason
        transcriber.requestAbort()
        job?.cancel()
    }

    /** Android 15+: the system's 6-hour limit for this service type was reached. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        RunLog.job("service", "System timeout for foreground service type $fgsType")
        requestStop(EndReason.TIME_LIMIT)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    // ---- jobs ----

    private fun runDownload(model: ModelType) {
        if (ModelManager.isDownloaded(this, model)) {
            RunLog.job("model", "Model ${model.id} already present")
            TranscriptionState.set(TState.Info(UiText(R.string.st_model_present, model.id)))
            return
        }
        ensureModel(model)
        TranscriptionState.set(TState.Info(UiText(R.string.st_model_downloaded, model.id)))
    }

    private fun ensureModel(model: ModelType) {
        if (ModelManager.isDownloaded(this, model)) return
        eta.reset(SystemClock.elapsedRealtime())
        val msg = UiText(R.string.st_model_downloading, model.id)
        ModelManager.download(this, model,
            onProgress = { pct -> publish(msg, pct) },
            isCancelled = { stopReason != null }
        )
    }

    private fun runTranscribe(intent: Intent, model: ModelType) {
        val uri = Uri.parse(intent.getStringExtra(EX_URI) ?: throw UserException(UiText(R.string.toast_pick_first)))
        val lang = SpeechLanguage.fromCode(intent.getStringExtra(EX_LANG))
        withTs = intent.getBooleanExtra(EX_TS, false)
        withSpk = intent.getBooleanExtra(EX_SPK, false)
        sourceName = intent.getStringExtra(EX_NAME) ?: ""
        RunLog.job("input", "File '$sourceName', ${querySize(uri)}, language=${lang.code}, timestamps=$withTs, speakers=$withSpk")
        ResultStore.clear(this)

        // 1) model
        ensureModel(model)
        checkStop()

        // 2) load model into memory
        publish(UiText(R.string.st_model_loading), -1)
        val t0 = SystemClock.elapsedRealtime()
        if (!transcriber.isLoaded && !transcriber.loadModel(ModelManager.modelFile(this, model))) {
            throw UserException(UiText(R.string.err_model_load))
        }
        RunLog.job("whisper", "Model ${model.id} loaded in ${SystemClock.elapsedRealtime() - t0} ms; " +
                "threads=${Transcriber.suggestedThreads()}; ${Transcriber.systemInfo()}")
        checkStop()

        // 3) decode and transcribe in 10-minute blocks
        val totalMs = AudioDecoder.durationMs(this, uri)
        RunLog.job("input", "Duration ${if (totalMs > 0) TimeFmt.duration(totalMs) else "unknown"}")
        val chunkSamples = CHUNK_SECONDS * AudioDecoder.TARGET_RATE
        eta.reset(SystemClock.elapsedRealtime())
        publish(UiText(R.string.st_transcribing), if (totalMs > 0) 0 else -1)

        AudioDecoder.decodeChunked(this, uri, chunkSamples, isCancelled = { stopReason != null }) { audio, startMs ->
            checkStop()
            val chunkLenMs = audio.size * 1000L / AudioDecoder.TARGET_RATE
            val c0 = SystemClock.elapsedRealtime()
            RunLog.job("chunk", "Block at ${TimeFmt.duration(startMs)}, length ${chunkLenMs / 1000} s")
            val minute = (startMs / 60000).toInt()
            val r = transcriber.transcribe(audio, lang.code, lang.prompt) { chunkPct ->
                if (totalMs > 0) {
                    val overall = ((startMs + chunkPct / 100.0 * chunkLenMs) / totalMs * 100).toInt().coerceIn(0, 99)
                    publish(UiText(R.string.st_transcribing), overall)
                } else {
                    publish(UiText(R.string.st_transcribing_minute, minute), -1)
                }
            }
            for (s in r.segments) segments.add(Segment(s.text, s.t0Ms + startMs, s.t1Ms + startMs))
            val took = SystemClock.elapsedRealtime() - c0
            RunLog.job("chunk", "rc=${r.returnCode}, segments=${r.segments.size}, language=${r.detectedLanguage}, " +
                    "took ${took / 1000} s (x${String.format(java.util.Locale.ROOT, "%.2f", took.toDouble() / maxOf(1L, chunkLenMs))} real time)" +
                    if (r.aborted) ", aborted" else "")
            if (r.returnCode != 0 && !r.aborted) RunLog.jobError("chunk", "whisper_full returned ${r.returnCode}")
            checkStop()
        }

        if (segments.isEmpty()) {
            RunLog.job("result", "No segments")
            TranscriptionState.set(TState.Error(UiText(R.string.err_no_speech)))
            return
        }
        finishWithResult(EndReason.COMPLETE)
    }

    private fun checkStop() {
        if (stopReason != null) throw InterruptedException("stopped")
    }

    private fun finishStopped() {
        val reason = stopReason ?: EndReason.CANCELLED
        RunLog.job("service", "Stopped: $reason, ${segments.size} segments so far")
        if (isTranscribeJob && segments.isNotEmpty()) {
            finishWithResult(reason)
        } else {
            val msg = if (reason == EndReason.TIME_LIMIT) R.string.st_time_limit_empty else R.string.st_cancelled
            TranscriptionState.set(TState.Stopped(UiText(msg)))
        }
    }

    private fun finishWithResult(reason: EndReason) {
        val labels = listOf(getString(R.string.speaker_label, "A"), getString(R.string.speaker_label, "B"))
        val text = Exporter.buildText(segments, withTs, withSpk, labels)
        try {
            ResultStore.save(this, text, sourceName, segments.size, reason)
        } catch (e: Exception) {
            RunLog.jobError("result", "Could not store result", e)
        }
        val duration = SystemClock.elapsedRealtime() - startedAt
        RunLog.job("result", "${segments.size} segments, ${text.length} characters, reason $reason, total ${TimeFmt.duration(duration)}")
        TranscriptionState.set(TState.Done(text, segments.size, reason, duration))
    }

    private fun querySize(uri: Uri): String = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) "${c.getLong(0) / 1024} KB" else "size unknown"
        } ?: "size unknown"
    } catch (e: Exception) { "size unknown (${e.javaClass.simpleName})" }

    // ---- progress ----

    /** Updates UI state and (throttled) the notification. */
    private fun publish(message: UiText, pct: Int) {
        val now = SystemClock.elapsedRealtime()
        if (message.res != lastMessage.res) eta.reset(now)
        val expectedEnd = if (pct in 0..100) eta.update(pct, now) else -1L
        TranscriptionState.set(TState.Running(pct, message, startedAt, expectedEnd))
        val changed = message.res != lastMessage.res || pct != lastNotifyPct
        lastMessage = message
        if (changed && (now - lastNotifyAt >= 1000 || lastNotifyPct == Int.MIN_VALUE)) {
            lastNotifyAt = now
            lastNotifyPct = pct
            val nm = getSystemService(NotificationManager::class.java)
            try { nm?.notify(NOTIF_ID, buildNotification(message, pct, expectedEnd)) } catch (_: Exception) {}
            if (pct >= 0 && pct % 10 == 0) RunLog.job("progress", "$pct %")
        }
    }

    // ---- notification / foreground ----

    private fun startAsForeground(n: Notification, transcribe: Boolean) {
        val type = when {
            Build.VERSION.SDK_INT >= 35 && transcribe -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun openAppIntent(): PendingIntent {
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildNotification(message: UiText, pct: Int, expectedEnd: Long): Notification {
        val cancelIntent = Intent(this, TranscriptionService::class.java).apply { action = ACTION_CANCEL }
        val cancelPi = PendingIntent.getService(this, 1, cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val remaining = if (expectedEnd > 0) TimeFmt.duration(expectedEnd - SystemClock.elapsedRealtime())
                        else getString(R.string.remaining_unknown)
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(message.resolve(this))
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(startedWall)
            .setUsesChronometer(true)
            .setContentIntent(openAppIntent())
            .addAction(R.drawable.ic_stat_mic, getString(R.string.btn_cancel), cancelPi)
        if (pct in 0..100) {
            b.setProgress(100, pct, false)
            b.setContentText(getString(R.string.notif_progress, pct, remaining))
        } else {
            b.setProgress(0, 0, true)
        }
        return b.build()
    }

    /** A dismissible note when a transcription ended (useful when the app is in the background). */
    private fun postFinalNotification() {
        if (!isTranscribeJob) return
        val text = when (val s = TranscriptionState.state.value) {
            is TState.Done -> when (s.reason) {
                EndReason.COMPLETE -> getString(R.string.notif_done, s.segmentCount)
                EndReason.CANCELLED -> getString(R.string.st_cancelled_partial, s.segmentCount)
                EndReason.TIME_LIMIT -> getString(R.string.st_time_limit, s.segmentCount)
            }
            is TState.Error -> s.message.resolve(this)
            else -> return
        }
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        try { getSystemService(NotificationManager::class.java)?.notify(DONE_NOTIF_ID, n) } catch (_: Exception) {}
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
                .apply { description = getString(R.string.notif_channel_desc) }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Transcriber:work")
        }
        try { wakeLock?.acquire(MAX_RUN_MS) } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
    }

    override fun onDestroy() {
        requestStop(EndReason.CANCELLED)
        super.onDestroy()
        scope.cancel()
    }
}
