package app.transcriber

/** JNI bindings to the bundled whisper.cpp (see app/src/main/cpp/jni.c). */
class WhisperLib {
    companion object {
        init {
            System.loadLibrary("whisper_android")
        }

        external fun initContext(modelPath: String): Long
        external fun freeContext(contextPtr: Long)
        /** Stops a running [fullTranscribe] as soon as possible (thread-safe). */
        external fun setAbort(value: Boolean)
        external fun fullTranscribe(
            contextPtr: Long,
            numThreads: Int,
            lang: String,
            prompt: String?,
            translate: Boolean,
            audioData: FloatArray,
            progress: ProgressBridge?
        ): Int
        external fun getSegmentCount(contextPtr: Long): Int
        external fun getSegmentText(contextPtr: Long, index: Int): String
        external fun getSegmentT0(contextPtr: Long, index: Int): Long
        external fun getSegmentT1(contextPtr: Long, index: Int): Long
        external fun getDetectedLanguage(contextPtr: Long): String
        external fun getSystemInfo(): String
    }
}
