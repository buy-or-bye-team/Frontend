package com.example.buyorbye.ui.detail

import com.example.buyorbye.ui.home.MockViewerId
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.DeletedCommentSnapshot
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.WishComment
import com.example.buyorbye.data.feed.formatUsdPrice
import com.example.buyorbye.data.feed.votePercentages
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadMetadata
import com.example.buyorbye.ui.home.formatReadPrice
import com.example.buyorbye.ui.vote.FirebaseVoteWishState
import com.example.buyorbye.ui.vote.FirebaseVotePhase
import com.example.buyorbye.ui.comment.FirebaseCommentUiState
import com.example.buyorbye.ui.components.VotedChip
import com.example.buyorbye.ui.components.WishLikeButton
import com.example.buyorbye.ui.components.WishEngagementMeta
import com.example.buyorbye.ui.components.voteButtonPresentation
import com.example.buyorbye.ui.theme.Inter
import coil3.compose.AsyncImage
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val DetailText = Color(0xFF111827)
private val DetailSecondaryText = Color(0xFF4B5563)
private val OwnerText = Color(0xFF6B7280)
private val PlaceholderText = Color(0xFF9CA3AF)
private val ProductBackground = Color(0xFFE5E7EB)
private val InputBackground = Color(0xFFF3F4F6)
private val SummaryBackground = Color(0xFFF9FAFB)
private val DetailBorder = Color(0xFFD1D5DB)
private val CommentMenuText = Color(0xFF374151)
private val BuyPink = Color(0xFFFF008C)
private val ByeBlack = Color(0xFF000000)
private val DeadlineBackground = Color(0xFFFEE2E2)
private val DeadlineText = Color(0xFFB91C1C)
private val CategoryBackground = Color(0xFFEEF2FF)
private val CategoryText = Color(0xFF4338CA)

private const val COMMENT_ITEMS_START_INDEX = 8

data class WishDetailUiState(
    val wish: Wish,
    val visibleComments: List<WishComment>,
    val referenceTime: Instant,
)

