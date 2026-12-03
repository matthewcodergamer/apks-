package com.matthewcodergamer.footagebench

import android.app.Application
import android.content.Context
import java.io.File

/**
 * Writes a small crash report before the system closes the app, so a future
 * session can see what failed instead of guessing. Recovery is handled by the
 * normal error paths; this is only the last line of defence.
 */
class FootageBenchApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                File(filesDir, CRASH_FILE).writeText(
                    buildString {
                        appendLine("Footage Bench crash")
                        appendLine(Util.isoNow())
                        appendLine("Thread: ${thread.name}")
                        appendLine(throwable.stackTraceToString())
                    },
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val CRASH_FILE = "last-crash.txt"

        fun lastCrash(context: Context): String? =
            File(context.filesDir, CRASH_FILE)
                .takeIf { it.isFile && it.length() > 0L }
                ?.readText()
                ?.take(20_000)

        fun clearCrash(context: Context) {
            File(context.filesDir, CRASH_FILE).delete()
        }
    }
}
