package com.example.buyorbye.data.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SignUpRepositoryTest {

    private val repository = MockSignUpRepository(delayMillis = 0)

    @Test
    fun nicknameResultsAreDeterministic() = runBlocking {
        assertEquals(
            NicknameAvailabilityResult.Unavailable,
            repository.checkNickname("takenuser"),
        )
        assertEquals(
            NicknameAvailabilityResult.Unavailable,
            repository.checkNickname("BUYORBYE"),
        )
        assertEquals(
            NicknameAvailabilityResult.Available,
            repository.checkNickname("freshname"),
        )
        assertEquals(
            NicknameAvailabilityResult.Failure(
                MockSignUpRepository.MOCK_NICKNAME_CHECK_ERROR_MESSAGE,
            ),
            repository.checkNickname(MockSignUpRepository.MOCK_NICKNAME_ERROR_VALUE),
        )
    }

    @Test
    fun signUpSuccessAndFailureAreDeterministic() = runBlocking {
        assertEquals(
            SignUpResult.Success,
            repository.signUp("freshname", "user@example.com", "password"),
        )
        assertEquals(
            SignUpResult.Failure(MockSignUpRepository.MOCK_FAILURE_MESSAGE),
            repository.signUp(
                "freshname",
                MockSignUpRepository.MOCK_FAILURE_EMAIL,
                "password",
            ),
        )
    }
}
