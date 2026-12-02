package com.example.buyorbye.data.feed.vote

import com.example.buyorbye.data.feed.VoteChoice

/** The reference Backend's first/same/switch and first-vote-only reward rule. */
internal data class VoteEffect(
    val changed: Boolean,
    val first: Boolean,
    val buyCount: Int,
    val byeCount: Int,
    val earnedPoints: Int,
)

internal object VoteTransactionPolicy {
    fun effect(previous: VoteChoice?, next: VoteChoice, buyCount: Int, byeCount: Int,
        voteRewardPoints: Int = 10): VoteEffect {
        val first = previous == null
        val changed = previous != next
        val buyDelta = (if (next == VoteChoice.Buy && changed) 1 else 0) -
            (if (previous == VoteChoice.Buy && changed) 1 else 0)
        val byeDelta = (if (next == VoteChoice.Bye && changed) 1 else 0) -
            (if (previous == VoteChoice.Bye && changed) 1 else 0)
        return VoteEffect(changed, first,
            (buyCount.toLong() + buyDelta).coerceAtLeast(0).toInt(),
            (byeCount.toLong() + byeDelta).coerceAtLeast(0).toInt(),
            if (first) voteRewardPoints.coerceAtLeast(0) else 0)
    }
}
