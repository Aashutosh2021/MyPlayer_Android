package com.myplayer.app.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyPlayerTelemetryEmailTest {

    @Test
    fun emailValidation_acceptsValidAndRejectsMalformed() {
        assertTrue(MyPlayerTelemetry.isValidEmail("user@example.com"))
        assertTrue(MyPlayerTelemetry.isValidEmail("  first.last+tag@my-domain.co.in  "))
        assertFalse(MyPlayerTelemetry.isValidEmail(null))
        assertFalse(MyPlayerTelemetry.isValidEmail(""))
        assertFalse(MyPlayerTelemetry.isValidEmail("   "))
        assertFalse(MyPlayerTelemetry.isValidEmail("not-an-email"))
        assertFalse(MyPlayerTelemetry.isValidEmail("user@domain"))
    }

    @Test
    fun registerUser_syncsNormalizedEmailStateAndIgnoresBlankUpdates() {
        // Blank email must not populate missing state
        MyPlayerTelemetry.registerUser(name = "Ashutosh", email = "   ")
        assertNull(MyPlayerTelemetry.getSavedUserEmail())
        assertFalse(MyPlayerTelemetry.hasSavedUserEmail())

        // Valid email normalizes and updates both getter and StateFlow
        MyPlayerTelemetry.registerUser(name = "Ashutosh", email = " User.Name@Example.COM ")
        assertEquals("user.name@example.com", MyPlayerTelemetry.getSavedUserEmail())
        assertEquals("user.name@example.com", MyPlayerTelemetry.userEmail.value)
        assertTrue(MyPlayerTelemetry.hasSavedUserEmail())

        // Subsequent blank email update (e.g. Display Name edit) preserves saved email
        MyPlayerTelemetry.registerUser(name = "Ashutosh Updated", email = null)
        assertEquals("user.name@example.com", MyPlayerTelemetry.getSavedUserEmail())
        assertEquals("user.name@example.com", MyPlayerTelemetry.userEmail.value)
    }
}
