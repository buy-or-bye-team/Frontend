package com.example.buyorbye.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.ui.login.LoginRoute
import com.example.buyorbye.ui.login.LoginViewModel
import com.example.buyorbye.ui.signup.SignUpRoute
import com.example.buyorbye.ui.signup.SignUpViewModel

enum class AuthScreen {
    Login,
    SignUp,
}

@Composable
fun AuthFlow(
    onLoginSuccess: () -> Unit,
    onGoogleLoginClick: () -> Unit,
    loginViewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory),
    signUpViewModelFactory: ViewModelProvider.Factory = SignUpViewModel.Factory,
) {
    var currentScreen by rememberSaveable { mutableStateOf(AuthScreen.Login) }

    when (currentScreen) {
        AuthScreen.Login -> LoginRoute(
            onLoginSuccess = onLoginSuccess,
            onSignUpClick = { currentScreen = AuthScreen.SignUp },
            onGoogleLoginClick = onGoogleLoginClick,
            viewModel = loginViewModel,
        )

        AuthScreen.SignUp -> SignUpRoute(
            onBack = { currentScreen = AuthScreen.Login },
            onSignUpSuccess = { currentScreen = AuthScreen.Login },
            viewModel = viewModel(factory = signUpViewModelFactory),
        )
    }
}
