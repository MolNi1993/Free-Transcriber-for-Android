package app.transcriber

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A text resource plus arguments, resolved in the current UI language when shown. */
class UiText(@StringRes val res: Int, vararg val args: Any) {
    fun resolve(ctx: Context): String = if (args.isEmpty()) ctx.getString(res) else ctx.getString(res, *args)
}

enum class EndReason { COMPLETE, CANCELLED, TIME_LIMIT }

sealed class TState {
    object Idle : TState()

    /**
     * @param percent 0..100, or -1 for indeterminate
     * @param startedAt job start (elapsedRealtime)
     * @param expectedEnd expected end of the current phase (elapsedRealtime), -1 unknown
     */
    data class Running(
        val percent: Int,
        val message: UiText,
        val startedAt: Long,
        val expectedEnd: Long
    ) : TState()

    data class Done(
        val text: String,
        val segmentCount: Int,
        val reason: EndReason,
        val durationMs: Long
    ) : TState()

    /** Job ended without a result (cancelled, nothing transcribed yet). */
    data class Stopped(val message: UiText) : TState()
    /** Short information, e.g. after a model download. */
    data class Info(val message: UiText) : TState()
    data class Error(val message: UiText) : TState()
}

/** Process-wide handoff between the foreground service and the UI. */
object TranscriptionState {
    private val _state = MutableStateFlow<TState>(TState.Idle)
    val state: StateFlow<TState> = _state
    fun set(s: TState) { _state.value = s }
    val isRunning: Boolean get() = _state.value is TState.Running
}
