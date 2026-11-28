package com.example.buyorbye.ui.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navOptions
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.example.buyorbye.ui.alerts.AlertsMockData
import com.example.buyorbye.ui.alerts.AlertsScreen
import com.example.buyorbye.ui.components.ConfirmationDialog
import com.example.buyorbye.ui.detail.WishDetailRoute
import com.example.buyorbye.ui.detail.WishDetailUiState
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.follow.rememberFollowState
import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.friends.FriendsScreen
import com.example.buyorbye.ui.friends.FriendsTab
import com.example.buyorbye.ui.home.HomeFlow
import com.example.buyorbye.ui.home.HomeFeedViewModel
import com.example.buyorbye.ui.home.WishInteractionState
import com.example.buyorbye.ui.my.MyCommentsScreen
import com.example.buyorbye.ui.my.LikedScreen
import com.example.buyorbye.ui.my.MyPageMockData
import com.example.buyorbye.ui.my.MyPageScreen
import com.example.buyorbye.ui.my.HiddenWishesContent
import com.example.buyorbye.ui.my.mockHiddenEntries
import com.example.buyorbye.ui.my.OwnedCommentUiData
import com.example.buyorbye.ui.points.PointsMockData
import com.example.buyorbye.ui.points.PointsScreen
import com.example.buyorbye.ui.profile.UserProfileMockData
import com.example.buyorbye.ui.profile.UserProfileScreen
import com.example.buyorbye.ui.review.PurchaseReviewMockData
import com.example.buyorbye.ui.review.PurchaseReviewScreen
import kotlinx.coroutines.launch

internal enum class MainTab(val route: String) {
    Home("home"), Friends("friends"), Alerts("alerts"), My("my"),
}

private const val ProfileRoute = "profile/{userId}"
private const val PointsRoute = "points"
private const val ReviewRoute = "review/{myWishId}"
private const val MyCommentsRoute = "my_comments"
private const val LikedRoute = "liked"
private const val LikedDetailRoute = "liked_detail/{wishId}"
private const val MyDetailRoute = "my_detail/{wishId}"
private const val NotInterestedRoute = "not_interested"
private const val ReviewUnavailable = "Review information is unavailable."

