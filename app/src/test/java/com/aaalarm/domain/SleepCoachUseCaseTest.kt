package com.aaalarm.domain

import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.SleepTrackingSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SleepCoachUseCaseTest {

    private lateinit var useCase: SleepCoachUseCase

    @Before
    fun setUp() {
        useCase = SleepCoachUseCase()
    }

    // --- 1. 90-Minute Cycle Ideal Bedtime Calculations ---

    @Test
    fun `ideal bedtime for 07_00 wake with 5 cycles and 15m latency is 23_15`() {
        val ideal = useCase.calculateIdealBedtimeMinutes(
            targetWakeMinutes = 7 * 60,
            cycles = 5,
            fallAsleepLatencyMinutes = 15,
        )
        assertEquals(23 * 60 + 15, ideal)
    }

    @Test
    fun `ideal bedtime wraps cleanly across midnight for 08_00 wake with 5 cycles`() {
        // 08:00 - 7h30m - 15m = 00:15
        val ideal = useCase.calculateIdealBedtimeMinutes(
            targetWakeMinutes = 8 * 60,
            cycles = 5,
            fallAsleepLatencyMinutes = 15,
        )
        assertEquals(15, ideal)
    }

    @Test
    fun `ideal bedtime supports 4 and 6 cycles accurately`() {
        // 07:00 - 6h00m (4 cycles) - 15m = 00:45
        assertEquals(45, useCase.calculateIdealBedtimeMinutes(7 * 60, cycles = 4, fallAsleepLatencyMinutes = 15))
        // 07:00 - 9h00m (6 cycles) - 15m = 21:45
        assertEquals(21 * 60 + 45, useCase.calculateIdealBedtimeMinutes(7 * 60, cycles = 6, fallAsleepLatencyMinutes = 15))
    }

    // --- 2. Midnight-Safe Averaging & Consistency Score (0..100) ---

    @Test
    fun `empty history yields zero consistency score and direct ideal bedtime`() {
        val result = useCase.evaluate(
            recentSessions = emptyList(),
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 30,
        )

        assertEquals(0, result.summary.consistencyScore)
        assertNull(result.summary.averageBedtimeMinutes)
        assertNull(result.summary.averageWakeMinutes)
        assertNull(result.summary.averageDurationMinutes)
        assertFalse(result.recommendation.isGradualShiftActive)
        assertEquals(23 * 60 + 15, result.recommendation.coachedBedtimeMinutes)
        assertEquals(22 * 60 + 30, result.recommendation.windDownNotificationMinutes)
    }

    @Test
    fun `midnight-crossing bedtimes 23_30 and 00_30 average to 00_00 instead of 12_00`() {
        val sessions = listOf(
            session("2026-12-08", bedtime = 23 * 60 + 30, wake = 7 * 60),
            session("2026-12-09", bedtime = 0 * 60 + 30, wake = 8 * 60),
        )

        val result = useCase.evaluate(
            recentSessions = sessions,
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 15,
        )

        assertEquals(0, result.summary.averageBedtimeMinutes)
        assertEquals(7 * 60 + 30, result.summary.averageWakeMinutes)
        assertEquals(450, result.summary.averageDurationMinutes)
    }

    @Test
    fun `perfectly consistent 7-day schedule scores 100 with zero deviation`() {
        val sessions = (1..7).map { day ->
            session("2026-12-0$day", bedtime = 23 * 60 + 15, wake = 7 * 60)
        }

        val result = useCase.evaluate(
            recentSessions = sessions,
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 15,
        )

        assertEquals(100, result.summary.consistencyScore)
        assertEquals(0, result.summary.deviationMinutes)
        assertEquals("Mükemmel Ritim", result.summary.consistencyStatus)
    }

    @Test
    fun `moderate variance yields balanced consistency score between 75 and 95`() {
        val sessions = listOf(
            session("2026-12-08", bedtime = 23 * 60 + 10, wake = 6 * 60 + 50),
            session("2026-12-09", bedtime = 23 * 60 + 30, wake = 7 * 60 + 5),
            session("2026-12-10", bedtime = 23 * 60 + 15, wake = 6 * 60 + 55),
            session("2026-12-11", bedtime = 23 * 60 + 40, wake = 7 * 60 + 15),
            session("2026-12-12", bedtime = 23 * 60 + 25, wake = 7 * 60 + 0),
        )

        val result = useCase.evaluate(
            recentSessions = sessions,
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 15,
        )

        assertTrue("Expected score in 75..95, got ${result.summary.consistencyScore}", result.summary.consistencyScore in 75..95)
        assertTrue(result.summary.deviationMinutes in 5..25)
    }

    @Test
    fun `highly erratic schedule clamps consistency score at 0 without going negative`() {
        val sessions = listOf(
            session("2026-12-08", bedtime = 21 * 60, wake = 5 * 60),
            session("2026-12-09", bedtime = 3 * 60, wake = 11 * 60),
            session("2026-12-10", bedtime = 21 * 60, wake = 5 * 60),
            session("2026-12-11", bedtime = 3 * 60, wake = 11 * 60),
        )

        val result = useCase.evaluate(
            recentSessions = sessions,
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 15,
        )

        assertEquals(0, result.summary.consistencyScore)
    }

    // --- 3. Gradual Bedtime Shift Boundary Conditions (>45 min rule) ---

    @Test
    fun `boundary exactly 45 min late does NOT trigger gradual shift`() {
        // Ideal = 23:15; avg bedtime = 00:00 (exact 45 min late)
        val sessions = listOf(
            session("2026-12-10", bedtime = 0 * 60, wake = 7 * 60),
            session("2026-12-11", bedtime = 0 * 60, wake = 7 * 60),
        )

        val result = useCase.evaluate(
            recentSessions = sessions,
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 15,
        )

        assertFalse(result.recommendation.isGradualShiftActive)
        assertEquals(23 * 60 + 15, result.recommendation.coachedBedtimeMinutes)
        assertEquals(0, result.recommendation.shiftStepMinutes)
    }

    @Test
    fun `boundary 46 min late triggers 15-minute gradual pull earlier`() {
        // Ideal = 23:15; avg bedtime = 00:01 (46 min late -> step 15 min -> coached 23:46)
        val sessions = listOf(
            session("2026-12-10", bedtime = 1, wake = 7 * 60),
            session("2026-12-11", bedtime = 1, wake = 7 * 60),
        )

        val result = useCase.evaluate(
            recentSessions = sessions,
            targetWakeMinutes = 7 * 60,
            targetBedtimeMinutes = 23 * 60 + 15,
            daysSinceShiftStart = 0,
        )

        assertTrue(result.recommendation.isGradualShiftActive)
        assertEquals(15, result.recommendation.shiftStepMinutes)
        assertEquals(46, result.recommendation.latenessFromIdealMinutes)
        assertEquals(23 * 60 + 46, result.recommendation.coachedBedtimeMinutes)
    }

    @Test
    fun `105 min late shifts 20 min earlier every 3 days and never overshoots ideal bedtime`() {
        // Ideal = 23:15; avg bedtime = 01:00 (105 min late -> 20 min per 3-day block)
        val sessions = listOf(
            session("2026-12-10", bedtime = 1 * 60, wake = 7 * 60 + 30),
            session("2026-12-11", bedtime = 1 * 60, wake = 7 * 60 + 30),
        )

        // Block 1 (day 0): 01:00 - 20m = 00:40
        val day0 = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15, daysSinceShiftStart = 0)
        assertTrue(day0.recommendation.isGradualShiftActive)
        assertEquals(20, day0.recommendation.shiftStepMinutes)
        assertEquals(0 * 60 + 40, day0.recommendation.coachedBedtimeMinutes)

        // Block 2 (day 3): 01:00 - 40m = 00:20
        val day3 = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15, daysSinceShiftStart = 3)
        assertEquals(0 * 60 + 20, day3.recommendation.coachedBedtimeMinutes)

        // Block 3 (day 6): 01:00 - 60m = 00:00
        val day6 = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15, daysSinceShiftStart = 6)
        assertEquals(0, day6.recommendation.coachedBedtimeMinutes)

        // Block 7 (day 21): capped cleanly at ideal 23:15 (no overshoot!)
        val day21 = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15, daysSinceShiftStart = 21)
        assertFalse(day21.recommendation.isGradualShiftActive)
        assertEquals(23 * 60 + 15, day21.recommendation.coachedBedtimeMinutes)
    }

    @Test
    fun `very late schedule over 120 min uses 30-minute gradual step`() {
        // Ideal = 23:15; avg bedtime = 01:45 (150 min late -> 30 min step -> 01:15)
        val sessions = listOf(
            session("2026-12-10", bedtime = 1 * 60 + 45, wake = 8 * 60),
            session("2026-12-11", bedtime = 1 * 60 + 45, wake = 8 * 60),
        )

        val result = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15, daysSinceShiftStart = 0)
        assertTrue(result.recommendation.isGradualShiftActive)
        assertEquals(30, result.recommendation.shiftStepMinutes)
        assertEquals(1 * 60 + 15, result.recommendation.coachedBedtimeMinutes)
    }

    @Test
    fun `sleeping earlier than ideal does not trigger gradual shift`() {
        // Ideal = 23:15; avg bedtime = 22:15 (60 min early)
        val sessions = listOf(
            session("2026-12-10", bedtime = 22 * 60 + 15, wake = 6 * 60 + 30),
            session("2026-12-11", bedtime = 22 * 60 + 15, wake = 6 * 60 + 30),
        )

        val result = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15)
        assertFalse(result.recommendation.isGradualShiftActive)
        assertEquals(23 * 60 + 15, result.recommendation.coachedBedtimeMinutes)
    }

    // --- 4. Wind-Down 45-Min Pre-Bedtime Notification & Morning Rating ---

    @Test
    fun `wind-down notification wraps cleanly across midnight`() {
        // Coached bedtime = 00:15 -> wind-down = 23:30
        assertEquals(23 * 60 + 30, useCase.calculateWindDownNotificationMinutes(15))
        // Coached bedtime = 00:00 -> wind-down = 23:15
        assertEquals(23 * 60 + 15, useCase.calculateWindDownNotificationMinutes(0))
    }

    @Test
    fun `morning ratings are averaged accurately across rated nights`() {
        val sessions = listOf(
            session("2026-12-10", bedtime = 23 * 60 + 15, wake = 7 * 60, rating = 4),
            session("2026-12-11", bedtime = 23 * 60 + 20, wake = 7 * 60, rating = null),
            session("2026-12-12", bedtime = 23 * 60 + 10, wake = 7 * 60, rating = 5),
        )

        val result = useCase.evaluate(sessions, 7 * 60, 23 * 60 + 15)
        assertEquals(4.5f, result.summary.averageMorningRating!!, 0.01f)
    }

    private fun session(
        dateKey: String,
        bedtime: Int,
        wake: Int,
        rating: Int? = null,
    ): DailySleepRecord = DailySleepRecord(
        dateKey = dateKey,
        dayShort = "G",
        dayFull = "Gün",
        bedtimeMinutes = bedtime,
        wakeMinutes = wake,
        source = SleepTrackingSource.SLEEP_API,
        morningRating = rating,
    )
}
