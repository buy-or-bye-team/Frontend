package com.example.buyorbye.ui.my

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.data.feed.write.WishDeleteRepository
import com.example.buyorbye.ui.components.ConfirmationDialog
import com.example.buyorbye.ui.detail.FirebaseWishDeletePhase
import com.example.buyorbye.ui.detail.FirebaseWishDeleteViewModel

/** Uses the existing owner/confirmation/unknown-outcome contract from a management surface. */
@Composable
internal fun FirebaseMyWishDelete(uid: String, wishId: String, ownerId: String?, confirmed: Boolean,
    repository: WishDeleteRepository, sessionActive: (String) -> Boolean,
    onDismiss: () -> Unit, onCanLeaveChanged: (() -> Boolean) -> Unit) {
    val model: FirebaseWishDeleteViewModel = viewModel(key = "my-wish-delete-$uid-$wishId",
        factory = FirebaseWishDeleteViewModel.factory(uid, wishId, repository))
    val state by model.state.collectAsStateWithLifecycle()
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestSession by rememberUpdatedState(sessionActive)
    val latestRegister by rememberUpdatedState(onCanLeaveChanged)
    DisposableEffect(model) {
        latestRegister { model.canLeave() }
        onDispose {
            latestRegister { true }
            if (!latestSession(uid) || repository.authenticatedUserId != uid) model.invalidate()
            else model.cancelConfirmation()
        }
    }
    LaunchedEffect(model, ownerId, confirmed) {
        if (latestSession(uid)) model.requestConfirmation(ownerId, confirmed)
    }
    LaunchedEffect(model) {
        model.events.collect { event ->
            if (event.userId == uid && event.wishId == wishId && latestSession(uid)) latestDismiss()
        }
    }
    val close = {
        if (model.canLeave()) { model.cancelConfirmation(); latestDismiss() }
    }
    BackHandler(onBack = close)
    ConfirmationDialog(title = "Delete this Wish?",
        message = if (state.phase == FirebaseWishDeletePhase.Deleting) "Deleting Wish…" else
            state.message ?: "This removes the Wish. Comments, votes, and uploaded images may remain.",
        cancelLabel = if (state.phase == FirebaseWishDeletePhase.Confirming) "Cancel" else "Close",
        confirmLabel = "Delete", onCancel = close,
        onConfirm = {
            if (confirmed && ownerId == uid && latestSession(uid) && repository.authenticatedUserId == uid)
                model.confirm()
        }, confirmEnabled = confirmed && ownerId == uid && latestSession(uid) && repository.authenticatedUserId == uid &&
            state.phase == FirebaseWishDeletePhase.Confirming,
        cancelEnabled = model.canLeave(),
        dialogTag = "my_wish_delete_dialog", cancelTag = "my_wish_delete_cancel", confirmTag = "my_wish_delete_confirm")
}
