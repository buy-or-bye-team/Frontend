package com.example.buyorbye.ui.my

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class HidePhase(val message: String) {
    Saving("Hiding wish…"),
    AwaitingSnapshot("Confirming hidden wish…"),
    Failed("Could not hide this wish. Try again."),
    Unknown("Hide outcome is uncertain. Check your hidden wishes.")
}

internal data class HideState(val phases: Map<String, HidePhase> = emptyMap(), val revision: Long = 0) {
    fun canSubmit(id: String) = phases[id] == null || phases[id] == HidePhase.Failed
}

/** Main-thread actions owned by one authenticated user's ViewModel. */
internal class HideStateHolder(
    private val uid: String,
    private val scope: CoroutineScope,
    private val currentUid: () -> String?,
    private val hide: suspend (String, String) -> Result<Unit>,
    private val confirmedFailure: (Throwable) -> Boolean,
) {
    private val mutable = MutableStateFlow(HideState())
    val state = mutable.asStateFlow()
    private val tickets = mutableMapOf<String, Any>()

    fun submit(id: String) {
        if (uid.isBlank() || currentUid() != uid || id.isBlank() || '/' in id || !mutable.value.canSubmit(id)) return
        val ticket = Any()
        tickets[id] = ticket
        mutable.value = mutable.value.copy(phases = mutable.value.phases + (id to HidePhase.Saving))
        scope.launch {
            val outcome = try { hide(uid, id) } catch (e: Exception) { Result.failure(e) }
            if (tickets[id] !== ticket) return@launch
            tickets.remove(id)
            val phase = when {
                currentUid() != uid -> HidePhase.Unknown
                outcome.isSuccess -> HidePhase.AwaitingSnapshot
                outcome.exceptionOrNull()?.let(confirmedFailure) == true -> HidePhase.Failed
                else -> HidePhase.Unknown
            }
            val old = mutable.value
            mutable.value = HideState(old.phases + (id to phase), old.revision + 1)
        }
    }

    fun acknowledge(hiddenIds: Set<String>) {
        if (currentUid() != uid) return
        tickets.keys.removeAll(hiddenIds)
        mutable.value = mutable.value.copy(phases = mutable.value.phases - hiddenIds)
    }

    fun endSession() {
        tickets.clear()
        mutable.value = HideState(mutable.value.phases.filterValues { it != HidePhase.Failed }.mapValues { HidePhase.Unknown })
    }
}
