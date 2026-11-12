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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.ui.theme.Inter

@Composable
fun NotInterestedScreen(
    wishes: List<Wish>,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).testTag("not_interested_screen")) {
        MySubscreenTopBar("Not interested", onBack)
        if (wishes.isEmpty()) {
            Box(Modifier.fillMaxSize().testTag("not_interested_empty"), contentAlignment = Alignment.Center) {
                Text("No hidden wishes.", color = Color(0xFF6B7280),
                    style = TextStyle(fontFamily = Inter, fontSize = 14.sp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(wishes, key = { it.id }) { wish ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                            .testTag("hidden_wish_${wish.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(wish.title, color = Color(0xFF111827),
                                style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                            Text("@${wish.authorNickname} · ${wish.category.name}", color = Color(0xFF6B7280),
                                style = TextStyle(fontFamily = Inter, fontSize = 12.sp))
                        }
                        Text("Show again", color = Color(0xFF111827),
                            style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            modifier = Modifier.background(Color(0xFFF3F4F6), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { onRestore(wish.id) }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("restore_wish_${wish.id}"),
                        )
                    }
                }
            }
        }
    }
}
