package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.read.WishFeedReadState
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.example.buyorbye.ui.friends.FriendsTab
import com.example.buyorbye.ui.home.HomeFeedUiState
import com.example.buyorbye.ui.newwish.FirebaseNewWishRoute
import com.example.buyorbye.ui.newwish.FirebaseNewWishViewModel
import com.example.buyorbye.ui.review.FirebasePurchaseReviewRoute
import com.example.buyorbye.ui.my.FirebaseMyPageRoute
import com.example.buyorbye.ui.my.FirebasePersonalDataRoute
import com.example.buyorbye.ui.my.PersonalSection
import com.example.buyorbye.ui.my.UnhideViewModel
import com.example.buyorbye.ui.alerts.AlertReadViewModel
import com.example.buyorbye.ui.alerts.FirebaseAlertsRoute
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
    var showingMy by rememberSaveable(profile.uid) { mutableStateOf(false) }
    var showingAlerts by rememberSaveable(profile.uid) { mutableStateOf(false) }
    var personalSection by rememberSaveable(profile.uid) { mutableStateOf<PersonalSection?>(null) }
    var requestedFriendsTab by rememberSaveable(profile.uid) { mutableStateOf<FriendsTab?>(null) }
    val myScreenState = rememberSaveableStateHolder()
    val unhide: UnhideViewModel = viewModel(key = "unhide-${profile.uid}", factory = UnhideViewModel.factory(profile.uid))
    DisposableEffect(unhide, profile.uid) {
        onDispose {
            if (!isSessionActive(profile.uid) || writeRepository.authenticatedUserId != profile.uid) {
                unhide.holder.endSession()
                unhide.hides.endSession()
            }
        }
    }
    val alerts: AlertReadViewModel = viewModel(key = "alerts-${profile.uid}", factory = AlertReadViewModel.factory(profile.uid))
    DisposableEffect(alerts, profile.uid) {
        onDispose { if (!alerts.active(profile.uid) || !isSessionActive(profile.uid)) alerts.actions.endSession() }
    }
    LaunchedEffect(profile.uid, showingFriends, showingMy, showingAlerts) {
        if (showingFriends || showingMy || showingAlerts) viewModel.pause() else viewModel.resume(profile.uid)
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
    var reviewId by rememberSaveable(profile.uid) { mutableStateOf<String?>(null) }
    var selectedWishId by rememberSaveable(profile.uid) { mutableStateOf<String?>(null) }
    val homeListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbar = remember(profile.uid) { SnackbarHostState() }
    var reportId by rememberSaveable(profile.uid) { mutableStateOf<String?>(null) }
    val reportTarget = reportId
    val reportVisible = reportTarget != null && state.visibleItems.any { it.wish.id == reportTarget }
    LaunchedEffect(reportTarget, reportVisible) {
        if (!reportVisible) reportId = null
    }
    if (reportTarget != null && reportVisible) {
        var reason by rememberSaveable(profile.uid, reportTarget) { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(onDismissRequest = { reportId = null },
            title = { Text("Report this wish?") },
            text = { androidx.compose.material3.OutlinedTextField(reason, { reason = it }, label = { Text("Reason") }) },
            dismissButton = { Button(onClick = { reportId = null }) { Text("Cancel") } },
            confirmButton = { Button(enabled = reason.isNotBlank(), onClick = {
                reportId = null
                if (isSessionActive(profile.uid) && viewModel.uiState.value.visibleItems.any { it.wish.id == reportTarget }) {
                    scope.launch {
                        val result = viewModel.reports.reportTarget(profile.uid, "WISH", reportTarget, reportTarget, reason)
                        if (isSessionActive(profile.uid)) snackbar.showSnackbar(
                            result.fold({ "Report submitted." }, { it.message ?: "Report failed." }))
                    }
                }
            }) { Text("Report") } })
    }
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
            backLabel = if (showingMy) "Back to My" else "Back to feed",
            requestedTab = requestedFriendsTab,
            onTabHandled = { requestedFriendsTab = null },
            onBack = { friendsViewModel.clear(); showingFriends = false; requestedFriendsTab = null },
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
    if (showingAlerts) {
        FirebaseAlertsRoute(profile.uid, alerts, isSessionActive,
            onWish = { if (isSessionActive(profile.uid)) selectedWishId = it },
            onBack = { showingAlerts = false })
        return
    }
    if (showingMy) {
        val review = reviewId
        if (review != null) {
            key(profile.uid, review) {
                FirebasePurchaseReviewRoute(profile.uid, review, isSessionActive) { reviewId = null }
            }
            return
        }
        val section = personalSection
        if (section != null) {
            FirebasePersonalDataRoute(profile.uid, section, commentViewModel, unhide.holder, unhide.hides, isSessionActive,
                onWish = { if (isSessionActive(profile.uid)) selectedWishId = it },
                onBack = { personalSection = null })
            return
        }
        FirebaseMyPageRoute(profile.uid, myScreenState,
            onBack = { showingMy = false },
            onReview = { if (isSessionActive(profile.uid)) reviewId = it },
            onWish = { if (isSessionActive(profile.uid)) selectedWishId = it },
            onFriends = { tab -> requestedFriendsTab = tab; showingFriends = true },
            onSection = { personalSection = it },
            onLogout = onLogout)
        return
    }
    val hideState by unhide.hides.state.collectAsStateWithLifecycle()
    val hidden = (state.feed as? WishFeedReadState.Content)?.hiddenWishIds
    LaunchedEffect(profile.uid, hidden) { hidden?.let(unhide.hides::acknowledge) }
    var menuId by remember(profile.uid) { mutableStateOf<String?>(null) }
    val homeState = state.homeFeed()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SignedInHomeTitle(profile.nickname, Modifier.weight(1f))
                Button(onClick = { newWishViewModel.invalidate(); detailViewModel.clear(); onLogout() }) { Text("Log out") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showingFriends = true }) { Text("People") }
                Button(onClick = { showingAlerts = true }) { Text("Alerts") }
                Button(onClick = { showingMy = true }) { Text("My") }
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
                openMenuWishId = menuId,
                onMenuClick = { menuId = it },
                onMenuDismiss = { menuId = null },
                canHide = hideState::canSubmit,
                hideMessagesByWishId = hideState.phases.mapValues { it.value.message },
                onReportClick = { id -> reportId = id; menuId = null },
                onHideClick = { id ->
                    menuId = null
                    if (isSessionActive(profile.uid) && viewModel.uiState.value.uid == profile.uid &&
                        viewModel.uiState.value.visibleItems.any { it.wish.id == id }) unhide.hides.submit(id)
                },
                onTabSelected = viewModel::onTabSelected,
                onCategorySelected = viewModel::onCategorySelected,
                onSortClick = { sortVisible = true },
                onVote = { wishId, choice ->
                    val latest = viewModel.uiState.value
                    latest.allItems.firstOrNull { it.wish.id == wishId && it.acceptsNewParticipation }?.let { item ->
                        if (latest.uid == profile.uid && isSessionActive(profile.uid)) voteViewModel.submit(profile.uid,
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
                    (it.acceptsNewParticipation && isSessionActive(profile.uid) && voteViewModel.canVote(profile.uid, it.wish)) },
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


@Composable
internal fun SignedInHomeTitle(nickname: String, modifier: Modifier = Modifier) {
    Text("Home · $nickname", modifier = modifier,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}
