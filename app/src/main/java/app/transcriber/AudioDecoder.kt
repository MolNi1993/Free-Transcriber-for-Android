package app.transcriber

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Streaming decoder: reads an audio file (mp3, aac/m4a, wav, ogg, ...), downmixes to mono,
 * resamples to 16 kHz on the fly and hands the caller fixed-size chunks of Float PCM
 * (range [-1, 1]) WITHOUT ever holding the whole file in memory.
 *
 * Peak memory is therefore bounded to roughly one chunk, regardless of file length.
 */
object AudioDecoder {

    const val TARGET_RATE = 16000

    /** Total duration in milliseconds, or -1 if unknown. */
    fun durationMs(context: Context, uri: Uri): Long {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(context, uri, null)
            var dur = -1L
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && f.containsKey(MediaFormat.KEY_DURATION)) {
                    dur = f.getLong(MediaFormat.KEY_DURATION) / 1000
                    break
                }
            }
            dur
        } catch (_: Exception) { -1L } finally { ex.release() }
    }

    /**
     * Decode the whole file, delivering it in chunks of [chunkSamples] mono 16 kHz samples.
     * The last chunk may be shorter. [onChunk] receives the audio buffer and the chunk's
     * start time in milliseconds; it is called synchronously, so the buffer may be reused
     * afterwards. [isCancelled] is polled to allow aborting.
     */
    fun decodeChunked(
        context: Context,
        uri: Uri,
        chunkSamples: Int,
        isCancelled: () -> Boolean,
        onChunk: (audio: FloatArray, startMs: Long) -> Unit
    ) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
        } catch (e: Exception) {
            throw UserException(UiText(R.string.err_open_file, e.message ?: e.javaClass.simpleName), e)
        }

        var trackIndex = -1
        var inputFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) { trackIndex = i; inputFormat = fmt; break }
        }
        if (trackIndex < 0 || inputFormat == null) {
            extractor.release()
            throw UserException(UiText(R.string.err_no_audio_track))
        }
        extractor.selectTrack(trackIndex)
        val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!

        var srcRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE))
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else TARGET_RATE
        var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

        RunLog.job("decode", "Track $trackIndex: $mime, ${srcRate} Hz, $channels ch")
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(inputFormat, null, null, 0)
        codec.start()
        RunLog.job("decode", "Decoder: ${codec.name}")

        // --- chunk + streaming-resampler state ---
        val chunk = FloatArray(chunkSamples)
        var ci = 0
        var chunkStartSample = 0L
        var step = 0.0
        var nextOutPos = 0.0
        var k = -1L
        var prev = 0f
        var cur = 0f
        var resamplerReady = false
        var producedAny = false

        fun emitOut(v: Float) {
            chunk[ci++] = v
            if (ci == chunkSamples) {
                onChunk(chunk, chunkStartSample * 1000L / TARGET_RATE)
                chunkStartSample += chunkSamples
                ci = 0
            }
        }

        fun pushSample(s: Float) {
            producedAny = true
            k++
            if (k == 0L) {
                cur = s
                while (nextOutPos <= 0.0) { emitOut(s); nextOutPos += step }
                prev = s
                return
            }
            prev = cur
            cur = s
            val kd = k.toDouble()
            while (nextOutPos <= kd) {
                val frac = (nextOutPos - (k - 1)).toFloat()
                emitOut(prev + (cur - prev) * frac)
                nextOutPos += step
            }
        }

        val bufferInfo = MediaCodec.BufferInfo()
        var sawInputEos = false
        var sawOutputEos = false

        try {
            while (!sawOutputEos) {
                if (isCancelled()) throw InterruptedException("cancelled")

                if (!sawInputEos) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex >= 0 -> {
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0)
                            sawOutputEos = true
                        if (bufferInfo.size > 0) {
                            if (!resamplerReady) {
                                step = srcRate.toDouble() / TARGET_RATE
                                resamplerReady = true
                            }
                            val outBuf = codec.getOutputBuffer(outIndex)!!
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            feedMono(outBuf, pcmEncoding, channels) { pushSample(it) }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                            srcRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                            channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (of.containsKey(MediaFormat.KEY_PCM_ENCODING))
                            pcmEncoding = of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    else -> { /* -1: no output yet */ }
                }
            }

            // flush resampler tail
            if (resamplerReady && k >= 0) {
                while (nextOutPos <= k.toDouble()) { emitOut(cur); nextOutPos += step }
            }
            // final partial chunk
            if (ci > 0) {
                onChunk(chunk.copyOf(ci), chunkStartSample * 1000L / TARGET_RATE)
            }
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            codec.release()
            extractor.release()
        }

        if (!producedAny) throw UserException(UiText(R.string.err_no_audio_data))
    }

    private inline fun feedMono(
        buf: ByteBuffer, encoding: Int, channels: Int, push: (Float) -> Unit
    ) {
        buf.order(ByteOrder.LITTLE_ENDIAN)
        val ch = if (channels <= 0) 1 else channels
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val fb = buf.asFloatBuffer()
                val n = fb.remaining()
                var i = 0
                while (i + ch <= n) {
                    var sum = 0f
                    for (c in 0 until ch) sum += fb.get(i + c)
                    push(sum / ch)
                    i += ch
                }
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                val n = buf.remaining()
                var i = 0
                while (i + ch <= n) {
                    var sum = 0f
                    for (c in 0 until ch) sum += ((buf.get(i + c).toInt() and 0xFF) - 128) / 128f
                    push(sum / ch)
                    i += ch
                }
            }
            else -> {
                val sb = buf.asShortBuffer()
                val n = sb.remaining()
                var i = 0
                while (i + ch <= n) {
                    var sum = 0f
                    for (c in 0 until ch) sum += sb.get(i + c) / 32768f
                    push(sum / ch)
                    i += ch
                }
            }
        }
    }
}
