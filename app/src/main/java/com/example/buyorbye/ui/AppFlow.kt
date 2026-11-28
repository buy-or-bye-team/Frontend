package com.example.buyorbye.ui

import android.content.pm.ApplicationInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.platform.LocalContext
import com.example.buyorbye.data.auth.AuthExecutionMode
import com.example.buyorbye.data.auth.AuthRepositoryProvider
import com.example.buyorbye.data.auth.FirebaseAuthSession
import com.example.buyorbye.data.auth.FirebaseSessionState
import com.example.buyorbye.ui.auth.AuthFlow
import com.example.buyorbye.ui.auth.FirebaseSessionStatusScreen
import com.example.buyorbye.ui.home.FirebaseHomeRoute
import com.example.buyorbye.ui.home.FirebaseHomeViewModel
import com.example.buyorbye.ui.detail.FirebaseDetailViewModel
import com.example.buyorbye.data.feed.write.FirebaseWishWriteRepository
import com.example.buyorbye.data.feed.write.FirebaseWishDeleteRepository
import com.example.buyorbye.data.feed.vote.FirebaseVoteWriteRepository
import com.example.buyorbye.data.feed.comment.FirebaseCommentWriteRepository
import com.example.buyorbye.data.feed.like.FirebaseLikeWriteRepository
import com.example.buyorbye.data.social.follow.FirebaseFollowWriteRepository
import com.example.buyorbye.ui.vote.FirebaseVoteViewModel
import com.example.buyorbye.ui.comment.FirebaseCommentViewModel
import com.example.buyorbye.ui.like.FirebaseLikeViewModel
import com.example.buyorbye.ui.follow.FirebaseFollowViewModel
import com.example.buyorbye.ui.friends.FirebaseFriendsViewModel
import com.example.buyorbye.ui.login.LoginViewModel
import com.example.buyorbye.ui.navigation.MainNavigation
import com.example.buyorbye.ui.signup.SignUpViewModel
import kotlinx.coroutines.launch

