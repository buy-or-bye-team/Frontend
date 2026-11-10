package com.example.buyorbye.ui.login

import com.example.buyorbye.data.auth.MockAuthRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginViewModelTest {
    @Test
    fun logoutClearsEnteredCredentials() {
        val viewModel = LoginViewModel(MockAuthRepository())
        viewModel.onEmailChange("private@example.com")
        viewModel.onPasswordChange("private-password")

        viewModel.resetForLogout()

        assertEquals(LoginUiState(), viewModel.uiState.value)
    }
}