@Composable
fun WishDetailRoute(
    uiState: WishDetailUiState,
    onBack: () -> Unit,
    onVote: (VoteChoice) -> Unit,
    onSubmitComment: (String) -> Boolean,
    onEditComment: (String, String) -> Boolean = { _, _ -> false },
    onDeleteComment: (String) -> DeletedCommentSnapshot? = { null },
    onUndoDeleteComment: (DeletedCommentSnapshot) -> Boolean = { false },
    isLiked: Boolean = false,
    likeCount: Int = 0,
    onLikeClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var commentDraft by rememberSaveable(uiState.wish.id) { mutableStateOf("") }
    var draftBeforeEditing by rememberSaveable(uiState.wish.id) { mutableStateOf("") }
    var editingCommentId by rememberSaveable(uiState.wish.id) { mutableStateOf<String?>(null) }
    var shouldScrollToNewComment by remember(uiState.wish.id) { mutableStateOf(false) }
    var isSubmitting by remember(uiState.wish.id) { mutableStateOf(false) }
    var focusEditRequest by remember(uiState.wish.id) { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val inputFocusRequester = remember(uiState.wish.id) { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val editingComment = editingCommentId?.let { id ->
        uiState.visibleComments.firstOrNull { comment ->
            comment.id == id && comment.isOwnedByCurrentUser && comment.wishId == uiState.wish.id
        }
    }
    val trimmedDraft = commentDraft.trim()
    val canSubmitComment = uiState.wish.purchaseStatus == com.example.buyorbye.data.feed.PurchaseStatus.Voting && trimmedDraft.isNotEmpty() &&
        !isSubmitting &&
        (editingCommentId == null || editingComment?.content?.trim() != trimmedDraft)

    LaunchedEffect(editingCommentId, editingComment, uiState.wish.id) {
        if (editingCommentId != null && editingComment == null) {
            editingCommentId = null
            commentDraft = draftBeforeEditing
            draftBeforeEditing = ""
        }
    }

    LaunchedEffect(focusEditRequest) {
        if (focusEditRequest > 0) {
            inputFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(uiState.visibleComments.size, shouldScrollToNewComment) {
        if (shouldScrollToNewComment && uiState.visibleComments.isNotEmpty()) {
            listState.animateScrollToItem(
                COMMENT_ITEMS_START_INDEX + uiState.visibleComments.lastIndex,
            )
            shouldScrollToNewComment = false
        }
    }

    WishDetailScreen(
        uiState = uiState,
        commentDraft = commentDraft,
        onCommentDraftChange = { commentDraft = it },
        onSubmitComment = {
            if (!canSubmitComment) {
                false
            } else {
                isSubmitting = true
                val submitted = editingCommentId?.let { commentId ->
                    onEditComment(commentId, commentDraft)
                } ?: onSubmitComment(commentDraft)
                isSubmitting = false
                if (submitted) {
                    commentDraft = ""
                    draftBeforeEditing = ""
                    if (editingCommentId == null) shouldScrollToNewComment = true
                    editingCommentId = null
                }
                submitted
            }
        },
        isCommentSubmitEnabled = canSubmitComment,
        isEditingComment = editingCommentId != null,
        inputFocusRequester = inputFocusRequester,
        onStartEditingComment = { comment ->
            if (editingCommentId == null) draftBeforeEditing = commentDraft
            editingCommentId = comment.id
            commentDraft = comment.content
            focusEditRequest++
        },
        onCancelEditingComment = {
            editingCommentId = null
            commentDraft = draftBeforeEditing
            draftBeforeEditing = ""
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        },
        onDeleteComment = onDeleteComment,
        onUndoDeleteComment = onUndoDeleteComment,
        onBack = onBack,
        onVote = onVote,
        isLiked = isLiked,
        likeCount = likeCount,
        onLikeClick = onLikeClick,
        listState = listState,
        modifier = modifier,
    )
}

@Composable
fun WishDetailScreen(
    uiState: WishDetailUiState,
    commentDraft: String,
    onCommentDraftChange: (String) -> Unit,
    onSubmitComment: () -> Boolean,
    onBack: () -> Unit,
    onVote: (VoteChoice) -> Unit,
    isCommentSubmitEnabled: Boolean = commentDraft.isNotBlank(),
    isEditingComment: Boolean = false,
    inputFocusRequester: FocusRequester = remember { FocusRequester() },
    onStartEditingComment: (WishComment) -> Unit = {},
    onCancelEditingComment: () -> Unit = {},
    onDeleteComment: (String) -> DeletedCommentSnapshot? = { null },
    onUndoDeleteComment: (DeletedCommentSnapshot) -> Boolean = { false },
    isLiked: Boolean = false,
    likeCount: Int = 0,
    onLikeClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedMessage = stringResource(R.string.comment_deleted_message)
    val undoAction = stringResource(R.string.undo_action)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
                ),
            ),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.White,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = { WishDetailAppBar(onBack = onBack) },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                CommentInputBar(
                    inputEnabled = uiState.wish.purchaseStatus == com.example.buyorbye.data.feed.PurchaseStatus.Voting,
                    value = commentDraft,
                    onValueChange = onCommentDraftChange,
                    onSubmit = onSubmitComment,
                    submitEnabled = isCommentSubmitEnabled,
                    isEditing = isEditingComment,
                    onCancelEditing = onCancelEditingComment,
                    focusRequester = inputFocusRequester,
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom),
                    ),
                )
            },
        ) { innerPadding ->
            WishDetailBody(
                uiState = uiState,
                onVote = onVote,
                isLiked = isLiked,
                likeCount = likeCount,
                onLikeClick = onLikeClick,
                onEditComment = onStartEditingComment,
                onDeleteComment = delete@{ comment ->
                    val deleted = onDeleteComment(comment.id) ?: return@delete
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result = snackbarHostState.showSnackbar(
                            message = deletedMessage,
                            actionLabel = undoAction,
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            onUndoDeleteComment(deleted)
                        }
                    }
                },
                listState = listState,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun WishDetailAppBar(onBack: () -> Unit) {
    val backDescription = stringResource(R.string.back_action)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onBack)
                .semantics {
                    contentDescription = backDescription
                    role = Role.Button
                }
                .testTag("detail_back"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "←",
                color = Color(0xFF1F2937),
                fontSize = 22.sp,
                fontFamily = Inter,
            )
        }
        Text(
            text = stringResource(R.string.detail_title),
            color = DetailText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
            ),
        )
    }
}

