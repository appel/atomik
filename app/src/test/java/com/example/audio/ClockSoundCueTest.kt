package com.example.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockSoundCueTest {

    @Test
    fun soundCueForSecond_mapsEverySecondInMinuteAccurately() {
        assertEquals(ClockSoundCue.MINUTE_MARK, soundCueForSecond(0))
        assertEquals(ClockSoundCue.FIVE_SECONDS_LEFT, soundCueForSecond(55))

        for (sec in 1..59) {
            val expected = when {
                sec == 55 -> ClockSoundCue.FIVE_SECONDS_LEFT
                sec % 5 == 0 -> ClockSoundCue.TOCK
                else -> ClockSoundCue.TICK
            }
            assertEquals("Mismatch at second $sec", expected, soundCueForSecond(sec))
        }
    }
}
