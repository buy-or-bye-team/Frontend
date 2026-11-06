package com.example.buyorbye.ui.signup

import androidx.core.util.PatternsCompat

internal object SignUpValidator {
    const val NICKNAME_REQUIRED = "Nickname is required."
    const val NICKNAME_LENGTH = "Nickname must be 2-10 characters."
    const val NICKNAME_CHECK_REQUIRED = "Check nickname availability."
    const val EMAIL_REQUIRED = "Email is required."
    const val INVALID_EMAIL = "Enter a valid email address."
    const val PASSWORD_REQUIRED = "Password is required."
    const val PASSWORD_LENGTH = "Password must be at least 8 characters."
    const val CONFIRM_PASSWORD_REQUIRED = "Confirm password is required."
    const val PASSWORDS_DO_NOT_MATCH = "Passwords do not match."

    fun validateNickname(nickname: String): String? = when {
        nickname.isBlank() -> NICKNAME_REQUIRED
        characterCount(nickname) !in 2..10 -> NICKNAME_LENGTH
        else -> null
    }

    fun validate(
        nickname: String,
        nicknameCheckStatus: NicknameCheckStatus,
        email: String,
        password: String,
        confirmPassword: String,
    ): String? = when {
        validateNickname(nickname) != null -> validateNickname(nickname)
        nicknameCheckStatus != NicknameCheckStatus.Available -> NICKNAME_CHECK_REQUIRED
        email.isBlank() -> EMAIL_REQUIRED
        !PatternsCompat.EMAIL_ADDRESS.matcher(email.trim()).matches() -> INVALID_EMAIL
        password.isEmpty() -> PASSWORD_REQUIRED
        characterCount(password) < 8 -> PASSWORD_LENGTH
        confirmPassword.isEmpty() -> CONFIRM_PASSWORD_REQUIRED
        password != confirmPassword -> PASSWORDS_DO_NOT_MATCH
        else -> null
    }

    fun characterCount(value: String): Int = value.codePointCount(0, value.length)
}
