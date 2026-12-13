package com.example.buyorbye.data.auth

import androidx.lifecycle.viewmodel.CreationExtras
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.AppSessionViewModel
import com.example.buyorbye.ui.login.LoginViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseAuthSessionTest {
    private val profile = UserDto(
        uid = "real-firebase-uid",
        email = "qa@example.test",
        nickname = "qa_user",
        points = 100,
        createdAt = 1234L,
    )

    @Test
    fun mockIsDefaultAndDoesNotCreateFirebaseGateway() {
        var gatewayCreations = 0
        val firebaseProvider = AuthRepositoryProvider.firebaseDevelopment {
            gatewayCreations++
            FakeGateway()
        }
        assertEquals(0, gatewayCreations)
        assertEquals(AuthExecutionMode.Mock, AuthRepositoryProvider.Mock.mode)
        assertTrue(AuthRepositoryProvider.Mock.createAuthRepository() is MockAuthRepository)
        assertTrue(AuthRepositoryProvider.Mock.createSignUpRepository() is MockSignUpRepository)

        val mockSession = AppSessionViewModel.factory(AuthRepositoryProvider.Mock)
            .create(AppSessionViewModel::class.java, CreationExtras.Empty)
        // AppFlow creates the callable-backed Detail only in the Firebase session branch.
        assertEquals(null, mockSession.firebaseSession)
        assertFalse(mockSession.isLoggedIn)
        mockSession.onLoginSuccess()
        assertTrue(mockSession.isLoggedIn)
        mockSession.onLogout()
        assertFalse(mockSession.isLoggedIn)
        assertEquals(0, gatewayCreations)

        assertEquals(AuthExecutionMode.FirebaseDevelopment, firebaseProvider.mode)
        val firebaseSession = firebaseProvider.createFirebaseSession()
        assertEquals(1, gatewayCreations)
        assertSame(firebaseSession, firebaseProvider.createAuthRepository())
        assertSame(firebaseSession, firebaseProvider.createSignUpRepository())
    }

    @Test
    fun validLoginKeepsActualUidAndProfile() = runBlocking {
        val gateway = FakeGateway().apply {
            onLogin = { _, _ -> currentUid = profile.uid; Result.success(profile) }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(AuthResult.Success, session.login(profile.email, "password123"))
        val state = session.state.value as FirebaseSessionState.Authenticated
        assertSame(profile, state.profile)
        assertEquals("real-firebase-uid", state.profile.uid)
        assertEquals(0, gateway.signOutCalls)
    }

    @Test
    fun invalidCredentialsNeverAuthenticate() = runBlocking {
        val gateway = FakeGateway().apply {
            onLogin = { _, _ -> Result.failure(IllegalStateException("The password is invalid.")) }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(AuthResult.Failure("The password is invalid."), session.login(profile.email, "wrong"))
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(1, gateway.signOutCalls)
    }

    @Test
    fun missingProfileAfterAuthClearsIncompleteSession() = runBlocking {
        val gateway = FakeGateway().apply {
            onLogin = { _, _ -> currentUid = profile.uid; Result.failure(IllegalStateException("User profile not found.")) }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(
            AuthResult.Failure("User profile not found."),
            session.login(profile.email, "password123"),
        )
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(null, gateway.currentUid)
        assertEquals(1, gateway.signOutCalls)
    }

    @Test
    fun mismatchedProfileUidIsRejectedAndCleared() = runBlocking {
        val gateway = FakeGateway().apply {
            onLogin = { _, _ -> currentUid = "different-uid"; Result.success(profile) }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(AuthResult.Failure("User profile is incomplete."), session.login(profile.email, "pw"))
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(null, gateway.currentUid)
    }

    @Test
    fun cleanupFailureNeverReportsLoginSuccess() = runBlocking {
        val gateway = FakeGateway().apply {
            onLogin = { _, _ -> currentUid = profile.uid; Result.failure(IllegalStateException("User profile not found.")) }
            signOutError = IllegalStateException("Sign out failed.")
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(
            AuthResult.Failure("Could not clear the incomplete authentication session."),
            session.login(profile.email, "pw"),
        )
        assertTrue(session.state.value is FirebaseSessionState.Error)
    }

    @Test
    fun signUpSuccessSignsOutAndReturnsToLoginState() = runBlocking {
        val gateway = FakeGateway().apply {
            onSignUp = { _, _, _ -> currentUid = profile.uid; Result.success(profile) }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(SignUpResult.Success, session.signUp(profile.nickname, profile.email, "password123"))
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(null, gateway.currentUid)
        assertEquals(1, gateway.signOutCalls)
    }

    @Test
    fun failedSignUpAndNicknameCollisionNeverAuthenticate() = runBlocking {
        val gateway = FakeGateway().apply {
            onSignUp = { _, _, _ -> Result.failure(IllegalStateException(NicknamePolicy.ERROR_TAKEN)) }
            nicknameResult = Result.success(false)
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(NicknameAvailabilityResult.Unavailable, session.checkNickname("qa_user"))
        assertEquals(
            SignUpResult.Failure(NicknamePolicy.ERROR_TAKEN),
            session.signUp(profile.nickname, profile.email, "password123"),
        )
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
    }

    @Test
    fun signUpCleanupFailureDoesNotReportSuccess() = runBlocking {
        val gateway = FakeGateway().apply {
            onSignUp = { _, _, _ -> currentUid = profile.uid; Result.success(profile) }
            signOutError = IllegalStateException("Sign out failed.")
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(
            SignUpResult.Failure("Account and profile were created, but sign-out failed. Do not sign up again; check account status."),
            session.signUp(profile.nickname, profile.email, "password123"),
        )
        assertEquals(
            FirebaseSessionState.Error("Account and profile were created, but sign-out failed. Do not sign up again; check account status."),
            session.state.value,
        )
        assertEquals(profile.uid, gateway.currentUid)
    }

    @Test
    fun failedSignUpPreservesOriginalReasonWhenSignOutAlsoFails() = runBlocking {
        val original = "Profile transaction failed. Auth account cleanup also failed. Check account status before signing up again."
        val gateway = FakeGateway().apply {
            onSignUp = { _, _, _ ->
                currentUid = profile.uid
                Result.failure(IllegalStateException(original))
            }
            signOutError = IllegalStateException("Sign out failed.")
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        val expected = "$original Sign-out also failed. Check account status before signing up again."
        assertEquals(SignUpResult.Failure(expected), session.signUp(profile.nickname, profile.email, "password123"))
        assertEquals(FirebaseSessionState.Error(expected), session.state.value)
        assertEquals(profile.uid, gateway.currentUid)
    }

    @Test
    fun failedSignUpPreservesOriginalReasonAfterSuccessfulSignOut() = runBlocking {
        val original = "Profile transaction failed."
        val gateway = FakeGateway().apply {
            onSignUp = { _, _, _ ->
                currentUid = profile.uid
                Result.failure(IllegalStateException(original))
            }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertEquals(SignUpResult.Failure(original), session.signUp(profile.nickname, profile.email, "password123"))
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(null, gateway.currentUid)
    }

    @Test
    fun restoreWithoutAuthUserShowsSignedOutWithoutProfileLookup() = runBlocking {
        val gateway = FakeGateway()
        val session = FirebaseAuthSession(gateway)
        assertEquals(FirebaseSessionState.Checking, session.state.value)

        session.restore()

        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(0, gateway.profileLookups)
    }

    @Test
    fun restoreRequiresMatchingServerProfileBeforeAuthentication() = runBlocking {
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.success(profile)
        }
        val session = FirebaseAuthSession(gateway)
        assertEquals(FirebaseSessionState.Checking, session.state.value)

        session.restore()

        assertSame(profile, (session.state.value as FirebaseSessionState.Authenticated).profile)
        assertEquals(1, gateway.profileLookups)
    }

    @Test
    fun restoreWithMissingProfileClearsAuthWithoutOpeningHome() = runBlocking {
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.success(null)
        }
        val session = FirebaseAuthSession(gateway)

        session.restore()

        assertTrue(session.state.value is FirebaseSessionState.Error)
        assertEquals(null, gateway.currentUid)
        assertEquals(1, gateway.signOutCalls)
        session.logout()
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
    }

    @Test
    fun transientRestoreErrorKeepsAuthForRetry() = runBlocking {
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.failure(IllegalStateException("Network unavailable."))
        }
        val session = FirebaseAuthSession(gateway)

        session.restore()
        assertEquals(FirebaseSessionState.Error("Network unavailable."), session.state.value)
        assertEquals(profile.uid, gateway.currentUid)
        assertEquals(0, gateway.signOutCalls)

        gateway.profileResult = Result.success(profile)
        session.restore()
        assertSame(profile, (session.state.value as FirebaseSessionState.Authenticated).profile)
    }

    @Test
    fun invalidStoredProfileOnRestoreSignsOutInsteadOfKeepingAuthForRetry() = runBlocking {
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.failure(InvalidUserProfileException(FirebaseUserProfileValidator.INVALID_POINTS))
        }
        val session = FirebaseAuthSession(gateway)

        session.restore()

        assertEquals(FirebaseSessionState.Error(FirebaseUserProfileValidator.INVALID_POINTS), session.state.value)
        assertEquals(null, gateway.currentUid)
        assertEquals(1, gateway.signOutCalls)
    }

    @Test
    fun logoutClearsProfileAndPreventsNextRestore() = runBlocking {
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.success(profile)
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        assertTrue(session.logout().isSuccess)
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(null, gateway.currentUid)
        session.restore()
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
    }

    @Test
    fun refreshProfileUsesServerValueAndFailureKeepsPriorConfirmedProfile() = runBlocking {
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.success(profile)
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()
        val refreshed = profile.copy(points = 70)
        gateway.profileResult = Result.success(refreshed)
        assertEquals(refreshed, session.refreshProfile(profile.uid).getOrThrow())
        assertEquals(70, (session.state.value as FirebaseSessionState.Authenticated).profile.points)
        gateway.profileResult = Result.failure(IllegalStateException("offline"))
        assertTrue(session.refreshProfile(profile.uid).isFailure)
        assertEquals(70, (session.state.value as FirebaseSessionState.Authenticated).profile.points)
    }

    @Test
    fun refreshProfileRejectsOtherUidAndLateResultAfterLogout() = runBlocking {
        val release = CompletableDeferred<Result<UserDto?>>()
        val gateway = FakeGateway().apply {
            currentUid = profile.uid
            profileResult = Result.success(profile)
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()
        assertTrue(session.refreshProfile("other-uid").isFailure)
        gateway.onProfileLookup = { release.await() }
        val pending = async { session.refreshProfile(profile.uid) }
        kotlinx.coroutines.yield()
        session.logout()
        release.complete(Result.success(profile.copy(points = 70)))
        assertTrue(pending.await().isFailure)
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
    }

    @Test
    fun lateLoginResultAfterLogoutCannotRestoreSession() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Result<UserDto>>()
        val gateway = FakeGateway().apply {
            onLogin = { _, _ ->
                started.complete(Unit)
                val result = release.await()
                currentUid = profile.uid
                result
            }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        val pending = async { session.login(profile.email, "password123") }
        started.await()
        session.logout()
        release.complete(Result.success(profile))

        assertEquals(AuthResult.Failure("Authentication was interrupted."), pending.await())
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
        assertEquals(null, gateway.currentUid)
    }

    @Test
    fun cancellationPropagatesAndDoesNotAuthenticate() = runBlocking {
        val gateway = FakeGateway().apply {
            onLogin = { _, _ -> throw CancellationException("cancelled") }
        }
        val session = FirebaseAuthSession(gateway)
        session.restore()

        val thrown = runCatching { session.login(profile.email, "password123") }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
        assertEquals(FirebaseSessionState.SignedOut, session.state.value)
    }

    @Test
    fun firebaseGoogleButtonReportsUnavailableWithoutLoginSuccess() {
        val viewModel = LoginViewModel(MockAuthRepository(delayMillis = 0))

        viewModel.rejectFirebaseGoogleSignIn()

        assertEquals(
            "Google sign-in is not available in Firebase development mode.",
            viewModel.uiState.value.errorMessage,
        )
    }

    private class FakeGateway : FirebaseSessionGateway {
        var currentUid: String? = null
        var profileResult: Result<UserDto?> = Result.success(null)
        var nicknameResult: Result<Boolean> = Result.success(true)
        var signOutError: Exception? = null
        var signOutCalls = 0
        var profileLookups = 0
        var onProfileLookup: (suspend () -> Result<UserDto?>)? = null
        var onLogin: suspend (String, String) -> Result<UserDto> = { _, _ ->
            Result.failure(IllegalStateException("Login not configured."))
        }
        var onSignUp: suspend (String, String, String) -> Result<UserDto> = { _, _, _ ->
            Result.failure(IllegalStateException("Sign up not configured."))
        }

        override suspend fun signInWithEmail(email: String, password: String): Result<UserDto> =
            onLogin(email, password)

        override suspend fun signUpWithEmail(
            email: String,
            password: String,
            nickname: String,
            profileImageUri: android.net.Uri?,
        ): Result<UserDto> = onSignUp(email, password, nickname)

        override suspend fun checkNickname(nickname: String): Result<Boolean> = nicknameResult

        override fun getCurrentUserId(): String? = currentUid

        override fun signOut() {
            signOutCalls++
            signOutError?.let { throw it }
            currentUid = null
        }

        override fun observeCurrentUser(): Flow<UserDto?> = flowOf(profileResult.getOrNull())

        override suspend fun getCurrentUserProfile(): Result<UserDto?> {
            profileLookups++
            return onProfileLookup?.invoke() ?: profileResult
        }
    }
}
