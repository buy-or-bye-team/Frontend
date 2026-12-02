package com.example.buyorbye.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal enum class MainTab(val route: String) {
    Home("home"), Friends("friends"), Alerts("alerts"), My("my"),
}

/** Shared presentation only: each mode keeps its own destinations and repositories. */
@Composable
internal fun MainNavigationShell(
    selectedTab: MainTab?,
    showBottomBar: Boolean,
    onSelect: (MainTab) -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = Color.White,
        snackbarHost = snackbarHost,
        bottomBar = {
            if (showBottomBar && selectedTab != null) MainBottomBar(selectedTab, onSelect)
        },
        content = content,
    )
}
