package com.example.buyorbye.ui.signup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.example.buyorbye.data.auth.AuthRepositoryProvider
import com.example.buyorbye.data.auth.NicknameAvailabilityResult
import com.example.buyorbye.data.auth.SignUpRepository
import com.example.buyorbye.data.auth.SignUpResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NicknameCheckStatus {
    NotChecked,
    Checking,
    Available,
    Unavailable,
    Error,
}

data class SignUpUiState(
    val nickname: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val photoUri: Uri? = null,
    val nicknameCheckStatus: NicknameCheckStatus = NicknameCheckStatus.NotChecked,
    val nicknameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val isLoading: Boolean = false,
    val isPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
)

sealed interface SignUpEvent {
    data class ShowMessage(val message: String) : SignUpEvent

    data object SignUpSucceeded : SignUpEvent
}

class SignUpViewModel(
    private val signUpRepository: SignUpRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignUpUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = Channel<SignUpEvent>(capacity = Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var nicknameCheckJob: Job? = null
    private var signUpJob: Job? = null

    fun onNicknameChange(nickname: String) {
        if (_uiState.value.isLoading) return
        nicknameCheckJob?.cancel()
        _uiState.update {
            it.copy(
                nickname = nickname,
                nicknameCheckStatus = NicknameCheckStatus.NotChecked,
                nicknameError = null,
            )
        }
    }

    fun onEmailChange(email: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(email = email, emailError = null) }
    }

    fun onPasswordChange(password: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(password = password, passwordError = null) }
    }

    fun onConfirmPasswordChange(confirmPassword: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(confirmPassword = confirmPassword, confirmPasswordError = null) }
    }

    fun onPhotoSelected(uri: Uri?) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(photoUri = uri) }
    }

    fun onPasswordVisibilityChange() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun onConfirmPasswordVisibilityChange() {
        if (_uiState.value.isLoading) return
        _uiState.update {
            it.copy(isConfirmPasswordVisible = !it.isConfirmPasswordVisible)
        }
    }

    fun checkNickname() {
        val currentState = _uiState.value
        if (currentState.isLoading || currentState.nicknameCheckStatus == NicknameCheckStatus.Checking) {
            return
        }

        val nickname = currentState.nickname
        val validationError = SignUpValidator.validateNickname(nickname)
        if (validationError != null) {
            _uiState.update { it.copy(nicknameError = validationError) }
            return
        }

        _uiState.update {
            it.copy(
                nicknameCheckStatus = NicknameCheckStatus.Checking,
                nicknameError = null,
            )
        }
        nicknameCheckJob = viewModelScope.launch {
            when (val result = signUpRepository.checkNickname(nickname)) {
                NicknameAvailabilityResult.Available -> {
                    updateNicknameResultIfCurrent(
                        nickname = nickname,
                        status = NicknameCheckStatus.Available,
                    )
                }

                NicknameAvailabilityResult.Unavailable -> {
                    updateNicknameResultIfCurrent(
                        nickname = nickname,
                        status = NicknameCheckStatus.Unavailable,
                    )
                }

                is NicknameAvailabilityResult.Failure -> {
                    updateNicknameResultIfCurrent(
                        nickname = nickname,
                        status = NicknameCheckStatus.Error,
                        message = result.message,
                    )
                }
            }
        }
    }

    fun submitSignUp() {
        val currentState = _uiState.value
        if (currentState.isLoading) return

        val validationError = SignUpValidator.validate(
            nickname = currentState.nickname,
            nicknameCheckStatus = currentState.nicknameCheckStatus,
            email = currentState.email,
            password = currentState.password,
            confirmPassword = currentState.confirmPassword,
        )
        if (validationError != null) {
            _uiState.update { it.withValidationError(validationError) }
            return
        }

        val normalizedEmail = currentState.email.trim()
        _uiState.update {
            it.clearValidationErrors().copy(email = normalizedEmail, isLoading = true)
        }
        signUpJob = viewModelScope.launch {
            when (
                val result = signUpRepository.signUp(
                    nickname = currentState.nickname,
                    email = normalizedEmail,
                    password = currentState.password,
                    profileImageUri = currentState.photoUri,
                )
            ) {
                SignUpResult.Success -> {
                    _uiState.value = SignUpUiState()
                    _events.send(SignUpEvent.SignUpSucceeded)
                }

                is SignUpResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(SignUpEvent.ShowMessage(result.message))
                }
            }
        }
    }

    fun reset() {
        nicknameCheckJob?.cancel()
        signUpJob?.cancel()
        _uiState.value = SignUpUiState()
    }

    private fun updateNicknameResultIfCurrent(
        nickname: String,
        status: NicknameCheckStatus,
        message: String? = null,
    ) {
        if (_uiState.value.nickname != nickname) return
        _uiState.update { it.copy(nicknameCheckStatus = status) }
        if (message != null) sendMessage(message)
    }

    private fun SignUpUiState.clearValidationErrors() = copy(
        nicknameError = null,
        emailError = null,
        passwordError = null,
        confirmPasswordError = null,
    )

    private fun SignUpUiState.withValidationError(message: String): SignUpUiState {
        val cleared = clearValidationErrors()
        return when (message) {
            SignUpValidator.NICKNAME_REQUIRED,
            SignUpValidator.NICKNAME_LENGTH,
            SignUpValidator.NICKNAME_CHECK_REQUIRED -> cleared.copy(nicknameError = message)

            SignUpValidator.EMAIL_REQUIRED,
            SignUpValidator.INVALID_EMAIL -> cleared.copy(emailError = message)

            SignUpValidator.PASSWORD_REQUIRED,
            SignUpValidator.PASSWORD_LENGTH -> cleared.copy(passwordError = message)

            SignUpValidator.CONFIRM_PASSWORD_REQUIRED,
            SignUpValidator.PASSWORDS_DO_NOT_MATCH ->
                cleared.copy(confirmPasswordError = message)

            else -> error("Unmapped sign-up validation message: $message")
        }
    }

    private fun sendMessage(message: String) {
        _events.trySend(SignUpEvent.ShowMessage(message))
    }

    companion object {
        const val NICKNAME_AVAILABLE_MESSAGE = "Nickname is available."
        const val NICKNAME_UNAVAILABLE_MESSAGE = "Nickname is unavailable."
        const val NICKNAME_CHECKING_MESSAGE = "Checking availability..."

        fun factory(createRepository: () -> SignUpRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SignUpViewModel(signUpRepository = createRepository())
            }
        }

        val Factory: ViewModelProvider.Factory = factory(AuthRepositoryProvider.Mock.createSignUpRepository)
    }
}