internal class AppSessionViewModel(
    val firebaseSession: FirebaseAuthSession? = null,
) : ViewModel() {
    // ViewModel survives Activity recreation, but a new app process starts at Login.
    var isLoggedIn by mutableStateOf(false)
        private set
    private var restoreStarted = false

    fun onLoginSuccess() {
        if (firebaseSession == null) isLoggedIn = true
    }

    fun onLogout() {
        if (firebaseSession == null) {
            isLoggedIn = false
        } else {
            firebaseSession.logout()
        }
    }

    fun initializeFirebaseSession() {
        if (firebaseSession == null || restoreStarted) return
        restoreStarted = true
        viewModelScope.launch { firebaseSession.restore() }
    }

    fun retryFirebaseRestore() {
        firebaseSession?.let { session -> viewModelScope.launch { session.restore() } }
    }

    companion object {
        fun factory(provider: AuthRepositoryProvider): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AppSessionViewModel(
                    firebaseSession = if (provider.mode == AuthExecutionMode.FirebaseDevelopment) {
                        provider.createFirebaseSession()
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
fun AppFlow(
    onGoogleLoginClick: () -> Unit = {},
    onNewWishClick: () -> Unit = {},
    onWishClick: (String) -> Unit = {},
    authRepositoryProvider: AuthRepositoryProvider = AuthRepositoryProvider.Mock,
) {
    val sessionViewModel: AppSessionViewModel = viewModel(factory = AppSessionViewModel.factory(authRepositoryProvider))
    val loginViewModel: LoginViewModel = viewModel(
        factory = LoginViewModel.factory {
            sessionViewModel.firebaseSession ?: authRepositoryProvider.createAuthRepository()
        },
    )

    val signUpFactory = SignUpViewModel.factory {
        sessionViewModel.firebaseSession ?: authRepositoryProvider.createSignUpRepository()
    }

    if (sessionViewModel.firebaseSession != null) {
        val application = LocalContext.current.applicationContext
        val resolver = application.contentResolver
        val isDebuggable = (application.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val firebaseWriteRepository = remember(sessionViewModel) {
            FirebaseWishWriteRepository.create(resolver, isDebuggable)
        }
        val firebaseDeleteRepository = remember(sessionViewModel) { FirebaseWishDeleteRepository() }
        val firebaseVoteRepository = remember(sessionViewModel) { FirebaseVoteWriteRepository() }
        val firebaseCommentRepository = remember(sessionViewModel) { FirebaseCommentWriteRepository() }
        val firebaseLikeRepository = remember(sessionViewModel) { FirebaseLikeWriteRepository() }
        val firebaseFollowRepository = remember(sessionViewModel) { FirebaseFollowWriteRepository() }
        LaunchedEffect(sessionViewModel) { sessionViewModel.initializeFirebaseSession() }
        val sessionState by sessionViewModel.firebaseSession.state.collectAsStateWithLifecycle()
        val firebaseHomeViewModel: FirebaseHomeViewModel = viewModel(factory = FirebaseHomeViewModel.Factory)
        val isSessionActive: (String) -> Boolean = { uid ->
            (sessionViewModel.firebaseSession.state.value as? FirebaseSessionState.Authenticated)?.profile?.uid == uid
        }
        val firebaseDetailViewModel: FirebaseDetailViewModel =
            viewModel(factory = FirebaseDetailViewModel.factory(isSessionActive))
        val firebaseVoteViewModel: FirebaseVoteViewModel = viewModel(
            factory = FirebaseVoteViewModel.factory(firebaseVoteRepository) { uid ->
                sessionViewModel.firebaseSession.refreshProfile(uid).map { Unit }
            })
        val firebaseCommentViewModel: FirebaseCommentViewModel = viewModel(
            factory = FirebaseCommentViewModel.factory(firebaseCommentRepository))
        val firebaseLikeViewModel: FirebaseLikeViewModel = viewModel(
            factory = FirebaseLikeViewModel.factory(firebaseLikeRepository))
        val firebaseFollowViewModel: FirebaseFollowViewModel = viewModel(
            factory = FirebaseFollowViewModel.factory(firebaseFollowRepository))
        val firebaseFriendsViewModel: FirebaseFriendsViewModel = viewModel(
            factory = FirebaseFriendsViewModel.Factory)
        LaunchedEffect(sessionState) {
            if (sessionState !is FirebaseSessionState.Authenticated) {
                firebaseHomeViewModel.clear()
                firebaseDetailViewModel.clear()
                firebaseVoteViewModel.clear()
                firebaseCommentViewModel.clear()
                firebaseLikeViewModel.clear()
                firebaseFollowViewModel.clear()
                firebaseFriendsViewModel.clear()
            }
        }

        when (val current = sessionState) {
            FirebaseSessionState.Checking -> FirebaseSessionStatusScreen()
            FirebaseSessionState.SignedOut -> AuthFlow(
                onLoginSuccess = sessionViewModel::onLoginSuccess,
                onGoogleLoginClick = loginViewModel::rejectFirebaseGoogleSignIn,
                loginViewModel = loginViewModel,
                signUpViewModelFactory = signUpFactory,
            )
            is FirebaseSessionState.Authenticated -> key(current.profile.uid) {
                FirebaseHomeRoute(
                    profile = current.profile,
                    viewModel = firebaseHomeViewModel,
                    detailViewModel = firebaseDetailViewModel,
                    voteViewModel = firebaseVoteViewModel,
                    commentViewModel = firebaseCommentViewModel,
                    likeViewModel = firebaseLikeViewModel,
                    followViewModel = firebaseFollowViewModel,
                    friendsViewModel = firebaseFriendsViewModel,
                    writeRepository = firebaseWriteRepository,
                    deleteRepository = firebaseDeleteRepository,
                    isSessionActive = isSessionActive,
                    onRefreshProfile = sessionViewModel.firebaseSession::refreshProfile,
                    onLogout = {
                        firebaseHomeViewModel.clear()
                        firebaseDetailViewModel.clear()
                        firebaseVoteViewModel.clear()
                        firebaseCommentViewModel.clear()
                        firebaseLikeViewModel.clear()
                        firebaseFollowViewModel.clear()
                        firebaseFriendsViewModel.clear()
                        loginViewModel.resetForLogout()
                        sessionViewModel.onLogout()
                    },
                )
            }
            is FirebaseSessionState.Error -> FirebaseSessionStatusScreen(
                errorMessage = current.message,
                onRetry = sessionViewModel::retryFirebaseRestore,
                onSignOut = sessionViewModel::onLogout,
            )
        }
    } else if (!sessionViewModel.isLoggedIn) {
        AuthFlow(
            onLoginSuccess = sessionViewModel::onLoginSuccess,
            onGoogleLoginClick = onGoogleLoginClick,
            loginViewModel = loginViewModel,
            signUpViewModelFactory = signUpFactory,
        )
    } else {
        MainNavigation(
            onLogout = {
                loginViewModel.resetForLogout()
                sessionViewModel.onLogout()
            },
            onNewWishClick = onNewWishClick,
            onWishClick = onWishClick,
        )
    }
}
