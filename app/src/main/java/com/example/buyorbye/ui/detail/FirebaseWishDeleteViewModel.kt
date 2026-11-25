package com.example.buyorbye.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.write.DeleteWishRequest
import com.example.buyorbye.data.feed.write.DeleteWishResult
import com.example.buyorbye.data.feed.write.WishDeleteRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

enum class FirebaseWishDeletePhase { Idle, Confirming, Deleting, Success, Failure, Missing, Unknown }

data class FirebaseWishDeleteState(
    val phase: FirebaseWishDeletePhase = FirebaseWishDeletePhase.Idle,
    val result: DeleteWishResult? = null,
    val message: String? = null,
)

data class FirebaseWishDeletedEvent(val userId: String, val wishId: String)

/** Keeps a single confirmed delete request across Activity recreation. */
class FirebaseWishDeleteStateHolder(
    private val userId: String,
    private val wishId: String,
    private val repository: WishDeleteRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(FirebaseWishDeleteState())
    val state = _state.asStateFlow()
    private val _events = Channel<FirebaseWishDeletedEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private var generation = 0L
    private var job: Job? = null

    fun canRequest(ownerId: String?, serverConfirmed: Boolean): Boolean =
        serverConfirmed && ownerId != null && ownerId == userId &&
            repository.authenticatedUserId == userId &&
            _state.value.result !is DeleteWishResult.NotOwner &&
            _state.value.result !is DeleteWishResult.InvalidRequest &&
            _state.value.phase in setOf(FirebaseWishDeletePhase.Idle, FirebaseWishDeletePhase.Failure)

    fun requestConfirmation(ownerId: String?, serverConfirmed: Boolean): Boolean {
        if (!canRequest(ownerId, serverConfirmed)) return false
        _state.value = FirebaseWishDeleteState(FirebaseWishDeletePhase.Confirming)
        return true
    }

    fun cancelConfirmation() {
        if (_state.value.phase == FirebaseWishDeletePhase.Confirming)
            _state.value = FirebaseWishDeleteState()
    }

    fun confirm() {
        if (_state.value.phase != FirebaseWishDeletePhase.Confirming || job?.isActive == true) return
        if (repository.authenticatedUserId != userId) {
            finish(DeleteWishResult.AuthenticationFailure)
            return
        }
        val ticket = ++generation
        _state.value = FirebaseWishDeleteState(FirebaseWishDeletePhase.Deleting,
            message = "Deleting Wish on the server...")
        job = scope.launch {
            try {
                val result = repository.delete(DeleteWishRequest(userId, wishId))
                if (ticket != generation) return@launch
                val isolated = if (result is DeleteWishResult.Success &&
                    repository.authenticatedUserId != userId)
                    DeleteWishResult.CompletedForPreviousUser(userId, wishId) else result
                finish(isolated)
            } catch (cancelled: CancellationException) {
                // The repository records an uncertain remote outcome before propagating cancellation.
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation) finish(DeleteWishResult.OutcomeUnknown(userId, wishId))
            }
        }
    }

    fun canLeave(): Boolean = _state.value.phase != FirebaseWishDeletePhase.Deleting

    fun invalidate() {
        generation++
        job?.cancel()
        job = null
        while (_events.tryReceive().isSuccess) { /* Drop stale navigation events. */ }
        _state.value = FirebaseWishDeleteState()
    }

    private fun finish(result: DeleteWishResult) {
        val state = when (result) {
            is DeleteWishResult.Success -> {
                if (result.userId != userId || result.wishId != wishId ||
                    repository.authenticatedUserId != userId) {
                    FirebaseWishDeleteState(FirebaseWishDeletePhase.Unknown, result,
                        "Deletion may have completed for another account. Check before retrying.")
                } else {
                    _events.trySend(FirebaseWishDeletedEvent(userId, wishId))
                    FirebaseWishDeleteState(FirebaseWishDeletePhase.Success, result, "Wish deleted.")
                }
            }
            is DeleteWishResult.CompletedForPreviousUser -> FirebaseWishDeleteState(
                FirebaseWishDeletePhase.Unknown, result,
                "Deletion completed for a previous account. Check that account.")
            is DeleteWishResult.OutcomeUnknown -> FirebaseWishDeleteState(
                FirebaseWishDeletePhase.Unknown, result,
                "Deletion may have completed. Check your account before retrying.")
            DeleteWishResult.Missing -> FirebaseWishDeleteState(FirebaseWishDeletePhase.Missing,
                result, "Wish is already unavailable. This delete request did not remove it.")
            DeleteWishResult.NotOwner -> FirebaseWishDeleteState(FirebaseWishDeletePhase.Failure,
                result, "Only the author can delete this Wish.")
            DeleteWishResult.AuthenticationFailure -> FirebaseWishDeleteState(FirebaseWishDeletePhase.Failure,
                result, "Sign in again before deleting.")
            DeleteWishResult.InvalidRequest -> FirebaseWishDeleteState(FirebaseWishDeletePhase.Failure,
                result, "Wish ID is invalid.")
            DeleteWishResult.ConfirmedFailure -> FirebaseWishDeleteState(FirebaseWishDeletePhase.Failure,
                result, "Could not delete the Wish. Please try again.")
            DeleteWishResult.AlreadyInProgress -> FirebaseWishDeleteState(FirebaseWishDeletePhase.Failure,
                result, "A deletion is already in progress.")
        }
        _state.value = state
    }
}

class FirebaseWishDeleteViewModel(
    userId: String, wishId: String, repository: WishDeleteRepository,
) : ViewModel() {
    private val holder = FirebaseWishDeleteStateHolder(userId, wishId, repository, viewModelScope)
    val state = holder.state
    val events = holder.events
    fun canRequest(ownerId: String?, serverConfirmed: Boolean) = holder.canRequest(ownerId, serverConfirmed)
    fun requestConfirmation(ownerId: String?, serverConfirmed: Boolean) =
        holder.requestConfirmation(ownerId, serverConfirmed)
    fun cancelConfirmation() = holder.cancelConfirmation()
    fun confirm() = holder.confirm()
    fun canLeave() = holder.canLeave()
    fun invalidate() = holder.invalidate()
    override fun onCleared() { holder.invalidate() }

    companion object {
        fun factory(userId: String, wishId: String, repository: WishDeleteRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { FirebaseWishDeleteViewModel(userId, wishId, repository) } }
    }
}
