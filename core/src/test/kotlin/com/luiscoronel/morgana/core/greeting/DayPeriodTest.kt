package com.luiscoronel.morgana.core.greeting

import org.junit.Assert.assertEquals
import org.junit.Test

class DayPeriodTest {
    @Test
    fun `de 5 a 12 es buen dia`() {
        assertEquals(DayPeriod.MORNING, DayPeriod.forHour(5))
        assertEquals(DayPeriod.MORNING, DayPeriod.forHour(12))
    }

    @Test
    fun `de 13 a 19 es buenas tardes`() {
        assertEquals(DayPeriod.AFTERNOON, DayPeriod.forHour(13))
        assertEquals(DayPeriod.AFTERNOON, DayPeriod.forHour(19))
    }

    @Test
    fun `de 20 a 4 es buenas noches`() {
        assertEquals(DayPeriod.NIGHT, DayPeriod.forHour(20))
        assertEquals(DayPeriod.NIGHT, DayPeriod.forHour(23))
        assertEquals(DayPeriod.NIGHT, DayPeriod.forHour(0))
        assertEquals(DayPeriod.NIGHT, DayPeriod.forHour(4))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `una hora negativa falla`() {
        DayPeriod.forHour(-1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `la hora 24 falla`() {
        DayPeriod.forHour(24)
    }
}
