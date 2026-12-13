package com.example.buyorbye.ui.points

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.BalanceCardBackground
import com.example.buyorbye.ui.theme.NotoSansKr

private val PrimaryText = Color(0xFF111827)
private val BackArrow = Color(0xFF1F2937)
private val SecondaryText = Color(0xFF6B7280)
private val MutedText = Color(0xFF9CA3AF)
private val PointCardBackground = BalanceCardBackground.copy(alpha = 0.27f)

@Composable
fun PointsScreen(
    data: PointsUiData,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("points_screen"),
    ) {
        PointsTopBar(onBack)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val headers = remember { mutableStateMapOf<Int, Int>() }
        val remaining = (maxHeight - 16.dp - 36.dp - with(LocalDensity.current) {
            headers.values.sum().toDp()
        }).coerceAtLeast(0.dp)
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize().testTag("points_content"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Box(Modifier.onSizeChanged { headers[0] = it.height }) { PointBalanceCard(data.balance) } }
            item { Box(Modifier.onSizeChanged { headers[1] = it.height }) { MonthlyPointSummary(data.earnedThisMonth, data.spentThisMonth) } }
            item {
                Text(
                    text = "Point history",
                    color = PrimaryText,
                    style = pointStyle(16, FontWeight.Bold),
                    modifier = Modifier.onSizeChanged { headers[2] = it.height }.padding(top = 4.dp),
                )
            }
            itemsIndexed(data.history, key = { index, row -> row.historyId ?: index }) { index, item ->
                PointHistoryRow(item, index)
            }
            if (data.history.isEmpty()) item {
                Box(Modifier.fillMaxWidth().heightIn(min = remaining).testTag("points_empty_region"), contentAlignment = Alignment.Center) {
                    Text("No point history yet.", color = SecondaryText, modifier = Modifier.testTag("points_empty_text"))
                }
            }
        }
    }
    }
}

@Composable
private fun PointsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" }
                .testTag("points_back"),
            contentAlignment = Alignment.Center,
        ) {
            Text("←", color = BackArrow, style = pointStyle(20, FontWeight.Medium))
        }
        Text("My points", color = PrimaryText, style = pointStyle(18, FontWeight.Bold))
    }
}

@Composable
private fun PointBalanceCard(balance: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(98.dp)
            .background(BalanceCardBackground, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Point balance", color = SecondaryText, style = pointStyle(13, FontWeight.Normal))
        Text(balance, color = PrimaryText, style = pointStyle(32, FontWeight.Bold))
    }
}

@Composable
private fun MonthlyPointSummary(earned: String, spent: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PointStatCard("Earned this month", earned, Modifier.weight(1f))
        PointStatCard("Spent this month", spent, Modifier.weight(1f))
    }
}

@Composable
private fun PointStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .height(58.dp)
            .background(PointCardBackground, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, color = SecondaryText, style = pointStyle(13, FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = PrimaryText, style = pointStyle(17, FontWeight.Bold))
    }
}

@Composable
private fun PointHistoryRow(item: PointHistoryItem, index: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(vertical = 8.dp)
            .testTag("points_history_row_$index"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.event, color = PrimaryText, style = pointStyle(15, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.date, color = MutedText, style = pointStyle(12, FontWeight.Normal))
        }
        Spacer(Modifier.size(8.dp))
        Text(item.amount, color = PrimaryText, style = pointStyle(15, FontWeight.Bold))
    }
}

private fun pointStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = NotoSansKr,
    fontWeight = weight,
    fontSize = size.sp,
)

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun PointsScreenPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        PointsScreen(data = PointsMockData.sample, onBack = {})
    }
}
