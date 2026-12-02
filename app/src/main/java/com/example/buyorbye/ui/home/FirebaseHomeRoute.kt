package com.example.buyorbye.ui.home

import com.example.buyorbye.ui.components.ReportConfirmation
import com.example.buyorbye.ui.components.USER_REPORT_REASON
import com.example.buyorbye.ui.components.visibleFeedback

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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.consumeWindowInsets
import com.example.buyorbye.ui.navigation.MainNavigationShell
import com.example.buyorbye.ui.navigation.MainTab
import com.example.buyorbye.ui.navigation.FirebaseRootNavigation
import com.example.buyorbye.ui.components.ConfirmationDialog
import com.example.buyorbye.ui.profile.FirebaseUserProfileViewModel
import com.example.buyorbye.ui.profile.FirebaseUserProfileRoute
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
    key(profile.uid) {
        FirebaseHomeSessionRoute(
            profile, viewModel, detailViewModel, voteViewModel, commentViewModel, likeViewModel,
            followViewModel, friendsViewModel, writeRepository, deleteRepository,
            isSessionActive, onRefreshProfile, onLogout,
        )
    }
}

@Composable
private fun FirebaseHomeSessionRoute(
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
    var myCanLeave by remember(profile.uid) { mutableStateOf<() -> Boolean>({ true }) }
    var selectedTab by rememberSaveable(profile.uid) { mutableStateOf(MainTab.Home) }
    var peopleReturnTab by rememberSaveable(profile.uid) { mutableStateOf(MainTab.Home) }
    val navigation = FirebaseRootNavigation(selectedTab, peopleReturnTab)
    val rootScreenState = rememberSaveableStateHolder()
    var showLogoutDialog by rememberSaveable(profile.uid) { mutableStateOf(false) }
    fun navigate(next: FirebaseRootNavigation) {
        selectedTab = next.selectedTab
        peopleReturnTab = next.peopleReturnTab
    }
    var personalSection by rememberSaveable(profile.uid) { mutableStateOf<PersonalSection?>(null) }
    var requestedFriendsTab by rememberSaveable(profile.uid) { mutableStateOf<FriendsTab?>(null) }
    val myScreenState = rememberSaveableStateHolder()
    val peopleScreenState = rememberSaveableStateHolder()
    val profileScreenState = rememberSaveableStateHolder()
    var selectedProfileId by rememberSaveable(profile.uid) { mutableStateOf<String?>(null) }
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
    LaunchedEffect(profile.uid, selectedTab) {
        if (navigation.pauseHome) viewModel.pause() else viewModel.resume(profile.uid)
    }
    LaunchedEffect(profile.uid, selectedTab, selectedProfileId) {
        if (selectedTab != MainTab.Friends || selectedProfileId != null) friendsViewModel.clear()
    }
    DisposableEffect(friendsViewModel, profile.uid) {
        onDispose { friendsViewModel.clear() }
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
        ReportConfirmation(onCancel = { reportId = null }, onConfirm = {
            reportId = null
            if (isSessionActive(profile.uid) && viewModel.uiState.value.visibleItems.any { it.wish.id == reportTarget }) {
                scope.launch {
                    val result = viewModel.reports.reportTarget(profile.uid, "WISH", reportTarget, reportTarget, USER_REPORT_REASON)
                    if (isSessionActive(profile.uid)) snackbar.showSnackbar(
                        result.fold({ "Report submitted." }, { it.message ?: "Report failed." }))
                }
            }
        })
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
    var menuId by remember(profile.uid) { mutableStateOf<String?>(null) }
    val showBottomBar = !creatingWish && selectedWishId == null && selectedProfileId == null && reviewId == null && personalSection == null
    BackHandler(enabled = showBottomBar && selectedTab != MainTab.Home) { if (myCanLeave()) navigate(navigation.back()) }
    val destination: @Composable () -> Unit = destination@{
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
            return@destination
        }
        if (selectedTab == MainTab.Friends && selectedProfileId == null && selectedWishId == null) {
            peopleScreenState.SaveableStateProvider(profile.uid) {
            FirebaseFriendsRoute(profile.uid, friendsViewModel, followViewModel,
                isSessionActive = isSessionActive,
                requestedTab = requestedFriendsTab,
                onTabHandled = { requestedFriendsTab = null },
                onBack = { navigate(navigation.back()); requestedFriendsTab = null },
                onUserClick = { if (isSessionActive(profile.uid)) selectedProfileId = it })
            }
            return@destination
        }
        if (selectedWishId != null || selectedProfileId != null) {
            val flowKey = selectedWishId?.let { "wish:$it" } ?: "profile:$selectedProfileId"
            key(profile.uid, flowKey) {
                com.example.buyorbye.ui.navigation.FirebaseAuthorNavigation(
                    profile, selectedWishId, selectedProfileId, voteViewModel, commentViewModel,
                    likeViewModel, followViewModel, deleteRepository, profileScreenState, isSessionActive,
                    onExit = { detailViewModel.clear(); selectedWishId = null; selectedProfileId = null },
                    onLogout = { newWishViewModel.invalidate(); detailViewModel.clear(); onLogout() },
                    onDeleted = { scope.launch { snackbar.showSnackbar("Wish deleted. Related records and images may remain.") } },
                )
            }
            return@destination
        }
        if (selectedTab == MainTab.Alerts) {
            FirebaseAlertsRoute(profile.uid, alerts, isSessionActive,
                onWish = { if (isSessionActive(profile.uid)) selectedWishId = it },
                onBack = { navigate(navigation.back()) })
            return@destination
        }
        if (selectedTab == MainTab.My) {
            val review = reviewId
            if (review != null) {
                key(profile.uid, review) {
                    FirebasePurchaseReviewRoute(profile.uid, review, isSessionActive) { reviewId = null }
                }
                return@destination
            }
            val section = personalSection
            if (section != null) {
                FirebasePersonalDataRoute(profile.uid, section, commentViewModel, unhide.holder, unhide.hides, isSessionActive,
                    onWish = { if (isSessionActive(profile.uid)) selectedWishId = it },
                    onBack = { personalSection = null })
                return@destination
            }
            FirebaseMyPageRoute(profile.uid, myScreenState,
                onBack = { if (myCanLeave()) navigate(navigation.back()) },
                onReview = { if (isSessionActive(profile.uid) && myCanLeave()) reviewId = it },
                onWish = { if (isSessionActive(profile.uid) && myCanLeave()) selectedWishId = it },
                onFriends = { tab -> if (myCanLeave()) { requestedFriendsTab = tab; navigate(navigation.peopleFromMy()) } },
                onSection = { if (myCanLeave()) personalSection = it },
                onLogout = { if (myCanLeave()) showLogoutDialog = true },
                deleteRepository = deleteRepository, sessionActive = isSessionActive,
                onCanLeaveChanged = { myCanLeave = it })
            return@destination
        }
        val hideState by unhide.hides.state.collectAsStateWithLifecycle()
        val hidden = (state.feed as? WishFeedReadState.Content)?.hiddenWishIds
        LaunchedEffect(profile.uid, hidden) { hidden?.let(unhide.hides::acknowledge) }
        val homeState = state.homeFeed()
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                HomeFeedScreen(
                    uiState = homeState,
                    onNewWishClick = {
                        if (!creatingWish && selectedWishId == null && writeRepository.authenticatedUserId == profile.uid) {
                            newWishViewModel.prepareForOpen()
                            creatingWish = true
                        }
                    },
                    onWishClick = { selectedWishId = it },
                    allowAuthorProfile = true,
                    onAuthorClick = { author ->
                        if (isSessionActive(profile.uid) && com.example.buyorbye.ui.navigation.commentAuthorUid(author) != null &&
                            viewModel.uiState.value.visibleItems.any { it.wish.authorUserId == author }) selectedProfileId = author
                    },
                    openMenuWishId = menuId,
                    onMenuClick = { menuId = it },
                    onMenuDismiss = { menuId = null },
                    canHide = hideState::canSubmit,
                    hideMessagesByWishId = hideState.phases.filterValues { it == com.example.buyorbye.ui.my.HidePhase.Failed || it == com.example.buyorbye.ui.my.HidePhase.Unknown }.mapValues { it.value.message },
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
                                item.wish, choice, nickname = profile.nickname)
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
                            followState.forTarget(item.wish.authorUserId.orEmpty()).visibleFeedback() else null) },
                    modifier = Modifier.weight(1f),
                    readOnly = true,
                    allowVoteInReadOnly = true,
                    voteEnabledByWishId = state.allItems.associate { it.wish.id to
                        (it.acceptsNewParticipation && isSessionActive(profile.uid) && voteViewModel.canVote(profile.uid, it.wish)) },
                    voteMessagesByWishId = voteState.wishes.mapValues { it.value.visibleFeedback() },
                    allowLikeInReadOnly = true,
                    likeEnabledByWishId = state.allItems.associate { it.wish.id to
                        (isSessionActive(profile.uid) && likeViewModel.canToggle(profile.uid, it)) },
                    likeMessagesByWishId = if (likeState.userId == profile.uid)
                        likeState.wishes.mapValues { it.value.visibleFeedback() } else emptyMap(),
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
    }
    MainNavigationShell(
        selectedTab = selectedTab,
        showBottomBar = showBottomBar,
        onSelect = { tab ->
            if (isSessionActive(profile.uid) && myCanLeave() && tab != selectedTab) {
                requestedFriendsTab = null
                sortVisible = false
                menuId = null
                reportId = null
                navigate(navigation.select(tab))
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            rootScreenState.SaveableStateProvider(selectedTab) { destination() }
        }
    }
    if (showLogoutDialog) {
        ConfirmationDialog(
            title = "Log out?", message = "Are you sure you want to log out?",
            cancelLabel = "Cancel", confirmLabel = "Log out",
            onCancel = { showLogoutDialog = false },
            onConfirm = { showLogoutDialog = false; newWishViewModel.invalidate(); detailViewModel.clear(); onLogout() },
            dialogTag = "logout_dialog", cancelTag = "logout_cancel", confirmTag = "logout_confirm",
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
