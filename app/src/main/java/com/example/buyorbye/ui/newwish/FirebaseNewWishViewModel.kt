package com.example.buyorbye.ui.newwish

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.write.WishWriteRepository
import com.example.buyorbye.data.feed.write.WishWriteRequest
import com.example.buyorbye.data.feed.write.WishWriteResult
import com.example.buyorbye.data.feed.write.WishWriteStage
import java.time.Clock
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirebaseNewWishPhase {
    Idle, ValidationFailure, CheckingProfile, Uploading, Submitting, CleaningUp,
    ConfirmedFailure, ConfirmedSuccess, OutcomeUnknown,
}

data class FirebaseNewWishState(
    val form: NewWishUiState = NewWishUiState(),
    val phase: FirebaseNewWishPhase = FirebaseNewWishPhase.Idle,
    val message: String? = null,
    val result: WishWriteResult? = null,
)

sealed interface FirebaseNewWishEvent {
    data class Message(val text: String) : FirebaseNewWishEvent
    data class Created(val uid: String, val wishId: String) : FirebaseNewWishEvent
}

/** Lifecycle-neutral state owner; ViewModel scope keeps one submission across rotation. */
class FirebaseNewWishStateHolder(
    private val uid: String,
    private val repository: WishWriteRepository,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val operationId: () -> String = { UUID.randomUUID().toString() },
) {
    private val _state = MutableStateFlow(FirebaseNewWishState())
    val state = _state.asStateFlow()
    private val _events = Channel<FirebaseNewWishEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private var submission: Job? = null
    private var generation = 0L

    fun onProductNameChange(value: String) = edit { copy(productName = value) }
    fun onPriceChange(value: String) = edit { copy(priceInput = value) }
    fun onCategorySelected(value: WishCategory) = edit { copy(category = value) }
    fun onDescriptionChange(value: String) = edit { copy(description = value) }
    fun onVisibilitySelected(value: FeedScope) = edit { copy(visibility = value) }
    fun onNoEndTimeSelected() = edit { copy(endTimeMode = EndTimeMode.NoEndTime, selectedEndTime = null) }
    fun onEndTimeConfirmed(value: Instant?) = edit {
        copy(endTimeMode = if (value == null) EndTimeMode.NoEndTime else EndTimeMode.SetEndTime,
            selectedEndTime = value)
    }
    fun onPhotosSelected(uris: List<String>) {
        if (!canEdit()) return
        val combined = (_state.value.form.selectedPhotoUris + uris).filter { it.isNotBlank() }.distinct()
        if (combined.size > MAX_PHOTOS) _events.trySend(FirebaseNewWishEvent.Message(NewWishValidator.MAX_PHOTOS))
        edit { copy(selectedPhotoUris = combined.take(MAX_PHOTOS)) }
    }
    fun onPhotoRemoved(uri: String) = edit { copy(selectedPhotoUris = selectedPhotoUris.filterNot { it == uri }) }

    fun submit() {
        if (!canEdit() || submission?.isActive == true) return
        val form = _state.value.form
        val validated = when (val check = NewWishValidator.validate(form, clock.instant())) {
            is NewWishValidationResult.Invalid -> {
                _state.update { it.copy(form = it.form.copy(validationError = check.error),
                    phase = FirebaseNewWishPhase.ValidationFailure, message = check.error.message) }
                _events.trySend(FirebaseNewWishEvent.Message(check.error.message))
                return
            }
            is NewWishValidationResult.Valid -> check.value
        }
        if (uid.isBlank() || repository.authenticatedUserId != uid) {
            fail(WishWriteResult.AuthenticationFailure("Sign in again before posting."))
            return
        }
        val request = WishWriteRequest(
            userId = uid,
            operationId = operationId(),
            title = validated.productName,
            priceMinorUnits = validated.priceMinorUnits,
            category = form.category,
            visibility = form.visibility,
            description = validated.description,
            photoUriStrings = form.selectedPhotoUris.toList(),
            endsAt = if (form.endTimeMode == EndTimeMode.SetEndTime) form.selectedEndTime else null,
            isUrgent = false, // The existing form has no Urgent selection.
        )
        val ticket = ++generation
        _state.update { it.copy(form = it.form.copy(isSubmitting = true, validationError = null),
            phase = FirebaseNewWishPhase.CheckingProfile, message = "Checking account and points...", result = null) }
        submission = scope.launch {
            val progress = launch {
                while (true) {
                    val attempt = repository.attempt(uid, request.operationId)
                    if (ticket == generation && attempt != null) {
                        val phase = when (attempt.stage) {
                            WishWriteStage.CheckingProfile -> FirebaseNewWishPhase.CheckingProfile
                            WishWriteStage.Uploading -> FirebaseNewWishPhase.Uploading
                            WishWriteStage.Submitting -> FirebaseNewWishPhase.Submitting
                            WishWriteStage.CleaningUp -> FirebaseNewWishPhase.CleaningUp
                            else -> null
                        }
                        if (phase != null) _state.update { it.copy(phase = phase,
                            message = when (phase) {
                                FirebaseNewWishPhase.Uploading -> "Uploading photos..."
                                FirebaseNewWishPhase.Submitting -> "Posting wish..."
                                FirebaseNewWishPhase.CleaningUp -> "Cleaning up uploaded photos..."
                                else -> "Checking account and points..."
                            }) }
                    }
                    delay(75)
                }
            }
            try {
                val result = repository.submit(request)
                if (ticket != generation) return@launch
                if (repository.authenticatedUserId != uid && result is WishWriteResult.Success) {
                    finish(WishWriteResult.CompletedForPreviousUser(uid, result.wishId, result.objects))
                } else {
                    finish(result)
                }
            } catch (cancelled: CancellationException) {
                // The repository owns the remote uncertainty ledger; never turn cancellation into failure.
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation) {
                    val attempt = repository.attempt(uid, request.operationId)
                    unknown(WishWriteResult.OutcomeUnknown(uid, request.operationId,
                        attempt?.stage ?: WishWriteStage.Unknown, attempt?.objects.orEmpty(),
                        attempt?.possibleWishId),
                        "Posting result is unavailable. Check your account before trying again.")
                }
            } finally {
                progress.cancel()
            }
        }
    }

    /** Busy work stays on screen; an unknown result stays visible on a later visit. */
    fun canLeave(): Boolean = !isBusy(_state.value.phase)

    fun prepareForOpen() {
        if (_state.value.phase == FirebaseNewWishPhase.ConfirmedSuccess) reset()
    }

    fun leave() {
        if (!canLeave()) return
        if (_state.value.phase != FirebaseNewWishPhase.OutcomeUnknown) reset()
    }

    fun invalidate() {
        generation++
        submission?.cancel()
        submission = null
        drainEvents()
        _state.value = FirebaseNewWishState()
    }

    private fun finish(result: WishWriteResult) {
        when (result) {
            is WishWriteResult.Success -> {
                if (result.wishId.isBlank() || '/' in result.wishId) {
                    // The transaction may have committed. Do not offer a new post attempt.
                    unknown(result, "Wish was posted, but its ID could not open Detail. Check your feed.")
                } else {
                    _state.update { it.copy(phase = FirebaseNewWishPhase.ConfirmedSuccess,
                        message = "Wish posted.", result = result) }
                    _events.trySend(FirebaseNewWishEvent.Created(uid, result.wishId))
                }
            }
            is WishWriteResult.OutcomeUnknown -> unknown(result,
                "Posting may have completed. Check your account before trying again.")
            is WishWriteResult.CompletedForPreviousUser -> unknown(result,
                "Wish may have posted for a previous account. Sign in to that account to check.")
            is WishWriteResult.ValidationFailure -> {
                _state.update { it.copy(form = it.form.copy(isSubmitting = false),
                    phase = FirebaseNewWishPhase.ValidationFailure, message = result.reason, result = result) }
                _events.trySend(FirebaseNewWishEvent.Message(result.reason))
            }
            else -> fail(result)
        }
    }

    private fun unknown(result: WishWriteResult, text: String) {
        _state.update { it.copy(form = it.form.copy(isSubmitting = true),
            phase = FirebaseNewWishPhase.OutcomeUnknown, message = text, result = result) }
        _events.trySend(FirebaseNewWishEvent.Message(text))
    }

    private fun fail(result: WishWriteResult) {
        val text = when (result) {
            is WishWriteResult.ValidationFailure -> result.reason
            is WishWriteResult.AuthenticationFailure -> "Sign in again before posting."
            is WishWriteResult.ImageFailure -> "Could not upload an image."
            is WishWriteResult.InsufficientPoints -> "Not enough points to post this Wish."
            is WishWriteResult.TransactionFailure -> "Could not post the Wish. Please try again."
            WishWriteResult.AlreadyInProgress -> "Posting is already in progress."
            else -> "Could not post the Wish."
        }
        val remaining = when (result) {
            is WishWriteResult.AuthenticationFailure -> result.cleanup.remainingObjects
            is WishWriteResult.ImageFailure -> result.cleanup.remainingObjects
            is WishWriteResult.InsufficientPoints -> result.cleanup.remainingObjects
            is WishWriteResult.TransactionFailure -> result.cleanup.remainingObjects
            else -> emptyList()
        }
        val displayed = text + if (remaining.isNotEmpty()) " Some photos may remain." else ""
        _state.update { it.copy(form = it.form.copy(isSubmitting = false),
            phase = FirebaseNewWishPhase.ConfirmedFailure, message = displayed, result = result) }
        _events.trySend(FirebaseNewWishEvent.Message(displayed))
    }

    private fun reset() {
        generation++
        submission = null
        drainEvents()
        _state.value = FirebaseNewWishState()
    }

    private fun drainEvents() {
        while (_events.tryReceive().isSuccess) { /* Drop stale events from a previous form. */ }
    }

    private fun canEdit() = _state.value.phase !in setOf(FirebaseNewWishPhase.CheckingProfile,
        FirebaseNewWishPhase.Uploading, FirebaseNewWishPhase.Submitting, FirebaseNewWishPhase.CleaningUp,
        FirebaseNewWishPhase.ConfirmedSuccess, FirebaseNewWishPhase.OutcomeUnknown)

    private fun edit(transform: NewWishUiState.() -> NewWishUiState) {
        if (!canEdit()) return
        _state.update { current ->
            val changed = current.form.transform()
            if (changed == current.form) current else current.copy(form = changed.copy(
                isDirty = true, validationError = null), phase = FirebaseNewWishPhase.Idle,
                message = null, result = null)
        }
    }

    private fun isBusy(phase: FirebaseNewWishPhase) = phase == FirebaseNewWishPhase.CheckingProfile ||
        phase == FirebaseNewWishPhase.Uploading || phase == FirebaseNewWishPhase.Submitting ||
        phase == FirebaseNewWishPhase.CleaningUp

    private companion object { const val MAX_PHOTOS = 5 }
}

