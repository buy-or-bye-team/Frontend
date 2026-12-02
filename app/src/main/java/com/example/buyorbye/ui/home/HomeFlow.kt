package com.example.buyorbye.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.ui.detail.WishDetailRoute
import com.example.buyorbye.ui.detail.WishDetailUiState
import com.example.buyorbye.ui.newwish.NewWishRoute
import com.example.buyorbye.ui.newwish.NewWishViewModel
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.follow.rememberFollowState
import com.example.buyorbye.ui.friends.FriendsMockData

@Composable
fun HomeFlow(
    onNewWishClick: () -> Unit,
    onWishClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialSelectedWishId: String? = null,
    viewModel: HomeFeedViewModel = viewModel(factory = HomeFeedViewModel.Factory),
    newWishViewModel: NewWishViewModel = viewModel(factory = NewWishViewModel.Factory),
    homeListState: LazyListState = rememberLazyListState(),
    onAuthorClick: (String) -> Unit = {},
    onHomeRootChanged: (Boolean) -> Unit = {},
    followState: FollowState = rememberFollowState(FriendsMockData.initialFollowingIds),
    wishInteractions: WishInteractionState = remember { WishInteractionState() },
    onReportFeedback: (String) -> Unit = {},
    onDetailBack: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedWishId by rememberSaveable { mutableStateOf(initialSelectedWishId) }
    var isCreatingWish by rememberSaveable { mutableStateOf(false) }
    val viewerFeed = uiState.copy(followingIds = followState.followingIds)
    androidx.compose.runtime.SideEffect { viewModel.updateFollowing(followState.followingIds) }
    LaunchedEffect(viewModel) {
        while (true) { viewModel.updateClock(); kotlinx.coroutines.delay(60_000) }
    }
    val selectedWish = selectedWishId?.let { wishId ->
        uiState.allWishes.firstOrNull { wish -> wish.id == wishId && viewerFeed.canRead(wish) }
    }
    SideEffect { onHomeRootChanged(!isCreatingWish && selectedWishId == null) }

    LaunchedEffect(selectedWishId, selectedWish) {
        if (selectedWishId != null && selectedWish == null) selectedWishId = null
    }
    if (isCreatingWish) {
        NewWishRoute(
            onBack = { isCreatingWish = false },
            onCreateWish = viewModel::onWishCreate,
            pointBalance = uiState.pointBalance,
            onWishCreated = { wishId ->
                selectedWishId = wishId
                isCreatingWish = false
                onWishClick(wishId)
            },
            modifier = modifier,
            viewModel = newWishViewModel,
        )
    } else if (selectedWishId != null && selectedWish != null) {
        val wishId = selectedWish.id
        val onBack = {
            if (onDetailBack != null) onDetailBack() else selectedWishId = null
        }
        BackHandler(onBack = onBack)
        WishDetailRoute(
            uiState = WishDetailUiState(
                wish = selectedWish,
                visibleComments = uiState.visibleCommentsByWishId[wishId].orEmpty(),
                referenceTime = uiState.referenceTime,
            ),
            onBack = onBack,
            onVote = { choice -> viewModel.onVote(wishId, choice) },
            onWishAuthorClick = { authorId ->
                val current = viewModel.uiState.value
                if (current.allWishes.any { it.id == wishId && it.authorUserId == authorId && current.canRead(it) })
                    onAuthorClick(authorId)
            },
            onCommentAuthorClick = { authorId ->
                val current = viewModel.uiState.value
                if (current.allWishes.any { it.id == wishId && current.canRead(it) } &&
                    current.visibleCommentsByWishId[wishId].orEmpty().any { it.authorUserId == authorId }) onAuthorClick(authorId)
            },
            onSubmitComment = { draft -> viewModel.onCommentSubmit(wishId, draft) },
            onEditComment = { commentId, content ->
                viewModel.onCommentEdit(wishId, commentId, content)
            },
            onDeleteComment = { commentId -> viewModel.onCommentDelete(wishId, commentId) },
            onUndoDeleteComment = viewModel::onCommentUndoDelete,
            isLiked = wishId in wishInteractions.likedIds,
            likeCount = wishInteractions.likeCount(wishId),
            onLikeClick = { wishInteractions.toggleLiked(wishId) },
            modifier = modifier,
        )
    } else {
        HomeFeedRoute(
            onNewWishClick = {
                isCreatingWish = true
                onNewWishClick()
            },
            onWishClick = { wishId ->
                if (uiState.allWishes.any { wish -> wish.id == wishId }) {
                    selectedWishId = wishId
                    onWishClick(wishId)
                }
            },
            onAuthorClick = onAuthorClick,
            modifier = modifier,
            viewModel = viewModel,
            listState = homeListState,
            followState = followState,
            wishInteractions = wishInteractions,
            onReportFeedback = onReportFeedback,
        )
    }
}
