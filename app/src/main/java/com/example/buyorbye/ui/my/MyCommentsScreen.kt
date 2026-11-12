package com.example.buyorbye.ui.my

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.Inter

data class OwnedCommentUiData(
    val commentId: String,
    val wishId: String,
    val wishTitle: String,
    val wishAuthor: String,
    val content: String,
)

@Composable
fun MyCommentsScreen(
    comments: List<OwnedCommentUiData>,
    onBack: () -> Unit,
    onCommentClick: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).testTag("my_comments_screen")) {
        MySubscreenTopBar("My comments", onBack)
        if (comments.isEmpty()) {
            Box(Modifier.fillMaxSize().testTag("my_comments_empty"), contentAlignment = Alignment.Center) {
                Text("No comments yet.", color = Color(0xFF6B7280), style = myListStyle(14))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(comments, key = { it.commentId }) { comment ->
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clickable(role = Role.Button) { onCommentClick(comment.wishId) }
                            .testTag("my_comment_${comment.commentId}")
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(comment.wishTitle, color = Color(0xFF111827),
                            style = myListStyle(14, FontWeight.Bold))
                        Text("@${comment.wishAuthor}", color = Color(0xFF6B7280), style = myListStyle(12))
                        Text(comment.content, color = Color(0xFF374151), style = myListStyle(14))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MySubscreenTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" }.testTag("my_subscreen_back"),
            contentAlignment = Alignment.Center,
        ) { Text("←", color = Color(0xFF111827), style = myListStyle(20)) }
        Text(title, color = Color(0xFF111827), style = myListStyle(18, FontWeight.Bold))
    }
}

private fun myListStyle(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = weight)
