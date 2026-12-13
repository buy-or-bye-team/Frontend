package com.example.buyorbye.ui.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.Inter

private val Border = Color(0xFFE5E7EB)
private val Pink = Color(0xFFFF008C)
private val Primary = Color(0xFF111827)
private val Gold = Color(0xFFF59E0B)
private val Secondary = Color(0xFF6B7280)
private val Body = Color(0xFF374151)
private val MatchBackground = Color(0xFFDCFCE7)
private val MatchText = Color(0xFF166534)
private val UnmatchBackground = Color(0xFFFEE2E2)
private val UnmatchText = Color(0xFF991B1B)

@Composable
internal fun AlertsResultCard(detail: AlertResultDetail, alertId: String) {
    Column(
        modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("alert_result_card_$alertId"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (detail.bought) "Bought it" else "Didn't buy",
            color = if (detail.bought) Pink else Primary,
            style = resultStyle(13, FontWeight.Bold))
        detail.displayRating?.let { rating ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    (1..5).joinToString(" ") { if (it <= rating.toDouble()) "★" else "☆" },
                    color = Gold,
                    style = resultStyle(13, FontWeight.Normal),
                    modifier = Modifier.testTag("alert_rating_stars_$alertId"),
                )
                Text("$rating/5", color = Secondary, style = resultStyle(12, FontWeight.Normal))
            }
        }
        if (detail.review.isNotBlank()) Text("\"${detail.review}\"", color = Body, style = resultStyle(12, FontWeight.Normal))
        if (detail.voteMatch.isNotBlank()) Text(
            detail.voteMatch,
            color = if (detail.isVoteMatch) MatchText else UnmatchText,
            style = resultStyle(11, FontWeight.Normal),
            modifier = Modifier.background(
                if (detail.isVoteMatch) MatchBackground else UnmatchBackground,
                RoundedCornerShape(6.dp),
            )
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun resultStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
)
