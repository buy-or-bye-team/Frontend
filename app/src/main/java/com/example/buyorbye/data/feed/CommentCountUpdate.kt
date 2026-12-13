package com.example.buyorbye.data.feed

/** Parent fields committed together when a comment is created, deleted, or restored. */
internal fun commentCountUpdate(count: Any): Map<String, Any> =
    mapOf("commentCount" to count, "aiSummaryUpdatedAt" to 0L)
