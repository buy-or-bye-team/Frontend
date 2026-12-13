package com.example.buyorbye.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.data.feed.read.FirebaseWishDetailReadRepository
import com.example.buyorbye.data.feed.read.FirestoreCommentReadGateway
import com.example.buyorbye.data.feed.read.FirestoreWishReadGateway
import com.example.buyorbye.data.feed.read.WishDetailReadRepository
import com.example.buyorbye.data.feed.read.WishDetailReadState
import com.example.buyorbye.data.feed.read.WishReadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.buyorbye.data.feed.CloudFunctionsCommentSummaryService
import com.example.buyorbye.data.feed.CommentSummaryService
import com.example.buyorbye.data.feed.CommentSummaryException
import com.example.buyorbye.data.feed.EMPTY_COMMENT_SUMMARY
import com.example.buyorbye.data.feed.SummaryFailure
import com.example.buyorbye.data.feed.read.CommentReadItem
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

sealed interface DetailSummary {
    data object Hidden : DetailSummary
    data object Available : DetailSummary
    data object Loading : DetailSummary
    data class Success(val text: String, val fromCache: Boolean) : DetailSummary
    data object Empty : DetailSummary
    data class Error(val reason: SummaryFailure) : DetailSummary
}

data class FirebaseDetailUiState(
    val uid: String? = null,
    val wishId: String? = null,
    val detail: WishDetailReadState = WishDetailReadState.Loading,
    val comments: CommentReadState = CommentReadState.Loading,
    val summary: DetailSummary = DetailSummary.Hidden,
)

