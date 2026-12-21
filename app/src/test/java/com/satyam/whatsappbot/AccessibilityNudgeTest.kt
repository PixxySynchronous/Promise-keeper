package com.satyam.whatsappbot

import java.time.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityNudgeTest {
    private val shown = LocalDateTime.of(2026, 12, 22, 15, 0)

    @Test
    fun remindsAtMostOnceADay() {
        assertTrue(AccessibilityNudge.isDue(null, shown))
        assertFalse("the check 2 minutes after switching off", AccessibilityNudge.isDue(shown, shown.plusMinutes(2)))
        assertFalse(AccessibilityNudge.isDue(shown, shown.plusHours(8)))
        assertTrue("the next morning", AccessibilityNudge.isDue(shown, LocalDateTime.of(2026, 12, 23, 10, 0)))
    }

    @Test
    fun midnightDoesNotRepeatIt() {
        val late = LocalDateTime.of(2026, 12, 22, 23, 59)
        assertFalse(AccessibilityNudge.isDue(late, late.plusMinutes(2)))
        assertTrue(AccessibilityNudge.isDue(late, LocalDateTime.of(2026, 12, 23, 10, 0)))
    }
}
