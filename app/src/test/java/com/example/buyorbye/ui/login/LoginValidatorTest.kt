package com.example.buyorbye.ui.login

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginValidatorTest {

    @Test
    fun emptyEmailReturnsEmailRequired() {
        assertEquals(
            LoginValidator.EMAIL_REQUIRED,
            LoginValidator.validate(email = "", password = "password"),
        )
    }

    @Test
    fun emptyPasswordReturnsPasswordRequired() {
        assertEquals(
            LoginValidator.PASSWORD_REQUIRED,
            LoginValidator.validate(email = "user@example.com", password = ""),
        )
    }

    @Test
    fun invalidEmailReturnsInvalidEmail() {
        assertEquals(
            LoginValidator.INVALID_EMAIL,
            LoginValidator.validate(email = "not-an-email", password = "password"),
        )
    }

    @Test
    fun validCredentialsPassValidation() {
        assertNull(
            LoginValidator.validate(email = "user@example.com", password = "password"),
        )
    }
}
