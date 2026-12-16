package com.luiscoronel.morgana.core.logging

/** Logs desde `:core`, sin depender de Android: la app lo implementa con `android.util.Log`. */
interface Logger {
    fun info(message: String)

    fun warn(
        message: String,
        error: Throwable? = null,
    )
}
