package com.example.buyorbye.ui.my

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.ui.theme.Inter
import java.time.Duration
import java.time.Instant
import androidx.compose.ui.res.stringResource

internal val listPrimary = Color(0xFF111827)
internal val listSecondary = Color(0xFF6B7280)
internal val listMuted = Color(0xFF9CA3AF)
internal val listBorder = Color(0xFFE5E7EB)
internal val listPink = Color(0xFFFF008C)

@Composable
internal fun WishThumbnail(wish: Wish, size: Dp, faded: Boolean = false) {
    WishImage(wish.photoUriStrings.firstOrNull().takeIf { wish.isAccessible }, Modifier.size(size)
        .alpha(if (faded) 0.6f else 1f))
}

@Composable
internal fun WishImage(uri: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var failed by androidx.compose.runtime.remember(uri) { androidx.compose.runtime.mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFE5E7EB)),
        contentAlignment = Alignment.Center) {
        if (uri.isNullOrBlank() || failed) {
            Text("Product image", color = listMuted, style = listText(10),
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        } else {
            AsyncImage(model = uri, contentDescription = "Product image",
                contentScale = contentScale, modifier = Modifier.fillMaxSize(),
                onError = { failed = true })
        }
    }
}

@Composable
internal fun WishDeadline(wish: Wish, referenceTime: Instant) {
    val endsAt = wish.endsAt
    val label = if (endsAt == null) stringResource(R.string.wish_no_end_time) else {
        val minutes = Duration.between(referenceTime, endsAt).toMinutes()
        when {
            minutes <= 0 -> stringResource(R.string.wish_ended)
            minutes >= 1440 -> stringResource(R.string.wish_ends_days, minutes / 1440)
            minutes >= 60 && minutes % 60 > 0 -> stringResource(R.string.wish_ends_hours_minutes,
                minutes / 60, minutes % 60)
            minutes >= 60 -> stringResource(R.string.wish_ends_hours, minutes / 60)
            else -> stringResource(R.string.wish_ends_minutes, minutes)
        }
    }
    val urgent = endsAt != null && Duration.between(referenceTime, endsAt).toMinutes() in 1..180
    Text(label, color = if (urgent) Color(0xFFB91C1C) else Color(0xFF4B5563),
        style = listText(11, FontWeight.Medium),
        modifier = Modifier.background(if (urgent) Color(0xFFFEE2E2) else Color(0xFFF3F4F6),
            RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("wish_list_deadline_${wish.id}"))
}

@Composable
internal fun WishListRow(
    wish: Wish,
    referenceTime: Instant,
    action: String,
    onAction: () -> Unit,
    onWishClick: (() -> Unit)? = null,
    faded: Boolean = false,
    rowTag: String,
    actionTag: String,
    actionEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth()
        .then(if (onWishClick != null) Modifier.clickable(role = Role.Button, onClick = onWishClick) else Modifier)
        .testTag(rowTag).padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        WishThumbnail(wish, 56.dp, faded)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(wish.title, color = if (faded) listSecondary else listPrimary,
                style = listText(14, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("wish_list_title_${wish.id}"))
            Spacer(Modifier.height(4.dp))
            Text("@${wish.authorNickname} · ${wish.category.name}", color = listSecondary,
                style = listText(12), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("wish_list_meta_${wish.id}"))
            Spacer(Modifier.height(6.dp))
            WishDeadline(wish, referenceTime)
        }
        Spacer(Modifier.width(8.dp))
        val voted = action == "✓ Voted"
        Text(action, color = if (voted) listPink else Color(0xFF374151),
            style = listText(12, FontWeight.Medium),
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                .background(if (voted) Color(0xFFFFE5F3) else Color.White)
                .then(if (voted) Modifier else Modifier.border(1.dp, Color(0xFFD1D5DB), RoundedCornerShape(10.dp)))
                .clickable(enabled = actionEnabled, role = Role.Button, onClick = onAction)
                .padding(horizontal = 14.dp, vertical = 7.dp).testTag(actionTag))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(listBorder))
}

internal fun listText(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = weight)
