package com.example.buyorbye.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.ui.auth.AuthFlow
import com.example.buyorbye.ui.login.LoginViewModel
import com.example.buyorbye.ui.navigation.MainNavigation

private enum class AppDestination {
    Auth,
    Home,
}

@Composable
fun AppFlow(
    onGoogleLoginClick: () -> Unit = {},
    onNewWishClick: () -> Unit = {},
    onWishClick: (String) -> Unit = {},
) {
    // Deliberately not saveable: a new app process starts at Login.
    var destination by remember { mutableStateOf(AppDestination.Auth) }
    val loginViewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory)

    when (destination) {
        AppDestination.Auth -> AuthFlow(
            onLoginSuccess = { destination = AppDestination.Home },
            onGoogleLoginClick = onGoogleLoginClick,
            loginViewModel = loginViewModel,
        )

        AppDestination.Home -> MainNavigation(
            onLogout = {
                loginViewModel.resetForLogout()
                destination = AppDestination.Auth
            },
            onNewWishClick = onNewWishClick,
            onWishClick = onWishClick,
        )
    }
}
