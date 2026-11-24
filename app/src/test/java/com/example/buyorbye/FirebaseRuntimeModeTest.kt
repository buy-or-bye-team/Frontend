package com.example.buyorbye

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseRuntimeModeTest {
    @Test
    fun debugLaunchRequiresExplicitRequest() {
        assertFalse(FirebaseRuntimeMode.isEnabled(isDebuggable = true, requested = false))
        assertTrue(FirebaseRuntimeMode.isEnabled(isDebuggable = true, requested = true))
    }

    @Test
    fun releaseLaunchCannotEnableFirebaseDevelopmentMode() {
        assertFalse(FirebaseRuntimeMode.isEnabled(isDebuggable = false, requested = true))
    }
}
