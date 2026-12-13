package com.example.buyorbye.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R

private val LikedPink = Color(0xFFFF008C)
private val UnlikedGray = Color(0xFF374151)

@Composable
fun WishLikeButton(
    wishTitle: String,
    liked: Boolean,
    count: Int,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    require(count >= 0)
    val countDescription = if (count == 1) "1 like" else "$count likes"
    val tint = if (liked) LikedPink else UnlikedGray
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = if (liked) "Unlike $wishTitle, $countDescription"
                    else "Like $wishTitle, $countDescription"
                selected = liked
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.background(Color.White.copy(alpha = 0.94f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp).testTag("${tag}_icon_${if (liked) "filled" else "outline"}"),
            )
            Text(count.toString(), color = tint, fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("${tag}_count"))
        }
    }
}
