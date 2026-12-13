package com.example.buyorbye.ui.home

import com.example.buyorbye.ui.components.ReportConfirmation
import com.example.buyorbye.ui.components.USER_REPORT_REASON
import com.example.buyorbye.ui.components.EmptyMessageStyle
import com.example.buyorbye.ui.components.RecoveryButton

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.follow.rememberFollowState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.read.WishReadMetadata
import com.example.buyorbye.ui.theme.Inter
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.components.ConfirmationDialog

private val HomeBackground = Color(0xFFFFFFFF)
private val PrimaryText = Color(0xFF111827)
private val SecondaryText = Color(0xFF4B5563)
private val BorderColor = Color(0xFFD1D5DB)
private val ChipBackground = Color(0xFFF3F4F6)
private val PinkAccent = Color(0xFFFF008C)

@Composable
fun HomeFeedRoute(
    onNewWishClick: () -> Unit,
    onWishClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeFeedViewModel = viewModel(factory = HomeFeedViewModel.Factory),
    listState: LazyListState = rememberLazyListState(),
    onAuthorClick: (String) -> Unit = {},
    followState: FollowState = rememberFollowState(FriendsMockData.initialFollowingIds),
    wishInteractions: WishInteractionState = WishInteractionState(),
    onReportFeedback: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSortSheetVisible by rememberSaveable { mutableStateOf(false) }
    var openMenuWishId by rememberSaveable { mutableStateOf<String?>(null) }
    var reportWishId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) openMenuWishId = null
        }
    }

    HomeFeedScreen(
        uiState = uiState.copy(followingIds = followState.followingIds, reportedUserIds = wishInteractions.reportedUserIds),
        onNewWishClick = onNewWishClick,
        onWishClick = onWishClick,
        onAuthorClick = onAuthorClick,
        onTabSelected = viewModel::onTabSelected,
        onCategorySelected = viewModel::onCategorySelected,
        onSortClick = { isSortSheetVisible = true },
        onVote = viewModel::onVote,
        modifier = modifier,
        listState = listState,
        followState = followState,
        wishInteractions = wishInteractions,
        openMenuWishId = openMenuWishId,
        onMenuClick = { id -> openMenuWishId = if (openMenuWishId == id) null else id },
        onMenuDismiss = { openMenuWishId = null },
        onLikeClick = wishInteractions::toggleLiked,
        onHideClick = { id -> wishInteractions.hide(id); openMenuWishId = null },
        onReportClick = { id -> reportWishId = id; openMenuWishId = null },
    )

    reportWishId?.let { id ->
        ReportConfirmation(onCancel = { reportWishId = null }, mock = true, onConfirm = {
            val wish = viewModel.uiState.value.allWishes.firstOrNull { it.id == id }
            val result = wish?.let { wishInteractions.report(it, USER_REPORT_REASON) }
            reportWishId = null
            onReportFeedback(result?.fold({ "Mock report submitted." }, { it.message ?: "Report failed." })
                ?: "This wish is no longer available.")
        })
    }

    if (isSortSheetVisible) {
        SortBottomSheet(
            appliedSort = uiState.selectedSort,
            onApply = { sort ->
                viewModel.onSortApplied(sort)
                isSortSheetVisible = false
            },
            onDismiss = { isSortSheetVisible = false },
        )
    }
}

