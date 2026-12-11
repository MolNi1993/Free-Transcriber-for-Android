package app.transcriber

import java.io.File

data class Segment(val text: String, val t0Ms: Long, val t1Ms: Long)

/** Result of one [Transcriber.transcribe] call. */
class ChunkResult(val segments: List<Segment>, val returnCode: Int, val aborted: Boolean, val detectedLanguage: String)

/**
 * High-level wrapper around the native whisper library.
 * Not thread-safe: run one transcription at a time.
 */
class Transcriber {
    private var ctx: Long = 0L
    @Volatile private var abortRequested = false

    val isLoaded: Boolean get() = ctx != 0L

    fun loadModel(modelFile: File): Boolean {
        release()
        ctx = WhisperLib.initContext(modelFile.absolutePath)
        return ctx != 0L
    }

    /** May be called from any thread. Native work stops within about one decoder step. */
    fun requestAbort() {
        abortRequested = true
        try { WhisperLib.setAbort(true) } catch (_: Throwable) {}
    }

    /**
     * @param lang whisper language code or "auto"
     * @param prompt optional initial prompt
     * Segments produced before an abort are returned as well.
     */
    fun transcribe(
        audio: FloatArray,
        lang: String,
        prompt: String?,
        onProgress: ((Int) -> Unit)? = null
    ): ChunkResult {
        if (ctx == 0L) return ChunkResult(emptyList(), -10, false, "")
        WhisperLib.setAbort(abortRequested)
        val bridge = if (onProgress != null) ProgressBridge(onProgress) else null
        val rc = WhisperLib.fullTranscribe(ctx, suggestedThreads(), lang, prompt, false, audio, bridge)
        val aborted = abortRequested
        if (rc != 0 && !aborted) return ChunkResult(emptyList(), rc, false, "")
        val n = WhisperLib.getSegmentCount(ctx)
        val out = ArrayList<Segment>(n)
        for (i in 0 until n) {
            val t = WhisperLib.getSegmentText(ctx, i).trim()
            out.add(Segment(t, WhisperLib.getSegmentT0(ctx, i), WhisperLib.getSegmentT1(ctx, i)))
        }
        val detected = try { WhisperLib.getDetectedLanguage(ctx) } catch (_: Throwable) { "" }
        return ChunkResult(out, rc, aborted, detected)
    }

    fun release() {
        if (ctx != 0L) {
            WhisperLib.freeContext(ctx)
            ctx = 0L
        }
        abortRequested = false
        try { WhisperLib.setAbort(false) } catch (_: Throwable) {}
    }

    companion object {
        fun suggestedThreads(): Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        fun systemInfo(): String = try { WhisperLib.getSystemInfo().trim() } catch (t: Throwable) { "n/a" }
    }
}