class FirebaseNewWishViewModel(uid: String, repository: WishWriteRepository) : ViewModel() {
    private val holder = FirebaseNewWishStateHolder(uid, repository, viewModelScope)
    val state = holder.state
    val events = holder.events
    fun onProductNameChange(value: String) = holder.onProductNameChange(value)
    fun onPriceChange(value: String) = holder.onPriceChange(value)
    fun onCategorySelected(value: WishCategory) = holder.onCategorySelected(value)
    fun onDescriptionChange(value: String) = holder.onDescriptionChange(value)
    fun onVisibilitySelected(value: FeedScope) = holder.onVisibilitySelected(value)
    fun onNoEndTimeSelected() = holder.onNoEndTimeSelected()
    fun onEndTimeConfirmed(value: Instant?) = holder.onEndTimeConfirmed(value)
    fun onPhotosSelected(uris: List<String>) = holder.onPhotosSelected(uris)
    fun onPhotoRemoved(uri: String) = holder.onPhotoRemoved(uri)
    fun submit() = holder.submit()
    fun canLeave() = holder.canLeave()
    fun prepareForOpen() = holder.prepareForOpen()
    fun leave() = holder.leave()
    fun invalidate() = holder.invalidate()
    override fun onCleared() { holder.invalidate() }

    companion object {
        fun factory(uid: String, repository: WishWriteRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseNewWishViewModel(uid, repository) }
        }
    }
}