/** Firebase Detail keeps the hardened read list as the only displayed comment source. */
@Composable
fun FirebaseWishDetailContent(
    item: WishReadItem,
    comments: CommentReadState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onRetryComments: () -> Unit,
    summary: DetailSummary = DetailSummary.Hidden,
    onRequestSummary: () -> Unit = {},
    onDeleteWish: (() -> Unit)? = null,
    deleteEnabled: Boolean = false,
    deleteMessage: String? = null,
    voteState: FirebaseVoteWishState = FirebaseVoteWishState(),
    voteEnabled: Boolean = false,
    onVote: (VoteChoice, String) -> Unit = { _, _ -> },
    onVoteReadConfirmed: () -> Unit = {},
    commentState: FirebaseCommentUiState = FirebaseCommentUiState(),
    commentEnabled: Boolean = false,
    onCommentDraftChange: (String) -> Unit = {},
    onCommentSubmit: () -> Boolean = { false },
    onCommentStartEdit: (WishComment) -> Unit = {},
    onCommentCancelEdit: () -> Unit = {},
    onCommentDelete: (WishComment) -> Unit = {},
    onCommentUndo: () -> Unit = {},
    onCommentUndoExpired: () -> Unit = {},
    logoutEnabled: Boolean = true,
    likeEnabled: Boolean = false,
    likeMessage: String? = null,
    onLike: () -> Unit = {},
) {
    val wish = item.wish
    val snackbarHostState = remember { SnackbarHostState() }
    val inputFocusRequester = remember { FocusRequester() }
    var lastShownDelete by remember(wish.id) { mutableStateOf(0) }
    val deletedMessage = stringResource(R.string.comment_deleted_message)
    val undoAction = stringResource(R.string.undo_action)
    LaunchedEffect(item.acceptsNewParticipation, commentState.deleteSequence, commentState.undoSnapshot?.commentId) {
        if (item.acceptsNewParticipation && commentState.undoSnapshot != null && commentState.deleteSequence > lastShownDelete) {
            lastShownDelete = commentState.deleteSequence
            val result = snackbarHostState.showSnackbar(deletedMessage, undoAction,
                duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) onCommentUndo()
            else onCommentUndoExpired()
        }
    }
    var voteCommentDraft by rememberSaveable(wish.id) { mutableStateOf("") }
    var lastCompletedVote by remember(wish.id) { mutableStateOf(voteState.completedSequence) }
    LaunchedEffect(voteState.completedSequence, wish.localVote) {
        if (voteState.completedSequence > lastCompletedVote) {
            voteCommentDraft = ""
            lastCompletedVote = voteState.completedSequence
        }
        if (voteState.phase == FirebaseVotePhase.Success) onVoteReadConfirmed()
    }
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.weight(1f)) { WishDetailAppBar(onBack) }
            if (onDeleteWish != null) {
                Button(onClick = onDeleteWish, enabled = deleteEnabled,
                    modifier = Modifier.testTag("firebase_wish_delete")) { Text("Delete") }
            }
            Button(onClick = onLogout, enabled = logoutEnabled) { Text("Log out") }
        }
        Text("Like this Wish, comment below, or add one with your vote.",
            color = DetailSecondaryText, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (deleteMessage != null) Text(deleteMessage, color = DetailSecondaryText,
            fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        likeMessage?.let { Text(it, color = DetailSecondaryText,
            fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()
            .testTag("firebase_detail_body"),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "product") {
                ProductImage(wish, item.metadata.isLiked == true, item.metadata.likeCount ?: 0,
                    onLikeClick = onLike, readOnly = true, readMetadata = item.metadata,
                    allowLikeInReadOnly = true, likeEnabled = likeEnabled)
            }
            item(key = "owner") { OwnerAndCategoryRow(wish, item.metadata.authorProfileUrl) }
            item(key = "wish_info") { WishInformation(wish, readOnly = true) }
            if (wish.cardVariant == com.example.buyorbye.data.feed.WishCardVariant.AccentContrast)
                item(key = "urgent") { Text("Urgent", color = DeadlineText) }
            if (wish.description.isNotBlank()) item(key = "description") {
                Text(wish.description, color = DetailSecondaryText)
            }
            item(key = "deadline") { DeadlineBanner(wish.endsAt, Instant.now()) }
            item(key = "vote_results") { VoteResultSection(wish) }
            item(key = "vote_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = voteCommentDraft,
                        onValueChange = { voteCommentDraft = it },
                        label = { Text("Optional comment with your vote") },
                        supportingText = { Text("Tap Buy or Bye to submit both in one transaction.") },
                        enabled = voteEnabled,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("firebase_vote_comment"),
                    )
                    VoteActionButtons(selectedVote = wish.localVote,
                        onVote = { onVote(it, voteCommentDraft) }, enabled = voteEnabled)
                    if (voteState.phase == FirebaseVotePhase.Submitting)
                        Text("Submitting vote...", color = DetailSecondaryText)
                    voteState.message?.let { Text(it, color = DetailSecondaryText,
                        modifier = Modifier.testTag("firebase_vote_status")) }
                }
            }
            if (item.metadata.status != null || summary != DetailSummary.Hidden) item(key = "metadata") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item.metadata.status?.let { Text("Status: ${it.name}", color = DetailSecondaryText) }
                    if (item.metadata.status == com.example.buyorbye.data.feed.read.WishReadStatus.Bought ||
                        item.metadata.status == com.example.buyorbye.data.feed.read.WishReadStatus.NotBought) {
                        item.metadata.satisfactionRating?.takeIf { it > 0f }?.let { Text("Rating: $it / 5") }
                        item.metadata.purchaseReview?.let { Text(it) }
                    }
                    if (summary != DetailSummary.Hidden) {
                        Text(stringResource(R.string.detail_comment_summary), color = DetailText,
                            style = detailSectionTitleStyle())
                        when (summary) {
                            DetailSummary.Loading -> Text("Summarizing comments…", color = DetailSecondaryText)
                            DetailSummary.Empty -> Text(com.example.buyorbye.data.feed.EMPTY_COMMENT_SUMMARY)
                            is DetailSummary.Success -> Text(summary.text, color = DetailSecondaryText)
                            is DetailSummary.Error -> {
                                Text(summary.reason.userMessage, color = DetailSecondaryText)
                                Button(onClick = onRequestSummary) { Text("Retry summary") }
                            }
                            DetailSummary.Available -> Button(onClick = onRequestSummary) { Text("Summarize comments") }
                            DetailSummary.Hidden -> Unit
                        }
                    }
                }
            }
            item(key = "comments_title") {
                Text(stringResource(R.string.detail_comments_title, wish.commentCount),
                    color = DetailText, style = detailSectionTitleStyle())
            }
            commentState.message?.let { message -> item(key = "comment_status") {
                Text(message, color = DetailSecondaryText,
                    modifier = Modifier.testTag("firebase_comment_status"))
            } }
            when (comments) {
                CommentReadState.Loading -> item(key = "comments_loading") {
                    Text("Checking comments on the server...", color = DetailSecondaryText)
                }
                is CommentReadState.Error -> item(key = "comments_error") {
                    Column {
                        Text("Comments unavailable.", color = DetailSecondaryText)
                        Button(onClick = onRetryComments) { Text("Retry comments") }
                    }
                }
                is CommentReadState.Content -> {
                    if (comments.rejectedDocumentCount > 0) item(key = "comments_warning") {
                        Text("Some comments could not be displayed.", color = DetailSecondaryText)
                    }
                    if (comments.items.isEmpty() && comments.rejectedDocumentCount == 0)
                        item(key = "comments_empty") {
                        Text("No comments yet.", color = DetailSecondaryText)
                    }
                    items(comments.items, key = { it.comment.id }) { readComment ->
                        Column {
                            CommentItem(readComment.comment,
                                onEdit = { onCommentStartEdit(readComment.comment) },
                                onDelete = { onCommentDelete(readComment.comment) },
                                readOnly = !commentEnabled,
                                authorProfileUrl = readComment.authorProfileUrl)
                            val postedAt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
                                .withZone(ZoneId.systemDefault())
                                .format(Instant.ofEpochMilli(readComment.createdAtMillis))
                            Text("${readComment.voteChoice?.name ?: "No vote"} · $postedAt",
                                color = OwnerText, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        CommentInputBar(
            value = commentState.draft,
            onValueChange = onCommentDraftChange,
            onSubmit = onCommentSubmit,
            inputEnabled = commentEnabled && item.acceptsNewParticipation,
            submitEnabled = commentEnabled && item.acceptsNewParticipation &&
                commentState.draft.trim().isNotEmpty() &&
                (commentState.editingCommentId == null ||
                    commentState.draft.trim() != commentState.draftBeforeEdit.trim()),
            isEditing = commentState.editingCommentId != null,
            onCancelEditing = onCommentCancelEdit,
            focusRequester = inputFocusRequester,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars
                .union(WindowInsets.ime).only(WindowInsetsSides.Bottom)),
        )
    }
    SnackbarHost(snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
    }
}

@Composable
private fun WishDetailBody(
    uiState: WishDetailUiState,
    onVote: (VoteChoice) -> Unit,
    isLiked: Boolean,
    likeCount: Int,
    onLikeClick: () -> Unit,
    onEditComment: (WishComment) -> Unit,
    onDeleteComment: (WishComment) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val wish = uiState.wish
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("detail_body"),
        contentPadding = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "product") { ProductImage(wish, isLiked, likeCount, onLikeClick) }
        item(key = "owner") { OwnerAndCategoryRow(wish = wish) }
        item(key = "wish_info") { WishInformation(wish = wish) }
        item(key = "deadline") {
            DeadlineBanner(
                endsAt = wish.endsAt,
                referenceTime = uiState.referenceTime,
            )
        }
        item(key = "vote_results") { VoteResultSection(wish = wish) }
        item(key = "vote_actions") {
            VoteActionButtons(
                selectedVote = wish.localVote,
                enabled = wish.openForVoting(uiState.referenceTime) && !wish.authorUserId.isNullOrBlank() && wish.authorUserId != MockViewerId,
                onVote = onVote,
            )
        }
        item(key = "summary") { CommentSummaryPlaceholder() }
        item(key = "comments_title") {
            Text(
                text = stringResource(R.string.detail_comments_title, wish.commentCount),
                color = DetailText,
                style = detailSectionTitleStyle(),
                modifier = Modifier.testTag("detail_comments_title"),
            )
        }
        items(
            items = uiState.visibleComments,
            key = { comment -> comment.id },
        ) { comment ->
            CommentItem(
                comment = comment,
                readOnly = wish.purchaseStatus != com.example.buyorbye.data.feed.PurchaseStatus.Voting,
                onEdit = { onEditComment(comment) },
                onDelete = { onDeleteComment(comment) },
            )
        }
    }
}

