package com.example.buyorbye.ui.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.Inter

private val Primary = Color(0xFF111827)
private val Secondary = Color(0xFF4B5563)
private val Muted = Color(0xFF9CA3AF)
private val RowBorder = Color(0xFFF3F4F6)
private val BadgeBackground = Color(0xFFE5E7EB)
private val UnreadBackground = Color(0xFFFFE5F3)
private val Pink = Color(0xFFFF008C)

@Composable
internal fun AlertsNotificationRow(
    alert: AlertItem,
    expanded: Boolean,
    unread: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(if (unread) UnreadBackground else Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, RowBorder, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (unread) "Unread" else "Read" }
            .testTag("alert_row_${alert.id}")
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(BadgeBackground, CircleShape)
                .testTag("alert_badge_${alert.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Text(alert.kind.name, color = Secondary, style = rowStyle(10, FontWeight.Medium))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val message = buildAnnotatedString {
                    val actor = alert.actorNickname
                    if (actor != null && alert.message.startsWith(actor)) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(actor) }
                        append(alert.message.substring(actor.length))
                    } else {
                        append(alert.message)
                    }
                }
                Text(message, color = Primary, style = rowStyle(13, FontWeight.Normal),
                    modifier = Modifier.weight(1f).testTag("alert_message_${alert.id}"))
                if (alert.kind == AlertKind.Result) {
                    ResultChevron(
                        expanded = expanded,
                        modifier = Modifier.testTag("alert_chevron_${alert.id}"),
                    )
                }
                if (unread) {
                    Box(Modifier.size(8.dp).background(Pink, CircleShape)
                        .testTag("alert_unread_dot_${alert.id}"))
                }
            }
            if (alert.kind == AlertKind.Result) {
                if (expanded) {
                    Spacer(Modifier.height(2.dp))
                    alert.resultDetail?.let { AlertsResultCard(it, alert.id) }
                }
            }
            Text(alert.timeLabel, color = Muted, style = rowStyle(11, FontWeight.Normal))
        }
    }
}

@Composable
private fun ResultChevron(expanded: Boolean, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier.size(20.dp).semantics {
            contentDescription = if (expanded) "Chevron up" else "Chevron right"
        },
    ) {
        val chevron = Path().apply {
            if (expanded) {
                moveTo(size.width * .23f, size.height * .62f)
                lineTo(size.width * .5f, size.height * .35f)
                lineTo(size.width * .77f, size.height * .62f)
            } else {
                moveTo(size.width * .38f, size.height * .23f)
                lineTo(size.width * .65f, size.height * .5f)
                lineTo(size.width * .38f, size.height * .77f)
            }
        }
        drawPath(chevron, Muted, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun rowStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
)
