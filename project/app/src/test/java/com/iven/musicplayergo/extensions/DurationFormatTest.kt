package com.iven.musicplayergo.extensions

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class DurationFormatTest {
    private fun millis(hours: Long = 0, minutes: Long = 0, seconds: Long = 0) =
        TimeUnit.HOURS.toMillis(hours) + TimeUnit.MINUTES.toMillis(minutes) + TimeUnit.SECONDS.toMillis(seconds)

    @Test
    fun albumTotalsReadAsMinutesAndSeconds() {
        assertEquals("7m 00s", millis(minutes = 7).toFormattedDuration(isAlbum = true, isSeekBar = false))
        assertEquals("0m 05s", millis(seconds = 5).toFormattedDuration(isAlbum = true, isSeekBar = false))
        assertEquals("59m 59s", millis(minutes = 59, seconds = 59).toFormattedDuration(isAlbum = true, isSeekBar = false))
    }

    @Test
    fun albumTotalsOfAnHourOrMoreReadAsHoursAndMinutes() {
        assertEquals("1h 00m", millis(hours = 1).toFormattedDuration(isAlbum = true, isSeekBar = false))
        assertEquals("1h 05m", millis(hours = 1, minutes = 5, seconds = 40).toFormattedDuration(isAlbum = true, isSeekBar = false))
        assertEquals("12h 30m", millis(hours = 12, minutes = 30).toFormattedDuration(isAlbum = true, isSeekBar = false))
    }

    @Test
    fun songRowsOfAnHourOrMoreReadAsHoursAndMinutes() {
        assertEquals("1h 05m", millis(hours = 1, minutes = 5, seconds = 9).toFormattedDuration(isAlbum = false, isSeekBar = false))
    }

    @Test
    fun shorterSongsAndTheSeekBarKeepTheirClockFormat() {
        assertEquals("01:35", millis(minutes = 1, seconds = 35).toFormattedDuration(isAlbum = false, isSeekBar = false))
        assertEquals("00:00", 0L.toFormattedDuration(isAlbum = false, isSeekBar = true))
        assertEquals("01:05:09", millis(hours = 1, minutes = 5, seconds = 9).toFormattedDuration(isAlbum = false, isSeekBar = true))
    }
}