@Composable
private fun ProductImage(wish: Wish, isLiked: Boolean, likeCount: Int, onLikeClick: () -> Unit,
                         readOnly: Boolean = false, readMetadata: WishReadMetadata? = null,
                         allowLikeInReadOnly: Boolean = false, likeEnabled: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ProductBackground)
            .testTag("detail_product_image"),
        contentAlignment = Alignment.Center,
    ) {
        val photos = wish.photoUriStrings.takeIf { wish.isAccessible }.orEmpty()
        key(wish.id, photos) {
            if (photos.size > 1) {
                val pager = rememberPagerState(pageCount = { photos.size })
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().testTag("detail_image_pager")) { page ->
                    com.example.buyorbye.ui.my.WishImage(photos[page], Modifier.fillMaxSize())
                }
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        .testTag("detail_image_page")
                        .semantics { contentDescription = "Image ${pager.currentPage + 1} of ${photos.size}" },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    photos.indices.forEach { index ->
                        Box(Modifier.size(6.dp).background(
                            if (index == pager.currentPage) Color(0xFFFF008C) else Color(0xFF9CA3AF),
                            CircleShape).testTag("detail_image_dot_$index")
                            .semantics { selected = index == pager.currentPage })
                    }
                }
            } else {
                com.example.buyorbye.ui.my.WishImage(photos.firstOrNull(), Modifier.fillMaxSize())
            }
        }
        if (readOnly && allowLikeInReadOnly && readMetadata?.isLiked != null &&
            readMetadata.likeCount != null) {
            WishLikeButton(wish.title, readMetadata.isLiked, readMetadata.likeCount,
                onLikeClick, "detail_like_${wish.id}",
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                enabled = likeEnabled)
        } else if (readOnly) {
            Text(
                readMetadata?.likeCount?.let { count ->
                    if (readMetadata.isLiked == true) "Liked · $count" else "Likes · $count"
                } ?: "Likes unavailable",
                modifier = Modifier.align(Alignment.BottomEnd)
                    .background(Color.White.copy(alpha = 0.94f), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                color = DetailSecondaryText,
            )
        } else WishLikeButton(
            wishTitle = wish.title,
            liked = isLiked,
            count = likeCount,
            onClick = onLikeClick,
            tag = "detail_like_${wish.id}",
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
        )
    }
}

