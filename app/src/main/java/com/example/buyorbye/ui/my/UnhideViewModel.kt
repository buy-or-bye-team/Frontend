package com.example.buyorbye.ui.my

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.personal.FirebaseHideRepository
import com.example.buyorbye.data.personal.FirestorePersonalDataGateway
import com.example.buyorbye.data.personal.FirestorePersonalWishGateway
import com.example.buyorbye.data.personal.HiddenRecord
import com.example.buyorbye.data.personal.UnhideResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class UnhideState(
    val operations: Map<HiddenRecord, UnhideResult> = emptyMap(),
    val revision: Int = 0,
) {
    fun canSubmit(record: HiddenRecord): Boolean = operations.none { (key, phase) ->
        key.wishId == record.wishId && (phase == UnhideResult.Saving || phase == UnhideResult.Unknown ||
            key == record && phase == UnhideResult.Removed)
    }
}

/** Owned by one UID's ViewModel. An ambiguous delete must never be replayed against a later hide. */
internal class UnhideStateHolder(
    private val uid: String,
    private val scope: CoroutineScope,
    private val currentUid: () -> String?,
    private val remove: suspend (String, String) -> UnhideResult,
) {
    private val mutable = MutableStateFlow(UnhideState())
    val state = mutable.asStateFlow()
    private var generation = 0L

    fun endSession() {
        generation++
        mutable.update { old ->
            UnhideState(old.operations.filterValues { it == UnhideResult.Saving || it == UnhideResult.Unknown }
                .mapValues { UnhideResult.Unknown })
        }
    }

    @Synchronized
    fun submit(record: HiddenRecord) {
        if (uid.isBlank() || currentUid() != uid || record.wishId.isBlank() || '/' in record.wishId) return
        if (!mutable.value.canSubmit(record)) return
        val ticket = generation
        mutable.update { it.copy(operations = it.operations + (record to UnhideResult.Saving)) }
        scope.launch {
            val result = try {
                val reply = remove(uid, record.wishId)
                if (currentUid() == uid) reply else UnhideResult.Unknown
            } catch (_: Exception) { UnhideResult.Unknown }
            if (generation != ticket) return@launch
            mutable.update { old ->
                old.copy(operations = old.operations + (record to result),
                    revision = if (result == UnhideResult.Removed) old.revision + 1 else old.revision)
            }
        }
    }

    fun acknowledge(records: Set<HiddenRecord>) {
        mutable.update { old ->
            old.copy(operations = old.operations.filter { (record, phase) ->
                record in records || phase == UnhideResult.Saving || phase == UnhideResult.Unknown
            })
        }
    }
}

internal class UnhideViewModel(uid: String, gateway: FirestorePersonalWishGateway) : ViewModel() {
    private val data = FirestorePersonalDataGateway(gateway)
    val hides = HideStateHolder(uid, viewModelScope, { gateway.authenticatedUserId }, FirebaseHideRepository(gateway)::hideWish) { error ->
        error is IllegalArgumentException || (error as? FirebaseFirestoreException)?.code in setOf(
            FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED,
            FirebaseFirestoreException.Code.INVALID_ARGUMENT)
    }
    val holder = UnhideStateHolder(uid, viewModelScope, { gateway.authenticatedUserId },
        data::unhide)

    companion object {
        fun factory(uid: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { UnhideViewModel(uid, FirestorePersonalWishGateway()) }
        }
    }
}
