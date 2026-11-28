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
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.data.feed.write.WishDeleteRepository
import com.example.buyorbye.data.feed.read.WishDetailReadState
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.ui.vote.FirebaseVoteViewModel
import com.example.buyorbye.ui.comment.FirebaseCommentViewModel
import com.example.buyorbye.ui.comment.FirebaseCommentUiState
import com.example.buyorbye.ui.like.FirebaseLikeViewModel
import com.example.buyorbye.ui.components.ConfirmationDialog

@Composable
fun FirebaseDetailRoute(
    uid: String,
    wishId: String,
    viewModel: FirebaseDetailViewModel,
    voteViewModel: FirebaseVoteViewModel,
    commentViewModel: FirebaseCommentViewModel,
    likeViewModel: FirebaseLikeViewModel,
    voterNickname: String,
    voterProfileUrl: String,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    deleteRepository: WishDeleteRepository,
    isSessionActive: (String) -> Boolean,
    onDeleted: () -> Unit,
) {
    val deleteViewModel: FirebaseWishDeleteViewModel = viewModel(
        key = "firebase-delete-$uid-$wishId",
        factory = FirebaseWishDeleteViewModel.factory(uid, wishId, deleteRepository),
    )
    val deletion by deleteViewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(uid, wishId, deleteViewModel) {
        onDispose {
            if (deleteRepository.authenticatedUserId != uid || !isSessionActive(uid))
                deleteViewModel.invalidate()
        }
    }
    LaunchedEffect(deleteViewModel, uid, wishId) {
        deleteViewModel.events.collect { event ->
            if (event.userId == uid && event.wishId == wishId) onDeleted()
        }
    }
    fun guardedBack() {
        when {
            deletion.phase == FirebaseWishDeletePhase.Confirming -> deleteViewModel.cancelConfirmation()
            deleteViewModel.canLeave() && commentViewModel.canLeave() -> onBack()
            else -> Unit // Keep the active server operation attached to this Detail.
        }
    }
    BackHandler { guardedBack() }
    val observed by viewModel.uiState.collectAsStateWithLifecycle()
    val voteUi by voteViewModel.state.collectAsStateWithLifecycle()
    val observedCommentUi by commentViewModel.state.collectAsStateWithLifecycle()
    val likeUi by likeViewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(viewModel, uid, wishId) {
        viewModel.bind(uid, wishId)
        onDispose { viewModel.clear() }
    }
    LaunchedEffect(uid, wishId) { commentViewModel.bind(uid, wishId) }
    val state = if (observed.uid == uid && observed.wishId == wishId) observed
        else FirebaseDetailUiState(uid = uid, wishId = wishId)
    val commentUi = if (observedCommentUi.userId == uid && observedCommentUi.wishId == wishId)
        observedCommentUi else FirebaseCommentUiState(userId = uid, wishId = wishId)
    LaunchedEffect(uid, wishId, state.comments, commentUi.expectedRead) {
        commentViewModel.acknowledgeRead(uid, wishId, state.comments)
    }
    LaunchedEffect(uid, wishId, state.detail, likeUi.wishes) {
        (state.detail as? WishDetailReadState.Content)?.item?.let {
            likeViewModel.acknowledgeRead(uid, it)
        }
    }
    fun latestItem() = viewModel.uiState.value.takeIf { it.uid == uid && it.wishId == wishId }
        ?.let { (it.detail as? WishDetailReadState.Content)?.item }
    fun commentsOpen() = latestItem()?.acceptsNewParticipation == true && isSessionActive(uid) &&
        viewModel.uiState.value.comments is CommentReadState.Content
    val open = (state.detail as? WishDetailReadState.Content)?.item?.acceptsNewParticipation == true
    LaunchedEffect(open, commentUi.phase) {
        if (!open) commentViewModel.withdrawActions()
    }
    when (val detail = state.detail) {
        is WishDetailReadState.Content -> FirebaseWishDetailContent(
            detail.item, state.comments, ::guardedBack,
            summary = if (viewModel.hasSummarySession(uid)) state.summary else DetailSummary.Hidden,
            onRequestSummary = viewModel::requestSummary,
            voteState = voteUi.forWish(wishId),
            voteEnabled = detail.item.acceptsNewParticipation && isSessionActive(uid) && voteViewModel.canVote(uid, detail.item.wish),
            onVote = { choice, comment ->
                latestItem()?.takeIf { it.acceptsNewParticipation && isSessionActive(uid) }?.let {
                    voteViewModel.submit(uid, it.wish, choice, comment, voterNickname, voterProfileUrl)
                }
            },
            onVoteReadConfirmed = { voteViewModel.acknowledgeRead(uid, detail.item.wish) },
            likeEnabled = isSessionActive(uid) && likeViewModel.canToggle(uid, detail.item),
            likeMessage = if (likeUi.userId == uid) likeUi.forWish(wishId).message else null,
            onLike = { if (isSessionActive(uid)) likeViewModel.toggle(uid, detail.item) },
            commentState = commentUi,
            commentEnabled = open && isSessionActive(uid) && state.comments is CommentReadState.Content &&
                commentViewModel.canMutate(uid, wishId),
            onCommentDraftChange = commentViewModel::onDraftChange,
            onCommentSubmit = {
                val item = latestItem()
                item != null && isSessionActive(uid) && viewModel.uiState.value.comments is CommentReadState.Content &&
                    item.acceptsNewParticipation &&
                    commentViewModel.submit(uid, wishId, voterNickname, voterProfileUrl)
            },
            onCommentStartEdit = { if (commentsOpen()) commentViewModel.startEdit(it) },
            onCommentCancelEdit = commentViewModel::cancelEdit,
            onCommentDelete = { if (commentsOpen()) commentViewModel.delete(uid, wishId, it) },
            onCommentUndo = { if (commentsOpen()) commentViewModel.restore(uid, wishId) },
            onCommentUndoExpired = commentViewModel::dismissUndo,
            onLogout = { if (commentViewModel.canLeave()) { deleteViewModel.invalidate(); onLogout() } },
            logoutEnabled = commentViewModel.canLeave(),
            onRetryComments = viewModel::retryComments,
            onDeleteWish = if (detail.item.wish.authorUserId == uid &&
                deleteRepository.authenticatedUserId == uid) {
                { deleteViewModel.requestConfirmation(detail.item.wish.authorUserId, serverConfirmed = true) }
            } else null,
            deleteEnabled = deleteViewModel.canRequest(detail.item.wish.authorUserId, serverConfirmed = true),
            deleteMessage = deletion.message)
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
            deletion.message?.let { Text(it) }
            Button(onClick = ::guardedBack,
                enabled = deleteViewModel.canLeave() && commentViewModel.canLeave()) { Text("Back to feed") }
            Button(onClick = { if (commentViewModel.canLeave()) { deleteViewModel.invalidate(); onLogout() } },
                enabled = commentViewModel.canLeave()) { Text("Log out") }
        }
    }
    if (deletion.phase == FirebaseWishDeletePhase.Confirming) {
        ConfirmationDialog(
            title = "Delete this Wish?",
            message = "This removes the Wish. Comments, votes, and uploaded images may remain.",
            cancelLabel = "Cancel",
            confirmLabel = "Delete",
            onCancel = deleteViewModel::cancelConfirmation,
            onConfirm = deleteViewModel::confirm,
            dialogTag = "firebase_wish_delete_dialog",
            cancelTag = "firebase_wish_delete_cancel",
            confirmTag = "firebase_wish_delete_confirm",
        )
    }
}
