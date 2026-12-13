package com.example.buyorbye.ui.navigation

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.ui.detail.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class CommentAuthorDetailSessionTest {
    private class Reads : WishDetailReadRepository {
        var detailStarts = 0; var commentStarts = 0; var active = 0
        val detail = MutableStateFlow<WishDetailReadState>(WishDetailReadState.Loading)
        val comments = MutableStateFlow<CommentReadState>(CommentReadState.Content(listOf(
            CommentReadItem(WishComment("c", "w", "old name", "unchanged"), "author-uid", null, 1L, VoteChoice.Buy)), 0))
        override fun observeDetail(uid: String, wishId: String): Flow<WishDetailReadState> = flow {
            detailStarts++; active++; try { emitAll(detail) } finally { active-- }
        }
        override fun observeComments(uid: String, wishId: String): Flow<CommentReadState> = flow {
            commentStarts++; active++; try { emitAll(comments) } finally { active-- }
        }
    }
    private class Summary : CommentSummaryService {
        var uid = "viewer"; var calls = 0
        override fun isCurrentUser(uid: String) = uid == this.uid
        override suspend fun summarize(uid: String, wishId: String, forceRefresh: Boolean): String { calls++; return "one summary" }
    }
    private class Session {
        val reads = Reads(); val api = Summary()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val holder = FirebaseDetailStateHolder(reads, scope, summaryService = api)
        fun open() {
            holder.bind("viewer", "w")
            val wish = MockFeedRepository().getWishes().first().copy(id = "w")
            reads.detail.value = WishDetailReadState.Content(WishReadItem(wish,
                WishReadMetadata(null, null, null, null, null, null, null, null)))
        }
        fun clear() { holder.clear(); scope.cancel() }
    }
    @Test fun authorProfileRoundTripAndNestedSameWishPreserveReadAndAiSession() {
        val pool = AuthorNavigationSessions(::Session, Session::clear)
        val first = pool.retain("viewer/w", "original"); first.open()
        val initial = first.holder.state.value
        assertEquals(1, first.api.calls)
        val nested = pool.retain("viewer/w", "nested"); nested.holder.bind("viewer", "w")
        assertSame(first, nested)
        assertEquals(initial, nested.holder.state.value)
        pool.release("nested")
        first.holder.bind("viewer", "w")
        assertEquals(1, first.api.calls); assertEquals(1, first.reads.detailStarts); assertEquals(1, first.reads.commentStarts)
        assertEquals(VoteChoice.Buy, (first.holder.state.value.comments as CommentReadState.Content).items.single().voteChoice)
        pool.release("original")
        assertEquals(0, first.reads.active); assertNull(first.holder.state.value.uid)
    }
    @Test fun coveredDetailStillWithdrawsCommentsAndSummaryWhenAccessIsRevoked() {
        val s = Session(); s.open()
        s.reads.detail.value = WishDetailReadState.Restricted
        assertEquals(WishDetailReadState.Restricted, s.holder.state.value.detail)
        assertEquals(CommentReadState.Loading, s.holder.state.value.comments)
        assertEquals(DetailSummary.Hidden, s.holder.state.value.summary)
        s.holder.bind("viewer", "w")
        assertEquals(WishDetailReadState.Restricted, s.holder.state.value.detail)
        assertEquals(1, s.api.calls)
        s.clear(); assertEquals(0, s.reads.active)
    }
    @Test fun scopeEndRejectsLateOldReadAndNewAccountStartsIndependent() {
        val pool = AuthorNavigationSessions(::Session, Session::clear)
        val old = pool.retain("old/w", "old"); old.open(); pool.clear()
        old.reads.comments.value = CommentReadState.Content(emptyList(), 0)
        assertNull(old.holder.state.value.uid); assertEquals(0, old.reads.active)
        val next = pool.retain("new/w", "next")
        assertNotSame(old, next); assertNull(next.holder.state.value.uid)
        pool.clear()
    }
}
