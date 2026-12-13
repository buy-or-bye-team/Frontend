package com.example.buyorbye.ui.points

import com.example.buyorbye.ui.my.toUi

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

/**
 * 200P is the existing opening balance, outside the current session's transaction history.
 * Only actual Mock actions append transactions; no synthetic reward is recorded.
 */
data class MockPointState(
    val transactions: List<com.example.buyorbye.data.model.PointHistoryDto> = emptyList(),
) {
    val balance: Int get() = 200 + transactions.sumOf { it.amount }

    fun toUi(now: java.time.Instant, zone: java.time.ZoneId): PointsUiData =
        com.example.buyorbye.data.personal.PointLedger(balance,
            transactions.sortedByDescending { it.createdAt }).toUi(now, zone)
}

object PointsMockData {
    val sample = MockPointState().toUi(java.time.Instant.EPOCH, java.time.ZoneOffset.UTC)
}
