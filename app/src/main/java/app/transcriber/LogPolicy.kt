package app.transcriber

/**
 * Rules for the debug log (pure logic, unit-tested):
 *  - always active during the first 24 hours after the first start,
 *  - afterwards for [minutes] after each app start (default 1, up to 99 999, or permanent),
 *  - plus a manual switch that keeps it on until switched off.
 */
object LogPolicy {
    const val INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
    const val DEFAULT_MINUTES = 1
    const val PERMANENT = -1
    const val MAX_MINUTES = 99_999
    /** Choices offered in the settings (besides "custom" and "permanent"). */
    val PRESETS = intArrayOf(1, 5, 15, 30, 60)

    enum class Reason { MANUAL, PERMANENT, INSTALL_WINDOW, START_WINDOW, NONE }

    fun reason(now: Long, firstStart: Long, processStart: Long, minutes: Int, manual: Boolean): Reason = when {
        manual -> Reason.MANUAL
        minutes == PERMANENT -> Reason.PERMANENT
        firstStart > 0 && now < firstStart + INSTALL_WINDOW_MS -> Reason.INSTALL_WINDOW
        now < processStart + normalize(minutes) * 60_000L -> Reason.START_WINDOW
        else -> Reason.NONE
    }

    fun isActive(now: Long, firstStart: Long, processStart: Long, minutes: Int, manual: Boolean): Boolean =
        reason(now, firstStart, processStart, minutes, manual) != Reason.NONE

    /** Remaining active time in ms for the time-based reasons, else -1. */
    fun remainingMs(now: Long, firstStart: Long, processStart: Long, minutes: Int, manual: Boolean): Long =
        when (reason(now, firstStart, processStart, minutes, manual)) {
            Reason.INSTALL_WINDOW -> maxOf(firstStart + INSTALL_WINDOW_MS - now,
                processStart + normalize(minutes) * 60_000L - now)
            Reason.START_WINDOW -> processStart + normalize(minutes) * 60_000L - now
            else -> -1
        }

    fun normalize(minutes: Int): Int =
        if (minutes == PERMANENT) PERMANENT else minutes.coerceIn(1, MAX_MINUTES)

    /** Parses user input for a custom period; null if invalid. */
    fun parseMinutes(text: String): Int? {
        val v = text.trim().toIntOrNull() ?: return null
        return if (v in 1..MAX_MINUTES) v else null
    }
}
