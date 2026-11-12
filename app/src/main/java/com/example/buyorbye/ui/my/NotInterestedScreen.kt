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
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun NotInterestedScreen(
    wishes: List<Wish>,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    referenceTime: Instant = Instant.now(),
) {
    Column(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).testTag("not_interested_screen")) {
        MySubscreenTopBar("Not interested", onBack)
        Text("These wishes are hidden from your feed. Tap Undo to see them again.",
            color = listSecondary, style = listText(12),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .background(Color(0xFFF9FAFB), RoundedCornerShape(10.dp))
                .padding(12.dp).testTag("not_interested_note"))
        Text("${wishes.size} hidden wishes", color = listSecondary, style = listText(12),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("not_interested_count"))
        if (wishes.isEmpty()) {
            Box(Modifier.fillMaxSize().testTag("not_interested_empty"), contentAlignment = Alignment.Center) {
                Text("No hidden wishes.", color = listSecondary, style = listText(14))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("not_interested_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                items(wishes, key = { it.id }) { wish ->
                    WishListRow(wish, referenceTime, "Undo", onAction = { onRestore(wish.id) },
                        faded = true, rowTag = "hidden_wish_${wish.id}",
                        actionTag = "restore_wish_${wish.id}")
                }
            }
        }
    }
}
