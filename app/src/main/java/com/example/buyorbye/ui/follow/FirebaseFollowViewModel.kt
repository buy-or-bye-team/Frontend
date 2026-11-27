package com.example.buyorbye.ui.follow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.social.follow.FollowWriteRepository
import com.example.buyorbye.data.social.follow.FollowWriteResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirebaseFollowPhase { Idle, Submitting, Success, ConfirmedFailure, OutcomeUnknown }

data class FirebaseFollowTargetState(
    val phase: FirebaseFollowPhase = FirebaseFollowPhase.Idle,
    val message: String? = null,
    val expectedFollowing: Boolean? = null,
    val baselineFollowing: Boolean? = null,
    val awaitingRead: Boolean = false,
)

data class FirebaseFollowUiState(
    val userId: String? = null,
    val targets: Map<String, FirebaseFollowTargetState> = emptyMap(),
) {
    fun forTarget(targetId: String) = targets[targetId] ?: FirebaseFollowTargetState()
}

/** Feed and Friends screen acknowledge against their existing confirmed relationship reads. */
class FirebaseFollowStateHolder(
    private val repository: FollowWriteRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(FirebaseFollowUiState())
    val state = _state.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()
    private var generation = 0L

    fun bind(userId: String) {
        if (userId.isBlank()) { clear(); return }
        if (_state.value.userId == userId) return
        clear()
        _state.value = FirebaseFollowUiState(userId)
    }

    fun clear() {
        generation++
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        _state.value = FirebaseFollowUiState()
    }

    fun canToggle(userId: String, targetId: String, serverFollowing: Boolean?): Boolean =
        _state.value.userId == userId && repository.authenticatedUserId == userId &&
            targetId.isNotBlank() && '/' !in targetId && targetId != userId &&
            serverFollowing != null && _state.value.forTarget(targetId).let {
                it.phase != FirebaseFollowPhase.Submitting &&
                    it.phase != FirebaseFollowPhase.OutcomeUnknown && !it.awaitingRead &&
                    (it.phase != FirebaseFollowPhase.Success || it.expectedFollowing == serverFollowing)
            }

    fun acknowledgeRead(userId: String, followingIds: Set<String>) {
        if (_state.value.userId != userId || repository.authenticatedUserId != userId) return
        for ((targetId, current) in _state.value.targets) {
            if (current.phase == FirebaseFollowPhase.Success && current.awaitingRead &&
                current.expectedFollowing != current.baselineFollowing &&
                current.expectedFollowing == (targetId in followingIds)) {
                update(targetId, current.copy(awaitingRead = false,
                    message = if (current.expectedFollowing == true) "Following." else "Unfollowed."))
            }
        }
    }

    fun toggle(userId: String, targetId: String, serverFollowing: Boolean?) {
        if (!canToggle(userId, targetId, serverFollowing)) return
        val previous = _state.value.forTarget(targetId)
        val ticket = generation
        update(targetId, previous.copy(phase = FirebaseFollowPhase.Submitting,
            message = "Saving follow...", awaitingRead = false))
        jobs[targetId] = scope.launch {
            try {
                val result = repository.toggle(userId, targetId)
                if (ticket != generation || _state.value.userId != userId) return@launch
                when (result) {
                    is FollowWriteResult.Toggled -> update(targetId, previous.copy(
                        phase = FirebaseFollowPhase.Success,
                        expectedFollowing = result.isFollowingNow,
                        baselineFollowing = serverFollowing, awaitingRead = true,
                        message = "Follow saved. Waiting for server update."))
                    is FollowWriteResult.ConfirmedFailure -> update(targetId, previous.copy(
                        phase = FirebaseFollowPhase.ConfirmedFailure, message = result.message))
                    FollowWriteResult.OutcomeUnknown -> unknown(targetId)
                    FollowWriteResult.AlreadyInProgress -> update(targetId, previous.copy(
                        phase = FirebaseFollowPhase.Submitting, message = "Saving follow..."))
                }
            } catch (cancelled: CancellationException) {
                if (ticket == generation) unknown(targetId)
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation) unknown(targetId)
            } finally { jobs.remove(targetId) }
        }
    }

    private fun unknown(targetId: String) = update(targetId,
        _state.value.forTarget(targetId).copy(phase = FirebaseFollowPhase.OutcomeUnknown,
            message = "Follow result is uncertain. Check server state before trying again.",
            awaitingRead = false))

    private fun update(targetId: String, value: FirebaseFollowTargetState) {
        _state.update { it.copy(targets = it.targets + (targetId to value)) }
    }
}

class FirebaseFollowViewModel(repository: FollowWriteRepository) : ViewModel() {
    private val holder = FirebaseFollowStateHolder(repository, viewModelScope)
    val state = holder.state
    fun bind(userId: String) = holder.bind(userId)
    fun clear() = holder.clear()
    fun canToggle(userId: String, targetId: String, serverFollowing: Boolean?) =
        holder.canToggle(userId, targetId, serverFollowing)
    fun acknowledgeRead(userId: String, followingIds: Set<String>) =
        holder.acknowledgeRead(userId, followingIds)
    fun toggle(userId: String, targetId: String, serverFollowing: Boolean?) =
        holder.toggle(userId, targetId, serverFollowing)
    override fun onCleared() { holder.clear() }

    companion object {
        fun factory(repository: FollowWriteRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseFollowViewModel(repository) }
        }
    }
}
