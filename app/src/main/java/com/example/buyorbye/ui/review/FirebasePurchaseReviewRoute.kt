package com.example.buyorbye.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.buyorbye.data.review.OwnerReviewRead

@Composable
internal fun FirebasePurchaseReviewRoute(uid: String, id: String, sessionActive: (String) -> Boolean, onBack: () -> Unit) {
    val model: PurchaseReviewViewModel = viewModel(key = "purchase-${uid.length}-$uid-$id",
        factory = PurchaseReviewViewModel.factory(uid, id))
    val editor = model.editor
    val state by editor.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val attempt = state.attempt
    LaunchedEffect(model, lifecycle, attempt) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { editor.observe(attempt) }
    }
    DisposableEffect(model) {
        onDispose { if (!sessionActive(uid) || !model.active(uid)) editor.endSession() }
    }
    val leave = {
        if (editor.state.value.action != ReviewAction.Saving) {
            editor.endSession()
            onBack()
        }
    }
    BackHandler(onBack = leave)
    val drafts = rememberSaveableStateHolder()
    val read = state.read
    val action = state.action
    val active = sessionActive(uid) && model.active(uid)
    if (active && read is OwnerReviewRead.Content && read.canSave &&
        (action == ReviewAction.Ready || action is ReviewAction.Failed || action == ReviewAction.Rechecked)) {
        val wish = read.item.wish
        drafts.SaveableStateProvider(attempt) {
            PurchaseReviewScreen(
                product = PurchaseReviewProduct(wish.title, "Buy ${wish.buyVotes} · Bye ${wish.byeVotes}", wish.photoUriStrings.firstOrNull()),
                initial = read.existing, onBack = leave,
                message = when (action) {
                    is ReviewAction.Failed -> action.message
                    ReviewAction.Rechecked -> "Latest server result loaded. Check it before submitting any changes."
                    else -> null
                },
                onSubmit = { if (sessionActive(uid) && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) editor.submit(it) })
        }
        return
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Text(when {
            !active -> "Sign in again to open this review."
            action is ReviewAction.Saved -> if (action.points == 0) "Review saved · no additional points."
                else "Review saved · +${action.points}P."
            action == ReviewAction.Unknown -> "Save outcome is uncertain. Check the current server result before editing again."
            action == ReviewAction.Saving -> "Saving review…"
            read == OwnerReviewRead.Unavailable -> "This wish is unavailable for your account."
            read == OwnerReviewRead.Error -> "Could not verify this wish or its review."
            read is OwnerReviewRead.Content -> "Purchase status could not be verified."
            else -> "Checking the purchase result on the server…"
        })
        if (active && action != ReviewAction.Saving && action !is ReviewAction.Saved)
            Button(onClick = editor::refresh) { Text("Check server result") }
        Button(onClick = leave, enabled = action != ReviewAction.Saving) { Text("Back to My") }
    }
}
