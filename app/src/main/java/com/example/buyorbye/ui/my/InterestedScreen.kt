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
fun InterestedScreen(
    wishes: List<Wish>,
    referenceTime: Instant,
    onBack: () -> Unit,
    onWishClick: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).testTag("interested_screen")) {
        MySubscreenTopBar("Interested", onBack)
        Text("${wishes.size} wishes you marked as interesting", color = listSecondary,
            style = listText(12), modifier = Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp).testTag("interested_count"))
        if (wishes.isEmpty()) {
            Box(Modifier.fillMaxSize().testTag("interested_empty"), contentAlignment = Alignment.Center) {
                Text("No interested wishes yet.", color = listSecondary, style = listText(14))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("interested_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                items(wishes, key = { it.id }) { wish ->
                    WishListRow(wish, referenceTime, if (wish.localVote == null) "Vote" else "✓ Voted",
                        onAction = { onWishClick(wish.id) }, onWishClick = { onWishClick(wish.id) },
                        rowTag = "interested_wish_${wish.id}", actionTag = "interested_vote_${wish.id}")
                }
            }
        }
    }
}