@Composable
private fun OwnerAndCategoryRow(wish: Wish, authorProfileUrl: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var avatarFailed by remember(authorProfileUrl) { mutableStateOf(false) }
        if (authorProfileUrl != null && !avatarFailed) {
            AsyncImage(model = authorProfileUrl, contentDescription = null,
                modifier = Modifier.size(24.dp).clip(CircleShape),
                contentScale = ContentScale.Crop, onError = { avatarFailed = true })
        } else {
            Image(
                painter = painterResource(R.drawable.ic_signup_default_avatar),
                contentDescription = null,
                modifier = Modifier.size(24.dp).clip(CircleShape),
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = if (wish.scope == FeedScope.Friends)
                stringResource(R.string.wish_author_scope, wish.authorNickname, stringResource(R.string.visibility_followers))
            else "@${wish.authorNickname}",
            color = OwnerText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = wish.category.detailLabel(),
            color = CategoryText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            modifier = Modifier
                .background(CategoryBackground, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("detail_category"),
        )
    }
}

@Composable
private fun WishInformation(wish: Wish, readOnly: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = wish.title,
            color = DetailText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 25.sp,
            ),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (readOnly) formatReadPrice(wish.priceMinorUnits, wish.currencyCode)
                    else formatUsdPrice(wish.priceMinorUnits),
                color = OwnerText,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.width(12.dp))
            WishEngagementMeta(
                commentCount = wish.commentCount,
                totalVotes = wish.buyVotes + wish.byeVotes,
                modifier = Modifier.weight(1f).testTag("detail_engagement_meta"),
                commentsTag = "detail_comment_count",
                separatorTag = "detail_meta_separator",
                votesTag = "detail_total_votes",
            )
        }
    }
}

