package com.example.buyorbye.ui.auth

import com.example.buyorbye.ui.components.ReadStateFrame
import com.example.buyorbye.ui.components.RecoveryButton

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.model.UserDto

/** Authentication-only destination; Firebase users never enter the Mock feed or social screens. */
@Composable
fun FirebaseAuthenticatedScreen(profile: UserDto, onLogout: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Firebase authentication development mode", fontWeight = FontWeight.Bold)
        Text("Signed in as ${profile.nickname}")
        Text("UID: ${profile.uid}")
        Text("Email: ${profile.email}")
        Text("Points: ${profile.points}")
        Text("Feed and social features are unavailable in this mode.")
        Button(onClick = onLogout) { Text("Log out") }
    }
}

@Composable
fun FirebaseSessionStatusScreen(
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.White,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (errorMessage != null) Box(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) { RecoveryButton("Sign out", onSignOut) }
        },
    ) { contentPadding ->
        ReadStateFrame("Buy or Bye", if (errorMessage == null) "Checking your session…"
            else "Could not verify your account. Check your connection and try again.",
            loading = errorMessage == null, onRetry = if (errorMessage != null) onRetry else null,
            modifier = Modifier.padding(contentPadding))
    }
}
