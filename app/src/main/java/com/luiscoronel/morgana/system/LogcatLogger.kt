package com.luiscoronel.morgana.system

import android.util.Log
import com.luiscoronel.morgana.core.logging.Logger

/** [Logger] de `:core` sobre logcat, con el tag de siempre. Info y no Debug: el Motorola oculta Debug. */
object LogcatLogger : Logger {
    private const val TAG = "Morgana"

    override fun info(message: String) {
        Log.i(TAG, message)
    }

    override fun warn(
        message: String,
        error: Throwable?,
    ) {
        Log.w(TAG, message, error)
    }
}
