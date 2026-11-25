package com.example.buyorbye.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.detail.FirebaseDetailRoute
import com.example.buyorbye.ui.detail.FirebaseDetailViewModel
import com.example.buyorbye.ui.home.HomeFeedUiState
import java.time.Instant

/** Firebase users enter this read-only root, never MainNavigation's Mock destinations. */
@Composable
fun FirebaseHomeRoute(
    profile: UserDto,
    viewModel: FirebaseHomeViewModel,
    detailViewModel: FirebaseDetailViewModel,
    onLogout: () -> Unit,
) {
    val observed by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(profile.uid) { viewModel.bind(profile.uid) }
    // The old UID's Content cannot be drawn during the frame before bind runs.
    val state = if (observed.uid == profile.uid) observed else FirebaseHomeUiState(uid = profile.uid)
    var sortVisible by rememberSaveable(profile.uid) { mutableStateOf(false) }
    var selectedWishId by rememberSaveable(profile.uid) { mutableStateOf<String?>(null) }
    val homeListState = rememberLazyListState()
    LaunchedEffect(selectedWishId) { if (selectedWishId == null) detailViewModel.clear() }
    val onBackFromDetail = { detailViewModel.clear(); selectedWishId = null }
    if (selectedWishId != null) {
        val wishId = requireNotNull(selectedWishId)
        BackHandler { onBackFromDetail() }
        key(wishId) {
            FirebaseDetailRoute(profile.uid, wishId, detailViewModel,
                onBack = onBackFromDetail,
                onLogout = { detailViewModel.clear(); selectedWishId = null; onLogout() })
        }
        return
    }
    val homeState = HomeFeedUiState(
        selectedScope = state.selectedScope,
        selectedCategory = state.selectedCategory,
        selectedSort = state.selectedSort,
        allWishes = state.allItems.map { it.wish },
        referenceTime = Instant.now(),
    )
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Firebase feed · ${profile.nickname} · Read only")
            Button(onClick = { detailViewModel.clear(); onLogout() }) { Text("Log out") }
        }
        HomeFeedScreen(
            uiState = homeState,
            onNewWishClick = null,
            onWishClick = { selectedWishId = it },
            onScopeSelected = viewModel::onScopeSelected,
            onCategorySelected = viewModel::onCategorySelected,
            onSortClick = { sortVisible = true },
            onVote = null,
            modifier = Modifier.weight(1f),
            readOnly = true,
            readMetadataByWishId = state.allItems.associate { it.wish.id to it.metadata },
            readDisplay = state.display,
            rejectedDocumentCount = state.rejectedDocumentCount,
            onRetry = viewModel::retry,
            applySafeDrawing = false,
            allowReadOnlyDetail = true,
            listState = homeListState,
        )
    }
    if (sortVisible) {
        SortBottomSheet(
            appliedSort = state.selectedSort,
            onApply = { viewModel.onSortApplied(it); sortVisible = false },
            onDismiss = { sortVisible = false },
        )
    }
}
