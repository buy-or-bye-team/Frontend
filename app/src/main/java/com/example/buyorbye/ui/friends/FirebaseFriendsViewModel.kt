package com.example.buyorbye.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.social.follow.FirebaseFriendsReadRepository
import com.example.buyorbye.data.social.follow.FriendsReadRepository
import com.example.buyorbye.data.social.follow.FriendsReadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FirebaseFriendsUiState(
    val userId: String? = null,
    val read: FriendsReadState = FriendsReadState.Loading,
)

class FirebaseFriendsStateHolder(
    private val repository: FriendsReadRepository,
    private val scope: CoroutineScope,
    private val serverWaitMillis: Long = 15_000L,
) {
    private val _state = MutableStateFlow(FirebaseFriendsUiState())
    val state = _state.asStateFlow()
    private var subscription: Job? = null
    private var timeout: Job? = null
    private var generation = 0L

    fun bind(userId: String) {
        if (userId.isBlank()) { clear(); return }
        if (_state.value.userId == userId) return
        start(userId)
    }

    fun retry() { _state.value.userId?.let(::start) }

    fun clear() {
        generation++
        subscription?.cancel()
        timeout?.cancel()
        subscription = null
        timeout = null
        _state.value = FirebaseFriendsUiState()
    }

    private fun start(userId: String) {
        clear()
        val ticket = generation
        _state.value = FirebaseFriendsUiState(userId)
        armTimeout(userId, ticket)
        subscription = scope.launch {
            try {
                repository.observe(userId).collect { result ->
                    if (ticket == generation && _state.value.userId == userId) {
                        _state.value = FirebaseFriendsUiState(userId, result)
                        if (result == FriendsReadState.Loading) armTimeout(userId, ticket)
                        else { timeout?.cancel(); timeout = null }
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (ticket == generation && _state.value.userId == userId)
                    _state.value = FirebaseFriendsUiState(userId, FriendsReadState.Error)
            }
        }
    }

    private fun armTimeout(userId: String, ticket: Long) {
        if (timeout?.isActive == true) return
        timeout = scope.launch {
            delay(serverWaitMillis)
            if (ticket == generation && _state.value.userId == userId &&
                _state.value.read == FriendsReadState.Loading) {
                _state.value = FirebaseFriendsUiState(userId, FriendsReadState.Error)
                subscription?.cancel()
            }
        }
    }
}

class FirebaseFriendsViewModel(repository: FriendsReadRepository) : ViewModel() {
    private val holder = FirebaseFriendsStateHolder(repository, viewModelScope)
    val state = holder.state
    fun bind(userId: String) = holder.bind(userId)
    fun retry() = holder.retry()
    fun clear() = holder.clear()
    override fun onCleared() { holder.clear() }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseFriendsViewModel(FirebaseFriendsReadRepository()) }
        }
    }
}
