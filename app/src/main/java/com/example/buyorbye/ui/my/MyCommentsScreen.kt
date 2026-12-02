package com.example.buyorbye.ui.my

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.feed.DeletedCommentSnapshot
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.votePercentages
import com.example.buyorbye.data.feed.comment.*
import kotlinx.coroutines.launch

data class OwnedCommentUiData(val commentId: String, val wish: Wish, val content: String)

@Composable
fun MyCommentsScreen(
    comments: List<OwnedCommentUiData>,
    onBack: () -> Unit,
    onCommentClick: (String) -> Unit,
    onDelete: (String, String) -> DeletedCommentSnapshot? = { _, _ -> null },
    onUndoDelete: (DeletedCommentSnapshot) -> Boolean = { false },
    serverDelete: ((OwnedCommentUiData) -> Unit)? = null,
    deleteEnabled: (OwnedCommentUiData) -> Boolean = { true },
    serverMessage: String? = null,
    undoSequence: Int? = null,
    serverUndo: () -> Unit = {},
    expireUndo: () -> Unit = {},
    deleteRestriction: (OwnedCommentUiData) -> String? = { null },
    restrictionSequence: Int? = null,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undo = rememberUpdatedState(serverUndo)
    val expire = rememberUpdatedState(expireUndo)
    LaunchedEffect(restrictionSequence) {
        if (restrictionSequence != null && restrictionSequence > 0) {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE)
        }
    }
    LaunchedEffect(undoSequence) {
        if (undoSequence != null) {
            if (snackbar.showSnackbar("Comment deleted.", "Undo", duration = SnackbarDuration.Short) ==
                SnackbarResult.ActionPerformed) undo.value() else expire.value()
        }
    }
    Scaffold(containerColor = Color.White, snackbarHost = {
        SnackbarHost(snackbar) { data -> Snackbar(data, containerColor = Color(0xFF111827),
            contentColor = Color.White, actionColor = Color.White, modifier = Modifier.testTag("my_comments_snackbar")) }
    },
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("my_comments_screen")) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            MySubscreenTopBar("My comments", onBack)
            serverMessage?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp)) }
            Text("${comments.size} comments", color = listSecondary, style = listText(12),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("my_comments_count"))
            if (comments.isEmpty()) {
                Box(Modifier.fillMaxSize().testTag("my_comments_empty"), contentAlignment = Alignment.Center) {
                    Text("No comments yet.", color = listSecondary, style = listText(14))
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    items(comments, key = { "${it.wish.id}/${it.commentId}" }) { comment ->
                        Column(Modifier.fillMaxWidth().testTag("my_comment_${comment.commentId}")
                            .padding(top = 15.dp)) {
                            Row(Modifier.fillMaxWidth().testTag("comment_product_${comment.commentId}")
                                .clickable(enabled = comment.wish.isAccessible, role = Role.Button) {
                                onCommentClick(comment.wish.id)
                            }, verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WishThumbnail(comment.wish, 28.dp)
                                Text(comment.wish.title + if (comment.wish.isAccessible) "" else " · Locked", color = listPrimary,
                                    style = listText(13, FontWeight.Medium), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                val result = comment.wish.votePercentages()
                                val resultText = if (result.buy >= result.bye) "Buy ${result.buy}%"
                                    else "Bye ${result.bye}%"
                                Text(resultText, color = Color(0xFF4B5563), style = listText(11, FontWeight.Medium),
                                    modifier = Modifier.background(Color(0xFFF3F4F6), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(comment.content, color = listPrimary, style = listText(14),
                                modifier = Modifier.fillMaxWidth().background(Color(0xFFFFE5F3), RoundedCornerShape(10.dp))
                                    .clickable(enabled = comment.wish.isAccessible, role = Role.Button) { onCommentClick(comment.wish.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("comment_bubble_${comment.commentId}"))
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().testTag("comment_footer_${comment.commentId}"),
                                verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.weight(1f))
                                Text("Delete", color = listMuted, style = listText(12, FontWeight.Medium),
                                    modifier = Modifier.clickable(enabled = comment.wish.isAccessible &&
                                        (purchaseResultDeleteMessage(comment.wish) != null || deleteEnabled(comment)), role = Role.Button) {
                                        val restriction = purchaseResultDeleteMessage(comment.wish) ?: deleteRestriction(comment)
                                        if (restriction != null) {
                                            scope.launch {
                                                snackbar.currentSnackbarData?.dismiss()
                                                snackbar.showSnackbar(restriction)
                                            }
                                            return@clickable
                                        }
                                        requestCommentDelete(comment.wish) {
                                        if (serverDelete != null) {
                                            serverDelete(comment)
                                        } else {
                                        val deleted = onDelete(comment.wish.id, comment.commentId)
                                        if (deleted != null) scope.launch {
                                            snackbar.currentSnackbarData?.dismiss()
                                            if (snackbar.showSnackbar("Comment deleted.", "Undo",
                                                    duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                                onUndoDelete(deleted)
                                            }
                                        }
                                        }
                                        }
                                    }.testTag("delete_comment_${comment.commentId}"))
                            }
                            Spacer(Modifier.height(15.dp))
                            Spacer(Modifier.fillMaxWidth().height(1.dp).background(listBorder)
                                .testTag("comment_divider_${comment.commentId}"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MySubscreenTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack)
            .semantics { contentDescription = "Back" }.testTag("my_subscreen_back"),
            contentAlignment = Alignment.Center) {
            Text("←", color = listPrimary, style = listText(20))
        }
        Text(title, color = listPrimary, style = listText(18, FontWeight.Bold))
    }
}
