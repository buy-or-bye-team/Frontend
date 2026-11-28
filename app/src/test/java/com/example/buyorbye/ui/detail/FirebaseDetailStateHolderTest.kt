package com.example.buyorbye.ui.detail

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.data.feed.read.WishDetailReadRepository
import com.example.buyorbye.data.feed.read.WishDetailReadState
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadMetadata
import com.example.buyorbye.data.feed.read.WishReadSource
import com.example.buyorbye.data.feed.CommentSummaryService
import com.example.buyorbye.data.feed.CommentSummaryException
import com.example.buyorbye.data.feed.EMPTY_COMMENT_SUMMARY
import com.example.buyorbye.data.feed.SummaryFailure
import com.example.buyorbye.data.feed.WishComment
import com.example.buyorbye.data.feed.read.CommentReadItem
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseDetailStateHolderTest {
    private fun content(id: String) = WishDetailReadState.Content(WishReadItem(
        Wish(id, "author", FeedScope.Public, WishCategory.Electronics, id, 100, "USD", 0, 0, 0,
            Instant.ofEpochMilli(1), null, WishCardVariant.SoftDualTone),
        WishReadMetadata(null, null, null, null, null, null, null, null)))
    private suspend fun until(check: () -> Boolean) = withTimeout(2000) { while (!check()) delay(10) }

    @Test fun startsCommentsOnlyAfterAccessAndClearsThemOnRevocation() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseDetailStateHolder(fake, scope)
            holder.bind("uid", "wish")
            until { fake.detailStarts.get() == 1 }
            assertEquals(0, fake.commentStarts.get())
            fake.detail("uid", "wish").value = content("wish")
            until { fake.commentStarts.get() == 1 }
            fake.comments("uid", "wish").value = CommentReadState.Content(emptyList(), 0)
            until { holder.state.value.comments is CommentReadState.Content }
            fake.detail("uid", "wish").value = WishDetailReadState.Restricted
            until { holder.state.value.detail == WishDetailReadState.Restricted }
            assertEquals(CommentReadState.Loading, holder.state.value.comments)
            until { fake.commentActive.get() == 0 }
            holder.clear()
            until { fake.detailActive.get() == 0 }
            assertEquals(null, holder.state.value.uid)
        } finally { scope.cancel() }
    }

    @Test fun uncertainAccessStopsCommentsUntilServerAccessReturns() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseDetailStateHolder(fake, scope)
            holder.bind("uid", "wish")
            fake.detail("uid", "wish").value = content("wish")
            until { fake.commentActive.get() == 1 }
            fake.comments("uid", "wish").value = CommentReadState.Content(emptyList(), 0)
            until { holder.state.value.comments is CommentReadState.Content }

            // The read repository emits Loading for pending access metadata.
            fake.detail("uid", "wish").value = WishDetailReadState.Loading
            until { holder.state.value.detail == WishDetailReadState.Loading }
            assertEquals(CommentReadState.Loading, holder.state.value.comments)
            until { fake.commentActive.get() == 0 }

            fake.detail("uid", "wish").value = content("wish")
            until { fake.commentStarts.get() == 2 }
            holder.clear()
            until { fake.commentActive.get() == 0 }
        } finally { scope.cancel() }
    }

    @Test fun switchesIdentityRetriesAndIgnoresPreviousResults() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseDetailStateHolder(fake, scope)
            holder.bind("a", "one")
            fake.detail("a", "one").value = content("one")
            until { holder.state.value.detail is WishDetailReadState.Content }
            holder.bind("b", "two")
            assertEquals("b", holder.state.value.uid)
            assertEquals(WishDetailReadState.Loading, holder.state.value.detail)
            fake.detail("a", "one").value = WishDetailReadState.Missing
            delay(30)
            assertEquals(WishDetailReadState.Loading, holder.state.value.detail)
            fake.detail("b", "two").value = WishDetailReadState.Missing
            until { holder.state.value.detail == WishDetailReadState.Missing }
            holder.retry()
            until { fake.detailStarts.get() == 3 }
            until { holder.state.value.detail == WishDetailReadState.Missing }
            assertEquals(WishDetailReadState.Missing, holder.state.value.detail)
            holder.bind("b", "two")
            assertEquals(3, fake.detailStarts.get())
        } finally { scope.cancel() }
    }

    @Test fun initialServerTimeoutIsErrorAndDoesNotStartComments() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseDetailStateHolder(fake, scope, serverWaitMillis = 40)
            holder.bind("uid", "wish")
            until { holder.state.value.detail == WishDetailReadState.Error(WishReadSource.Timeout) }
            assertEquals(0, fake.commentStarts.get())
            until { fake.detailActive.get() == 0 }
        } finally { scope.cancel() }
    }

    private class DelayedSummary : CommentSummaryService {
        var activeUid = "a"
        val replies = mutableListOf<Continuation<String>>()
        override fun isCurrentUser(uid: String) = uid == activeUid

        // The reply can arrive even after the caller has abandoned its screen.
        override suspend fun summarize(uid: String, wishId: String, forceRefresh: Boolean): String =
            suspendCoroutine { replies.add(it) }
    }

    private inner class SummaryScreen {
        val reads = FakeRepository()
        val api = DelayedSummary()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val holder = FirebaseDetailStateHolder(reads, scope, summaryService = api)
        val state get() = holder.state.value

        fun open(uid: String = "a", wish: String = "one", text: String? = "first",
                 cache: String? = null, at: Long? = null) {
            api.activeUid = uid
            holder.bind(uid, wish)
            metadata(uid, wish, cache, at)
            comments(uid, wish, text)
        }

        fun metadata(uid: String, wish: String, cache: String?, at: Long?) {
            val item = content(wish).item
            reads.detail(uid, wish).value = WishDetailReadState.Content(item.copy(
                metadata = item.metadata.copy(aiCommentSummary = cache, aiSummaryUpdatedAtMillis = at)))
        }

        fun comments(uid: String, wish: String, text: String?) {
            val items = if (text == null) emptyList() else listOf(CommentReadItem(
                WishComment("comment", wish, "Author", text), "author", null, 5, null))
            reads.comments(uid, wish).value = CommentReadState.Content(items, 0)
        }
    }

    @Test fun summaryStartsOnceAndManualRetryDoesNotRestartDetailOrComments() {
        val screen = SummaryScreen()
        try {
            screen.open()
            assertEquals(DetailSummary.Loading, screen.state.summary)
            screen.holder.bind("a", "one")
            screen.holder.requestSummary()
            assertEquals(1, screen.api.replies.size)
            screen.api.replies.single().resumeWithException(CommentSummaryException(SummaryFailure.Permission))
            assertEquals(DetailSummary.Error(SummaryFailure.Permission), screen.state.summary)
            assertTrue(screen.state.detail is WishDetailReadState.Content)
            assertTrue(screen.state.comments is CommentReadState.Content)
            screen.holder.bind("a", "one")
            assertEquals(1, screen.api.replies.size)
            screen.holder.requestSummary()
            screen.api.replies.last().resume("new summary")
            assertEquals(DetailSummary.Success("new summary", fromCache = false), screen.state.summary)
            assertEquals(1, screen.reads.detailStarts.get())
            assertEquals(1, screen.reads.commentStarts.get())
        } finally { screen.scope.cancel() }
    }

    @Test fun emptyAndFreshCacheAvoidCallsAndInvalidatedTextCannotReappear() {
        val screen = SummaryScreen()
        try {
            screen.open(text = null)
            assertEquals(DetailSummary.Empty, screen.state.summary)
            screen.open(wish = "two", cache = "stored", at = 10)
            assertEquals(DetailSummary.Success("stored", fromCache = true), screen.state.summary)
            assertEquals(0, screen.api.replies.size)
            screen.comments("a", "two", "edited at the same creation time")
            assertEquals(DetailSummary.Available, screen.state.summary)
            screen.metadata("a", "two", "stored", null)
            assertEquals(DetailSummary.Available, screen.state.summary)
            screen.holder.requestSummary()
            screen.api.replies.single().resume(EMPTY_COMMENT_SUMMARY)
            assertEquals(DetailSummary.Empty, screen.state.summary)
        } finally { screen.scope.cancel() }
    }

    @Test fun oldAccountWishAndDisposedScreenCannotReceiveLateSummary() {
        val screen = SummaryScreen()
        try {
            screen.open()
            screen.open(uid = "b")
            screen.open(uid = "b", wish = "two")
            screen.api.replies[0].resume("old account")
            screen.api.replies[1].resume("old wish")
            assertEquals(DetailSummary.Loading, screen.state.summary)
            screen.holder.clear()
            screen.api.replies[2].resume("disposed screen")
            assertEquals(DetailSummary.Hidden, screen.state.summary)
        } finally { screen.scope.cancel() }
    }

    @Test fun changedCommentsAndRevokedAccessDiscardOutstandingReplies() {
        val screen = SummaryScreen()
        try {
            screen.open()
            screen.comments("a", "one", "changed")
            screen.api.replies.single().resume("before edit")
            assertEquals(DetailSummary.Available, screen.state.summary)
            screen.holder.requestSummary()
            screen.reads.detail("a", "one").value = WishDetailReadState.Restricted
            screen.api.replies.last().resume("restricted")
            assertEquals(DetailSummary.Hidden, screen.state.summary)
            screen.metadata("a", "one", null, null)
            assertEquals(DetailSummary.Available, screen.state.summary)
            assertEquals(2, screen.api.replies.size)
        } finally { screen.scope.cancel() }
    }

    @Test fun cacheResetAndMissingWishDiscardRepliesWithoutAnotherAutomaticRequest() {
        val screen = SummaryScreen()
        try {
            screen.open(cache = "older than the comment", at = 1)
            assertEquals(DetailSummary.Loading, screen.state.summary)
            screen.metadata("a", "one", "older than the comment", null)
            screen.api.replies.single().resume("invalidated")
            assertEquals(DetailSummary.Available, screen.state.summary)
            screen.holder.requestSummary()
            screen.reads.detail("a", "one").value = WishDetailReadState.Missing
            screen.api.replies.last().resumeWithException(CommentSummaryException(SummaryFailure.Unavailable))
            assertEquals(DetailSummary.Hidden, screen.state.summary)
            assertEquals(2, screen.api.replies.size)
        } finally { screen.scope.cancel() }
    }

    @Test fun pendingOrRejectedCommentsAndAuthLossSuppressSummary() {
        val screen = SummaryScreen()
        try {
            screen.open(cache = "expired", at = null)
            screen.reads.comments("a", "one").value = CommentReadState.Content(emptyList(), 0, true)
            screen.api.replies.single().resume("late")
            assertEquals(DetailSummary.Hidden, screen.state.summary)
            screen.reads.comments("a", "one").value = CommentReadState.Content(emptyList(), 1)
            assertEquals(DetailSummary.Hidden, screen.state.summary)
            screen.comments("a", "one", "back")
            screen.holder.requestSummary()
            screen.api.activeUid = "other"
            screen.api.replies.last().resume("signed out")
            assertEquals(DetailSummary.Hidden, screen.state.summary)
        } finally { screen.scope.cancel() }
    }

    private class FakeRepository : WishDetailReadRepository {
        val detailStarts = AtomicInteger()
        val detailActive = AtomicInteger()
        val commentStarts = AtomicInteger()
        val commentActive = AtomicInteger()
        private val details = ConcurrentHashMap<String, MutableStateFlow<WishDetailReadState>>()
        private val commentFlows = ConcurrentHashMap<String, MutableStateFlow<CommentReadState>>()
        private fun key(uid: String, id: String) = "$uid/$id"
        fun detail(uid: String, id: String) = details.computeIfAbsent(key(uid, id)) {
            MutableStateFlow(WishDetailReadState.Loading) }
        fun comments(uid: String, id: String) = commentFlows.computeIfAbsent(key(uid, id)) {
            MutableStateFlow(CommentReadState.Loading) }
        override fun observeDetail(userId: String, wishId: String): Flow<WishDetailReadState> = flow {
            detailStarts.incrementAndGet(); detailActive.incrementAndGet()
            try { emitAll(detail(userId, wishId)) } finally { detailActive.decrementAndGet() }
        }
        override fun observeComments(userId: String, wishId: String): Flow<CommentReadState> = flow {
            commentStarts.incrementAndGet(); commentActive.incrementAndGet()
            try { emitAll(comments(userId, wishId)) } finally { commentActive.decrementAndGet() }
        }
    }
}
