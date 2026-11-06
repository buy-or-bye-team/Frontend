package com.example.buyorbye.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.buyorbye.ui.login.LoginRoute
import com.example.buyorbye.ui.signup.SignUpRoute

enum class AuthScreen {
    Login,
    SignUp,
}

@Composable
fun AuthFlow(
    onLoginSuccess: () -> Unit,
    onGoogleLoginClick: () -> Unit,
) {
    var currentScreen by rememberSaveable { mutableStateOf(AuthScreen.Login) }

    when (currentScreen) {
        AuthScreen.Login -> LoginRoute(
            onLoginSuccess = onLoginSuccess,
            onSignUpClick = { currentScreen = AuthScreen.SignUp },
            onGoogleLoginClick = onGoogleLoginClick,
        )

        AuthScreen.SignUp -> SignUpRoute(
            onBack = { currentScreen = AuthScreen.Login },
            onSignUpSuccess = { currentScreen = AuthScreen.Login },
        )
    }
}
