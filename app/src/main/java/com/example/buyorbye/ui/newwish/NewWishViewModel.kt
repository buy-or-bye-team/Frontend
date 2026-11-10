package com.example.buyorbye.ui.newwish

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.CreateWishRequest
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

sealed interface NewWishEvent {
    data class ShowMessage(val message: String) : NewWishEvent
    data class Submit(val request: CreateWishRequest) : NewWishEvent
}

class NewWishViewModel(
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewWishUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = Channel<NewWishEvent>(capacity = Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun onProductNameChange(value: String) = updateIfChanged { copy(productName = value) }

    fun onPriceChange(value: String) = updateIfChanged { copy(priceInput = value) }

    fun onCategorySelected(value: WishCategory) = updateIfChanged { copy(category = value) }

    fun onDescriptionChange(value: String) = updateIfChanged { copy(description = value) }

    fun onVisibilitySelected(value: FeedScope) = updateIfChanged { copy(visibility = value) }

    fun onNoEndTimeSelected() {
        updateIfChanged {
            copy(
                endTimeMode = EndTimeMode.NoEndTime,
                selectedEndTime = null,
            )
        }
    }

    fun onEndTimeConfirmed(value: Instant?) {
        updateIfChanged {
            copy(
                endTimeMode = if (value == null) EndTimeMode.NoEndTime else EndTimeMode.SetEndTime,
                selectedEndTime = value,
            )
        }
    }

    fun onPhotosSelected(uriStrings: List<String>) {
        if (_uiState.value.isSubmitting) return
        val combined = (_uiState.value.selectedPhotoUris + uriStrings)
            .filter { it.isNotBlank() }
            .distinct()
        if (combined.size > MAX_PHOTO_COUNT) {
            _events.trySend(NewWishEvent.ShowMessage(NewWishValidator.MAX_PHOTOS))
        }
        val limited = combined.take(MAX_PHOTO_COUNT)
        if (limited != _uiState.value.selectedPhotoUris) {
            _uiState.update {
                it.copy(
                    selectedPhotoUris = limited,
                    validationError = null,
                    isDirty = true,
                )
            }
        }
    }

    fun onPhotoRemoved(uriString: String) {
        if (_uiState.value.isSubmitting) return
        val updated = _uiState.value.selectedPhotoUris.filterNot { it == uriString }
        if (updated != _uiState.value.selectedPhotoUris) {
            _uiState.update {
                it.copy(selectedPhotoUris = updated, validationError = null, isDirty = true)
            }
        }
    }

    fun submit() {
        val state = _uiState.value
        if (state.isSubmitting) return

        when (val result = NewWishValidator.validate(state, clock.instant())) {
            is NewWishValidationResult.Invalid -> {
                _uiState.update { it.copy(validationError = result.error) }
                _events.trySend(NewWishEvent.ShowMessage(result.error.message))
            }

            is NewWishValidationResult.Valid -> {
                _uiState.update { it.copy(isSubmitting = true, validationError = null) }
                _events.trySend(
                    NewWishEvent.Submit(
                        CreateWishRequest(
                            authorNickname = MOCK_AUTHOR,
                            authorUserId = MOCK_AUTHOR_ID,
                            scope = state.visibility,
                            category = state.category,
                            title = result.value.productName,
                            priceMinorUnits = result.value.priceMinorUnits,
                            currencyCode = CURRENCY_USD,
                            description = result.value.description,
                            photoUriStrings = state.selectedPhotoUris,
                            endsAt = if (state.endTimeMode == EndTimeMode.SetEndTime) {
                                state.selectedEndTime
                            } else {
                                null
                            },
                        ),
                    ),
                )
            }
        }
    }

    fun onSubmissionFailed(message: String) {
        _uiState.update { it.copy(isSubmitting = false) }
        _events.trySend(NewWishEvent.ShowMessage(message))
    }

    fun reset() {
        _uiState.value = NewWishUiState()
    }

    private inline fun updateIfChanged(transform: NewWishUiState.() -> NewWishUiState) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { current ->
            val updated = current.transform()
            if (updated == current) current else updated.copy(validationError = null, isDirty = true)
        }
    }

    companion object {
        private const val MAX_PHOTO_COUNT = 5
        private const val MOCK_AUTHOR = "me"
        private const val MOCK_AUTHOR_ID = "mock-user-me"
        private const val CURRENCY_USD = "USD"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { NewWishViewModel(clock = Clock.systemUTC()) }
        }
    }
}
