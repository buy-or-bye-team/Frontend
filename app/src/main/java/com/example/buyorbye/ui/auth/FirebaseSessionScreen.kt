package com.example.buyorbye.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (errorMessage == null) {
            CircularProgressIndicator()
            Text("Checking Firebase session...")
        } else {
            Text(errorMessage)
            Button(onClick = onRetry) { Text("Retry") }
            Button(onClick = onSignOut) { Text("Sign out") }
        }
    }
}
