package com.example.buyorbye.ui.comment

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.comment.*
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.ui.home.HomeFeedViewModel
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class MyCommentsRestrictionTest {
    private val now = Instant.parse("2026-11-29T03:00:00Z")
    private val wish = MockFeedRepository(Clock.fixed(now, ZoneOffset.UTC)).getWishes().first().copy(id = "w")
    private val comment = WishComment("c", "w", "me", "owned", true)
    private class Repo : CommentWriteRepository {
        override val authenticatedUserId = "viewer"
        var calls = 0; var result: CommentWriteResult = CommentWriteResult.ConfirmedFailure("generic")
        override suspend fun create(userId: String, wishId: String, nickname: String, profileUrl: String, content: String) = error("No create")
        override suspend fun update(userId: String, wishId: String, commentId: String, content: String) = error("No edit")
        override suspend fun delete(userId: String, wishId: String, commentId: String): CommentWriteResult { calls++; return result }
        override suspend fun restore(userId: String, snapshot: DeletedFirebaseComment): CommentWriteResult { calls++; return CommentWriteResult.Restored }
    }
    private fun holder(repo: Repo) = FirebaseCommentStateHolder(repo, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
    @Test fun knownResultEmitsRestrictionWithoutCallingDeleteOrCreatingUndo() {
        val r = Repo(); val h = holder(r); h.bind("viewer", "w")
        h.delete("viewer", "w", comment, wish.copy(purchaseStatus = PurchaseStatus.Bought))
        assertEquals(0, r.calls); assertEquals(1, h.state.value.restrictionSequence)
        assertEquals(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, h.state.value.message)
        assertNull(h.state.value.undoSnapshot); assertNull(h.state.value.expectedRead)
        assertEquals(0, h.state.value.deleteSequence)
    }
    @Test fun typedResultRaceGetsSameFeedbackWithoutSuccessfulDeleteState() {
        val r = Repo(); r.result = CommentWriteResult.ConfirmedFailure("closed", CommentFailureReason.PurchaseResult)
        val h = holder(r); h.bind("viewer", "w"); h.delete("viewer", "w", comment, wish)
        assertEquals(1, r.calls); assertEquals(FirebaseCommentPhase.ConfirmedFailure, h.state.value.phase)
        assertEquals(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, h.state.value.message)
        assertEquals(1, h.state.value.restrictionSequence); assertEquals(0, h.state.value.deleteSequence)
        assertNull(h.state.value.undoSnapshot); assertNull(h.state.value.expectedRead)
    }
    @Test fun genericPermissionNetworkAndUnknownFailuresAreNotPurchaseResultFeedback() {
        for (result in listOf(CommentWriteResult.ConfirmedFailure("permission denied"), CommentWriteResult.OutcomeUnknown)) {
            val r = Repo(); r.result = result
            val h = holder(r); h.bind("viewer", "w"); h.delete("viewer", "w", comment, wish)
            assertEquals(0, h.state.value.restrictionSequence)
            assertNotEquals(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, h.state.value.message)
            assertNull(h.state.value.undoSnapshot)
            if (result == CommentWriteResult.OutcomeUnknown) {
                h.delete("viewer", "w", comment, wish); assertEquals(1, r.calls)
            }
        }
    }
    @Test fun deadlineAloneStillAllowsDeleteAndVerifiedUndo() {
        val r = Repo(); r.result = CommentWriteResult.Deleted(DeletedFirebaseComment("w", "c",
            mapOf("authorId" to "viewer", "commentId" to "c", "wishId" to "w", "createdAt" to 1L, "content" to "owned")))
        val h = holder(r); h.bind("viewer", "w")
        h.delete("viewer", "w", comment, wish.copy(endsAt = now.minusSeconds(1)))
        assertEquals(1, r.calls); assertEquals(1, h.state.value.deleteSequence)
        assertEquals(0, h.state.value.restrictionSequence)
        h.acknowledgeRead("viewer", "w", CommentReadState.Content(emptyList(), 0))
        h.restore("viewer", "w")
        assertEquals(2, r.calls); assertNull(h.state.value.undoSnapshot)
    }
    @Test fun sharedUiDecisionKeepsKnownResultRowsAndNeverDispatchesDelete() {
        var calls = 0
        for (status in listOf(PurchaseStatus.Bought, PurchaseStatus.NotBought)) {
            assertEquals(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, requestCommentDelete(wish.copy(purchaseStatus = status)) { calls++ })
        }
        assertEquals(0, calls)
        assertNull(requestCommentDelete(wish.copy(endsAt = now.minusSeconds(1))) { calls++ })
        assertEquals(1, calls)
    }
    @Test fun inaccessibleOrForeignRowsAndSessionsCannotDispatchOrLeakRestriction() {
        var calls = 0
        assertNull(requestCommentDelete(wish.copy(isAccessible = false, purchaseStatus = PurchaseStatus.Bought)) { calls++ })
        val r = Repo(); val h = holder(r); h.bind("viewer", "w")
        h.delete("viewer", "w", comment.copy(isOwnedByCurrentUser = false), wish)
        h.delete("viewer", "w", comment, wish.copy(isAccessible = false))
        h.clear(); h.delete("viewer", "w", comment, wish)
        assertEquals(0, r.calls); assertEquals(0, calls); assertEquals(0, h.state.value.restrictionSequence)
    }
    @Test fun mockResultRestrictionPreservesCommentCountsPointsAndBlocksEveryCrudPath() {
        val repo = MockFeedRepository(Clock.fixed(now, ZoneOffset.UTC)); val m = HomeFeedViewModel(repo)
        val id = MockFeedRepository.AIRPODS_ID
        assertTrue(m.onCommentSubmit(id, "owned"))
        val row = m.uiState.value.visibleCommentsByWishId[id]!!.last()
        val deleted = m.onCommentDelete(id, row.id)!!; assertTrue(m.onCommentUndoDelete(deleted))
        repo.setPurchaseStatus(id, PurchaseStatus.Bought); m.updateClock()
        val state = m.uiState.value
        assertEquals(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, m.commentDeleteRestriction(id))
        assertNull(m.onCommentDelete(id, row.id)); assertFalse(m.onCommentEdit(id, row.id, "no"))
        assertFalse(m.onCommentSubmit(id, "no")); assertFalse(m.onCommentUndoDelete(deleted))
        assertEquals(state, m.uiState.value); assertEquals(210, m.uiState.value.pointBalance)
        assertEquals(10, m.uiState.value.points.transactions.single().amount)
    }
    @Test fun mockStaleVotingRowUsesCurrentRepositoryAndDeadlineDeleteUndoRemainAllowed() {
        var time = now
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId) = this
            override fun instant() = time
        }
        val repo = MockFeedRepository(clock); val m = HomeFeedViewModel(repo); val id = MockFeedRepository.AIRPODS_ID
        m.onCommentSubmit(id, "after deadline"); val c = m.uiState.value.visibleCommentsByWishId[id]!!.last()
        time = now.plusSeconds(100_000)
        val deleted = m.onCommentDelete(id, c.id)!!; assertTrue(m.onCommentUndoDelete(deleted))
        repo.setPurchaseStatus(id, PurchaseStatus.NotBought)
        assertEquals(PurchaseStatus.Voting, m.uiState.value.allWishes.first { it.id == id }.purchaseStatus)
        assertEquals(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, m.commentDeleteRestriction(id))
        assertNull(m.onCommentDelete(id, c.id)); assertEquals(210, m.uiState.value.pointBalance)
    }
}
