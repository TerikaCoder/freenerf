package dev.freenerf.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun onlyStrictlyHigherVersionsCompareAsUpdates() {
        assertEquals(1, compareReleaseVersions("1.3.8", "1.3.7"))
        assertEquals(-1, compareReleaseVersions("1.3.6", "1.3.7"))
        assertEquals(0, compareReleaseVersions("1.3.7.0", "1.3.7"))
    }

    @Test
    fun comparesNumericSegmentsRatherThanLexically() {
        assertEquals(1, compareReleaseVersions("1.3.10", "1.3.9"))
    }

    @Test
    fun deferredUpdatesAreCheckedOnNextLaunchEvenWithoutAutomaticChecks() {
        assertTrue(shouldCheckForUpdatesOnLaunch(false, true))
        assertFalse(shouldCheckForUpdatesOnLaunch(false, false))
        assertTrue(shouldCheckForUpdatesOnLaunch(true, false))
    }
}