@Composable
fun MainNavigation(
    onLogout: () -> Unit,
    onNewWishClick: () -> Unit = {},
    onWishClick: (String) -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val selectedTab = MainTab.entries.firstOrNull { it.route == currentRoute }
    var homeRootVisible by remember { mutableStateOf(true) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var requestedFriendsTab by remember { mutableStateOf<FriendsTab?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val followState = rememberFollowState(
        FriendsMockData.initialFollowingIds,
    )
    val wishInteractions = remember { WishInteractionState() }
    val homeViewModel = remember {
        HomeFeedViewModel(MockFeedRepository(), MockCommentRepository())
    }
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()

    val viewerFeed = homeState.copy(followingIds = followState.followingIds)
    androidx.compose.runtime.SideEffect { homeViewModel.updateFollowing(followState.followingIds) }
    androidx.compose.runtime.LaunchedEffect(currentRoute) {
        if (currentRoute == LikedDetailRoute) while (true) {
            homeViewModel.updateClock()
            kotlinx.coroutines.delay(60_000)
        }
    }
    val readable = homeState.allWishes.filter(viewerFeed::canRead)
    fun selectTab(tab: MainTab) {
        if (currentRoute == tab.route) return
        navController.navigate(tab.route, navOptions {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        })
    }

    fun openProfile(userId: String) {
        if (UserProfileMockData.forUserId(userId) != null) {
            navController.navigate("profile/${Uri.encode(userId)}")
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = Color.White,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (selectedTab != null && (selectedTab != MainTab.Home || homeRootVisible)) {
                MainBottomBar(selectedTab, onSelect = ::selectTab)
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MainTab.Home.route,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            composable(MainTab.Home.route) {
                HomeFlow(
                    onNewWishClick = onNewWishClick,
                    onWishClick = onWishClick,
                    onAuthorClick = ::openProfile,
                    onHomeRootChanged = { homeRootVisible = it },
                    viewModel = homeViewModel,
                    followState = followState,
                    wishInteractions = wishInteractions,
                    onReportFeedback = { message ->
                        snackbar.currentSnackbarData?.dismiss()
                        scope.launch { snackbar.showSnackbar(message) }
                    },
                )
            }
            composable(MainTab.Friends.route) {
                BackHandler(enabled = currentRoute == MainTab.Friends.route) { selectTab(MainTab.Home) }
                FriendsScreen(
                    users = FriendsMockData.users,
                    followState = followState,
                    onUserClick = ::openProfile,
                    showBottomNavigation = false,
                    requestedTab = requestedFriendsTab,
                    onRequestedTabHandled = { requestedFriendsTab = null },
                )
            }
            composable(MainTab.Alerts.route) {
                BackHandler(enabled = currentRoute == MainTab.Alerts.route) { selectTab(MainTab.Home) }
                AlertsScreen(AlertsMockData.alerts, showBottomNavigation = false)
            }
            composable(MainTab.My.route) {
                BackHandler(enabled = currentRoute == MainTab.My.route) { selectTab(MainTab.Home) }
                MyPageScreen(
                    data = MyPageMockData.sample.copy(balance = "${homeState.pointBalance} P", followingCount = followState.followingIds.size,
                        votes = MyPageMockData.sample.votes.mapNotNull { row ->
                            homeState.allWishes.find { it.id == row.feedWishId }?.let { row.copy(isAccessible = viewerFeed.canRead(it)) }
                        },
                        wishes = MyPageMockData.sample.wishes.mapNotNull { row ->
                                readable.firstOrNull { it.id == row.feedWishId }?.let { wish ->
                                    row.copy(summary = row.summary.substringBefore(" · ") + " · ${wish.commentCount} comments",
                                        imageUri = wish.photoUriStrings.firstOrNull())
                                }
                            } +
                            readable.filter { it.authorUserId == com.example.buyorbye.ui.home.MockViewerId }.map {
                                com.example.buyorbye.ui.my.MyPageWish(it.id, it.id, it.title, it.purchaseStatus.name, it.photoUriStrings.firstOrNull())
                            }),
                    showBottomNavigation = false,
                    onPointsClick = { navController.navigate(PointsRoute) },
                    onReviewClick = { myWishId ->
                        if (PurchaseReviewMockData.forMyWishId(myWishId) != null || readable.any { it.id == myWishId && it.authorUserId == com.example.buyorbye.ui.home.MockViewerId }) {
                            snackbar.currentSnackbarData?.dismiss()
                            navController.navigate("review/${Uri.encode(myWishId)}")
                        } else {
                            snackbar.currentSnackbarData?.dismiss()
                            scope.launch { snackbar.showSnackbar(ReviewUnavailable) }
                        }
                    },
                    onWishClick = { wishId ->
                        if (readable.any { it.id == wishId }) {
                            navController.navigate("my_detail/${Uri.encode(wishId)}")
                        }
                    },
                    onLogoutClick = { showLogoutDialog = true },
                    onMyCommentsClick = { navController.navigate(MyCommentsRoute) },
                    onLikedClick = { navController.navigate(LikedRoute) },
                    onNotInterestedClick = { navController.navigate(NotInterestedRoute) },
                    onFollowersClick = {
                        requestedFriendsTab = FriendsTab.Followers
                        selectTab(MainTab.Friends)
                    },
                    onFollowingClick = {
                        requestedFriendsTab = FriendsTab.Following
                        selectTab(MainTab.Friends)
                    },
                )
            }
            composable(MyDetailRoute,
                arguments = listOf(navArgument("wishId") { type = NavType.StringType })) { entry ->
                val wishId = entry.arguments?.getString("wishId").orEmpty()
                if (readable.any { it.id == wishId }) {
                    HomeFlow(
                        onNewWishClick = onNewWishClick,
                        onWishClick = onWishClick,
                        initialSelectedWishId = wishId,
                        viewModel = homeViewModel,
                        followState = followState,
                        wishInteractions = wishInteractions,
                        onDetailBack = { navController.popBackStack() },
                    )
                } else {
                    LaunchedEffect(wishId) { navController.popBackStack() }
                }
            }
            composable(MyCommentsRoute) {
                val comments = homeState.allWishes.flatMap { wish ->
                    homeState.visibleCommentsByWishId[wish.id].orEmpty()
                        .filter { it.isOwnedByCurrentUser }
                        .map { comment ->
                            OwnedCommentUiData(comment.id, wish.copy(isAccessible = viewerFeed.canRead(wish)), comment.content)
                        }
                }
                MyCommentsScreen(
                    comments = comments,
                    onBack = { navController.popBackStack() },
                    onCommentClick = { wishId ->
                        if (readable.any { it.id == wishId }) {
                            navController.navigate("my_detail/${Uri.encode(wishId)}")
                        }
                    },
                    onDelete = homeViewModel::onCommentDelete,
                    onUndoDelete = homeViewModel::onCommentUndoDelete,
                )
            }
            composable(LikedRoute) {
                LikedScreen(
                    wishes = homeState.allWishes.filter { it.id in wishInteractions.likedIds }
                        .sortedWith(compareByDescending<com.example.buyorbye.data.feed.Wish> { it.createdAt }.thenBy { it.id })
                        .map { it.copy(isAccessible = viewerFeed.canRead(it), isLikedByCurrentUser = true) },
                    referenceTime = homeState.referenceTime,
                    onBack = { navController.popBackStack() },
                    onWishClick = { wishId ->
                        if (readable.any { it.id == wishId }) {
                            navController.navigate("liked_detail/${Uri.encode(wishId)}")
                        }
                    },
                )
            }
            composable(LikedDetailRoute,
                arguments = listOf(navArgument("wishId") { type = NavType.StringType })) { entry ->
                val wishId = entry.arguments?.getString("wishId").orEmpty()
                val wish = readable.firstOrNull { it.id == wishId }
                if (wish != null) {
                    WishDetailRoute(
                        uiState = WishDetailUiState(wish,
                            homeState.visibleCommentsByWishId[wishId].orEmpty(), homeState.referenceTime),
                        onBack = { navController.popBackStack() },
                        onVote = { choice -> homeViewModel.onVote(wishId, choice) },
                        onSubmitComment = { draft -> homeViewModel.onCommentSubmit(wishId, draft) },
                        onEditComment = { id, content -> homeViewModel.onCommentEdit(wishId, id, content) },
                        onDeleteComment = { id -> homeViewModel.onCommentDelete(wishId, id) },
                        onUndoDeleteComment = homeViewModel::onCommentUndoDelete,
                        isLiked = wishId in wishInteractions.likedIds,
                        likeCount = wishInteractions.likeCount(wishId),
                        onLikeClick = { wishInteractions.toggleLiked(wishId) },
                    )
                } else {
                    LaunchedEffect(wishId) { navController.popBackStack() }
                }
            }
            composable(NotInterestedRoute) {
                HiddenWishesContent(
                    entries = viewerFeed.mockHiddenEntries(wishInteractions.hiddenIds),
                    onBack = { navController.popBackStack() },
                    onRestore = { wishInteractions.restore(it.wishId) },
                    referenceTime = homeState.referenceTime,
                )
            }
            composable(
                route = ProfileRoute,
                arguments = listOf(navArgument("userId") { type = NavType.StringType }),
            ) { entry ->
                val userId = entry.arguments?.getString("userId").orEmpty()
                val data = UserProfileMockData.forUserId(userId)
                if (data != null) {
                    UserProfileScreen(
                        data = data.copy(wishes = data.wishes.map { row ->
                            readable.firstOrNull { it.id == row.feedWishId }?.let { wish ->
                                row.copy(summary = row.summary.substringBefore(" · ") + " · ${wish.commentCount} comments")
                            } ?: row
                        }),
                        isFollowing = followState.isFollowing(userId),
                        onFollowToggle = followState::toggle,
                        onBack = { navController.popBackStack() },
                        displayFollowersCount = followState.displayFollowers(userId, data.followersCount),
                    )
                } else {
                    LaunchedEffect(userId) { navController.popBackStack() }
                }
            }
            composable(PointsRoute) {
                LaunchedEffect(Unit) { homeViewModel.updateClock() }
                PointsScreen(homeState.points.toUi(homeViewModel.uiState.value.referenceTime, java.time.ZoneId.systemDefault()), onBack = { navController.popBackStack() })
            }
            composable(
                route = ReviewRoute,
                arguments = listOf(navArgument("myWishId") { type = NavType.StringType }),
            ) { entry ->
                val myWishId = entry.arguments?.getString("myWishId").orEmpty()
                val product = PurchaseReviewMockData.forMyWishId(myWishId)
                val owned = homeState.allWishes.find { it.id == myWishId && it.authorUserId == com.example.buyorbye.ui.home.MockViewerId }
                if (owned != null) {
                    PurchaseReviewScreen(com.example.buyorbye.ui.review.PurchaseReviewProduct(owned.title,
                        "Buy ${owned.buyVotes} · Bye ${owned.byeVotes}", owned.photoUriStrings.firstOrNull()), onBack = { navController.popBackStack() },
                        initial = homeViewModel.review(owned.id), onSubmit = {
                            homeViewModel.saveReview(owned.id, it)
                            navController.popBackStack()
                        })
                } else if (product != null) {
                    PurchaseReviewScreen(product.copy(imageUri = readable.firstOrNull { wish ->
                        MyPageMockData.sample.wishes.any { it.id == myWishId && it.feedWishId == wish.id }
                    }?.photoUriStrings?.firstOrNull()), onBack = { navController.popBackStack() })
                } else {
                    LaunchedEffect(myWishId) {
                        navController.popBackStack()
                        scope.launch { snackbar.showSnackbar(ReviewUnavailable) }
                    }
                }
            }
        }
    }

    if (showLogoutDialog) {
        ConfirmationDialog(
            title = "Log out?",
            message = "Are you sure you want to log out?",
            cancelLabel = "Cancel",
            confirmLabel = "Log out",
            onCancel = { showLogoutDialog = false },
            onConfirm = { showLogoutDialog = false; wishInteractions.clear(); onLogout() },
            dialogTag = "logout_dialog",
            cancelTag = "logout_cancel",
            confirmTag = "logout_confirm",
        )
    }
}
