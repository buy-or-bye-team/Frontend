package com.example.buyorbye.ui.my

import androidx.compose.runtime.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.buyorbye.ui.components.ActionPopupMenu
import com.example.buyorbye.ui.components.ActionMenuItem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.Inter

private val Primary = Color(0xFF111827)
private val Secondary = Color(0xFF6B7280)
private val ImageBackground = Color(0xFFE5E7EB)
private val ReviewBorder = Color(0xFFD1D5DB)
private val ReviewText = Color(0xFF374151)

@Composable
internal fun MyPageWishRow(
    wish: MyPageWish,
    onReviewClick: (() -> Unit)? = null,
    onWishClick: (() -> Unit)? = null,
    showReview: Boolean = true,
    onDeleteClick: (() -> Unit)? = null,
) {
    var menu by remember(wish.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp)
            .then(onWishClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            .testTag("my_wish_row_${wish.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WishImage(wish.imageUri, Modifier.size(56.dp))
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                wish.name,
                color = Primary,
                style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                wish.summary,
                color = Secondary,
                style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showReview) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.width(72.dp).height(31.dp)
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .border(1.dp, ReviewBorder, RoundedCornerShape(10.dp))
                    .then(onReviewClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
                    .testTag("my_review_${wish.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Review",
                    color = ReviewText,
                    style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
        if (onDeleteClick != null) Box(Modifier.size(48.dp)) {
            Box(Modifier.size(48.dp).clickable(role = Role.Button) { menu = true }
                .semantics { contentDescription = "Manage ${wish.name}" }
                .testTag("my_wish_manage_${wish.id}"), contentAlignment = Alignment.Center) {
                Text("⋮", fontFamily = Inter, fontSize = 22.sp, color = Secondary)
            }
            if (menu) ActionPopupMenu(listOf(ActionMenuItem("Delete", "my_wish_delete_${wish.id}",
                onClick = { menu = false; onDeleteClick() }, destructive = true)),
                onDismiss = { menu = false }, popupTag = "my_wish_menu_${wish.id}")
        }

    }
}

@Composable
internal fun MyPageThumbnail() {
    WishImage(null, Modifier.size(56.dp))
}
