package com.example.buyorbye.ui.navigation

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.data.profile.*
import com.example.buyorbye.ui.home.*
import com.example.buyorbye.ui.profile.UserProfileMockData
import com.example.buyorbye.ui.profile.toUi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CommentAuthorNavigationTest {
    @Test fun opaqueUidValidationNeverUsesOrRepairsANickname() {
        for (id in listOf(null, "", " ", " bad", "bad ", "bad/id", ".", "..")) assertNull(commentAuthorUid(id))
        assertEquals("opaque-uid-123", commentAuthorUid("opaque-uid-123"))
        assertNotEquals("mina", commentAuthorUid("opaque-uid-123"))
    }
    @Test fun mockFixtureAuthorsMatchExistingFriendIdentitiesAndTheirActualWishCounts() {
        val comments = MockCommentRepository().getVisibleComments(MockFeedRepository.AIRPODS_ID)
        assertEquals(listOf("jisoo", "theo"), comments.map { it.authorUserId })
        val state = HomeFeedViewModel(MockFeedRepository()).uiState.value
        comments.forEach { comment ->
            val base = UserProfileMockData.forUserId(comment.authorUserId!!)!!
            assertEquals("@${comment.authorNickname}", base.nickname)
            val data = state.mockProfile(base)
            assertEquals(0, data.wishesCount)
            assertTrue(data.wishes.isEmpty())
        }
        assertNull(UserProfileMockData.forUserId("deleted-user"))
    }
    @Test fun mockOwnCommentUidSurvivesEditDeleteUndoAndUsesExistingSelfProfile() {
        val model = HomeFeedViewModel(MockFeedRepository()); val id = MockFeedRepository.AIRPODS_ID
        model.onCommentSubmit(id, "owned")
        val row = model.uiState.value.visibleCommentsByWishId[id]!!.last()
        assertEquals(MockViewerId, row.authorUserId)
        assertTrue(model.onCommentEdit(id, row.id, "edited"))
        val snapshot = model.onCommentDelete(id, row.id)!!
        assertEquals(MockViewerId, snapshot.comment.authorUserId)
        assertTrue(model.onCommentUndoDelete(snapshot))
        val restored = model.uiState.value.visibleCommentsByWishId[id]!!.last()
        assertEquals(MockViewerId, restored.authorUserId)
        val profile = model.uiState.value.mockProfile(UserProfileMockData.forUserId(MockViewerId)!!)
        assertEquals("@nickname", profile.nickname)
        assertEquals(model.uiState.value.followingIds.size, profile.followingCount)
        assertEquals(210, model.uiState.value.pointBalance)
        assertEquals("Commented", model.uiState.value.points.transactions.single().reason)
    }
    @Test fun firebaseWrapperUidSelectsActualProfileDespiteOldOrDuplicateNickname() = runBlocking {
        val document = CommentReadDocument("c", mapOf("wishId" to "w", "authorId" to "actual-author",
            "authorNickname" to "mina", "content" to "comment", "createdAt" to 1L, "voteChoice" to "BUY"))
        val read = CommentReadMapper.map(document, "w", "viewer")!!
        assertEquals("actual-author", commentAuthorUid(read.authorUserId))
        var requested: String? = null
        val gateway = object : UserProfileReadGateway {
        override fun observeReportedUserIds(userId: String) = kotlinx.coroutines.flow.flowOf(com.example.buyorbye.data.feed.read.ReadSnapshot(emptySet<String>(), false))
            override val authenticatedUserId = "viewer"
            override fun observeUser(viewer: String, target: String): Flow<ReadSnapshot<PublicUserProfile?>> {
                requested = target
                return flowOf(ReadSnapshot(PublicUserProfile(target, "Renamed actual author", null, setOf("one"), emptySet()), false))
            }
            override fun observeFollowing(viewer: String) = flowOf(ReadSnapshot(emptySet<String>(), false))
            override fun observeVotes(viewer: String) = flowOf(ReadSnapshot(emptyList<VoteReadDocument>(), false))
            override fun observeAuthorWishes(viewer: String, target: String, includeFollowers: Boolean) =
                flowOf(ReadSnapshot(emptyList<WishReadDocument>(), false))
        }
        val profile = UserProfileReadRepository(gateway).observe("viewer", commentAuthorUid(read.authorUserId)!!)
            .first { it is UserProfileReadState.Content } as UserProfileReadState.Content
        assertEquals("actual-author", requested)
        assertEquals("Renamed actual author", profile.toUi().nickname)
        assertEquals(1, profile.toUi().followersCount)
        assertEquals(VoteChoice.Buy, read.voteChoice)
        assertEquals("comment", read.comment.content)
    }
    @Test fun missingFirebaseUidStaysUnlinkedEvenWhenNicknameMatchesKnownFixture() {
        val read = CommentReadMapper.map(CommentReadDocument("c", mapOf("content" to "comment",
            "authorNickname" to "mina", "createdAt" to 1L)), "w", "viewer")!!
        assertNull(read.authorUserId)
        assertNull(commentAuthorUid(read.authorUserId))
        assertEquals("mina", read.comment.authorNickname)
    }
}
