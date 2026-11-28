package com.example.buyorbye

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseRuntimeModeTest {
    @Test
    fun demonstrationDefaultEnablesFirebaseWithoutLaunchArguments() {
        assertTrue(FirebaseRuntimeMode.isEnabled(false, false, firebaseByDefault = true))
        assertTrue(FirebaseRuntimeMode.isEnabled(false, true, firebaseByDefault = true))
        assertTrue(FirebaseRuntimeMode.isEnabled(true, false, firebaseByDefault = true))
    }

    @Test
    fun savedDevelopmentChoiceCannotOverrideDemonstrationDefault() {
        val savedMockRequest = false
        assertTrue(FirebaseRuntimeMode.isEnabled(false, savedMockRequest, firebaseByDefault = true))
        assertFalse(FirebaseRuntimeMode.isEnabled(false, savedMockRequest, firebaseByDefault = false))
    }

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
