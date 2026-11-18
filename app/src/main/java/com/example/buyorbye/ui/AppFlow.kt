package com.example.buyorbye.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.ui.auth.AuthFlow
import com.example.buyorbye.ui.login.LoginViewModel
import com.example.buyorbye.ui.navigation.MainNavigation

internal class AppSessionViewModel : ViewModel() {
    // ViewModel survives Activity recreation, but a new app process starts at Login.
    var isLoggedIn by mutableStateOf(false)
        private set

    fun onLoginSuccess() {
        isLoggedIn = true
    }

    fun onLogout() {
        isLoggedIn = false
    }
}

@Composable
fun AppFlow(
    onGoogleLoginClick: () -> Unit = {},
    onNewWishClick: () -> Unit = {},
    onWishClick: (String) -> Unit = {},
) {
    val sessionViewModel: AppSessionViewModel = viewModel()
    val loginViewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory)

    if (!sessionViewModel.isLoggedIn) {
        AuthFlow(
            onLoginSuccess = sessionViewModel::onLoginSuccess,
            onGoogleLoginClick = onGoogleLoginClick,
            loginViewModel = loginViewModel,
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
