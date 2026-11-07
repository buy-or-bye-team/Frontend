package com.example.buyorbye.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.buyorbye.ui.auth.AuthFlow
import com.example.buyorbye.ui.home.HomeFeedRoute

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

    when (destination) {
        AppDestination.Auth -> AuthFlow(
            onLoginSuccess = { destination = AppDestination.Home },
            onGoogleLoginClick = onGoogleLoginClick,
        )

        AppDestination.Home -> HomeFeedRoute(
            onNewWishClick = onNewWishClick,
            onWishClick = onWishClick,
        )
    }
}
