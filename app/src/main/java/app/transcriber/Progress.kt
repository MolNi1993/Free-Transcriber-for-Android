package app.transcriber

import java.util.Locale

object TimeFmt {
    /** "H:MM:SS", always with Latin digits. */
    fun duration(ms: Long): String {
        val s = maxOf(0L, ms / 1000)
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }
}

/**
 * Estimates when a phase will end from its progress in percent. The expected end time is
 * smoothed so the displayed remaining time does not jump with every update.
 * All times use the same monotonic clock (elapsedRealtime in the app).
 */
class EtaEstimator {
    private var phaseStart = 0L
    private var smoothedEnd = -1.0

    fun reset(now: Long) {
        phaseStart = now
        smoothedEnd = -1.0
    }

    /** @return expected end time, or -1 while no sensible estimate is possible */
    fun update(percent: Int, now: Long): Long {
        if (percent >= 100) return now
        val elapsed = now - phaseStart
        if (percent < 1 || elapsed < MIN_ELAPSED_MS) return -1
        val rawEnd = now + elapsed.toDouble() * (100 - percent) / percent
        smoothedEnd = if (smoothedEnd < 0) rawEnd else smoothedEnd * 0.7 + rawEnd * 0.3
        return maxOf(smoothedEnd, now.toDouble()).toLong()
    }

    companion object {
        const val MIN_ELAPSED_MS = 3_000L
    }
}
