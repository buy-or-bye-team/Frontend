package com.example.buyorbye.ui.friends

import org.junit.Assert.assertEquals
import org.junit.Test

class FriendsFilterTest {
    @Test fun searchIsBoundedToActualRelationshipTabAndMatchesNickname() {
        val users = listOf(
            FriendUser("alice-id", "@Alice", followsMe = false, initiallyFollowing = true, wishesCount = null),
            FriendUser("bob-id", "@Bob", followsMe = true, initiallyFollowing = false, wishesCount = null),
            FriendUser("alina-id", "@Alina", followsMe = true, initiallyFollowing = true, wishesCount = null),
        )
        val following = setOf("alice-id", "alina-id")
        assertEquals(listOf("alice-id", "alina-id"),
            filteredFriendUsers(users, FriendsTab.Following, following, " @ALI ").map { it.id })
        assertEquals(listOf("alina-id"),
            filteredFriendUsers(users, FriendsTab.Followers, following, "@ali").map { it.id })
        assertEquals(emptyList<String>(),
            filteredFriendUsers(users, FriendsTab.Following, following, "Bob").map { it.id })
    }
}
