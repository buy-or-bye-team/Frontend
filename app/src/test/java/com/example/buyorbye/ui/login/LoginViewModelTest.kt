package com.example.buyorbye.ui.login

import com.example.buyorbye.data.auth.MockAuthRepository
import com.example.buyorbye.data.auth.AuthResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginViewModelTest {
    @Test
    fun successClearsPasswordButKeepsEmailAndOneTimeEvent() = runBlocking {
        val viewModel = LoginViewModel(MockAuthRepository())
        viewModel.onEmailChange("qa@example.test")
        viewModel.onPasswordChange("entered-password")

        viewModel.handleLoginResult(AuthResult.Success)

        assertEquals("qa@example.test", viewModel.uiState.value.email)
        assertEquals("", viewModel.uiState.value.password)
        assertEquals(false, viewModel.uiState.value.isLoading)
        assertEquals(null, viewModel.uiState.value.errorMessage)
        assertEquals(LoginEvent.LoginSucceeded, viewModel.events.first())
    }

    @Test
    fun failureKeepsEnteredPasswordForRetryAndErrorEvent() = runBlocking {
        val viewModel = LoginViewModel(MockAuthRepository())
        viewModel.onEmailChange("qa@example.test")
        viewModel.onPasswordChange("entered-password")

        viewModel.handleLoginResult(AuthResult.Failure("Incorrect password."))

        assertEquals("entered-password", viewModel.uiState.value.password)
        assertEquals("Incorrect password.", viewModel.uiState.value.errorMessage)
        assertEquals(LoginEvent.ShowError("Incorrect password."), viewModel.events.first())
    }

    @Test
    fun logoutClearsEnteredCredentials() {
        val viewModel = LoginViewModel(MockAuthRepository())
        viewModel.onEmailChange("private@example.com")
        viewModel.onPasswordChange("private-password")

        viewModel.resetForLogout()

        assertEquals(LoginUiState(), viewModel.uiState.value)
    }
}
