package com.example.buyorbye.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.ui.detail.WishDetailRoute
import com.example.buyorbye.ui.detail.WishDetailUiState

@Composable
fun HomeFlow(
    onNewWishClick: () -> Unit,
    onWishClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialSelectedWishId: String? = null,
    viewModel: HomeFeedViewModel = viewModel(factory = HomeFeedViewModel.Factory),
    homeListState: LazyListState = rememberLazyListState(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedWishId by rememberSaveable { mutableStateOf(initialSelectedWishId) }
    val selectedWish = selectedWishId?.let { wishId ->
        uiState.allWishes.firstOrNull { wish -> wish.id == wishId }
    }

    LaunchedEffect(selectedWishId, selectedWish) {
        if (selectedWishId != null && selectedWish == null) selectedWishId = null
    }

    if (selectedWishId != null && selectedWish != null) {
        val wishId = selectedWish.id
        val onBack = { selectedWishId = null }
        BackHandler(onBack = onBack)
        WishDetailRoute(
            uiState = WishDetailUiState(
                wish = selectedWish,
                visibleComments = uiState.visibleCommentsByWishId[wishId].orEmpty(),
                referenceTime = uiState.referenceTime,
            ),
            onBack = onBack,
            onVote = { choice -> viewModel.onVote(wishId, choice) },
            onSubmitComment = { draft -> viewModel.onCommentSubmit(wishId, draft) },
            onEditComment = { commentId, content ->
                viewModel.onCommentEdit(wishId, commentId, content)
            },
            onDeleteComment = { commentId -> viewModel.onCommentDelete(wishId, commentId) },
            onUndoDeleteComment = viewModel::onCommentUndoDelete,
            modifier = modifier,
        )
    } else {
        HomeFeedRoute(
            onNewWishClick = onNewWishClick,
            onWishClick = { wishId ->
                if (uiState.allWishes.any { wish -> wish.id == wishId }) {
                    selectedWishId = wishId
                    onWishClick(wishId)
                }
            },
            modifier = modifier,
            viewModel = viewModel,
            listState = homeListState,
        )
    }
}