/** Only a server-confirmed, accessible Wish can start its comment listener. */
class FirebaseDetailStateHolder(
    private val repository: WishDetailReadRepository,
    private val scope: CoroutineScope,
    private val serverWaitMillis: Long = 15_000L,
    private val summaryService: CommentSummaryService? = null,
) {
    init { require(serverWaitMillis > 0) }
    private val _state = MutableStateFlow(FirebaseDetailUiState())
    val state = _state.asStateFlow()
    private var detailJob: Job? = null
    private var commentJob: Job? = null
    private var detailTimeout: Job? = null
    private var commentTimeout: Job? = null
    private var generation = 0L
    private var commentGeneration = 0L
    private var commentStarted = false
    private var summaryJob: Job? = null
    private var summaryGeneration = 0L
    private var initialSummaryHandled = false
    private var lastComments: List<CommentReadItem>? = null
    private var lastCacheTime: Long? = null
    private var invalidCacheTime: Long? = null

    @Synchronized
    fun bind(uid: String, wishId: String) {
        if (uid.isBlank() || wishId.isBlank()) { clear(); return }
        if (_state.value.uid == uid && _state.value.wishId == wishId) return
        start(uid, wishId)
    }
    @Synchronized
    fun retry() { val s = _state.value; if (s.uid != null && s.wishId != null) start(s.uid, s.wishId) }
    @Synchronized
    fun retryComments() {
        val s = _state.value
        if (s.uid != null && s.wishId != null && s.detail is WishDetailReadState.Content)
            startComments(s.uid, s.wishId, generation)
    }
    @Synchronized
    fun clear() {
        generation++
        discardSummary()
        initialSummaryHandled = false
        lastComments = null
        lastCacheTime = null
        invalidCacheTime = null
        detailJob?.cancel(); commentJob?.cancel(); detailTimeout?.cancel(); commentTimeout?.cancel()
        detailJob = null; commentJob = null; detailTimeout = null; commentTimeout = null
        commentStarted = false
        _state.value = FirebaseDetailUiState()
    }

    private fun start(uid: String, wishId: String) {
        clear()
        val ticket = generation
        _state.value = FirebaseDetailUiState(uid = uid, wishId = wishId)
        armDetailTimeout(uid, wishId, ticket)
        detailJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                repository.observeDetail(uid, wishId).collect { result ->
                    synchronized(this@FirebaseDetailStateHolder) {
                        if (!isCurrent(uid, wishId, ticket)) return@collect
                        if (result !is WishDetailReadState.Content) {
                            stopComments()
                            publishRead(_state.value.copy(detail = result, comments = CommentReadState.Loading))
                        } else {
                            publishRead(_state.value.copy(detail = result))
                            if (!commentStarted) startComments(uid, wishId, ticket)
                        }
                        if (result == WishDetailReadState.Loading) armDetailTimeout(uid, wishId, ticket)
                        else { detailTimeout?.cancel(); detailTimeout = null }
                        if (result is WishDetailReadState.Error) detailJob?.cancel()
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                synchronized(this@FirebaseDetailStateHolder) {
                    if (isCurrent(uid, wishId, ticket)) {
                        stopComments(); detailTimeout?.cancel()
                        publishRead(_state.value.copy(detail = WishDetailReadState.Error(WishReadSource.Mapping), comments = CommentReadState.Loading))
                    }
                }
            }
        }
        detailJob?.start()
    }

    private fun startComments(uid: String, wishId: String, ticket: Long) {
        stopComments()
        val commentTicket = commentGeneration
        commentStarted = true
        publishRead(_state.value.copy(comments = CommentReadState.Loading))
        armCommentTimeout(uid, wishId, ticket)
        commentJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                repository.observeComments(uid, wishId).collect { result ->
                    synchronized(this@FirebaseDetailStateHolder) {
                        if (commentGeneration != commentTicket || !isCurrent(uid, wishId, ticket) || _state.value.detail !is WishDetailReadState.Content) return@collect
                        publishRead(_state.value.copy(comments = result))
                        if (result == CommentReadState.Loading) armCommentTimeout(uid, wishId, ticket)
                        else { commentTimeout?.cancel(); commentTimeout = null }
                        if (result is CommentReadState.Error) commentJob?.cancel()
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                synchronized(this@FirebaseDetailStateHolder) {
                    if (commentTicket == commentGeneration && isCurrent(uid, wishId, ticket) && _state.value.detail is WishDetailReadState.Content)
                        publishRead(_state.value.copy(comments = CommentReadState.Error(WishReadSource.Comments)))
                }
            }
        }
        commentJob?.start()
    }

    private fun stopComments() {
        commentGeneration++
        commentJob?.cancel(); commentTimeout?.cancel()
        commentJob = null; commentTimeout = null
        commentStarted = false
    }
    private fun armDetailTimeout(uid: String, wishId: String, ticket: Long) {
        if (detailTimeout?.isActive == true) return
        detailTimeout = scope.launch {
            delay(serverWaitMillis)
            synchronized(this@FirebaseDetailStateHolder) {
                if (isCurrent(uid, wishId, ticket) && _state.value.detail == WishDetailReadState.Loading) {
                    stopComments()
                    publishRead(_state.value.copy(detail = WishDetailReadState.Error(WishReadSource.Timeout), comments = CommentReadState.Loading))
                    detailJob?.cancel()
                }
            }
        }
    }
    private fun armCommentTimeout(uid: String, wishId: String, ticket: Long) {
        if (commentTimeout?.isActive == true) return
        val commentTicket = commentGeneration
        commentTimeout = scope.launch {
            delay(serverWaitMillis)
            synchronized(this@FirebaseDetailStateHolder) {
                if (commentTicket == commentGeneration && isCurrent(uid, wishId, ticket) &&
                    _state.value.detail is WishDetailReadState.Content && _state.value.comments == CommentReadState.Loading) {
                    publishRead(_state.value.copy(comments = CommentReadState.Error(WishReadSource.Timeout)))
                    commentJob?.cancel()
                }
            }
        }
    }
    // Called under the same monitor as the detail/comment listener generation checks.
    private fun publishRead(next: FirebaseDetailUiState) {
        val service = summaryService
        val uid = next.uid
        val wishId = next.wishId
        val item = (next.detail as? WishDetailReadState.Content)?.item
        val comments = next.comments as? CommentReadState.Content
        if (service == null || uid == null || wishId == null || item?.wish?.id != wishId ||
            !service.isCurrentUser(uid) || comments == null || comments.hasPendingWrites ||
            comments.rejectedDocumentCount != 0) {
            discardSummary()
            _state.value = next.copy(summary = DetailSummary.Hidden)
            return
        }

        val cacheTime = item.metadata.aiSummaryUpdatedAtMillis
        val commentsChanged = lastComments != null && lastComments != comments.items
        val cacheReset = lastCacheTime != null && cacheTime == null
        if (commentsChanged || cacheReset) {
            invalidCacheTime = lastCacheTime
            discardSummary()
        }
        lastComments = comments.items
        lastCacheTime = cacheTime

        val cached = item.metadata.aiCommentSummary
        val latest = comments.items.maxOfOrNull { it.createdAtMillis } ?: 0L
        val result = when {
            comments.items.isEmpty() -> DetailSummary.Empty
            !cached.isNullOrBlank() && cached != EMPTY_COMMENT_SUMMARY && cacheTime != null &&
                cacheTime > 0 && cacheTime >= latest && cacheTime != invalidCacheTime ->
                DetailSummary.Success(cached, fromCache = true)
            commentsChanged || cacheReset || next.summary == DetailSummary.Hidden ||
                (next.summary is DetailSummary.Success && next.summary.fromCache) -> DetailSummary.Available
            else -> next.summary
        }
        if (result is DetailSummary.Success && result.fromCache || result == DetailSummary.Empty) {
            discardSummary()
        }
        _state.value = next.copy(summary = result)
        if (!initialSummaryHandled) {
            initialSummaryHandled = true
            if (result == DetailSummary.Available) requestSummary()
        }
    }

    private fun discardSummary() {
        summaryGeneration++
        summaryJob?.cancel()
        summaryJob = null
    }

    @Synchronized
    fun requestSummary() {
        val service = summaryService ?: return
        val state = _state.value
        val uid = state.uid ?: return
        val wishId = state.wishId ?: return
        if (state.summary != DetailSummary.Available && state.summary !is DetailSummary.Error) return
        if (!service.isCurrentUser(uid)) return
        val ticket = ++summaryGeneration
        _state.value = state.copy(summary = DetailSummary.Loading)
        summaryJob = scope.launch(start = CoroutineStart.LAZY) {
            val result = try {
                val text = service.summarize(uid, wishId)
                if (text == EMPTY_COMMENT_SUMMARY) DetailSummary.Empty
                else DetailSummary.Success(text, fromCache = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: CommentSummaryException) {
                DetailSummary.Error(error.reason)
            } catch (_: Exception) {
                DetailSummary.Error(SummaryFailure.Unavailable)
            }
            synchronized(this@FirebaseDetailStateHolder) {
                if (ticket == summaryGeneration) {
                    val current = _state.value
                    val visible = current.uid == uid && current.wishId == wishId &&
                        current.detail is WishDetailReadState.Content && service.isCurrentUser(uid)
                    _state.value = current.copy(summary = if (visible) result else DetailSummary.Hidden)
                    summaryJob = null
                }
            }
        }
        summaryJob?.start()
    }

    private fun isCurrent(uid: String, wishId: String, ticket: Long) =
        generation == ticket && _state.value.uid == uid && _state.value.wishId == wishId
}

class FirebaseDetailViewModel(repository: WishDetailReadRepository, private val service: CommentSummaryService) : ViewModel() {
    private val holder = FirebaseDetailStateHolder(repository, viewModelScope, summaryService = service)
    val uiState = holder.state
    fun bind(uid: String, wishId: String) = holder.bind(uid, wishId)
    fun retry() = holder.retry()
    fun retryComments() = holder.retryComments()
    fun requestSummary() = holder.requestSummary()
    fun hasSummarySession(uid: String) = service.isCurrentUser(uid)
    fun clear() = holder.clear()
    override fun onCleared() { holder.clear() }
    companion object {
        fun factory(activeSession: (String) -> Boolean): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                FirebaseDetailViewModel(FirebaseWishDetailReadRepository(
                    FirestoreWishReadGateway(), FirestoreCommentReadGateway()),
                    CloudFunctionsCommentSummaryService(activeSession))
            }
        }
    }
}