@Composable
fun HomeFeedScreen(
    uiState: HomeFeedUiState,
    onNewWishClick: (() -> Unit)?,
    onWishClick: ((String) -> Unit)?,
    onTabSelected: (HomeTab) -> Unit,
    onCategorySelected: (FeedCategoryFilter) -> Unit,
    onSortClick: () -> Unit,
    onVote: ((String, VoteChoice) -> Unit)?,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onAuthorClick: (String) -> Unit = {},
    followState: FollowState = FollowState(emptySet()),
    wishInteractions: WishInteractionState = WishInteractionState(),
    openMenuWishId: String? = null,
    onMenuClick: (String) -> Unit = {},
    onMenuDismiss: () -> Unit = {},
    onLikeClick: (String) -> Unit = {},
    onHideClick: (String) -> Unit = {},
    onReportClick: ((String) -> Unit)? = null,
    readOnly: Boolean = false,
    allowAuthorProfile: Boolean = false,
    readMetadataByWishId: Map<String, WishReadMetadata> = emptyMap(),
    readDisplay: FirebaseHomeDisplay? = null,
    rejectedDocumentCount: Int = 0,
    onRetry: (() -> Unit)? = null,
    applySafeDrawing: Boolean = true,
    allowReadOnlyDetail: Boolean = false,
    allowVoteInReadOnly: Boolean = false,
    voteEnabledByWishId: Map<String, Boolean> = emptyMap(),
    voteMessagesByWishId: Map<String, String?> = emptyMap(),
    allowLikeInReadOnly: Boolean = false,
    likeEnabledByWishId: Map<String, Boolean> = emptyMap(),
    likeMessagesByWishId: Map<String, String?> = emptyMap(),
    serverFollowingIds: Set<String>? = null,
    serverUserId: String? = null,
    onServerFollowClick: ((String) -> Unit)? = null,
    followEnabledByWishId: Map<String, Boolean> = emptyMap(),
    followMessagesByWishId: Map<String, String?> = emptyMap(),
    hideMessagesByWishId: Map<String, String> = emptyMap(),
    canHide: ((String) -> Boolean)? = null,
) {
    require(if (readOnly) (onVote == null || allowVoteInReadOnly) &&
        (allowReadOnlyDetail == (onWishClick != null))
        else onNewWishClick != null && onWishClick != null && onVote != null)
    val noFollowing = uiState.selectedTab == HomeTab.Following && uiState.followingIds.isEmpty()
    val visibleWishes = if (readOnly) uiState.visibleWishes
        else uiState.visibleWishes.filterNot { it.id in wishInteractions.hiddenIds ||
            com.example.buyorbye.data.social.isByReportedAuthor(it.authorUserId, uiState.viewerId, wishInteractions.reportedUserIds) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HomeBackground)
            .then(if (applySafeDrawing) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier),
    ) {
        HomeAppBar(onNewWishClick = onNewWishClick, readOnly = readOnly)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val headerSizes = remember { mutableStateMapOf<String, Int>() }
        val warning = readOnly && rejectedDocumentCount > 0 && readDisplay != FirebaseHomeDisplay.AllInvalid
        val headerKeys = listOf("scope", "category", "sort") + if (warning) listOf("warning") else emptyList()
        val feedPadding = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 16.dp)
        val feedItemSpacing = 10.dp
        val density = LocalDensity.current
        val verticalPaddingPx = with(density) {
            feedPadding.calculateTopPadding().roundToPx() + feedPadding.calculateBottomPadding().roundToPx()
        }
        val gapsPx = with(density) { feedItemSpacing.roundToPx() } * headerKeys.size
        val emptyHeightPx = (constraints.maxHeight - verticalPaddingPx - gapsPx -
            headerKeys.sumOf { headerSizes[it] ?: 0 }).coerceAtLeast(0)
        val emptyHeight = with(density) { emptyHeightPx.toDp() }
        fun measured(key: String) = Modifier.onSizeChanged { headerSizes[key] = it.height }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("wish_feed"),
            contentPadding = feedPadding,
            verticalArrangement = Arrangement.spacedBy(feedItemSpacing),
        ) {
            item(key = "scope") { Box(measured("scope")) { ScopeFilterRow(uiState.selectedTab, onTabSelected) } }
            item(key = "category") { Box(measured("category")) { CategoryFilterRow(uiState.selectedCategory, onCategorySelected) } }
            item(key = "sort") {
                Box(measured("sort")) { SortRow(uiState.selectedSort, visibleWishes.size, onSortClick) }
            }
            if (readOnly && rejectedDocumentCount > 0 && readDisplay != FirebaseHomeDisplay.AllInvalid) {
                item(key = "read_warning") { Box(measured("warning")) { Text("Some wishes could not be displayed.", color = SecondaryText) } }
            }
            if (readOnly && readDisplay != FirebaseHomeDisplay.Content) {
                item(key = "read_status") {
                    val successfulEmpty = readDisplay == FirebaseHomeDisplay.Empty || readDisplay == FirebaseHomeDisplay.FilterEmpty
                    Column(
                        modifier = if (successfulEmpty) Modifier.fillMaxWidth().heightIn(min = emptyHeight).testTag("home_empty_region")
                            else Modifier.fillMaxWidth().padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = if (successfulEmpty) Arrangement.Center else Arrangement.spacedBy(12.dp),
                    ) {
                        when (readDisplay) {
                            FirebaseHomeDisplay.Loading -> {
                                CircularProgressIndicator(color = PrimaryText)
                                Text("Loading wishes…", color = SecondaryText, style = EmptyMessageStyle)
                            }
                            FirebaseHomeDisplay.Error -> {
                                Text("Could not load the feed. Check your connection and try again.", color = SecondaryText, style = EmptyMessageStyle)
                                if (onRetry != null) RecoveryButton("Retry", onRetry)
                            }
                            FirebaseHomeDisplay.AllInvalid -> Text("Feed data could not be displayed.", color = SecondaryText)
                            FirebaseHomeDisplay.FilterEmpty -> Text(if (noFollowing) "Follow people to see their wishes here." else "No wishes match this filter.", color = SecondaryText, style = EmptyMessageStyle, modifier = Modifier.testTag("home_empty_text"))
                            FirebaseHomeDisplay.Empty -> Text(if (noFollowing) "Follow people to see their wishes here." else "No accessible wishes yet.", color = SecondaryText, style = EmptyMessageStyle, modifier = Modifier.testTag("home_empty_text"))
                            else -> Unit
                        }
                    }
                }
            } else if (visibleWishes.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth().heightIn(min = emptyHeight).testTag("home_empty_region"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (noFollowing) "Follow people to see their wishes here." else stringResource(R.string.home_empty_feed),
                            modifier = Modifier.testTag("home_empty_text"),
                            color = SecondaryText,
                            style = TextStyle(
                                fontFamily = Inter,
                                fontWeight = FontWeight.Normal,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                            ),
                        )
                    }
                }
            } else {
                items(
                    items = visibleWishes,
                    key = { wish -> wish.id },
                ) { wish ->
                    WishCard(
                        wish = wish,
                        referenceTime = uiState.referenceTime,
                        onClick = { onWishClick?.invoke(wish.id) },
                        onAuthorClick = onAuthorClick,
                        onVote = { choice -> onVote?.invoke(wish.id, choice) },
                        isFollowing = wish.authorUserId?.let { authorId ->
                            if (readOnly) authorId in (serverFollowingIds ?: emptySet())
                            else followState.isFollowing(authorId) } == true,
                        isLiked = wish.id in wishInteractions.likedIds,
                        likeCount = wishInteractions.likeCount(wish.id),
                        menuExpanded = openMenuWishId == wish.id,
                        onFollowToggle = { wish.authorUserId?.let { authorId ->
                            if (readOnly) onServerFollowClick?.invoke(authorId)
                            else followState.toggle(authorId) } },
                        onMenuClick = { onMenuClick(wish.id) },
                        onMenuDismiss = onMenuDismiss,
                        onLikeClick = { onLikeClick(wish.id) },
                        onHideClick = { onHideClick(wish.id) },
                        allowServerHide = readOnly && canHide != null,
                        hideEnabled = canHide?.invoke(wish.id) ?: !readOnly,
                        hideMessage = hideMessagesByWishId[wish.id],
                        onReportClick = { onReportClick?.invoke(wish.id) },
                        allowServerReport = readOnly && onReportClick != null,
                        readOnly = readOnly,
                        allowAuthorProfile = allowAuthorProfile,
                        readMetadata = readMetadataByWishId[wish.id],
                        allowReadOnlyDetail = allowReadOnlyDetail,
                        voteEnabled = !wish.authorUserId.isNullOrBlank() && wish.authorUserId != uiState.viewerId &&
                            (!readOnly || voteEnabledByWishId[wish.id] == true),
                        voteMessage = if (readOnly) voteMessagesByWishId[wish.id] else null,
                        allowLikeInReadOnly = allowLikeInReadOnly,
                        likeEnabled = if (readOnly) likeEnabledByWishId[wish.id] == true else true,
                        likeMessage = if (readOnly) likeMessagesByWishId[wish.id] else null,
                        allowFollowInReadOnly = readOnly && serverFollowingIds != null &&
                            onServerFollowClick != null && wish.authorUserId != serverUserId,
                        followEnabled = if (readOnly) followEnabledByWishId[wish.id] == true else true,
                        followMessage = if (readOnly) followMessagesByWishId[wish.id] else null,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun HomeAppBar(onNewWishClick: (() -> Unit)?, readOnly: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            color = PrimaryText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
            ),
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (readOnly && onNewWishClick == null) "Read only" else stringResource(R.string.home_new_wish),
            color = PinkAccent,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 18.sp,
            ),
            modifier = Modifier
                .then(if (onNewWishClick == null) Modifier else Modifier.clickable { onNewWishClick() })
                .padding(horizontal = 4.dp, vertical = 8.dp)
                .testTag("new_wish"),
        )
    }
}

