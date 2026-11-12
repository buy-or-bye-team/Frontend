package com.example.buyorbye.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.theme.Inter

data class VoteButtonPresentation(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    val selected: Boolean,
)

fun voteButtonPresentation(choice: VoteChoice, currentVote: VoteChoice?): VoteButtonPresentation {
    val selected = currentVote == choice
    val otherSelected = currentVote != null && !selected
    return VoteButtonPresentation(
        label = if (selected) "✓ ${choice.name} (your vote)" else choice.name,
        containerColor = when {
            otherSelected -> Color(0xFFF3F4F6)
            choice == VoteChoice.Buy -> Color(0xFFFF008C)
            else -> Color.Black
        },
        contentColor = if (otherSelected) Color(0xFF6B7280) else Color.White,
        selected = selected,
    )
}

@Composable
fun VotedChip(choice: VoteChoice, modifier: Modifier = Modifier) {
    Text(
        text = "✓ Voted: ${choice.name}",
        color = Color(0xFF6B7280),
        style = TextStyle(
            fontFamily = Inter,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 15.sp,
        ),
        modifier = modifier,
    )
}
