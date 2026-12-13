package com.example.buyorbye.data.auth

import java.util.Locale
import kotlinx.coroutines.delay

sealed interface NicknameAvailabilityResult {
    data object Available : NicknameAvailabilityResult

    data object Unavailable : NicknameAvailabilityResult

    data class Failure(val message: String) : NicknameAvailabilityResult
}

sealed interface SignUpResult {
    data object Success : SignUpResult

    data class Failure(val message: String) : SignUpResult
}

interface SignUpRepository {
    suspend fun checkNickname(nickname: String): NicknameAvailabilityResult

    suspend fun signUp(nickname: String, email: String, password: String, profileImageUri: android.net.Uri? = null): SignUpResult
}

class MockSignUpRepository(
    private val delayMillis: Long = DEFAULT_DELAY_MILLIS,
    private val reservedNicknames: Set<String> = DEFAULT_RESERVED_NICKNAMES,
    private val nicknameErrorValue: String = MOCK_NICKNAME_ERROR_VALUE,
    private val failureEmail: String = MOCK_FAILURE_EMAIL,
) : SignUpRepository {

    init {
        require(delayMillis >= 0) { "delayMillis must not be negative" }
    }

    override suspend fun checkNickname(nickname: String): NicknameAvailabilityResult {
        delay(delayMillis)
        val normalizedNickname = nickname.lowercase(Locale.ROOT)

        return when {
            normalizedNickname == nicknameErrorValue.lowercase(Locale.ROOT) -> {
                NicknameAvailabilityResult.Failure(MOCK_NICKNAME_CHECK_ERROR_MESSAGE)
            }

            reservedNicknames.any { it.lowercase(Locale.ROOT) == normalizedNickname } -> {
                NicknameAvailabilityResult.Unavailable
            }

            else -> NicknameAvailabilityResult.Available
        }
    }

    override suspend fun signUp(
        nickname: String,
        email: String,
        password: String,
        profileImageUri: android.net.Uri?,
    ): SignUpResult {
        delay(delayMillis)

        return if (email.equals(failureEmail, ignoreCase = true)) {
            SignUpResult.Failure(MOCK_FAILURE_MESSAGE)
        } else {
            SignUpResult.Success
        }
    }

    companion object {
        val DEFAULT_RESERVED_NICKNAMES = setOf("takenuser", "buyorbye")
        const val MOCK_NICKNAME_ERROR_VALUE = "erroruser"
        const val MOCK_NICKNAME_CHECK_ERROR_MESSAGE =
            "Mock nickname check failed. Please try again."
        const val MOCK_FAILURE_EMAIL = "fail-signup@buyorbye.test"
        const val MOCK_FAILURE_MESSAGE = "Mock sign up failed. Please try again."
        private const val DEFAULT_DELAY_MILLIS = 600L
    }
}