@Composable
private fun DeadlineBanner(endsAt: Instant?, referenceTime: Instant) {
    val noEndTime = endsAt == null
    val remainingLabel: String
    val dateLabel: String
    if (endsAt == null) {
        remainingLabel = stringResource(R.string.detail_no_end_time)
        dateLabel = stringResource(R.string.detail_no_end_explanation)
    } else {
        val absoluteDeadline = remember(endsAt) {
            DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
                .withZone(ZoneId.systemDefault())
                .format(endsAt)
        }
        val remainingMinutes = Duration.between(referenceTime, endsAt).toMinutes()
        remainingLabel = if (remainingMinutes <= 0) {
            stringResource(R.string.detail_voting_ended_label)
        } else {
            stringResource(
                R.string.detail_voting_remaining,
                remainingTimeLabel(remainingMinutes),
            )
        }
        dateLabel = stringResource(R.string.detail_voting_date, absoluteDeadline)
    }
    val label = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(remainingLabel) }
        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(dateLabel) }
    }
    Text(
        text = label,
        color = if (noEndTime) DetailSecondaryText else DeadlineText,
        style = TextStyle(
            fontFamily = Inter,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (noEndTime) SummaryBackground else DeadlineBackground,
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("detail_deadline"),
    )
}

@Composable
private fun VoteResultSection(wish: Wish) {
    val percentages = wish.votePercentages()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        wish.localVote?.let { vote ->
            VotedChip(vote, modifier = Modifier.testTag("detail_voted"))
        }
        Row(Modifier.fillMaxWidth()) {
            VoteResultLabel(
                title = stringResource(R.string.wish_buy_percentage, percentages.buy),
                votes = wish.buyVotes,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            VoteResultLabel(
                title = stringResource(R.string.wish_bye_percentage, percentages.bye),
                votes = wish.byeVotes,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        VoteResultBar(
            buyVotes = wish.buyVotes,
            byeVotes = wish.byeVotes,
            buyPercentage = percentages.buy,
            byePercentage = percentages.bye,
        )
    }
}

@Composable
private fun VoteResultLabel(
    title: String,
    votes: Int,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            color = DetailText,
            textAlign = textAlign,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                lineHeight = 17.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = pluralStringResource(R.plurals.detail_vote_count, votes, votes),
            color = OwnerText,
            textAlign = textAlign,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun VoteResultBar(
    buyVotes: Int,
    byeVotes: Int,
    buyPercentage: Int,
    byePercentage: Int,
) {
    val totalVotes = buyVotes.toLong() + byeVotes.toLong()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(ProductBackground)
            .semantics {
                contentDescription = "Buy $buyPercentage percent, Bye $byePercentage percent"
            }
            .testTag("detail_vote_bar"),
    ) {
        if (totalVotes > 0) {
            if (buyVotes > 0) {
                Spacer(
                    modifier = Modifier
                        .weight(buyVotes.toFloat())
                        .fillMaxHeight()
                        .background(BuyPink),
                )
            }
            if (byeVotes > 0) {
                Spacer(
                    modifier = Modifier
                        .weight(byeVotes.toFloat())
                        .fillMaxHeight()
                        .background(ByeBlack),
                )
            }
        }
    }
}

@Composable
private fun VoteActionButtons(
    selectedVote: VoteChoice?,
    onVote: (VoteChoice) -> Unit,
    enabled: Boolean = true,
) {
    val buyPresentation = voteButtonPresentation(VoteChoice.Buy, selectedVote)
    val byePresentation = voteButtonPresentation(VoteChoice.Bye, selectedVote)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DetailVoteButton(
            text = buyPresentation.label,
            containerColor = buyPresentation.containerColor,
            contentColor = buyPresentation.contentColor,
            selected = buyPresentation.selected,
            onClick = { onVote(VoteChoice.Buy) },
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_vote_buy"),
        )
        DetailVoteButton(
            text = byePresentation.label,
            containerColor = byePresentation.containerColor,
            contentColor = byePresentation.contentColor,
            selected = byePresentation.selected,
            onClick = { onVote(VoteChoice.Bye) },
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_vote_bye"),
        )
    }
}

@Composable
private fun DetailVoteButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(47.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 8.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 20.sp,
            ),
        )
    }
}

