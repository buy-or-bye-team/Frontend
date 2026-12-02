package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.CancellationException

class FirebaseLoginAdapter(
    private val backend: FirebaseAuthGateway,
) : AuthRepository {
    /** The exact profile returned by Backend; the existing AuthResult has no payload. */
    var lastAuthenticatedUser: UserDto? = null
        private set

    override suspend fun login(email: String, password: String): AuthResult {
        lastAuthenticatedUser = null
        return try {
            backend.signInWithEmail(email, password).fold(
                onSuccess = { user ->
                    if (user.uid.isBlank()) {
                        AuthResult.Failure(PROFILE_INCOMPLETE)
                    } else {
                        lastAuthenticatedUser = user
                        AuthResult.Success
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    AuthResult.Failure(error.messageOr("Sign in failed."))
                },
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AuthResult.Failure(error.messageOr("Sign in failed."))
        }
    }
}

class FirebaseSignUpAdapter(
    private val backend: FirebaseAuthGateway,
) : SignUpRepository {
    /** The exact profile returned by Backend; the existing SignUpResult has no payload. */
    var lastRegisteredUser: UserDto? = null
        private set

    override suspend fun checkNickname(nickname: String): NicknameAvailabilityResult = try {
        backend.checkNickname(nickname).fold(
            onSuccess = { available ->
                if (available) NicknameAvailabilityResult.Available else NicknameAvailabilityResult.Unavailable
            },
            onFailure = { error ->
                if (error is CancellationException) throw error
                NicknameAvailabilityResult.Failure(error.messageOr("Nickname check failed."))
            },
        )
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        NicknameAvailabilityResult.Failure(error.messageOr("Nickname check failed."))
    }

    override suspend fun signUp(nickname: String, email: String, password: String, profileImageUri: android.net.Uri?): SignUpResult {
        lastRegisteredUser = null
        return try {
            backend.signUpWithEmail(email, password, nickname, profileImageUri).fold(
                onSuccess = { user ->
                    if (user.uid.isBlank()) {
                        SignUpResult.Failure(PROFILE_INCOMPLETE)
                    } else {
                        lastRegisteredUser = user
                        SignUpResult.Success
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    SignUpResult.Failure(error.messageOr("Sign up failed."))
                },
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            SignUpResult.Failure(error.messageOr("Sign up failed."))
        }
    }
}

private const val PROFILE_INCOMPLETE = "User profile is incomplete."

private fun Throwable.messageOr(fallback: String): String = message?.takeIf { it.isNotBlank() } ?: fallback
