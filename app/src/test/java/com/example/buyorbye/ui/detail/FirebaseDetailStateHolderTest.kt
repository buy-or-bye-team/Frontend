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
