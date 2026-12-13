package com.example.buyorbye.ui.my

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.feed.Wish
import java.time.Instant

@Composable
fun LikedScreen(
    wishes: List<Wish>,
    referenceTime: Instant,
    onBack: () -> Unit,
    onWishClick: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).testTag("liked_screen")) {
        MySubscreenTopBar("Liked", onBack)
        Text("${wishes.size} wishes you hearted", color = listSecondary,
            style = listText(12), modifier = Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp).testTag("liked_count"))
        if (wishes.isEmpty()) {
            Box(Modifier.fillMaxSize().testTag("liked_empty"), contentAlignment = Alignment.Center) {
                Text("No liked wishes yet.", color = listSecondary, style = listText(14))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("liked_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                items(wishes, key = { it.id }) { wish ->
                    WishListRow(wish, referenceTime, if (!wish.isAccessible) "Locked" else if (wish.localVote == null) "Vote" else "✓ Voted",
                        onAction = { if (wish.isAccessible) onWishClick(wish.id) }, actionEnabled = wish.isAccessible,
                        onWishClick = if (wish.isAccessible) ({ onWishClick(wish.id) }) else null,
                        rowTag = "liked_wish_${wish.id}", actionTag = "liked_vote_${wish.id}")
                }
            }
        }
    }
}
