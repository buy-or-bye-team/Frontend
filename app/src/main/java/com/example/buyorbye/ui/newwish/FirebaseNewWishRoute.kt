package com.example.buyorbye.ui.newwish

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun FirebaseNewWishRoute(
    uid: String,
    viewModel: FirebaseNewWishViewModel,
    onBack: () -> Unit,
    onWishCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.systemDefaultZone(),
    zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showEndTimeScreen by rememberSaveable { mutableStateOf(false) }
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnWishCreated by rememberUpdatedState(onWishCreated)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        uris.forEach { uri ->
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Some picker providers supply only a temporary read grant.
            } catch (_: IllegalArgumentException) {
                // A non-persistable grant remains usable while Android keeps it alive.
            }
        }
        viewModel.onPhotosSelected(uris.map(Uri::toString))
    }

    fun requestBack() {
        when {
            !viewModel.canLeave() -> scope.launch { snackbar.showSnackbar("Wait for posting to finish before leaving.") }
            state.phase == FirebaseNewWishPhase.OutcomeUnknown -> {
                viewModel.leave() // Preserve the uncertain attempt for a later visit.
                currentOnBack()
            }
            state.form.isDirty -> showDiscardDialog = true
            else -> { viewModel.leave(); currentOnBack() }
        }
    }

    BackHandler {
        if (showEndTimeScreen) showEndTimeScreen = false else requestBack()
    }

    LaunchedEffect(viewModel, uid) {
        viewModel.events.collect { event ->
            when (event) {
                is FirebaseNewWishEvent.Message -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(event.text)
                }
                is FirebaseNewWishEvent.Created -> if (event.uid == uid) {
                    currentOnWishCreated(event.wishId)
                }
            }
        }
    }

    if (showEndTimeScreen) {
        EndTimeRoute(
            confirmedEndTime = state.form.selectedEndTime,
            onBack = { showEndTimeScreen = false },
            onDone = { value -> viewModel.onEndTimeConfirmed(value); showEndTimeScreen = false },
            modifier = modifier,
            clock = clock,
            zoneId = zoneId,
            snackbarHostState = snackbar,
        )
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = Color.White,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbar) },
        ) { innerPadding ->
            NewWishScreen(
                uiState = state.form,
                onBack = ::requestBack,
                onAddPhotos = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemovePhoto = viewModel::onPhotoRemoved,
                onProductNameChange = viewModel::onProductNameChange,
                onPriceChange = viewModel::onPriceChange,
                onCategorySelected = viewModel::onCategorySelected,
                onDescriptionChange = viewModel::onDescriptionChange,
                onVisibilitySelected = viewModel::onVisibilitySelected,
                onNoEndTimeSelected = viewModel::onNoEndTimeSelected,
                onSetEndTimeSelected = { showEndTimeScreen = true },
                onPostWish = viewModel::submit,
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                pointMessage = "Posting costs 30P. Balance is checked on the server.",
                submissionMessage = state.message,
            )
        }
    }

    if (showDiscardDialog) {
        NewWishDiscardDialog(
            onCancel = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                viewModel.leave()
                currentOnBack()
            },
        )
    }
}
