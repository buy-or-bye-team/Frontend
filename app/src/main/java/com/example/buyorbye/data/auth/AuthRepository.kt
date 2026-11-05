package com.example.buyorbye.data.auth

import kotlinx.coroutines.delay

sealed interface AuthResult {
    data object Success : AuthResult

    data class Failure(val message: String) : AuthResult
}

interface AuthRepository {
    suspend fun login(email: String, password: String): AuthResult
}

class MockAuthRepository(
    private val delayMillis: Long = DEFAULT_DELAY_MILLIS,
    private val failureEmail: String = MOCK_FAILURE_EMAIL,
) : AuthRepository {

    init {
        require(delayMillis >= 0) { "delayMillis must not be negative" }
    }

    override suspend fun login(email: String, password: String): AuthResult {
        delay(delayMillis)

        return if (email.equals(failureEmail, ignoreCase = true)) {
            AuthResult.Failure(MOCK_FAILURE_MESSAGE)
        } else {
            AuthResult.Success
        }
    }

    companion object {
        const val MOCK_FAILURE_EMAIL = "fail@buyorbye.test"
        const val MOCK_FAILURE_MESSAGE = "Mock authentication failed. Please try again."
        private const val DEFAULT_DELAY_MILLIS = 600L
    }
}
