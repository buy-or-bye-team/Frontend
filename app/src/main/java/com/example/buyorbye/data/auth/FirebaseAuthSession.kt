package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface FirebaseSessionState {
    data object Checking : FirebaseSessionState

    data object SignedOut : FirebaseSessionState

    data class Authenticated(val profile: UserDto) : FirebaseSessionState

    data class Error(val message: String) : FirebaseSessionState
}

/** The sole owner of Firebase development-mode authentication state. */
class FirebaseAuthSession(
    private val gateway: FirebaseSessionGateway,
) : AuthRepository, SignUpRepository {
    private val operationMutex = Mutex()
    private val generation = AtomicLong()
    private val _state = MutableStateFlow<FirebaseSessionState>(FirebaseSessionState.Checking)
    val state = _state.asStateFlow()

    override suspend fun login(email: String, password: String): AuthResult {
        val ticket = generation.incrementAndGet()
        return operationMutex.withLock {
            if (ticket != generation.get()) return@withLock AuthResult.Failure(INTERRUPTED)

            try {
                val adapter = FirebaseLoginAdapter(gateway)
                val result = adapter.login(email, password)
                if (ticket != generation.get()) {
                    clearAuthentication(FirebaseSessionState.SignedOut)
                    return@withLock AuthResult.Failure(INTERRUPTED)
                }

                if (result is AuthResult.Failure) {
                    return@withLock if (clearAuthentication(FirebaseSessionState.SignedOut)) {
                        result
                    } else {
                        AuthResult.Failure(CLEANUP_FAILED)
                    }
                }

                val profile = adapter.lastAuthenticatedUser
                val uid = gateway.getCurrentUserId()
                if (!isValidProfile(profile, uid)) {
                    return@withLock if (clearAuthentication(FirebaseSessionState.SignedOut)) {
                        AuthResult.Failure(PROFILE_INVALID)
                    } else {
                        AuthResult.Failure(CLEANUP_FAILED)
                    }
                }

                _state.value = FirebaseSessionState.Authenticated(requireNotNull(profile))
                AuthResult.Success
            } catch (error: CancellationException) {
                clearAuthentication(FirebaseSessionState.SignedOut)
                throw error
            } catch (error: Exception) {
                if (clearAuthentication(FirebaseSessionState.SignedOut)) {
                    AuthResult.Failure(error.messageOr("Sign in failed."))
                } else {
                    AuthResult.Failure(CLEANUP_FAILED)
                }
            }
        }
    }

    override suspend fun checkNickname(nickname: String): NicknameAvailabilityResult =
        FirebaseSignUpAdapter(gateway).checkNickname(nickname)

    override suspend fun signUp(nickname: String, email: String, password: String, profileImageUri: android.net.Uri?): SignUpResult {
        val ticket = generation.incrementAndGet()
        return operationMutex.withLock {
            if (ticket != generation.get()) return@withLock SignUpResult.Failure(INTERRUPTED)

            var backendReportedSuccess = false
            try {
                val adapter = FirebaseSignUpAdapter(gateway)
                val result = adapter.signUp(nickname, email, password, profileImageUri)
                backendReportedSuccess = result == SignUpResult.Success
                if (ticket != generation.get()) {
                    clearAuthentication(FirebaseSessionState.SignedOut)
                    return@withLock SignUpResult.Failure(INTERRUPTED)
                }

                if (result is SignUpResult.Failure) {
                    val cleanupFailure = "${result.message} $SIGNUP_SIGNOUT_FAILED"
                    return@withLock if (clearAuthentication(FirebaseSessionState.SignedOut, cleanupFailure)) {
                        result
                    } else {
                        SignUpResult.Failure(cleanupFailure)
                    }
                }

                val profile = adapter.lastRegisteredUser
                val uid = gateway.getCurrentUserId()
                if (!isValidProfile(profile, uid)) {
                    val cleanupFailure = "$SIGNUP_CREATED_PROFILE_INVALID $SIGNUP_SIGNOUT_FAILED"
                    return@withLock if (clearAuthentication(FirebaseSessionState.SignedOut, cleanupFailure)) {
                        SignUpResult.Failure(SIGNUP_CREATED_PROFILE_INVALID)
                    } else {
                        SignUpResult.Failure(cleanupFailure)
                    }
                }

                // The existing sign-up flow returns to Login rather than opening Home.
                if (clearAuthentication(FirebaseSessionState.SignedOut, SIGNUP_CREATED_SIGNOUT_FAILED)) {
                    SignUpResult.Success
                } else {
                    SignUpResult.Failure(SIGNUP_CREATED_SIGNOUT_FAILED)
                }
            } catch (error: CancellationException) {
                clearAuthentication(FirebaseSessionState.SignedOut)
                throw error
            } catch (error: Exception) {
                val failure = if (backendReportedSuccess) {
                    "$SIGNUP_CREATED_PROFILE_INVALID ${error.messageOr("Profile verification failed.")}"
                } else {
                    error.messageOr("Sign up failed.")
                }
                val cleanupFailure = "$failure $SIGNUP_SIGNOUT_FAILED"
                if (clearAuthentication(FirebaseSessionState.SignedOut, cleanupFailure)) {
                    SignUpResult.Failure(failure)
                } else {
                    SignUpResult.Failure(cleanupFailure)
                }
            }
        }
    }

    /** Restores only after a server-backed profile lookup; transient lookup errors keep Auth intact. */
    suspend fun restore() {
        val ticket = generation.incrementAndGet()
        _state.value = FirebaseSessionState.Checking

        operationMutex.withLock {
            if (ticket != generation.get()) return@withLock

            try {
                val uid = gateway.getCurrentUserId()
                if (uid == null) {
                    _state.value = FirebaseSessionState.SignedOut
                    return@withLock
                }

                val profileResult = gateway.getCurrentUserProfile()
                if (ticket != generation.get()) return@withLock

                profileResult.fold(
                    onSuccess = { profile ->
                        if (isValidProfile(profile, uid)) {
                            _state.value = FirebaseSessionState.Authenticated(requireNotNull(profile))
                        } else {
                            clearAuthentication(FirebaseSessionState.Error("User profile not found. Sign in again."))
                        }
                    },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        val message = error.messageOr("Could not load your profile. Try again.")
                        if (error is InvalidUserProfileException) {
                            clearAuthentication(FirebaseSessionState.Error(message))
                        } else {
                            _state.value = FirebaseSessionState.Error(message)
                        }
                    },
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = FirebaseSessionState.Error(error.messageOr("Could not restore your session. Try again."))
            }
        }
    }

    /** Invalidates outstanding work before clearing the local Firebase Auth session. */
    fun logout(): Result<Unit> {
        generation.incrementAndGet()
        return if (clearAuthentication(FirebaseSessionState.SignedOut)) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException(CLEANUP_FAILED))
        }
    }

    /** Refreshes a confirmed profile from the server without undoing a completed Wish write. */
    suspend fun refreshProfile(expectedUid: String): Result<UserDto> {
        val ticket = generation.get()
        return operationMutex.withLock {
            val current = _state.value as? FirebaseSessionState.Authenticated
            if (current?.profile?.uid != expectedUid || gateway.getCurrentUserId() != expectedUid ||
                ticket != generation.get()) {
                return@withLock Result.failure(IllegalStateException("Authentication changed."))
            }
            val loaded = try {
                gateway.getCurrentUserProfile()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                return@withLock Result.failure(error)
            }
            if (ticket != generation.get() || gateway.getCurrentUserId() != expectedUid ||
                (_state.value as? FirebaseSessionState.Authenticated)?.profile?.uid != expectedUid) {
                return@withLock Result.failure(IllegalStateException("Authentication changed."))
            }
            loaded.fold(
                onSuccess = { profile ->
                    if (!isValidProfile(profile, expectedUid))
                        Result.failure(IllegalStateException("Server profile is unavailable."))
                    else {
                        val verified = requireNotNull(profile)
                        _state.value = FirebaseSessionState.Authenticated(verified)
                        Result.success(verified)
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    Result.failure(error)
                },
            )
        }
    }

    private fun clearAuthentication(
        nextState: FirebaseSessionState,
        failureMessage: String = CLEANUP_FAILED,
    ): Boolean = try {
        gateway.signOut()
        _state.value = nextState
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        _state.value = FirebaseSessionState.Error(failureMessage)
        false
    }

    private fun isValidProfile(profile: UserDto?, uid: String?): Boolean =
        uid != null && profile != null && profile.uid == uid && profile.nickname.isNotBlank()

    private fun Throwable.messageOr(fallback: String): String = message?.takeIf { it.isNotBlank() } ?: fallback

    private companion object {
        const val INTERRUPTED = "Authentication was interrupted."
        const val PROFILE_INVALID = "User profile is incomplete."
        const val CLEANUP_FAILED = "Could not clear the incomplete authentication session."
        const val SIGNUP_SIGNOUT_FAILED = "Sign-out also failed. Check account status before signing up again."
        const val SIGNUP_CREATED_PROFILE_INVALID =
            "Account may have been created, but its profile could not be verified. Check account status before signing up again."
        const val SIGNUP_CREATED_SIGNOUT_FAILED =
            "Account and profile were created, but sign-out failed. Do not sign up again; check account status."
    }
}
