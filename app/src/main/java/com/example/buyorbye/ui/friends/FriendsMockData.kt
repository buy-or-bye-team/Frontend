package com.example.buyorbye.ui.friends

data class FriendUser(
    val id: String,
    val nickname: String,
    val followsMe: Boolean,
    val initiallyFollowing: Boolean,
    val wishesCount: Int?,
)

object FriendsMockData {
    val initialFollowingIds: Set<String> get() = users.filter { it.initiallyFollowing }.map { it.id }.toSet()

    val users = listOf(
        FriendUser("mina", "@mina", followsMe = true, initiallyFollowing = true, wishesCount = 0),
        FriendUser("joon", "@joon", followsMe = true, initiallyFollowing = true, wishesCount = 0),
        FriendUser("jisoo", "@jisoo", followsMe = true, initiallyFollowing = false, wishesCount = 0),
        FriendUser("theo", "@theo", followsMe = true, initiallyFollowing = false, wishesCount = 0),
        FriendUser("harin", "@harin", followsMe = true, initiallyFollowing = true, wishesCount = 0),
    )
}
