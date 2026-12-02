package com.example.buyorbye.data.auth

import androidx.lifecycle.viewmodel.CreationExtras
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.login.LoginViewModel
import com.example.buyorbye.ui.signup.SignUpViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseAuthAdaptersTest {
    private val profile = UserDto(
        uid = "firebase-uid-123",
        email = "qa@example.test",
        nickname = "qa_user",
        profileImageUrl = "https://example.test/avatar.jpg",
        points = 100,
        createdAt = 1234L,
    )

    @Test
    fun loginMapsSuccessAndPreservesRealProfileAndRequest() = runBlocking {
        val gateway = FakeGateway().apply { loginResult = Result.success(profile) }
        val adapter = FirebaseLoginAdapter(gateway)

        assertEquals(AuthResult.Success, adapter.login("qa@example.test", "password123"))
        assertSame(profile, adapter.lastAuthenticatedUser)
        assertEquals("firebase-uid-123", adapter.lastAuthenticatedUser?.uid)
        assertEquals("qa@example.test" to "password123", gateway.loginRequest)
    }

    @Test
    fun invalidCredentialsAndMissingProfileStayFailures() = runBlocking {
        val gateway = FakeGateway().apply { loginResult = Result.success(profile) }
        val adapter = FirebaseLoginAdapter(gateway)
        assertEquals(AuthResult.Success, adapter.login("qa@example.test", "password123"))

        gateway.loginResult = Result.failure(IllegalStateException("The password is invalid."))
        assertEquals(
            AuthResult.Failure("The password is invalid."),
            adapter.login("qa@example.test", "wrong"),
        )
        assertNull(adapter.lastAuthenticatedUser)

        gateway.loginResult = Result.failure(IllegalStateException("User profile not found."))
        assertEquals(
            AuthResult.Failure("User profile not found."),
            adapter.login("qa@example.test", "password123"),
        )
        assertNull(adapter.lastAuthenticatedUser)
    }

    @Test
    fun loginDoesNotInventMissingUidOrProfileFields() = runBlocking {
        val gateway = FakeGateway().apply { loginResult = Result.success(profile.copy(uid = "")) }
        val adapter = FirebaseLoginAdapter(gateway)

        assertEquals(AuthResult.Failure("User profile is incomplete."), adapter.login("qa@example.test", "pw"))
        assertNull(adapter.lastAuthenticatedUser)

        val legacy = profile.copy(email = "", nickname = "", points = 0)
        gateway.loginResult = Result.success(legacy)
        assertEquals(AuthResult.Success, adapter.login("qa@example.test", "pw"))
        assertSame(legacy, adapter.lastAuthenticatedUser)
        assertEquals("", adapter.lastAuthenticatedUser?.nickname)
        assertEquals(0, adapter.lastAuthenticatedUser?.points)
    }

    @Test
    fun loginMapsThrownExceptionAndBlankMessageWithoutSuccess() = runBlocking {
        val gateway = FakeGateway().apply { loginException = IllegalStateException() }
        val adapter = FirebaseLoginAdapter(gateway)

        assertEquals(AuthResult.Failure("Sign in failed."), adapter.login("qa@example.test", "pw"))
        assertNull(adapter.lastAuthenticatedUser)
    }

    @Test
    fun nicknameAvailabilityDistinguishesTakenFromErrors() = runBlocking {
        val gateway = FakeGateway()
        val adapter = FirebaseSignUpAdapter(gateway)

        gateway.nicknameResult = Result.success(true)
        assertEquals(NicknameAvailabilityResult.Available, adapter.checkNickname("qa_user"))
        gateway.nicknameResult = Result.success(false)
        assertEquals(NicknameAvailabilityResult.Unavailable, adapter.checkNickname("qa_user"))
        gateway.nicknameResult = Result.failure(IllegalArgumentException(NicknamePolicy.ERROR_INVALID_CHARACTERS))
        assertEquals(
            NicknameAvailabilityResult.Failure(NicknamePolicy.ERROR_INVALID_CHARACTERS),
            adapter.checkNickname("a/b"),
        )
        assertEquals("a/b", gateway.nicknameRequest)
    }

    @Test
    fun signUpMapsSuccessAndPreservesBackendUidProfileAndWelcomePoints() = runBlocking {
        val signup = newFirebaseAccount(profile.uid, profile.email, profile.nickname, profile.profileImageUrl,
            "welcome", 1234L).user
        val gateway = FakeGateway().apply { signUpResult = Result.success(signup) }
        val adapter = FirebaseSignUpAdapter(gateway)

        assertEquals(SignUpResult.Success, adapter.signUp("qa_user", "qa@example.test", "password123"))
        assertSame(signup, adapter.lastRegisteredUser)
        assertEquals("firebase-uid-123", adapter.lastRegisteredUser?.uid)
        assertEquals(200, adapter.lastRegisteredUser?.points)
        assertEquals(Triple("qa@example.test", "password123", "qa_user"), gateway.signUpRequest)
    }

    @Test
    fun signUpPropagatesNicknameRaceAndRollbackFailure() = runBlocking {
        val gateway = FakeGateway().apply {
            signUpResult = Result.failure(IllegalStateException(NicknamePolicy.ERROR_TAKEN))
        }
        val adapter = FirebaseSignUpAdapter(gateway)

        assertEquals(
            SignUpResult.Failure(NicknamePolicy.ERROR_TAKEN),
            adapter.signUp("qa_user", "qa@example.test", "password123"),
        )
        assertNull(adapter.lastRegisteredUser)

        gateway.signUpResult = Result.failure(IllegalStateException("Profile transaction failed."))
        assertEquals(
            SignUpResult.Failure("Profile transaction failed."),
            adapter.signUp("qa_user", "qa@example.test", "password123"),
        )
        assertNull(adapter.lastRegisteredUser)
    }

    @Test
    fun signUpDoesNotInventMissingUidAndMapsUnexpectedException() = runBlocking {
        val gateway = FakeGateway().apply { signUpResult = Result.success(profile.copy(uid = "")) }
        val adapter = FirebaseSignUpAdapter(gateway)

        assertEquals(
            SignUpResult.Failure("User profile is incomplete."),
            adapter.signUp("qa_user", "qa@example.test", "password123"),
        )
        assertNull(adapter.lastRegisteredUser)

        gateway.signUpException = IllegalStateException()
        assertEquals(
            SignUpResult.Failure("Sign up failed."),
            adapter.signUp("qa_user", "qa@example.test", "password123"),
        )
    }

    @Test
    fun cancellationIsNeverMappedToAuthenticationFailure() {
        val cancellation = CancellationException("cancelled")
        val gateway = FakeGateway()
        val login = FirebaseLoginAdapter(gateway)
        val signup = FirebaseSignUpAdapter(gateway)

        gateway.loginResult = Result.failure(cancellation)
        assertSame(cancellation, runCatching { runBlocking { login.login("qa@example.test", "pw") } }.exceptionOrNull())
        gateway.signUpResult = Result.failure(cancellation)
        assertSame(
            cancellation,
            runCatching { runBlocking { signup.signUp("qa_user", "qa@example.test", "pw") } }.exceptionOrNull(),
        )
        gateway.nicknameException = cancellation
        assertSame(cancellation, runCatching { runBlocking { signup.checkNickname("qa_user") } }.exceptionOrNull())
    }

    @Test
    fun providerKeepsMockDefaultAndAcceptsAlternateRepositories() {
        val default = AuthRepositoryProvider.Mock
        assertTrue(default.createAuthRepository() is MockAuthRepository)
        assertTrue(default.createSignUpRepository() is MockSignUpRepository)
        assertNotSame(default.createAuthRepository(), default.createAuthRepository())
        assertNotSame(default.createSignUpRepository(), default.createSignUpRepository())

        val gateway = FakeGateway()
        val provider = AuthRepositoryProvider(
            createAuthRepository = { FirebaseLoginAdapter(gateway) },
            createSignUpRepository = { FirebaseSignUpAdapter(gateway) },
        )
        assertTrue(provider.createAuthRepository() is FirebaseLoginAdapter)
        assertTrue(provider.createSignUpRepository() is FirebaseSignUpAdapter)
    }

    @Test
    fun viewModelFactoriesCreateUsingInjectedRepository() {
        var loginCreations = 0
        var signupCreations = 0
        val loginRepository = MockAuthRepository(delayMillis = 0)
        val signupRepository = MockSignUpRepository(delayMillis = 0)

        val login = LoginViewModel.factory {
            loginCreations++
            loginRepository
        }.create(LoginViewModel::class.java, CreationExtras.Empty)
        val signup = SignUpViewModel.factory {
            signupCreations++
            signupRepository
        }.create(SignUpViewModel::class.java, CreationExtras.Empty)

        assertNotNull(login)
        assertNotNull(signup)
        assertEquals(1, loginCreations)
        assertEquals(1, signupCreations)
    }

    private class FakeGateway : FirebaseAuthGateway {
        var loginResult: Result<UserDto> = Result.failure(IllegalStateException("Login not configured."))
        var signUpResult: Result<UserDto> = Result.failure(IllegalStateException("Sign up not configured."))
        var nicknameResult: Result<Boolean> = Result.failure(IllegalStateException("Nickname not configured."))
        var loginException: Exception? = null
        var signUpException: Exception? = null
        var nicknameException: Exception? = null
        var loginRequest: Pair<String, String>? = null
        var signUpRequest: Triple<String, String, String>? = null
        var nicknameRequest: String? = null

        override suspend fun signInWithEmail(email: String, password: String): Result<UserDto> {
            loginRequest = email to password
            loginException?.let { throw it }
            return loginResult
        }

        override suspend fun signUpWithEmail(
            email: String,
            password: String,
            nickname: String,
            profileImageUri: android.net.Uri?,
        ): Result<UserDto> {
            signUpRequest = Triple(email, password, nickname)
            signUpException?.let { throw it }
            return signUpResult
        }

        override suspend fun checkNickname(nickname: String): Result<Boolean> {
            nicknameRequest = nickname
            nicknameException?.let { throw it }
            return nicknameResult
        }

        override fun getCurrentUserId(): String? = null

        override fun signOut() = Unit

        override fun observeCurrentUser(): Flow<UserDto?> = flowOf(null)
    }
}
