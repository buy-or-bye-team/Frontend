package com.example.buyorbye.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R
import com.example.buyorbye.ui.theme.Inter

/** The same live comment and total-vote counts on a card and its detail screen. */
@Composable
fun WishEngagementMeta(
    commentCount: Int,
    totalVotes: Int,
    modifier: Modifier = Modifier,
    commentsTag: String? = null,
    separatorTag: String? = null,
    votesTag: String? = null,
) {
    val style = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 15.sp,
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.wish_comments, commentCount),
            color = Color(0xFF6B7280),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
                .then(commentsTag?.let { Modifier.testTag(it) } ?: Modifier),
        )
        Text("·", color = Color(0xFF6B7280), style = style,
            modifier = separatorTag?.let { Modifier.testTag(it) } ?: Modifier)
        Text(
            text = pluralStringResource(R.plurals.detail_vote_count, totalVotes, totalVotes),
            color = Color(0xFF6B7280),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = votesTag?.let { Modifier.testTag(it) } ?: Modifier,
        )
    }
}
