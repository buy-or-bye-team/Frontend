package com.example.buyorbye.ui.like

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.like.LikeWriteRepository
import com.example.buyorbye.data.feed.like.LikeWriteResult
import com.example.buyorbye.data.feed.read.WishReadItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirebaseLikePhase { Idle, Submitting, Success, ConfirmedFailure, OutcomeUnknown }

data class FirebaseLikeWishState(
    val phase: FirebaseLikePhase = FirebaseLikePhase.Idle,
    val message: String? = null,
    val expectedLiked: Boolean? = null,
    val baselineLiked: Boolean? = null,
    val baselineCount: Int? = null,
    val awaitingRead: Boolean = false,
)

data class FirebaseLikeUiState(
    val userId: String? = null,
    val wishes: Map<String, FirebaseLikeWishState> = emptyMap(),
) {
    fun forWish(wishId: String) = wishes[wishId] ?: FirebaseLikeWishState()
}

/** Home and Detail share this holder; displayed likes always come from hardened Wish reads. */
class FirebaseLikeStateHolder(
    private val repository: LikeWriteRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(FirebaseLikeUiState())
    val state = _state.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()
    private var generation = 0L

    fun bind(userId: String) {
        if (userId.isBlank()) { clear(); return }
        if (_state.value.userId == userId) return
        clear()
        _state.value = FirebaseLikeUiState(userId)
    }

    fun clear() {
        generation++
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        _state.value = FirebaseLikeUiState()
    }

    fun canToggle(userId: String, item: WishReadItem): Boolean =
        _state.value.userId == userId && repository.authenticatedUserId == userId &&
            item.wish.id.isNotBlank() && item.metadata.isLiked != null &&
            item.metadata.likeCount != null &&
            _state.value.forWish(item.wish.id).let {
                it.phase != FirebaseLikePhase.Submitting &&
                    it.phase != FirebaseLikePhase.OutcomeUnknown && !it.awaitingRead &&
                    (it.phase != FirebaseLikePhase.Success ||
                        (it.expectedLiked == item.metadata.isLiked &&
                            (it.expectedLiked != it.baselineLiked ||
                                item.metadata.likeCount != it.baselineCount)))
            }

    /** Only call with a server-confirmed Wish item from Home or Detail. */
    fun acknowledgeRead(userId: String, item: WishReadItem) {
        if (_state.value.userId != userId || repository.authenticatedUserId != userId) return
        val current = _state.value.forWish(item.wish.id)
        if (current.phase != FirebaseLikePhase.Success || !current.awaitingRead) return
        val expected = current.expectedLiked ?: return
        val count = item.metadata.likeCount ?: return
        if (item.metadata.isLiked == expected &&
            // If a concurrent client made the returned toggle equal our old state,
            // the unchanged old snapshot must not acknowledge this transaction.
            (expected != current.baselineLiked || count != current.baselineCount)) {
            update(item.wish.id, current.copy(awaitingRead = false,
                message = if (expected) "Liked." else "Unliked."))
        }
    }

    fun toggle(userId: String, item: WishReadItem) {
        if (!canToggle(userId, item)) return
        val wishId = item.wish.id
        val previous = _state.value.forWish(wishId)
        val ticket = generation
        update(wishId, previous.copy(phase = FirebaseLikePhase.Submitting,
            message = "Saving like...", awaitingRead = false))
        jobs[wishId] = scope.launch {
            try {
                val result = repository.toggle(userId, wishId)
                if (ticket != generation || _state.value.userId != userId) return@launch
                when (result) {
                    is LikeWriteResult.Toggled -> update(wishId, previous.copy(
                        phase = FirebaseLikePhase.Success, expectedLiked = result.isLikedNow,
                        baselineLiked = item.metadata.isLiked,
                        baselineCount = item.metadata.likeCount, awaitingRead = true,
                        message = "Like saved. Waiting for server update."))
                    is LikeWriteResult.ConfirmedFailure -> update(wishId, previous.copy(
                        phase = FirebaseLikePhase.ConfirmedFailure, message = result.message))
                    LikeWriteResult.OutcomeUnknown -> unknown(wishId)
                    LikeWriteResult.AlreadyInProgress -> update(wishId, previous.copy(
                        phase = FirebaseLikePhase.Submitting, message = "Saving like..."))
                }
            } catch (cancelled: CancellationException) {
                if (ticket == generation) unknown(wishId)
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation) unknown(wishId)
            } finally { jobs.remove(wishId) }
        }
    }

    private fun unknown(wishId: String) = update(wishId, _state.value.forWish(wishId).copy(
        phase = FirebaseLikePhase.OutcomeUnknown,
        message = "Like result is uncertain. Check server state before trying again.",
        awaitingRead = false))

    private fun update(wishId: String, value: FirebaseLikeWishState) {
        _state.update { it.copy(wishes = it.wishes + (wishId to value)) }
    }
}

class FirebaseLikeViewModel(repository: LikeWriteRepository) : ViewModel() {
    private val holder = FirebaseLikeStateHolder(repository, viewModelScope)
    val state = holder.state
    fun bind(userId: String) = holder.bind(userId)
    fun clear() = holder.clear()
    fun canToggle(userId: String, item: WishReadItem) = holder.canToggle(userId, item)
    fun toggle(userId: String, item: WishReadItem) = holder.toggle(userId, item)
    fun acknowledgeRead(userId: String, item: WishReadItem) = holder.acknowledgeRead(userId, item)
    override fun onCleared() { holder.clear() }

    companion object {
        fun factory(repository: LikeWriteRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseLikeViewModel(repository) }
        }
    }
}
