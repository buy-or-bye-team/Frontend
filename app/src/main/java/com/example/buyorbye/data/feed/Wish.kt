package com.example.buyorbye.data.feed

import java.time.Instant
import kotlin.math.roundToInt

enum class FeedScope {
    Public,
    Friends,
}

enum class PurchaseStatus { Voting, Bought, NotBought }

enum class WishCategory {
    Electronics,
    Beauty,
    Fashion,
    Home,
    Food,
    Hobby,
    Other,
}

enum class FeedCategoryFilter {
    All,
    Electronics,
    Beauty,
    Fashion,
    Home,
    Food,
    Hobby,
    Other,
}

enum class FeedSortOption {
    EndingSoon,
    Newest,
    MostVotes,
    FewestVotes,
    PriceHighToLow,
    PriceLowToHigh,
}

enum class VoteChoice {
    Buy,
    Bye,
}

enum class WishCardVariant {
    AccentContrast,
    SoftDualTone,
}

data class Wish(
    val id: String,
    val authorNickname: String,
    val scope: FeedScope,
    val category: WishCategory,
    val title: String,
    val priceMinorUnits: Long,
    val currencyCode: String,
    val commentCount: Int,
    val buyVotes: Int,
    val byeVotes: Int,
    val createdAt: Instant,
    val endsAt: Instant?,
    val cardVariant: WishCardVariant,
    val description: String = "",
    val photoUriStrings: List<String> = emptyList(),
    val localVote: VoteChoice? = null,
    /** Stable mock identity, independent of the Wish id and display nickname. */
    val authorUserId: String? = null,
    val purchaseStatus: PurchaseStatus = PurchaseStatus.Voting,
    val isAccessible: Boolean = true,
    val isLikedByCurrentUser: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "Wish id must not be blank" }
        require(priceMinorUnits >= 0) { "Price must not be negative" }
        require(commentCount >= 0) { "Comment count must not be negative" }
        require(buyVotes >= 0 && byeVotes >= 0) { "Vote counts must not be negative" }
        require(photoUriStrings.size <= 5) { "A Wish can contain at most five photos" }
        require(photoUriStrings.none { it.isBlank() }) { "Photo URI must not be blank" }
    }

    fun openForVoting(now: Instant): Boolean = purchaseStatus == PurchaseStatus.Voting &&
        (endsAt == null || now < endsAt)

    val totalVotes: Long get() = buyVotes.toLong() + byeVotes.toLong()
}

data class VotePercentages(
    val buy: Int,
    val bye: Int,
)

fun Wish.votePercentages(): VotePercentages {
    if (totalVotes == 0L) return VotePercentages(buy = 0, bye = 0)

    val buyPercentage = (buyVotes.toDouble() * 100.0 / totalVotes.toDouble())
        .roundToInt()
        .coerceIn(0, 100)
    return VotePercentages(
        buy = buyPercentage,
        bye = 100 - buyPercentage,
    )
}

internal fun FeedCategoryFilter.matches(category: WishCategory): Boolean = when (this) {
    FeedCategoryFilter.All -> true
    FeedCategoryFilter.Electronics -> category == WishCategory.Electronics
    FeedCategoryFilter.Beauty -> category == WishCategory.Beauty
    FeedCategoryFilter.Fashion -> category == WishCategory.Fashion
    FeedCategoryFilter.Home -> category == WishCategory.Home
    FeedCategoryFilter.Food -> category == WishCategory.Food
    FeedCategoryFilter.Hobby -> category == WishCategory.Hobby
    FeedCategoryFilter.Other -> category == WishCategory.Other
}
