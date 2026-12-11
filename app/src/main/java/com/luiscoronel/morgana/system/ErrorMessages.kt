package com.luiscoronel.morgana.system

import androidx.annotation.StringRes
import com.luiscoronel.morgana.R
import com.luiscoronel.morgana.audio.MicrophoneUnavailableException
import com.luiscoronel.morgana.audio.ModelUnavailableException
import com.luiscoronel.morgana.audio.SpeakerUnavailableException

/** Texto para el usuario de un error fatal: lo usan la notificación de error y la pantalla. */
@StringRes
fun errorMessageFor(error: Throwable): Int =
    when (error) {
        is MicrophoneUnavailableException -> R.string.error_microphone
        is SpeakerUnavailableException -> R.string.error_speaker
        is ModelUnavailableException -> R.string.error_model
        else -> R.string.error_generic
    }
