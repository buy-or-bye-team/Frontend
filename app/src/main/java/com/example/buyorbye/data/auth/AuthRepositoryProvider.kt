package com.example.buyorbye.data.auth

/** Creates repositories when their ViewModels are first created. */
class AuthRepositoryProvider(
    val createAuthRepository: () -> AuthRepository,
    val createSignUpRepository: () -> SignUpRepository,
    val mode: AuthExecutionMode = AuthExecutionMode.Mock,
    private val createSession: (() -> FirebaseAuthSession)? = null,
) {
    fun createFirebaseSession(): FirebaseAuthSession =
        requireNotNull(createSession) { "Firebase development mode is not selected." }()

    companion object {
        val Mock = AuthRepositoryProvider(
            createAuthRepository = { MockAuthRepository() },
            createSignUpRepository = { MockSignUpRepository() },
        )

        /** Explicit opt-in only. The gateway is created when the Firebase session is first requested. */
        fun firebaseDevelopment(
            createGateway: () -> FirebaseSessionGateway = { FirebaseAuthRepository() },
        ): AuthRepositoryProvider {
            val session by lazy(LazyThreadSafetyMode.NONE) { FirebaseAuthSession(createGateway()) }
            return AuthRepositoryProvider(
                createAuthRepository = { session },
                createSignUpRepository = { session },
                mode = AuthExecutionMode.FirebaseDevelopment,
                createSession = { session },
            )
        }
    }
}

enum class AuthExecutionMode {
    Mock,
    FirebaseDevelopment,
}
