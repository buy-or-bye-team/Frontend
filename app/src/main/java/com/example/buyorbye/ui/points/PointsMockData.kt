package com.example.buyorbye.ui.points

data class PointHistoryItem(
    val event: String,
    val date: String,
    val amount: String,
    val historyId: String? = null,
)

data class PointsUiData(
    val balance: String,
    val earnedThisMonth: String,
    val spentThisMonth: String,
    val history: List<PointHistoryItem>,
)

object PointsMockData {
    val sample = PointsUiData(
        balance = "200 P",
        earnedThisMonth = "+000P",
        spentThisMonth = "-000P",
        history = listOf(
            PointHistoryItem("Voted", "2026.11.05", "+00P"),
            PointHistoryItem("Commented", "2026.11.04", "+00P"),
            PointHistoryItem("Posted a wishlist", "2026.11.03", "-00P"),
            PointHistoryItem("Voted", "2026.11.02", "+00P"),
            PointHistoryItem("Commented", "2026.11.01", "+00P"),
        ),
    )
}