@Composable
private fun ScopeFilterRow(
    selectedTab: HomeTab,
    onTabSelected: (HomeTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HomeTab.entries.forEach { scope ->
            val selected = scope == selectedTab
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .background(
                        color = if (selected) PrimaryText else ChipBackground,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onTabSelected(scope) },
                    )
                    .padding(horizontal = 16.dp)
                    .testTag("scope_${scope.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = scope.name,
                    color = if (selected) Color.White else SecondaryText,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(
    selectedCategory: FeedCategoryFilter,
    onCategorySelected: (FeedCategoryFilter) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("category_row"),
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = FeedCategoryFilter.entries,
            key = { category -> category.name },
        ) { category ->
            val selected = category == selectedCategory
            Box(
                modifier = Modifier
                    .height(29.dp)
                    .background(
                        color = if (selected) Color.Black else Color.White,
                        shape = RoundedCornerShape(15.dp),
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) Color.Black else BorderColor,
                        shape = RoundedCornerShape(15.dp),
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onCategorySelected(category) },
                    )
                    .padding(horizontal = 13.dp)
                    .testTag("category_${category.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = category.label(),
                    color = if (selected) Color.White else SecondaryText,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SortRow(
    selectedSort: FeedSortOption,
    resultCount: Int,
    onSortClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .height(31.dp)
                .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
                .clickable(onClick = onSortClick)
                .padding(horizontal = 10.dp)
                .testTag("sort_button"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_sort_format, selectedSort.label()),
                color = PrimaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                ),
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = pluralStringResource(
                R.plurals.home_wish_count,
                resultCount,
                resultCount,
            ),
            color = SecondaryText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
            modifier = Modifier.testTag("wish_count"),
        )
    }
}

@Composable
private fun FeedCategoryFilter.label(): String = stringResource(
    when (this) {
        FeedCategoryFilter.All -> R.string.category_all
        FeedCategoryFilter.Electronics -> R.string.category_electronics
        FeedCategoryFilter.Beauty -> R.string.category_beauty
        FeedCategoryFilter.Fashion -> R.string.category_fashion
        FeedCategoryFilter.Home -> R.string.category_home
        FeedCategoryFilter.Food -> R.string.category_food
        FeedCategoryFilter.Hobby -> R.string.category_hobby
        FeedCategoryFilter.Other -> R.string.category_other
    },
)
