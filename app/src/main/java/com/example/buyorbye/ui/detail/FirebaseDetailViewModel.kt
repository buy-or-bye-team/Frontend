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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FirebaseDetailUiState(
    val uid: String? = null,
    val wishId: String? = null,
    val detail: WishDetailReadState = WishDetailReadState.Loading,
    val comments: CommentReadState = CommentReadState.Loading,
)

/** Only a server-confirmed, accessible Wish can start its comment listener. */
class FirebaseDetailStateHolder(
    private val repository: WishDetailReadRepository,
    private val scope: CoroutineScope,
    private val serverWaitMillis: Long = 15_000L,
) {
    init { require(serverWaitMillis > 0) }
    private val _state = MutableStateFlow(FirebaseDetailUiState())
    val state = _state.asStateFlow()
    private var detailJob: Job? = null
    private var commentJob: Job? = null
    private var detailTimeout: Job? = null
    private var commentTimeout: Job? = null
    private var generation = 0L
    private var commentStarted = false

    fun bind(uid: String, wishId: String) {
        if (uid.isBlank() || wishId.isBlank()) { clear(); return }
        if (_state.value.uid == uid && _state.value.wishId == wishId) return
        start(uid, wishId)
    }
    fun retry() { val s = _state.value; if (s.uid != null && s.wishId != null) start(s.uid, s.wishId) }
    fun retryComments() {
        val s = _state.value
        if (s.uid != null && s.wishId != null && s.detail is WishDetailReadState.Content)
            startComments(s.uid, s.wishId, generation)
    }
    fun clear() {
        generation++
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
        detailJob = scope.launch {
            try {
                repository.observeDetail(uid, wishId).collect { result ->
                    if (!isCurrent(uid, wishId, ticket)) return@collect
                    if (result !is WishDetailReadState.Content) {
                        stopComments()
                        _state.update { it.copy(detail = result, comments = CommentReadState.Loading) }
                    } else {
                        _state.update { it.copy(detail = result) }
                        if (!commentStarted) startComments(uid, wishId, ticket)
                    }
                    if (result == WishDetailReadState.Loading) armDetailTimeout(uid, wishId, ticket)
                    else { detailTimeout?.cancel(); detailTimeout = null }
                    if (result is WishDetailReadState.Error) detailJob?.cancel()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (isCurrent(uid, wishId, ticket)) {
                    stopComments(); detailTimeout?.cancel()
                    _state.update { it.copy(detail = WishDetailReadState.Error(WishReadSource.Mapping), comments = CommentReadState.Loading) }
                }
            }
        }
    }

    private fun startComments(uid: String, wishId: String, ticket: Long) {
        stopComments()
        commentStarted = true
        _state.update { it.copy(comments = CommentReadState.Loading) }
        armCommentTimeout(uid, wishId, ticket)
        commentJob = scope.launch {
            try {
                repository.observeComments(uid, wishId).collect { result ->
                    if (!isCurrent(uid, wishId, ticket) || _state.value.detail !is WishDetailReadState.Content) return@collect
                    _state.update { it.copy(comments = result) }
                    if (result == CommentReadState.Loading) armCommentTimeout(uid, wishId, ticket)
                    else { commentTimeout?.cancel(); commentTimeout = null }
                    if (result is CommentReadState.Error) commentJob?.cancel()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (isCurrent(uid, wishId, ticket) && _state.value.detail is WishDetailReadState.Content)
                    _state.update { it.copy(comments = CommentReadState.Error(WishReadSource.Comments)) }
            }
        }
    }

    private fun stopComments() {
        commentJob?.cancel(); commentTimeout?.cancel()
        commentJob = null; commentTimeout = null
        commentStarted = false
    }
    private fun armDetailTimeout(uid: String, wishId: String, ticket: Long) {
        if (detailTimeout?.isActive == true) return
        detailTimeout = scope.launch {
            delay(serverWaitMillis)
            if (isCurrent(uid, wishId, ticket) && _state.value.detail == WishDetailReadState.Loading) {
                stopComments()
                _state.update { it.copy(detail = WishDetailReadState.Error(WishReadSource.Timeout), comments = CommentReadState.Loading) }
                detailJob?.cancel()
            }
        }
    }
    private fun armCommentTimeout(uid: String, wishId: String, ticket: Long) {
        if (commentTimeout?.isActive == true) return
        commentTimeout = scope.launch {
            delay(serverWaitMillis)
            if (isCurrent(uid, wishId, ticket) && _state.value.detail is WishDetailReadState.Content &&
                _state.value.comments == CommentReadState.Loading) {
                _state.update { it.copy(comments = CommentReadState.Error(WishReadSource.Timeout)) }
                commentJob?.cancel()
            }
        }
    }
    private fun isCurrent(uid: String, wishId: String, ticket: Long) =
        generation == ticket && _state.value.uid == uid && _state.value.wishId == wishId
}

class FirebaseDetailViewModel(repository: WishDetailReadRepository) : ViewModel() {
    private val holder = FirebaseDetailStateHolder(repository, viewModelScope)
    val uiState = holder.state
    fun bind(uid: String, wishId: String) = holder.bind(uid, wishId)
    fun retry() = holder.retry()
    fun retryComments() = holder.retryComments()
    fun clear() = holder.clear()
    override fun onCleared() { holder.clear() }
    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                FirebaseDetailViewModel(FirebaseWishDetailReadRepository(
                    FirestoreWishReadGateway(), FirestoreCommentReadGateway()))
            }
        }
    }
}
