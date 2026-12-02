package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.votePercentages
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.my.MyPageMockData
import com.example.buyorbye.ui.my.MyPageVote
import com.example.buyorbye.ui.my.MyPageVoteChoice
import com.example.buyorbye.ui.my.MyPageWish
import com.example.buyorbye.ui.profile.UserProfileUiData
import com.example.buyorbye.ui.profile.UserProfileWishUiData
import com.example.buyorbye.ui.profile.UserProfileReviewUiData
import com.example.buyorbye.data.feed.PurchaseStatus

/** Runtime projections of one Mock session; preview activity is never merged into vote history. */
internal fun HomeFeedUiState.mockMyVotes(): List<MyPageVote> = allWishes.filterNot(::byReportedAuthor).mapNotNull { wish ->
    wish.localVote?.let { choice ->
        MyPageVote(wish.id, wish.id, wish.title,
            if (choice == VoteChoice.Buy) MyPageVoteChoice.Buy else MyPageVoteChoice.Bye,
            wish.isAccessible && canRead(wish))
    }
}

internal fun HomeFeedUiState.mockMyPage() = MyPageMockData.sample.copy(
    balance = "$pointBalance P", followingCount = followingIds.size,
    votes = mockMyVotes(),
    wishes = allWishes.filter { it.authorUserId == viewerId && it.isAccessible && canRead(it) }
        .map { MyPageWish(it.id, it.id, it.title, it.mockSummary(), it.photoUriStrings.firstOrNull()) },
    reviews = allWishes.filter { it.authorUserId == viewerId && it.isAccessible && canRead(it) &&
        it.purchaseStatus != PurchaseStatus.Voting }.map {
        UserProfileReviewUiData(it.id, it.title,
            if (it.purchaseStatus == PurchaseStatus.Bought) "Bought" else "Did not buy",
            purchaseReviews[it.id]?.text.orEmpty())
    },
)

internal fun HomeFeedUiState.mockProfile(base: UserProfileUiData): UserProfileUiData {
    val wishes = allWishes.filter { it.authorUserId == base.userId && it.isAccessible && canRead(it) }
        .sortedWith(compareByDescending<Wish> { it.createdAt }.thenBy { it.id })
        .map { UserProfileWishUiData(it.id, it.title, it.mockSummary(), it.localVote != null, it.id) }
    val reported = com.example.buyorbye.data.social.isByReportedAuthor(base.userId, viewerId, reportedUserIds)
    return base.copy(wishes = if (reported) emptyList() else wishes, wishesCount = if (reported) 0 else wishes.size,
        reviews = if (reported) emptyList() else base.reviews,
        followingCount = if (base.userId == viewerId) followingIds.size else base.followingCount)
}

private fun Wish.mockSummary(): String {
    val percentages = votePercentages()
    return "Buy ${percentages.buy}% · $commentCount comments"
}
