package com.example.buyorbye.ui.my

import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.points.PointsMockData

data class MyPageProfile(
    val nickname: String,
    val bio: String,
)

data class MyPageWish(
    val id: String,
    val name: String,
    val summary: String,
)

enum class MyPageVoteChoice { Buy, Bye }

data class MyPageVote(
    val id: String,
    val name: String,
    val choice: MyPageVoteChoice,
)

data class MyPageUiData(
    val profile: MyPageProfile,
    val balance: String,
    val followersCount: Int,
    val followingCount: Int,
    val wishes: List<MyPageWish>,
    val votes: List<MyPageVote>,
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
            MyPageWish("my-wish-airpods", "AirPods Pro (2nd gen)", "Buy 62% · 12 comments"),
            MyPageWish("my-wish-vacuum", "Budget robot vacuum", "Bye 65% · 8 comments"),
        ),
        // My votes are independent display-only Mock activity, not FeedRepository.localVote.
        votes = listOf(
            MyPageVote("my-vote-keyboard", "Mechanical keyboard", MyPageVoteChoice.Buy),
            MyPageVote("my-vote-headphones", "Wireless headphones", MyPageVoteChoice.Bye),
        ),
    )
}
