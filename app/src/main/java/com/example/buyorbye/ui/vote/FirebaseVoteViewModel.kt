package com.example.buyorbye.ui.vote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.vote.VoteWriteRepository
import com.example.buyorbye.data.feed.vote.VoteWriteRequest
import com.example.buyorbye.data.feed.vote.VoteWriteResult
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirebaseVotePhase { Idle, Submitting, Success, ConfirmedFailure, OutcomeUnknown }

data class FirebaseVoteWishState(
    val phase: FirebaseVotePhase = FirebaseVotePhase.Idle,
    val message: String? = null,
    val earnedPoints: Int? = null,
    val completedSequence: Int = 0,
    val submittedChoice: VoteChoice? = null,
    val awaitingRead: Boolean = false,
)

data class FirebaseVoteUiState(
    val userId: String? = null,
    val wishes: Map<String, FirebaseVoteWishState> = emptyMap(),
) {
    fun forWish(wishId: String): FirebaseVoteWishState = wishes[wishId] ?: FirebaseVoteWishState()
}

class FirebaseVoteStateHolder(
    private val repository: VoteWriteRepository,
    private val scope: CoroutineScope,
    private val refreshProfile: suspend (String) -> Result<Unit>,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val _state = MutableStateFlow(FirebaseVoteUiState())
    val state = _state.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()
    private var generation = 0L

    fun bind(userId: String) {
        if (userId.isBlank()) { clear(); return }
        if (_state.value.userId == userId) return
        clear()
        _state.value = FirebaseVoteUiState(userId = userId)
    }

    fun clear() {
        generation++
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        _state.value = FirebaseVoteUiState()
    }

    fun canVote(userId: String, wish: Wish): Boolean =
        _state.value.userId == userId && repository.authenticatedUserId == userId &&
            wish.authorUserId != userId &&
            (wish.endsAt == null || clock.instant().isBefore(wish.endsAt)) &&
            _state.value.forWish(wish.id).let { state ->
                state.phase != FirebaseVotePhase.Submitting &&
                    state.phase != FirebaseVotePhase.OutcomeUnknown && !state.awaitingRead
            }

    /** Called only with a server-confirmed Wish from the existing hardened read flow. */
    fun acknowledgeRead(userId: String, wish: Wish) {
        if (_state.value.userId != userId) return
        val current = _state.value.forWish(wish.id)
        if (current.phase == FirebaseVotePhase.Success && current.awaitingRead &&
            current.submittedChoice == wish.localVote) {
            update(wish.id, current.copy(awaitingRead = false))
        }
    }

    fun submit(userId: String, wish: Wish, choice: VoteChoice, commentText: String = "",
        nickname: String = "", profileUrl: String = "") {
        if (_state.value.userId != userId || repository.authenticatedUserId != userId) {
            update(wish.id, FirebaseVoteWishState(FirebaseVotePhase.ConfirmedFailure,
                "Sign in again before voting."))
            return
        }
        if (wish.authorUserId == userId) {
            update(wish.id, FirebaseVoteWishState(FirebaseVotePhase.ConfirmedFailure,
                "You cannot vote on your own wish."))
            return
        }
        if (wish.endsAt != null && !clock.instant().isBefore(wish.endsAt)) {
            update(wish.id, FirebaseVoteWishState(FirebaseVotePhase.ConfirmedFailure,
                "Voting has ended for this wish."))
            return
        }
        if (!canVote(userId, wish)) return
        val ticket = generation
        val previous = _state.value.forWish(wish.id)
        update(wish.id, previous.copy(phase = FirebaseVotePhase.Submitting,
            message = "Submitting vote...", earnedPoints = null))
        val request = VoteWriteRequest(userId, wish.id, choice, commentText.trim(), nickname, profileUrl)
        jobs[wish.id] = scope.launch {
            var voteConfirmed = false
            try {
                val result = repository.submit(request)
                if (ticket != generation || _state.value.userId != userId) return@launch
                when (result) {
                    is VoteWriteResult.Success -> {
                        if (repository.authenticatedUserId != userId) {
                            unknown(wish.id)
                            return@launch
                        }
                        voteConfirmed = true
                        update(wish.id, previous.copy(phase = FirebaseVotePhase.Success,
                            earnedPoints = result.earnedPoints,
                            completedSequence = previous.completedSequence + 1,
                            submittedChoice = choice,
                            awaitingRead = true,
                            message = if (result.earnedPoints > 0)
                                "Vote saved · +${result.earnedPoints}P. Checking points..."
                            else "Vote saved · no additional points."))
                        val refreshed = try { refreshProfile(userId) }
                            catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { Result.failure<Unit>(IllegalStateException()) }
                        if (ticket == generation && _state.value.userId == userId && refreshed.isFailure)
                            update(wish.id, _state.value.forWish(wish.id).copy(
                                message = "Vote saved. Points balance could not be refreshed."))
                        else if (ticket == generation && _state.value.userId == userId && refreshed.isSuccess)
                            update(wish.id, _state.value.forWish(wish.id).copy(
                                message = if (result.earnedPoints > 0)
                                    "Vote saved · +${result.earnedPoints}P." else "Vote saved · no additional points."))
                    }
                    is VoteWriteResult.ConfirmedFailure -> update(wish.id,
                        previous.copy(phase = FirebaseVotePhase.ConfirmedFailure, message = result.message))
                    VoteWriteResult.OutcomeUnknown -> unknown(wish.id)
                    VoteWriteResult.AlreadyInProgress -> update(wish.id,
                        previous.copy(phase = FirebaseVotePhase.Submitting, message = "Submitting vote..."))
                }
            } catch (cancelled: CancellationException) {
                if (!voteConfirmed && ticket == generation && _state.value.userId == userId)
                    unknown(wish.id)
                throw cancelled
            } catch (_: Exception) {
                if (!voteConfirmed && ticket == generation && _state.value.userId == userId)
                    unknown(wish.id)
            } finally {
                jobs.remove(wish.id)
            }
        }
    }

    private fun unknown(wishId: String) = update(wishId,
        _state.value.forWish(wishId).copy(phase = FirebaseVotePhase.OutcomeUnknown,
            message = "Vote result is uncertain. Check server state before trying again."))

    private fun update(wishId: String, value: FirebaseVoteWishState) {
        _state.update { it.copy(wishes = it.wishes + (wishId to value)) }
    }
}

class FirebaseVoteViewModel(
    repository: VoteWriteRepository,
    refreshProfile: suspend (String) -> Result<Unit>,
) : ViewModel() {
    private val holder = FirebaseVoteStateHolder(repository, viewModelScope, refreshProfile)
    val state = holder.state
    fun bind(userId: String) = holder.bind(userId)
    fun clear() = holder.clear()
    fun canVote(userId: String, wish: Wish) = holder.canVote(userId, wish)
    fun acknowledgeRead(userId: String, wish: Wish) = holder.acknowledgeRead(userId, wish)
    fun submit(userId: String, wish: Wish, choice: VoteChoice, commentText: String = "",
        nickname: String = "", profileUrl: String = "") =
        holder.submit(userId, wish, choice, commentText, nickname, profileUrl)
    override fun onCleared() { holder.clear() }

    companion object {
        fun factory(repository: VoteWriteRepository,
            refreshProfile: suspend (String) -> Result<Unit>): ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseVoteViewModel(repository, refreshProfile) }
        }
    }
}
