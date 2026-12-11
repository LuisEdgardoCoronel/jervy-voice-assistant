package com.luiscoronel.morgana.core.greeting

/** Franja del día para el saludo al activar (R1). */
enum class DayPeriod {
    /** "Buen día": de 5 a 12:59. */
    MORNING,

    /** "Buenas tardes": de 13 a 19:59. */
    AFTERNOON,

    /** "Buenas noches": de 20 a 4:59. */
    NIGHT,
    ;

    companion object {
        /** Franja de [hour] (0 a 23). Falla con [IllegalArgumentException] fuera de ese rango. */
        fun forHour(hour: Int): DayPeriod {
            require(hour in 0..23) { "Hora fuera de rango: $hour" }
            return when (hour) {
                in 5..12 -> MORNING
                in 13..19 -> AFTERNOON
                else -> NIGHT
            }
        }
    }
}
