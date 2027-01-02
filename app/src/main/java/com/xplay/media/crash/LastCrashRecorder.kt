package com.xplay.media.crash

import android.content.Context
import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight uncaught-exception recorder persisting the most recent crash stack trace
 * synchronously into SharedPreferences so it can be inspected via "Copy Debug Log".
 */
object LastCrashRecorder {
    private const val TAG = "XPlayCrash"
    private const val PREFS_NAME = "xplay_last_crash"
    private const val KEY_TRACE = "last_crash_trace"
    private const val MAX_CHARS = 2400

    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = "[$ts] thread=${thread.name} ${sw.toString().take(MAX_CHARS)}"
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_TRACE, trace)
                    .commit()
                Log.e(TAG, "Recorded fatal crash: ${throwable::class.java.simpleName}: ${throwable.message}")
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String {
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TRACE, null)
                ?.takeIf { it.isNotBlank() }
                ?: "none"
        }.getOrDefault("unavailable")
    }
}
