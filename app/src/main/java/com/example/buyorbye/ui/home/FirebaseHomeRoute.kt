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
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.data.feed.write.WishWriteRepository
import com.example.buyorbye.data.feed.write.WishDeleteRepository
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.detail.FirebaseDetailRoute
import com.example.buyorbye.ui.detail.FirebaseDetailViewModel
import com.example.buyorbye.ui.vote.FirebaseVoteViewModel
import com.example.buyorbye.ui.comment.FirebaseCommentViewModel
import com.example.buyorbye.ui.like.FirebaseLikeViewModel
import com.example.buyorbye.ui.follow.FirebaseFollowViewModel
import com.example.buyorbye.ui.friends.FirebaseFriendsViewModel
import com.example.buyorbye.ui.friends.FirebaseFriendsRoute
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
    voteViewModel: FirebaseVoteViewModel,
    commentViewModel: FirebaseCommentViewModel,
    likeViewModel: FirebaseLikeViewModel,
    followViewModel: FirebaseFollowViewModel,
    friendsViewModel: FirebaseFriendsViewModel,
    writeRepository: WishWriteRepository,
    deleteRepository: WishDeleteRepository,
    isSessionActive: (String) -> Boolean,
    onRefreshProfile: suspend (String) -> Result<UserDto>,
    onLogout: () -> Unit,
) {
    val observed by viewModel.uiState.collectAsStateWithLifecycle()
    var showingFriends by rememberSaveable(profile.uid) { mutableStateOf(false) }
    LaunchedEffect(profile.uid, showingFriends) {
        if (showingFriends) viewModel.pause() else viewModel.resume(profile.uid)
    }
    LaunchedEffect(profile.uid) { voteViewModel.bind(profile.uid) }
    LaunchedEffect(profile.uid) { likeViewModel.bind(profile.uid) }
    LaunchedEffect(profile.uid) { followViewModel.bind(profile.uid) }
    val voteState by voteViewModel.state.collectAsStateWithLifecycle()
    val likeState by likeViewModel.state.collectAsStateWithLifecycle()
    val followState by followViewModel.state.collectAsStateWithLifecycle()
    // The old UID's Content cannot be drawn during the frame before bind runs.
    val state = if (observed.uid == profile.uid) observed else FirebaseHomeUiState(uid = profile.uid)
    LaunchedEffect(profile.uid, state.allItems, voteState.wishes) {
        state.allItems.forEach { voteViewModel.acknowledgeRead(profile.uid, it.wish) }
    }
    LaunchedEffect(profile.uid, state.allItems, likeState.wishes) {
        state.allItems.forEach { likeViewModel.acknowledgeRead(profile.uid, it) }
    }
    LaunchedEffect(profile.uid, state.followingIds, followState.targets) {
        state.followingIds?.let { followViewModel.acknowledgeRead(profile.uid, it) }
    }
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
    if (showingFriends) {
        FirebaseFriendsRoute(profile.uid, friendsViewModel, followViewModel,
            isSessionActive = isSessionActive,
            onBack = { friendsViewModel.clear(); showingFriends = false },
            onLogout = { friendsViewModel.clear(); showingFriends = false; onLogout() })
        return
    }
    if (selectedWishId != null) {
        val wishId = requireNotNull(selectedWishId)
        Box(Modifier.fillMaxSize()) {
            key(wishId) {
                FirebaseDetailRoute(profile.uid, wishId, detailViewModel,
                    voteViewModel = voteViewModel,
                    commentViewModel = commentViewModel,
                    likeViewModel = likeViewModel,
                    voterNickname = profile.nickname,
                    voterProfileUrl = profile.profileImageUrl,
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
                Text("Firebase feed · ${profile.nickname}", modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Button(onClick = { showingFriends = true }) { Text("Friends") }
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
                onVote = { wishId, choice ->
                    state.allItems.firstOrNull { it.wish.id == wishId }?.let { item ->
                        if (isSessionActive(profile.uid)) voteViewModel.submit(profile.uid,
                            item.wish, choice, nickname = profile.nickname,
                            profileUrl = profile.profileImageUrl)
                    }
                },
                onLikeClick = { wishId ->
                    state.allItems.firstOrNull { it.wish.id == wishId }?.let { item ->
                        if (isSessionActive(profile.uid)) likeViewModel.toggle(profile.uid, item)
                    }
                },
                serverFollowingIds = state.followingIds,
                serverUserId = profile.uid,
                onServerFollowClick = { targetId ->
                    if (isSessionActive(profile.uid)) followViewModel.toggle(profile.uid,
                        targetId, state.followingIds?.let { targetId in it })
                },
                followEnabledByWishId = state.allItems.associate { item -> item.wish.id to
                    (isSessionActive(profile.uid) && followViewModel.canToggle(profile.uid,
                        item.wish.authorUserId.orEmpty(),
                        state.followingIds?.let { item.wish.authorUserId in it })) },
                followMessagesByWishId = state.allItems.associate { item -> item.wish.id to
                    (if (followState.userId == profile.uid)
                        followState.forTarget(item.wish.authorUserId.orEmpty()).message else null) },
                modifier = Modifier.weight(1f),
                readOnly = true,
                allowVoteInReadOnly = true,
                voteEnabledByWishId = state.allItems.associate { it.wish.id to
                    (isSessionActive(profile.uid) && voteViewModel.canVote(profile.uid, it.wish)) },
                voteMessagesByWishId = voteState.wishes.mapValues { it.value.message },
                allowLikeInReadOnly = true,
                likeEnabledByWishId = state.allItems.associate { it.wish.id to
                    (isSessionActive(profile.uid) && likeViewModel.canToggle(profile.uid, it)) },
                likeMessagesByWishId = if (likeState.userId == profile.uid)
                    likeState.wishes.mapValues { it.value.message } else emptyMap(),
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
