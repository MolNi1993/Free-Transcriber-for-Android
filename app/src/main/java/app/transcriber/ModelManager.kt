package app.transcriber

import android.content.Context
import androidx.annotation.StringRes
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class ModelType(
    val id: String,
    val fileName: String,
    val url: String,
    val approxMb: Int,
    @StringRes val label: Int
) {
    TINY("tiny", "ggml-tiny.bin",
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin",
        75, R.string.model_tiny),
    BASE("base", "ggml-base.bin",
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin",
        142, R.string.model_base),
    SMALL("small", "ggml-small.bin",
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin",
        466, R.string.model_small);

    companion object {
        val DEFAULT = BASE
        fun fromId(id: String?): ModelType = values().firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Error with a message for the user (shown in the UI language). */
class UserException(val text: UiText, cause: Throwable? = null) : Exception(text.res.toString(), cause)

object ModelManager {

    fun modelsDir(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }

    fun modelFile(context: Context, type: ModelType): File = File(modelsDir(context), type.fileName)

    fun isDownloaded(context: Context, type: ModelType): Boolean {
        val f = modelFile(context, type)
        // require at least ~60 % of the expected size to guard against partial files
        return f.exists() && f.length() > type.approxMb * 1024L * 1024L * 6 / 10
    }

    /**
     * Downloads the model. Calls [onProgress] with 0..100 (or -1 if the size is unknown).
     * Throws [InterruptedException] when [isCancelled] becomes true.
     */
    fun download(
        context: Context,
        type: ModelType,
        onProgress: (Int) -> Unit,
        isCancelled: () -> Boolean
    ): File {
        val target = modelFile(context, type)
        val tmp = File(target.absolutePath + ".part")
        if (tmp.exists()) tmp.delete()

        RunLog.job("model", "Download ${type.id} from ${type.url}")
        val conn = URL(type.url).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 30_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("User-Agent", "Transcriber/${BuildConfig.VERSION_NAME}")
            try {
                conn.connect()
            } catch (e: Exception) {
                throw UserException(UiText(R.string.err_download, e.javaClass.simpleName + ": " + (e.message ?: "")), e)
            }
            val code = conn.responseCode
            if (code / 100 != 2) throw UserException(UiText(R.string.err_download_http, code))

            val total = conn.contentLengthLong
            RunLog.job("model", "HTTP $code, size ${if (total > 0) "${total / (1024 * 1024)} MB" else "unknown"}")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(1 shl 16)
                    var readTotal = 0L
                    var lastPct = -2
                    while (true) {
                        if (isCancelled()) {
                            tmp.delete()
                            throw InterruptedException("cancelled")
                        }
                        val r = input.read(buf)
                        if (r < 0) break
                        output.write(buf, 0, r)
                        readTotal += r
                        val pct = if (total > 0) (readTotal * 100 / total).toInt() else -1
                        if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                    }
                    if (total > 0 && readTotal < total) {
                        tmp.delete()
                        throw UserException(UiText(R.string.err_download, "incomplete ($readTotal / $total bytes)"))
                    }
                }
            }
        } catch (e: UserException) {
            tmp.delete(); throw e
        } catch (e: InterruptedException) {
            tmp.delete(); throw e
        } catch (e: Exception) {
            tmp.delete()
            throw UserException(UiText(R.string.err_download, e.javaClass.simpleName + ": " + (e.message ?: "")), e)
        } finally {
            conn.disconnect()
        }

        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        RunLog.job("model", "Saved ${target.name} (${target.length() / (1024 * 1024)} MB)")
        return target
    }
}