@Composable
private fun CommentSummaryPlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.detail_comment_summary),
            color = DetailText,
            style = detailSectionTitleStyle(),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 87.dp)
                .background(SummaryBackground, RoundedCornerShape(10.dp))
                .border(1.dp, DetailBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("detail_comment_summary"),
        ) {
            Text(
                text = stringResource(R.string.detail_comment_summary_placeholder),
                color = PlaceholderText,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                ),
            )
        }
    }
}

@Composable
private fun CommentItem(
    comment: WishComment,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    readOnly: Boolean = false,
    authorProfileUrl: String? = null,
) {
    var menuExpanded by rememberSaveable(comment.id) { mutableStateOf(false) }
    var menuRequested by rememberSaveable(comment.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(menuRequested, imeBottom) {
        if (menuRequested && imeBottom == 0) {
            menuExpanded = true
            menuRequested = false
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_comment_${comment.id}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        var avatarFailed by remember(authorProfileUrl) { mutableStateOf(false) }
        if (authorProfileUrl != null && !avatarFailed) {
            AsyncImage(model = authorProfileUrl, contentDescription = null,
                modifier = Modifier.size(32.dp).clip(CircleShape),
                contentScale = ContentScale.Crop, onError = { avatarFailed = true })
        } else {
            Image(
                painter = painterResource(R.drawable.ic_signup_default_avatar),
                contentDescription = null,
                modifier = Modifier.size(32.dp).clip(CircleShape),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "@${comment.authorNickname}",
                color = DetailText,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
            )
            Text(
                text = comment.content,
                color = DetailSecondaryText,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                ),
            )
        }
        if (comment.isOwnedByCurrentUser && !readOnly) {
            Box {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        menuRequested = true
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("comment_menu_${comment.id}"),
                ) {
                    Text(
                        text = "⋮",
                        color = DetailSecondaryText,
                        fontFamily = Inter,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        modifier = Modifier.semantics {
                            contentDescription = "Comment options"
                        },
                    )
                }
                if (menuExpanded) {
                    CompactCommentMenu(
                        commentId = comment.id,
                        onDismiss = { menuExpanded = false },
                        onEdit = {
                            menuExpanded = false
                            onEdit()
                        },
                        onDelete = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactCommentMenu(
    commentId: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val positionProvider = remember(imeBottom) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val x = (anchorBounds.right - popupContentSize.width)
                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val visibleBottom = (windowSize.height - imeBottom).coerceAtLeast(0)
                val y = if (anchorBounds.bottom + popupContentSize.height <= visibleBottom) {
                    anchorBounds.bottom
                } else {
                    (anchorBounds.top - popupContentSize.height).coerceAtLeast(0)
                }
                return IntOffset(x, y)
            }
        }
    }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            clippingEnabled = true,
        ),
    ) {
        Surface(
            modifier = Modifier
                .width(108.dp)
                .testTag("comment_menu_popup_$commentId"),
            shape = RoundedCornerShape(8.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 3.dp,
            border = BorderStroke(1.dp, ProductBackground),
        ) {
            Column {
                CommentMenuAction(
                    text = stringResource(R.string.comment_edit),
                    onClick = onEdit,
                    modifier = Modifier.testTag("comment_edit_$commentId"),
                )
                HorizontalDivider(
                    modifier = Modifier.testTag("comment_menu_divider_$commentId"),
                    thickness = 1.dp,
                    color = ProductBackground,
                )
                CommentMenuAction(
                    text = stringResource(R.string.comment_delete),
                    onClick = onDelete,
                    modifier = Modifier.testTag("comment_delete_$commentId"),
                )
            }
        }
    }
}

@Composable
private fun CommentMenuAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            color = CommentMenuText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        )
    }
}

