package com.ymagenuz.snipdotranslate.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunningLineTest {
    @Test
    fun runsFromOneEndToTheOtherAndBack() {
        assertEquals(0f, sweepPlace(0), 1e-6f)
        assertEquals(0.5f, sweepPlace(SWEEP_MS / 2L), 1e-6f)
        assertEquals(1f, sweepPlace(SWEEP_MS.toLong()), 1e-6f)
        assertEquals(0f, sweepPlace(SWEEP_MS * 2L), 1e-6f)
        // Still exact after an hour of sweeping.
        assertEquals(0f, sweepPlace(SWEEP_MS * 2_000L), 1e-6f)
    }

    @Test
    fun slowsIntoEachEndAndStaysWithinTheWidth() {
        val step = SWEEP_MS / 18L
        assertTrue(sweepPlace(step) - sweepPlace(0) < sweepPlace(SWEEP_MS / 2L + step) - sweepPlace(SWEEP_MS / 2L))
        for (ms in 0L..SWEEP_MS * 4L step 37) assertTrue(sweepPlace(ms) in 0f..1f)
    }
}
