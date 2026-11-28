package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.read.WishFeedReadRepository
import com.example.buyorbye.data.feed.read.WishFeedReadState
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

class FirebaseHomeStateHolderTest {
    private fun item(id: String, scope: FeedScope = FeedScope.Public, category: WishCategory = WishCategory.Electronics,
                     price: Long = 100L, created: Long = 100L): WishReadItem = WishReadItem(
        Wish(id, "author", scope, category, id, price, "USD", 1, 2, 3,
            Instant.ofEpochMilli(created), null, WishCardVariant.SoftDualTone, authorUserId = "author"),
        WishReadMetadata(null, null, null, null, null, null, null, null),
    )
    private suspend fun until(check: () -> Boolean) = withTimeout(2000) { while (!check()) delay(10) }

    @Test fun showsRealEmptyFilterEmptyAndAllInvalidSeparately() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseHomeStateHolder(fake, scope)
            holder.bind("uid-a")
            assertEquals(FirebaseHomeDisplay.Loading, holder.state.value.display)
            fake.emit("uid-a", WishFeedReadState.Content(emptyList(), 0))
            until { holder.state.value.display == FirebaseHomeDisplay.Empty }
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("one")), 0))
            until { holder.state.value.display == FirebaseHomeDisplay.Content }
            holder.onCategorySelected(FeedCategoryFilter.Beauty)
            assertEquals(FirebaseHomeDisplay.FilterEmpty, holder.state.value.display)
            fake.emit("uid-a", WishFeedReadState.Content(emptyList(), 2))
            until { holder.state.value.display == FirebaseHomeDisplay.AllInvalid }
            fake.emit("uid-a", WishFeedReadState.Content(emptyList(), 1, 1))
            until { holder.state.value.display == FirebaseHomeDisplay.Empty }
        } finally { scope.cancel() }
    }

    @Test fun filtersAndSortsLocallyWithoutResubscribingAndKeepsSelectionsOnUpdates() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseHomeStateHolder(fake, scope)
            holder.bind("uid-a")
            fake.emit("uid-a", WishFeedReadState.Content(listOf(
                item("cheap", price = 100), item("expensive", price = 300),
                item("friend", scope = FeedScope.Friends, price = 500),
            ), 0, followingIds = setOf("author")))
            until { holder.state.value.visibleItems.size == 3 }
            holder.onSortApplied(FeedSortOption.PriceHighToLow)
            assertEquals(listOf("friend", "expensive", "cheap"), holder.state.value.visibleItems.map { it.wish.id })
            holder.onTabSelected(HomeTab.Following)
            assertEquals(listOf("friend", "expensive", "cheap"), holder.state.value.visibleItems.map { it.wish.id })
            holder.onCategorySelected(FeedCategoryFilter.Beauty)
            assertTrue(holder.state.value.visibleItems.isEmpty())
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("new", FeedScope.Friends, WishCategory.Beauty)), 0, followingIds = setOf("author")))
            until { holder.state.value.visibleItems.map { it.wish.id } == listOf("new") }
            holder.bind("uid-a")
            assertEquals(1, fake.starts)
            holder.pause()
            until { fake.active == 0 }
            assertEquals(FeedCategoryFilter.Beauty, holder.state.value.selectedCategory)
            assertEquals(HomeTab.Following, holder.state.value.selectedTab)
            holder.resume("uid-a")
            until { fake.starts == 2 }
            assertEquals(FeedSortOption.PriceHighToLow, holder.state.value.selectedSort)
        } finally { scope.cancel() }
    }

    @Test fun timeoutClearsSubscriptionAndRetryStartsFreshRead() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseHomeStateHolder(fake, scope, serverWaitMillis = 40)
            holder.bind("uid-a")
            until { holder.state.value.feed == WishFeedReadState.Error(WishReadSource.Timeout) }
            until { fake.active == 0 }
            holder.retry()
            until { fake.starts == 2 }
            assertEquals(FirebaseHomeDisplay.Loading, holder.state.value.display)
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("safe")), 0))
            until { holder.state.value.display == FirebaseHomeDisplay.Content }
        } finally { scope.cancel() }
    }

    @Test fun laterAuxiliaryErrorRemovesOldContent() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseHomeStateHolder(fake, scope)
            holder.bind("uid-a")
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("safe")), 0))
            until { holder.state.value.display == FirebaseHomeDisplay.Content }
            fake.emit("uid-a", WishFeedReadState.Error(WishReadSource.Hidden))
            until { holder.state.value.display == FirebaseHomeDisplay.Error }
            assertTrue(holder.state.value.allItems.isEmpty())
            until { fake.active == 0 }
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("late")), 0))
            delay(30)
            assertEquals(FirebaseHomeDisplay.Error, holder.state.value.display)
        } finally { scope.cancel() }
    }

    @Test fun uidSwitchAndLogoutClearDataAndCancelOldCollection() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val fake = FakeRepository()
            val holder = FirebaseHomeStateHolder(fake, scope)
            holder.bind("uid-a")
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("old")), 0))
            until { holder.state.value.display == FirebaseHomeDisplay.Content }
            holder.onCategorySelected(FeedCategoryFilter.Beauty)
            holder.bind("uid-b")
            assertEquals("uid-b", holder.state.value.uid)
            assertEquals(FeedCategoryFilter.All, holder.state.value.selectedCategory)
            assertTrue(holder.state.value.allItems.isEmpty())
            fake.emit("uid-a", WishFeedReadState.Content(listOf(item("late")), 0))
            delay(30)
            assertTrue(holder.state.value.allItems.isEmpty())
            fake.emit("uid-b", WishFeedReadState.Content(listOf(item("new")), 0))
            until { holder.state.value.allItems.firstOrNull()?.wish?.id == "new" }
            holder.clear()
            assertEquals(null, holder.state.value.uid)
            assertTrue(holder.state.value.allItems.isEmpty())
            until { fake.active == 0 }
        } finally { scope.cancel() }
    }

    private class FakeRepository : WishFeedReadRepository {
        val feeds = ConcurrentHashMap<String, MutableStateFlow<WishFeedReadState>>()
        private val startCount = AtomicInteger()
        private val activeCount = AtomicInteger()
        val starts get() = startCount.get()
        val active get() = activeCount.get()
        private fun feed(uid: String) = feeds.computeIfAbsent(uid) { MutableStateFlow(WishFeedReadState.Loading) }
        fun emit(uid: String, value: WishFeedReadState) { feed(uid).value = value }
        override fun observeFeed(userId: String): Flow<WishFeedReadState> = flow {
            startCount.incrementAndGet()
            activeCount.incrementAndGet()
            try { emitAll(feed(userId)) }
            finally { activeCount.decrementAndGet() }
        }
    }
}
