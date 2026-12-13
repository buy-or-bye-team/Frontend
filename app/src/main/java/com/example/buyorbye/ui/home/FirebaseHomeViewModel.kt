package com.example.buyorbye.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.read.FirebaseWishReadRepository
import com.example.buyorbye.data.feed.read.FirestoreWishReadGateway
import com.example.buyorbye.data.feed.read.WishFeedReadRepository
import com.example.buyorbye.data.feed.read.WishFeedReadState
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirebaseHomeDisplay { Loading, Content, Empty, FilterEmpty, AllInvalid, Error }

data class FirebaseHomeUiState(
    val uid: String? = null,
    val referenceTime: java.time.Instant = java.time.Instant.now(),
    val feed: WishFeedReadState = WishFeedReadState.Loading,
    val selectedTab: HomeTab = HomeTab.All,
    val selectedCategory: FeedCategoryFilter = FeedCategoryFilter.All,
    val selectedSort: FeedSortOption = FeedSortOption.EndingSoon,
) {
    val allItems: List<WishReadItem> get() = (feed as? WishFeedReadState.Content)?.items.orEmpty()
    val rejectedDocumentCount: Int get() = (feed as? WishFeedReadState.Content)?.rejectedDocumentCount ?: 0
    val accessExcludedDocumentCount: Int get() = (feed as? WishFeedReadState.Content)?.accessExcludedDocumentCount ?: 0
    val followingIds: Set<String>? get() = (feed as? WishFeedReadState.Content)?.followingIds
    fun homeFeed() = HomeFeedUiState(referenceTime = referenceTime, selectedTab = selectedTab, viewerId = uid,
        followingIds = followingIds.orEmpty(), selectedCategory = selectedCategory,
        selectedSort = selectedSort, allWishes = allItems.map { it.wish })
    val visibleItems: List<WishReadItem> get() {
        val byId = allItems.associateBy { it.wish.id }
        return homeFeed().visibleWishes.map { byId.getValue(it.id) }
    }
    val display: FirebaseHomeDisplay get() = when (feed) {
        WishFeedReadState.Loading -> FirebaseHomeDisplay.Loading
        is WishFeedReadState.Error -> FirebaseHomeDisplay.Error
        is WishFeedReadState.Content -> when {
            allItems.isEmpty() && rejectedDocumentCount > 0 && accessExcludedDocumentCount == 0 -> FirebaseHomeDisplay.AllInvalid
            allItems.isEmpty() -> FirebaseHomeDisplay.Empty
            visibleItems.isEmpty() -> FirebaseHomeDisplay.FilterEmpty
            else -> FirebaseHomeDisplay.Content
        }
    }
}

/** Lifecycle-neutral state owner for Fake Repository JVM tests and one ViewModel subscription. */
class FirebaseHomeStateHolder(
    private val repository: WishFeedReadRepository,
    private val scope: CoroutineScope,
    private val serverWaitMillis: Long = SERVER_WAIT_MILLIS,
) {
    init { require(serverWaitMillis > 0) }
    private val _state = MutableStateFlow(FirebaseHomeUiState())
    val state = _state.asStateFlow()
    private var subscription: Job? = null
    private var timeout: Job? = null
    private var generation = 0L

    fun bind(uid: String) {
        if (uid.isBlank()) { clear(); return }
        if (_state.value.uid == uid) return
        start(uid, resetFilters = true)
    }

    fun retry() {
        val uid = _state.value.uid ?: return
        start(uid, resetFilters = false)
    }

    /** Stop the feed listener while Friends owns the relationship listener; keep filters. */
    fun pause() {
        generation++
        subscription?.cancel()
        timeout?.cancel()
        subscription = null
        timeout = null
        _state.update { it.copy(feed = WishFeedReadState.Loading) }
    }

    fun resume(uid: String) {
        if (_state.value.uid == uid) start(uid, resetFilters = false) else bind(uid)
    }

    fun clear() {
        generation++
        subscription?.cancel()
        timeout?.cancel()
        subscription = null
        timeout = null
        _state.value = FirebaseHomeUiState()
    }

    fun onTabSelected(value: HomeTab) { _state.update { it.copy(selectedTab = value) } }
    fun onCategorySelected(value: FeedCategoryFilter) { _state.update { it.copy(selectedCategory = value) } }
    fun onSortApplied(value: FeedSortOption) { _state.update { it.copy(selectedSort = value) } }

    private fun start(uid: String, resetFilters: Boolean) {
        generation++
        val ticket = generation
        subscription?.cancel()
        timeout?.cancel()
        timeout = null
        _state.value = if (resetFilters) FirebaseHomeUiState(uid = uid) else _state.value.copy(feed = WishFeedReadState.Loading)
        armTimeout(uid, ticket)
        subscription = scope.launch {
            val clock = launch {
                while (true) {
                    _state.update { it.copy(referenceTime = java.time.Instant.now()) }
                    delay(60_000)
                }
            }
            try {
                repository.observeFeed(uid).collect { result ->
                    if (ticket != generation || _state.value.uid != uid) return@collect
                    _state.update { it.copy(feed = result) }
                    if (result == WishFeedReadState.Loading) armTimeout(uid, ticket)
                    else { timeout?.cancel(); timeout = null }
                    if (result is WishFeedReadState.Error) subscription?.cancel()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation && _state.value.uid == uid) {
                    timeout?.cancel()
                    timeout = null
                    _state.update { it.copy(feed = WishFeedReadState.Error(WishReadSource.Mapping)) }
                }
            } finally { clock.cancel() }
        }
    }

    private fun armTimeout(uid: String, ticket: Long) {
        if (timeout?.isActive == true) return
        timeout = scope.launch {
            delay(serverWaitMillis)
            if (ticket == generation && _state.value.uid == uid && _state.value.feed == WishFeedReadState.Loading) {
                _state.update { it.copy(feed = WishFeedReadState.Error(WishReadSource.Timeout)) }
                subscription?.cancel()
            }
        }
    }

    companion object { const val SERVER_WAIT_MILLIS = 15_000L }
}

class FirebaseHomeViewModel(
    repository: WishFeedReadRepository,
) : ViewModel() {
    internal val reports = com.example.buyorbye.data.social.FirebaseReportRepository()
    private val holder = FirebaseHomeStateHolder(repository, viewModelScope)
    val uiState = holder.state
    fun bind(uid: String) = holder.bind(uid)
    fun retry() = holder.retry()
    fun pause() = holder.pause()
    fun resume(uid: String) = holder.resume(uid)
    fun clear() = holder.clear()
    fun onTabSelected(value: HomeTab) = holder.onTabSelected(value)
    fun onCategorySelected(value: FeedCategoryFilter) = holder.onCategorySelected(value)
    fun onSortApplied(value: FeedSortOption) = holder.onSortApplied(value)
    override fun onCleared() { holder.clear() }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseHomeViewModel(FirebaseWishReadRepository(FirestoreWishReadGateway())) }
        }
    }
}
