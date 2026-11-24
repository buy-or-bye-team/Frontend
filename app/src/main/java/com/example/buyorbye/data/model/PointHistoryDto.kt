package com.example.buyorbye.data.model

data class PointHistoryDto(
    val historyId: String = "",
    val amount: Int = 0,
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
