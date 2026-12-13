package com.example.buyorbye.ui.my

import com.example.buyorbye.ui.components.RecoveryButton

import androidx.compose.foundation.background
import androidx.compose.material3.TextButton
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
import com.example.buyorbye.ui.home.HomeFeedUiState
import java.time.Instant
import com.example.buyorbye.data.personal.HiddenEntry
import com.example.buyorbye.data.personal.HiddenRecord

internal fun HomeFeedUiState.mockHiddenEntries(hiddenIds: Set<String>): List<HiddenEntry> =
    allWishes.filter { it.id in hiddenIds && !byReportedAuthor(it) }.map { wish ->
        HiddenEntry(HiddenRecord(wish.id, 0), wish.takeIf(::canRead))
    }

@Composable
internal fun HiddenWishesContent(
    entries: List<HiddenEntry>,
    onBack: () -> Unit,
    onRestore: (HiddenRecord) -> Unit,
    referenceTime: Instant = Instant.now(),
    enabled: (HiddenRecord) -> Boolean = { true },
    message: String? = null,
) {
    Column(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).testTag("not_interested_screen")) {
        MySubscreenTopBar("Not interested", onBack)
        Text("Undo removes the wish from your hidden list.",
            color = listSecondary, style = listText(12),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .background(Color(0xFFF9FAFB), RoundedCornerShape(10.dp))
                .padding(12.dp).testTag("not_interested_note"))
        message?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp)) }
        Text("${entries.size} hidden wishes", color = listSecondary, style = listText(12),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("not_interested_count"))
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().testTag("not_interested_empty"), contentAlignment = Alignment.Center) {
                Text("No hidden wishes.", color = listSecondary, style = listText(14))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("not_interested_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                items(entries, key = { it.record.wishId }) { entry ->
                    val wish = entry.visibleWish
                    if (wish == null) {
                        RecoveryButton("Unavailable wish · Undo hide", { onRestore(entry.record) }, enabled = enabled(entry.record))
                    } else WishListRow(wish, referenceTime, "Undo", onAction = { onRestore(entry.record) },
                        faded = true, rowTag = "hidden_wish_${wish.id}",
                        actionEnabled = enabled(entry.record),
                        actionTag = "restore_wish_${wish.id}")
                }
            }
        }
    }
}
