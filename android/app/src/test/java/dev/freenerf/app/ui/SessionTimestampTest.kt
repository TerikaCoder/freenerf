package dev.freenerf.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class SessionTimestampTest {
    @Test
    fun keepsUtcOffsetAndMillisecondsWhenFormattingSessionTime() {
        val originalLocale = Locale.getDefault()
        val originalTimeZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals(
                "Dec 4, 2026 · 6:31 AM",
                formatSessionTimestamp("2026-12-04T06:31:15.441+00:00"),
            )
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun formatsTimestampsWithNonUtcOffsetsAsTheSameInstant() {
        val originalLocale = Locale.getDefault()
        val originalTimeZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals(
                "Dec 4, 2026 · 6:31 AM",
                formatSessionTimestamp("2026-12-04T08:31:15.441+02:00"),
            )
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalTimeZone)
        }
    }
}
