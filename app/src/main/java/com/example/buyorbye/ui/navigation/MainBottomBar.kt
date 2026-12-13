package com.example.buyorbye.ui.navigation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.Inter

private val Pink = Color(0xFFFF008C)
private val Muted = Color(0xFF9CA3AF)
private val Border = Color(0xFFE5E7EB)

@Composable
internal fun MainBottomBar(selectedTab: MainTab, onSelect: (MainTab) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color.White)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(62.dp).drawBehind {
                drawLine(Border, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            }.testTag("main_bottom_navigation"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            val color = if (selected) Pink else Muted
            Column(
                modifier = Modifier.weight(1f)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) })
                    .testTag("main_bottom_${tab.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                TabIcon(tab, color)
                Text(if (tab == MainTab.Friends) "People" else tab.name, color = color,
                    style = TextStyle(fontFamily = Inter, fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.8.dp.toPx()
        val center = size.width / 2
        when (tab) {
            MainTab.Home -> {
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
            MainTab.Friends -> {
                drawCircle(color, radius = size.width * .11f,
                    center = Offset(size.width * .68f, size.height * .28f), style = Stroke(stroke))
                val back = Path().apply {
                    moveTo(size.width * .58f, size.height * .52f)
                    cubicTo(size.width * .78f, size.height * .48f, size.width * .89f, size.height * .61f,
                        size.width * .89f, size.height * .82f)
                }
                drawPath(back, color, style = Stroke(stroke, cap = StrokeCap.Round))
                drawCircle(color, radius = size.width * .13f,
                    center = Offset(size.width * .34f, size.height * .34f), style = Stroke(stroke))
                val front = Path().apply {
                    moveTo(size.width * .10f, size.height * .83f)
                    cubicTo(size.width * .10f, size.height * .65f, size.width * .19f, size.height * .57f,
                        size.width * .34f, size.height * .57f)
                    cubicTo(size.width * .49f, size.height * .57f, size.width * .58f, size.height * .65f,
                        size.width * .58f, size.height * .83f)
                }
                drawPath(front, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            MainTab.Alerts -> {
                drawArc(color, 180f, 180f, false, Offset(size.width * .2f, size.height * .18f),
                    Size(size.width * .6f, size.height * .6f), style = Stroke(stroke))
                drawLine(color, Offset(size.width * .2f, size.height * .5f),
                    Offset(size.width * .12f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .8f, size.height * .5f),
                    Offset(size.width * .88f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .12f, size.height * .78f),
                    Offset(size.width * .88f, size.height * .78f), stroke)
                drawCircle(color, radius = stroke, center = Offset(center, size.height * .88f))
            }
            MainTab.My -> {
                drawCircle(color, radius = size.width * .17f,
                    center = Offset(center, size.height * .33f), style = Stroke(stroke))
                drawArc(color, 180f, 180f, false, Offset(size.width * .14f, size.height * .5f),
                    Size(size.width * .72f, size.height * .45f), style = Stroke(stroke))
            }
        }
    }
}