@Composable
private fun CommentInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Boolean,
    submitEnabled: Boolean,
    isEditing: Boolean,
    onCancelEditing: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    inputEnabled: Boolean = true,
) {
    val focusManager = LocalFocusManager.current
    val inputDescription = stringResource(R.string.detail_write_comment)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White)
            .drawBehind {
                drawLine(
                    color = ProductBackground,
                    start = Offset.Zero,
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        if (isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, bottom = 6.dp)
                    .testTag("comment_editing_status"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.editing_comment_status),
                    color = DetailSecondaryText,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                )
                Text(
                    text = stringResource(R.string.cancel_action),
                    color = BuyPink,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onCancelEditing)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("edit_comment_cancel"),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(InputBackground, RoundedCornerShape(24.dp))
                .padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = inputEnabled,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = inputDescription }
                    .testTag("detail_comment_input"),
                singleLine = true,
                textStyle = TextStyle(
                    color = DetailText,
                    fontFamily = Inter,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = { if (submitEnabled) submitComment(onSubmit, focusManager) },
                ),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = stringResource(R.string.detail_write_comment),
                                color = PlaceholderText,
                                style = TextStyle(
                                    fontFamily = Inter,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                ),
                            )
                        }
                        innerTextField()
                    }
                },
            )
            IconButton(
                onClick = { submitComment(onSubmit, focusManager) },
                enabled = submitEnabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_send_comment"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_send_comment),
                    contentDescription = stringResource(
                        if (isEditing) R.string.save_comment else R.string.send_comment,
                    ),
                    tint = if (submitEnabled) BuyPink else PlaceholderText,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

private fun submitComment(onSubmit: () -> Boolean, focusManager: FocusManager) {
    if (onSubmit()) focusManager.clearFocus()
}


@Composable
private fun WishCategory.detailLabel(): String = stringResource(
    when (this) {
        WishCategory.Electronics -> R.string.category_electronics
        WishCategory.Beauty -> R.string.category_beauty
        WishCategory.Fashion -> R.string.category_fashion
        WishCategory.Home -> R.string.category_home
        WishCategory.Food -> R.string.category_food
        WishCategory.Hobby -> R.string.category_hobby
        WishCategory.Other -> R.string.category_other
    },
)

private fun remainingTimeLabel(remainingMinutes: Long): String {
    val days = remainingMinutes / (24 * 60)
    val hours = (remainingMinutes % (24 * 60)) / 60
    val minutes = remainingMinutes % 60
    return when {
        days > 0 && hours > 0 -> "${days}d ${hours}h"
        days > 0 -> "${days}d"
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}

private fun detailSectionTitleStyle() = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.Bold,
    fontSize = 15.sp,
    lineHeight = 19.sp,
)
