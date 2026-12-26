package com.artisha.vpn.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SnowfallSeasonTest {
    private val zone = TimeZone.getTimeZone("Europe/Moscow")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun snowIsActiveInDecemberAndUntilJanuary20() {
        assertTrue(SnowfallSeason.isActive(at(2026, Calendar.DECEMBER, 22, 12), zone))
        assertTrue(SnowfallSeason.isActive(at(2027, Calendar.JANUARY, 1, 0), zone))
        assertTrue(SnowfallSeason.isActive(at(2027, Calendar.JANUARY, 19, 23, 59), zone))
        assertFalse(SnowfallSeason.isActive(at(2026, Calendar.NOVEMBER, 30, 23, 59), zone))
    }

    @Test
    fun snowSwitchesOffOnJanuary20WithoutUpdate() {
        assertFalse(SnowfallSeason.isActive(at(2027, Calendar.JANUARY, 20, 0, 0), zone))
        assertFalse(SnowfallSeason.isActive(at(2027, Calendar.JANUARY, 21, 12), zone))
        assertFalse(SnowfallSeason.isActive(at(2027, Calendar.FEBRUARY, 1), zone))
    }

    @Test
    fun nextChangePointsToThe20JanuaryOr1DecemberBoundary() {
        assertEquals(at(2027, Calendar.JANUARY, 20), SnowfallSeason.nextChangeMillis(at(2026, Calendar.DECEMBER, 22), zone))
        assertEquals(at(2027, Calendar.JANUARY, 20), SnowfallSeason.nextChangeMillis(at(2027, Calendar.JANUARY, 19, 23, 59), zone))
        assertEquals(at(2027, Calendar.DECEMBER, 1), SnowfallSeason.nextChangeMillis(at(2027, Calendar.JANUARY, 20), zone))
        assertEquals(at(2028, Calendar.JANUARY, 20), SnowfallSeason.nextChangeMillis(at(2027, Calendar.DECEMBER, 1), zone))
    }
}
