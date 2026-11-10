package com.example.buyorbye.ui.follow

import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.profile.UserProfileMockData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowStateTest {
    private val users = FriendsMockData.users
    private val initialIds = users.filter { it.initiallyFollowing }.map { it.id }.toSet()

    @Test
    fun initialIdsAndTogglesAreSharedByUserIdWithoutChangingFollowerRelationships() {
        val state = FollowState(initialIds)
        assertEquals(setOf("mina", "joon", "harin"), state.followingIds)
        assertTrue(state.isFollowing("mina"))
        assertFalse(state.isFollowing("jisoo"))

        state.toggle("mina")
        assertFalse(state.isFollowing("mina"))
        state.toggle("mina")
        assertTrue(state.isFollowing("mina"))
        state.toggle("jisoo")
        assertTrue(state.isFollowing("jisoo"))
        assertTrue(users.first { it.id == "jisoo" }.followsMe)
    }

    @Test
    fun followersCountUsesDeltaFromInitialRelationship() {
        val state = FollowState(initialIds)
        val mina = UserProfileMockData.mina
        assertEquals(124, state.displayFollowers(mina.userId, mina.followersCount))
        state.toggle("mina")
        assertEquals(123, state.displayFollowers(mina.userId, mina.followersCount))
        state.toggle("mina")
        assertEquals(124, state.displayFollowers(mina.userId, mina.followersCount))

        assertEquals(124, state.displayFollowers("jisoo", 124))
        state.toggle("jisoo")
        assertEquals(125, state.displayFollowers("jisoo", 124))
        state.toggle("jisoo")
        assertEquals(124, state.displayFollowers("jisoo", 124))
    }

    @Test
    fun onlyMinaHasDetailedProfileMock() {
        assertEquals("mina", UserProfileMockData.forUserId("mina")?.userId)
        assertNull(UserProfileMockData.forUserId("joon"))
        assertNull(UserProfileMockData.forUserId("mock-user-alex"))
    }
}
