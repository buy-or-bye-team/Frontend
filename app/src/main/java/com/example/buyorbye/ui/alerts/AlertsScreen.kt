package com.example.buyorbye.ui.alerts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.Inter

private val Primary = Color(0xFF111827)
private val Muted = Color(0xFF9CA3AF)
private val LightBorder = Color(0xFFE5E7EB)
private val Pink = Color(0xFFFF008C)

private enum class BottomItem { Home, Friends, Alerts, My }

@Composable
fun AlertsScreen(
    alerts: List<AlertItem>,
    modifier: Modifier = Modifier,
    showBottomNavigation: Boolean = true,
) {
    AlertsScreenContent(alerts, modifier, initialExpandedIds = emptyList(), showBottomNavigation)
}

@Composable
internal fun AlertsScreenContent(
    alerts: List<AlertItem>,
    modifier: Modifier,
    initialExpandedIds: List<String>,
    showBottomNavigation: Boolean = true,
    onMarkRead: ((String) -> Unit)? = null,
    rowActions: @Composable (String) -> Unit = {},
) {
    var expandedIds by rememberSaveable { mutableStateOf(ArrayList(initialExpandedIds)) }
    var readIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }

    Column(
        modifier = modifier.fillMaxSize().background(Color.White)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("alerts_screen"),
    ) {
        Box(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            Text("Alerts", color = Primary, style = alertStyle(18, FontWeight.Bold))
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("alerts_list"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(alerts, key = { it.id }) { alert ->
                AlertsNotificationRow(
                    alert = alert,
                    expanded = alert.id in expandedIds,
                    unread = alert.initiallyUnread && (onMarkRead != null || alert.id !in readIds),
                    onClick = {
                        if (onMarkRead != null) {
                            if (alert.initiallyUnread) onMarkRead(alert.id)
                        } else if (alert.id !in readIds) {
                            readIds = ArrayList(readIds).apply { add(alert.id) }
                        }
                        if (alert.resultDetail != null) {
                            expandedIds = ArrayList(expandedIds).apply {
                                if (alert.id in this) remove(alert.id) else add(alert.id)
                            }
                        }
                    },
                )
                rowActions(alert.id)
            }
        }
        if (showBottomNavigation) AlertsBottomNavigation()
    }
}

@Composable
private fun AlertsBottomNavigation() {
    Row(
        modifier = Modifier.fillMaxWidth().height(62.dp).border(1.dp, LightBorder)
            .testTag("alerts_bottom_navigation"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomItem.entries.forEach { item ->
            val active = item == BottomItem.Alerts
            val color = if (active) Pink else Muted
            Column(
                modifier = Modifier.weight(1f).semantics { selected = active }
                    .testTag("alerts_bottom_${item.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BottomIcon(item, color)
                Text(if (item == BottomItem.Friends) "People" else item.name, color = color, style = alertStyle(11, if (active) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
    }
}

@Composable
private fun BottomIcon(item: BottomItem, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.8.dp.toPx()
        val center = size.width / 2
        when (item) {
            BottomItem.Home -> {
                val roof = Path().apply {
                    moveTo(size.width * .12f, size.height * .46f)
                    lineTo(center, size.height * .12f)
                    lineTo(size.width * .88f, size.height * .46f)
                }
                drawPath(roof, color, style = Stroke(stroke, cap = StrokeCap.Round))
                val house = Path().apply {
                    moveTo(size.width * .22f, size.height * .42f)
                    lineTo(size.width * .22f, size.height * .88f)
                    lineTo(size.width * .78f, size.height * .88f)
                    lineTo(size.width * .78f, size.height * .42f)
                }
                drawPath(house, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            BottomItem.Friends -> {
                drawCircle(color, radius = size.width * .11f, center = Offset(size.width * .68f, size.height * .28f), style = Stroke(stroke))
                val backShoulders = Path().apply {
                    moveTo(size.width * .58f, size.height * .52f)
                    cubicTo(size.width * .78f, size.height * .48f, size.width * .89f, size.height * .61f,
                        size.width * .89f, size.height * .82f)
                }
                drawPath(backShoulders, color, style = Stroke(stroke, cap = StrokeCap.Round))
                drawCircle(color, radius = size.width * .13f, center = Offset(size.width * .34f, size.height * .34f), style = Stroke(stroke))
                val frontShoulders = Path().apply {
                    moveTo(size.width * .10f, size.height * .83f)
                    cubicTo(size.width * .10f, size.height * .65f, size.width * .19f, size.height * .57f,
                        size.width * .34f, size.height * .57f)
                    cubicTo(size.width * .49f, size.height * .57f, size.width * .58f, size.height * .65f,
                        size.width * .58f, size.height * .83f)
                }
                drawPath(frontShoulders, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            BottomItem.Alerts -> {
                drawArc(color, 180f, 180f, false, Offset(size.width * .2f, size.height * .18f),
                    Size(size.width * .6f, size.height * .6f), style = Stroke(stroke))
                drawLine(color, Offset(size.width * .2f, size.height * .5f), Offset(size.width * .12f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .8f, size.height * .5f), Offset(size.width * .88f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .12f, size.height * .78f), Offset(size.width * .88f, size.height * .78f), stroke)
                drawCircle(color, radius = stroke, center = Offset(center, size.height * .88f))
            }
            BottomItem.My -> {
                drawCircle(color, radius = size.width * .17f, center = Offset(center, size.height * .33f), style = Stroke(stroke))
                drawArc(color, 180f, 180f, false, Offset(size.width * .14f, size.height * .5f),
                    Size(size.width * .72f, size.height * .45f), style = Stroke(stroke))
            }
        }
    }
}

private fun alertStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
)

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun AlertsScreenPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        AlertsScreen(AlertsMockData.alerts)
    }
}

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun AlertsExpandedPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        AlertsScreenContent(
            AlertsMockData.alerts,
            modifier = Modifier,
            initialExpandedIds = listOf("result-mina"),
        )
    }
}
