package com.luiscoronel.morgana.system

import android.content.Context
import com.luiscoronel.morgana.R
import com.luiscoronel.morgana.core.assistant.CommandHandler
import com.luiscoronel.morgana.core.assistant.Outcome

/** Temporal (2.1–2.2c), hasta el parser y las acciones del 2.4: repite lo que entendió. */
class EchoCommandHandler(
    private val context: Context,
) : CommandHandler {
    override suspend fun handle(text: String): Outcome = Outcome.Understood(context.getString(R.string.tts_heard, text))
}
