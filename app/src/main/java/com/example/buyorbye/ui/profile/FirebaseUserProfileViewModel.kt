package com.example.buyorbye.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.profile.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class FirebaseUserProfileState(val viewer: String? = null, val target: String? = null,
    val read: UserProfileReadState = UserProfileReadState.Loading)

internal class FirebaseUserProfileStateHolder(private val repository: UserProfileReadRepository,
    private val scope: CoroutineScope, private val timeoutMillis: Long = 15_000) {
    private val _state = MutableStateFlow(FirebaseUserProfileState())
    val state = _state.asStateFlow()
    private var generation = 0L
    private var job: Job? = null
    private var timeout: Job? = null
    fun bind(viewer: String, target: String) {
        if (_state.value.viewer == viewer && _state.value.target == target) return
        start(viewer, target)
    }
    fun retry() { val s = _state.value; if (s.viewer != null && s.target != null) start(s.viewer, s.target) }
    fun clear() {
        generation++; job?.cancel(); timeout?.cancel(); job = null; timeout = null
        _state.value = FirebaseUserProfileState()
    }
    fun clearIfBoundTo(viewer: String, target: String) {
        if (_state.value.viewer == viewer && _state.value.target == target) clear()
    }
    private fun start(viewer: String, target: String) {
        clear(); val ticket = generation
        _state.value = FirebaseUserProfileState(viewer, target)
        fun armTimeout() {
            if (timeout?.isActive == true) return
            timeout = scope.launch {
                delay(timeoutMillis)
                if (ticket == generation && _state.value.read == UserProfileReadState.Loading) {
                    _state.value = FirebaseUserProfileState(viewer, target, UserProfileReadState.Error)
                    job?.cancel()
                }
            }
        }
        armTimeout()
        job = scope.launch {
            try {
                repository.observe(viewer, target).collect { read ->
                    if (ticket == generation) {
                        _state.value = FirebaseUserProfileState(viewer, target, read)
                        if (read == UserProfileReadState.Loading) armTimeout()
                        else { timeout?.cancel(); timeout = null }
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (ticket == generation) _state.value = FirebaseUserProfileState(viewer, target, UserProfileReadState.Error) }
        }
    }
}

internal class FirebaseUserProfileViewModel : ViewModel() {
    private val holder = FirebaseUserProfileStateHolder(UserProfileReadRepository(FirestoreUserProfileGateway()), viewModelScope)
    val state = holder.state
    fun bind(viewer: String, target: String) = holder.bind(viewer, target)
    fun retry() = holder.retry()
    fun clear() = holder.clear()
    fun clearIfBoundTo(viewer: String, target: String) = holder.clearIfBoundTo(viewer, target)
    override fun onCleared() { holder.clear() }
    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory { initializer { FirebaseUserProfileViewModel() } }
    }
}
