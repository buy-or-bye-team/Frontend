package com.example.buyorbye.ui.login

import androidx.core.util.PatternsCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.example.buyorbye.data.auth.AuthRepository
import com.example.buyorbye.data.auth.AuthRepositoryProvider
import com.example.buyorbye.data.auth.AuthResult
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isPasswordVisible: Boolean = false,
)

sealed interface LoginEvent {
    data class ShowError(val message: String) : LoginEvent

    data object LoginSucceeded : LoginEvent
}

internal object LoginValidator {
    const val EMAIL_REQUIRED = "Email is required."
    const val PASSWORD_REQUIRED = "Password is required."
    const val INVALID_EMAIL = "Enter a valid email address."

    fun validate(email: String, password: String): String? = when {
        email.isBlank() -> EMAIL_REQUIRED
        password.isBlank() -> PASSWORD_REQUIRED
        !PatternsCompat.EMAIL_ADDRESS.matcher(email).matches() -> INVALID_EMAIL
        else -> null
    }
}

class LoginViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = Channel<LoginEvent>(capacity = Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun resetForLogout() {
        _uiState.value = LoginUiState()
    }

    fun rejectFirebaseGoogleSignIn() {
        val message = "Google sign-in is not available in Firebase development mode."
        _uiState.update { it.copy(errorMessage = message) }
        _events.trySend(LoginEvent.ShowError(message))
    }

    fun onEmailChange(email: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(email = email, errorMessage = null) }
    }

    fun onPasswordChange(password: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(password = password, errorMessage = null) }
    }

    fun onPasswordVisibilityChange() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun submitLogin() {
        val currentState = _uiState.value
        if (currentState.isLoading) return

        val normalizedEmail = currentState.email.trim()
        val validationError = LoginValidator.validate(
            email = normalizedEmail,
            password = currentState.password,
        )
        if (validationError != null) {
            showError(validationError)
            return
        }

        _uiState.update {
            it.copy(
                email = normalizedEmail,
                isLoading = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            handleLoginResult(authRepository.login(
                email = normalizedEmail,
                password = currentState.password,
            ))
        }
    }

    /** Keeps the one-time event while clearing the real credential after success. */
    internal suspend fun handleLoginResult(result: AuthResult) {
        when (result) {
            AuthResult.Success -> {
                _uiState.update { it.copy(password = "", isLoading = false, errorMessage = null) }
                _events.send(LoginEvent.LoginSucceeded)
            }

            is AuthResult.Failure -> {
                _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                _events.send(LoginEvent.ShowError(result.message))
            }
        }
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
        viewModelScope.launch {
            _events.send(LoginEvent.ShowError(message))
        }
    }

    companion object {
        fun factory(createRepository: () -> AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LoginViewModel(authRepository = createRepository())
            }
        }

        val Factory: ViewModelProvider.Factory = factory(AuthRepositoryProvider.Mock.createAuthRepository)
    }
}
