package com.strengthjournal.app.util

import android.util.Log
import com.strengthjournal.app.BuildConfig

/**
 * Debug-only logging wrapper so release builds never emit endpoint URLs,
 * activity IDs, or server response previews to Logcat.
 */
object AppLog {
    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(tag, message)
        }
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            if (throwable != null) {
                Log.w(tag, message, throwable)
            } else {
                Log.w(tag, message)
            }
        }
    }
}
