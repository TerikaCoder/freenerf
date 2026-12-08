package dev.freenerf.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperAccessTest {
    @Test
    fun acceptsDeveloperPasswordAndClearsProvidedCharacters() {
        val password = intArrayOf(100, 117, 108, 111, 112, 49, 49, 52)
            .map(Int::toChar)
            .toCharArray()

        assertTrue(matchesDeveloperUnlockPassword(password))
        assertTrue(password.all { it == '\u0000' })
    }

    @Test
    fun rejectsIncorrectDeveloperPassword() {
        assertFalse(matchesDeveloperUnlockPassword("wrong".toCharArray()))
    }
}
