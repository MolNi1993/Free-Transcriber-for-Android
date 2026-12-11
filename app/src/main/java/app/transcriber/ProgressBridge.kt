package app.transcriber

import androidx.annotation.Keep

/** Called from native code (whisper progress callback) with a value 0..100. */
@Keep
class ProgressBridge(private val cb: (Int) -> Unit) {
    @Keep
    fun onProgress(percent: Int) {
        cb(percent)
    }
}
