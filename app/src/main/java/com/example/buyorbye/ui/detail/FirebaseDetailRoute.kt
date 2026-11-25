package com.example.buyorbye.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.buyorbye.data.feed.read.WishDetailReadState

@Composable
fun FirebaseDetailRoute(
    uid: String,
    wishId: String,
    viewModel: FirebaseDetailViewModel,
    onBack: () -> Unit,
    onLogout: () -> Unit,
) {
    val observed by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uid, wishId) { viewModel.bind(uid, wishId) }
    val state = if (observed.uid == uid && observed.wishId == wishId) observed
        else FirebaseDetailUiState(uid = uid, wishId = wishId)
    when (val detail = state.detail) {
        is WishDetailReadState.Content -> FirebaseWishDetailContent(
            detail.item, state.comments, onBack, onLogout, viewModel::retryComments)
        else -> Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (detail) {
                WishDetailReadState.Loading -> {
                    CircularProgressIndicator()
                    Text("Checking Wish access on the server...")
                }
                WishDetailReadState.Missing -> Text("Wish is unavailable.")
                WishDetailReadState.Restricted -> Text("This Wish is not available to you.")
                WishDetailReadState.Invalid -> Text("Wish data could not be displayed.")
                is WishDetailReadState.Error -> {
                    Text("Could not load Wish. Check your connection and try again.")
                    Button(onClick = viewModel::retry) { Text("Retry") }
                }
                else -> Unit
            }
            Button(onClick = onBack) { Text("Back to feed") }
            Button(onClick = onLogout) { Text("Log out") }
        }
    }
}
