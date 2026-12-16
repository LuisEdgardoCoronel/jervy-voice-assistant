package com.luiscoronel.morgana.system

import android.content.Context
import com.luiscoronel.morgana.R
import com.luiscoronel.morgana.core.assistant.AssistantTexts
import com.luiscoronel.morgana.core.greeting.DayPeriod
import java.time.LocalTime

/** Textos del orquestador, desde `strings.xml`. El saludo depende de la hora (R1). */
class AndroidAssistantTexts(
    private val context: Context,
) : AssistantTexts {
    override fun greeting(): String =
        context.getString(
            when (DayPeriod.forHour(LocalTime.now().hour)) {
                DayPeriod.MORNING -> R.string.tts_greeting_morning
                DayPeriod.AFTERNOON -> R.string.tts_greeting_afternoon
                DayPeriod.NIGHT -> R.string.tts_greeting_night
            },
        )

    override fun askAgain(): String = context.getString(R.string.tts_ask_again)

    override fun gaveUp(): String = context.getString(R.string.tts_gave_up)

    override fun noConnection(): String = context.getString(R.string.tts_no_connection)
}
