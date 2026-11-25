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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.data.feed.write.WishWriteRepository
import com.example.buyorbye.data.feed.write.WishDeleteRepository
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.detail.FirebaseDetailRoute
import com.example.buyorbye.ui.detail.FirebaseDetailViewModel
import com.example.buyorbye.ui.home.HomeFeedUiState
import com.example.buyorbye.ui.newwish.FirebaseNewWishRoute
import com.example.buyorbye.ui.newwish.FirebaseNewWishViewModel
import java.time.Instant
import kotlinx.coroutines.launch

/** Firebase users enter this route, never MainNavigation's Mock destinations. */
@Composable
fun FirebaseHomeRoute(
    profile: UserDto,
    viewModel: FirebaseHomeViewModel,
    detailViewModel: FirebaseDetailViewModel,
    writeRepository: WishWriteRepository,
    deleteRepository: WishDeleteRepository,
    isSessionActive: (String) -> Boolean,
    onRefreshProfile: suspend (String) -> Result<UserDto>,
    onLogout: () -> Unit,
) {
    val observed by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(profile.uid) { viewModel.bind(profile.uid) }
    // The old UID's Content cannot be drawn during the frame before bind runs.
    val state = if (observed.uid == profile.uid) observed else FirebaseHomeUiState(uid = profile.uid)
    var sortVisible by rememberSaveable(profile.uid) { mutableStateOf(false) }
    var creatingWish by rememberSaveable(profile.uid) { mutableStateOf(false) }
    var selectedWishId by rememberSaveable(profile.uid) { mutableStateOf<String?>(null) }
    val homeListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val newWishViewModel: FirebaseNewWishViewModel = viewModel(
        key = "firebase-new-wish-${profile.uid}",
        factory = FirebaseNewWishViewModel.factory(profile.uid, writeRepository),
    )
    DisposableEffect(profile.uid, newWishViewModel) {
        onDispose {
            // Rotation keeps the same Auth UID and ViewModel; account changes invalidate old work.
            if (writeRepository.authenticatedUserId != profile.uid || !isSessionActive(profile.uid))
                newWishViewModel.invalidate()
        }
    }
    LaunchedEffect(selectedWishId) { if (selectedWishId == null) detailViewModel.clear() }
    val onBackFromDetail = { detailViewModel.clear(); selectedWishId = null }
    if (creatingWish) {
        FirebaseNewWishRoute(profile.uid, newWishViewModel,
            onBack = { creatingWish = false },
            onWishCreated = { wishId ->
                if (creatingWish && selectedWishId == null) {
                    creatingWish = false
                    selectedWishId = wishId
                    scope.launch {
                        val refreshed = onRefreshProfile(profile.uid)
                        if (refreshed.isFailure) {
                            snackbar.showSnackbar("Wish posted. Could not refresh points; try again later.")
                        }
                    }
                }
            })
        return
    }
    if (selectedWishId != null) {
        val wishId = requireNotNull(selectedWishId)
        Box(Modifier.fillMaxSize()) {
            key(wishId) {
                FirebaseDetailRoute(profile.uid, wishId, detailViewModel,
                    onBack = onBackFromDetail,
                    deleteRepository = deleteRepository,
                    isSessionActive = isSessionActive,
                    onDeleted = {
                        onBackFromDetail()
                        scope.launch { snackbar.showSnackbar("Wish deleted. Related records and images may remain.") }
                    },
                    onLogout = {
                        newWishViewModel.invalidate()
                        detailViewModel.clear(); selectedWishId = null; onLogout()
                    })
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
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
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Firebase feed · ${profile.nickname}")
                Button(onClick = { newWishViewModel.invalidate(); detailViewModel.clear(); onLogout() }) { Text("Log out") }
            }
            HomeFeedScreen(
                uiState = homeState,
                onNewWishClick = {
                    if (!creatingWish && selectedWishId == null && writeRepository.authenticatedUserId == profile.uid) {
                        newWishViewModel.prepareForOpen()
                        creatingWish = true
                    }
                },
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
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
    if (sortVisible) {
        SortBottomSheet(
            appliedSort = state.selectedSort,
            onApply = { viewModel.onSortApplied(it); sortVisible = false },
            onDismiss = { sortVisible = false },
        )
    }
}
