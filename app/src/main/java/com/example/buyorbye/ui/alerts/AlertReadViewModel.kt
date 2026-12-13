package com.example.buyorbye.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.alerts.AlertReadRepository
import com.example.buyorbye.data.alerts.AlertReceipt
import com.example.buyorbye.data.alerts.FirestoreAlertGateway
import com.example.buyorbye.data.alerts.MarkReadResult
import com.example.buyorbye.data.alerts.validAlertPathId
import com.example.buyorbye.data.feed.read.FirestoreWishReadGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ReadPhase { Saving, AwaitingSnapshot, Failed, Unknown }

internal class AlertReadActions(
    private val uid: String,
    private val scope: CoroutineScope,
    private val currentUid: () -> String?,
    private val write: suspend (String, String) -> MarkReadResult,
) {
    private val phases = MutableStateFlow(emptyMap<String, ReadPhase>())
    val state = phases.asStateFlow()
    private val tickets = mutableMapOf<String, Any>()

    fun submit(receipt: AlertReceipt) {
        val id = receipt.id
        if (receipt.isRead || receipt.recipient != uid || currentUid() != uid || !validAlertPathId(id)) return
        val phase = phases.value[id]
        if (phase != null && phase != ReadPhase.Failed) return
        val ticket = Any()
        tickets[id] = ticket
        phases.value += id to ReadPhase.Saving
        scope.launch {
            val reply = try { write(uid, id) } catch (_: Exception) { MarkReadResult.Unknown }
            if (tickets[id] !== ticket) return@launch
            tickets.remove(id)
            phases.value += id to when {
                currentUid() != uid -> ReadPhase.Unknown
                reply == MarkReadResult.Success -> ReadPhase.AwaitingSnapshot
                reply == MarkReadResult.Failed -> ReadPhase.Failed
                else -> ReadPhase.Unknown
            }
        }
    }

    fun acknowledge(receipts: List<AlertReceipt>) {
        val confirmed = receipts.filter { it.recipient == uid && it.isRead }.map { it.id }.toSet()
        tickets.keys.removeAll(confirmed)
        phases.value -= confirmed
    }

    fun endSession() {
        tickets.clear()
        phases.value = phases.value.filterValues { it != ReadPhase.Failed }.mapValues { ReadPhase.Unknown }
    }
}

internal class AlertReadViewModel(uid: String, private val gateway: FirestoreAlertGateway) : ViewModel() {
    val repository = AlertReadRepository(gateway::observeAlerts, FirestoreWishReadGateway())
    val actions = AlertReadActions(uid, viewModelScope, { gateway.currentUid }, gateway::markAlertAsRead)
    fun active(uid: String) = gateway.currentUid == uid

    companion object {
        fun factory(uid: String) = viewModelFactory {
            initializer { AlertReadViewModel(uid, FirestoreAlertGateway()) }
        }
    }
}
