package com.example.buyorbye.ui.my

import com.example.buyorbye.ui.profile.UserProfileReviewUiData
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.points.PointsMockData

data class MyPageProfile(
    val nickname: String,
    val bio: String,
    val profileImageUrl: String? = null,
)

data class MyPageWish(
    val id: String,
    val feedWishId: String,
    val name: String,
    val summary: String,
    val imageUri: String? = null,
)

enum class MyPageVoteChoice { Buy, Bye }

data class MyPageVote(
    val id: String,
    val feedWishId: String,
    val name: String,
    val choice: MyPageVoteChoice,
    val isAccessible: Boolean = true,
)

data class MyPageUiData(
    val profile: MyPageProfile,
    val balance: String,
    val followersCount: Int,
    val followingCount: Int,
    val wishes: List<MyPageWish>,
    val votes: List<MyPageVote>,
    val reviews: List<UserProfileReviewUiData>? = null,
) {
    val wishesCount: Int get() = wishes.size
}

object MyPageMockData {
    val sample = MyPageUiData(
        profile = MyPageProfile("@nickname", "Add a short bio"),
        balance = PointsMockData.sample.balance,
        followersCount = FriendsMockData.users.count { it.followsMe },
        followingCount = FriendsMockData.users.count { it.initiallyFollowing },
        wishes = listOf(
            MyPageWish("my-wish-airpods", MockFeedRepository.AIRPODS_ID,
                "AirPods Pro (2nd gen)", "Buy 62% · 2 comments"),
            MyPageWish("my-wish-vacuum", MockFeedRepository.ROBOT_VACUUM_ID,
                "Budget robot vacuum", "Bye 65% · 0 comments"),
        ),
        // My votes are display-only Mock activity; feedWishId links rows to their detail.
        votes = listOf(
            MyPageVote("my-vote-keyboard", MockFeedRepository.MECHANICAL_KEYBOARD_ID,
                "Mechanical keyboard", MyPageVoteChoice.Buy),
            MyPageVote("my-vote-vacuum", MockFeedRepository.ROBOT_VACUUM_ID,
                "Budget robot vacuum", MyPageVoteChoice.Bye),
        ),
    )
}
