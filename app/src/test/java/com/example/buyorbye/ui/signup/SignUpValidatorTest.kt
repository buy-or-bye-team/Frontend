package com.example.buyorbye.ui.signup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignUpValidatorTest {

    @Test
    fun nicknameIsRequiredAndUsesUnicodeCodePointLength() {
        assertEquals(
            SignUpValidator.NICKNAME_REQUIRED,
            validate(nickname = ""),
        )
        assertEquals(
            SignUpValidator.NICKNAME_LENGTH,
            validate(nickname = "😀"),
        )
        assertNull(validate(nickname = "😀a"))
        assertEquals(2, SignUpValidator.characterCount("😀a"))
        assertEquals(
            SignUpValidator.NICKNAME_LENGTH,
            validate(nickname = "abcdefghijk"),
        )
    }

    @Test
    fun nicknameMustBeCheckedForCurrentInput() {
        assertEquals(
            SignUpValidator.NICKNAME_CHECK_REQUIRED,
            validate(nicknameCheckStatus = NicknameCheckStatus.NotChecked),
        )
        assertEquals(
            SignUpValidator.NICKNAME_CHECK_REQUIRED,
            validate(nicknameCheckStatus = NicknameCheckStatus.Unavailable),
        )
    }

    @Test
    fun emailIsRequiredAndMustBeValid() {
        assertEquals(SignUpValidator.EMAIL_REQUIRED, validate(email = ""))
        assertEquals(SignUpValidator.INVALID_EMAIL, validate(email = "not-an-email"))
    }

    @Test
    fun passwordIsRequiredAndMustHaveEightCodePoints() {
        assertEquals(SignUpValidator.PASSWORD_REQUIRED, validate(password = ""))
        assertEquals(SignUpValidator.PASSWORD_LENGTH, validate(password = "1234567"))
        assertNull(validate(password = "😀1234567", confirmPassword = "😀1234567"))
    }

    @Test
    fun confirmationIsRequiredAndMustMatch() {
        assertEquals(
            SignUpValidator.CONFIRM_PASSWORD_REQUIRED,
            validate(confirmPassword = ""),
        )
        assertEquals(
            SignUpValidator.PASSWORDS_DO_NOT_MATCH,
            validate(confirmPassword = "different"),
        )
    }

    @Test
    fun validInputPassesValidation() {
        assertNull(validate())
    }

    private fun validate(
        nickname: String = "newuser",
        nicknameCheckStatus: NicknameCheckStatus = NicknameCheckStatus.Available,
        email: String = "user@example.com",
        password: String = "password",
        confirmPassword: String = password,
    ): String? = SignUpValidator.validate(
        nickname = nickname,
        nicknameCheckStatus = nicknameCheckStatus,
        email = email,
        password = password,
        confirmPassword = confirmPassword,
    )
}
