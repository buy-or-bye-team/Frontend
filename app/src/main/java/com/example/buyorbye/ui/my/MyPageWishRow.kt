package com.example.buyorbye.ui.my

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
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp)
            .then(onWishClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            .testTag("my_wish_row_${wish.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MyPageThumbnail()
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
    }
}

@Composable
internal fun MyPageThumbnail() {
    Box(
        modifier = Modifier.size(56.dp)
            .background(ImageBackground, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "IMG",
            color = Secondary,
            style = TextStyle(fontFamily = Inter, fontSize = 11.sp, fontWeight = FontWeight.Normal),
        )
    }
}
