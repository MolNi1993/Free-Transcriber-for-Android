package app.transcriber

import android.app.Application

class TranscriberApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RunLog.init(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                RunLog.e("crash", "Uncaught exception in thread '${thread.name}'", error)
                RunLog.flush()
            } catch (_: Throwable) {}
            previous?.uncaughtException(thread, error)
        }
    }
}
