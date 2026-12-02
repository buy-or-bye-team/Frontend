package com.example.buyorbye.ui.alerts

import com.example.buyorbye.ui.components.ReadStateFrame
import com.example.buyorbye.ui.components.RecoveryButton

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.buyorbye.data.alerts.InboxAlert
import com.example.buyorbye.data.alerts.InboxState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun InboxAlert.toItem(format: DateTimeFormatter): AlertItem {
    val result = body?.takeIf { it.type == "RESULT" && it.status in setOf("BOUGHT", "NOT_BOUGHT") }
    val detail = result?.let {
        val bought = it.status == "BOUGHT"
        val choice = when (it.choice) { "BUY" -> "Buy"; "BYE" -> "Bye"; else -> null }
        val matched = (choice == "Buy") == bought
        val match = choice?.let { c -> "You voted $c · ${if (matched) "matched" else "unmatched"} the result" }
        val rating = it.rating?.let { r -> if (r == r.toInt().toDouble()) r.toInt() else r }
        AlertResultDetail(bought, rating, it.review.orEmpty(), match.orEmpty(), matched)
    }
    return AlertItem(receipt.id, when (body?.type) {
        "RESULT" -> AlertKind.Result
        "VOTE" -> AlertKind.Vote
        "ENDING" -> AlertKind.Ending
        else -> AlertKind.Alert
    }, body?.message?.takeIf { it.isNotBlank() } ?: "Alert received", body?.nickname,
        format.format(Instant.ofEpochMilli(receipt.createdAt)), !receipt.isRead, detail)
}

@Composable
internal fun FirebaseAlertsRoute(
    uid: String, model: AlertReadViewModel, isSessionActive: (String) -> Boolean,
    onWish: (String) -> Unit, onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val owner = LocalLifecycleOwner.current
    var attempt by remember(uid) { mutableIntStateOf(0) }
    var inbox by remember(uid, attempt) { mutableStateOf<InboxState>(InboxState.Loading) }
    val phases by model.actions.state.collectAsStateWithLifecycle()
    val format = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()) }
    fun active() = isSessionActive(uid) && model.active(uid)
    fun current(id: String) = if (active())
        (inbox as? InboxState.Content)?.alerts?.firstOrNull { it.receipt.id == id } else null

    LaunchedEffect(uid, owner, attempt) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                model.repository.observe(uid).collect {
                    inbox = if (active()) it else InboxState.Error
                    (inbox as? InboxState.Content)?.let { page -> model.actions.acknowledge(page.alerts.map { row -> row.receipt }) }
                }
            } finally {
                inbox = InboxState.Loading
            }
        }
    }

    FirebaseAlertsContent(if (active()) inbox else InboxState.Error, phases, format,
        onRetry = { attempt++ },
        onMarkRead = { id -> current(id)?.let { model.actions.submit(it.receipt) } },
        onOpenWish = { id -> current(id)?.let { row -> row.accessibleWishId?.let { wishId ->
            model.actions.submit(row.receipt)
            onWish(wishId)
        } } })
}

/** Presentation only: the route retains all current-session and write guards. */
@Composable
internal fun FirebaseAlertsContent(inbox: InboxState, phases: Map<String, ReadPhase>, format: DateTimeFormatter,
    onRetry: () -> Unit, onMarkRead: (String) -> Unit, onOpenWish: (String) -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        when (val page = inbox) {
            InboxState.Loading -> ReadStateFrame("Alerts", "Loading alerts…", loading = true)
            InboxState.Error -> ReadStateFrame("Alerts", "Could not load alerts.", onRetry = onRetry)
            is InboxState.Content -> {
                if (page.alerts.isEmpty()) {
                    ReadStateFrame("Alerts", "No alerts yet", modifier = Modifier.testTag("alerts_empty_region"))
                } else {
                    val items = remember(page, format) { page.alerts.map { it.toItem(format) } }
                    AlertsScreenContent(items, Modifier, emptyList(), showBottomNavigation = false,
                        onMarkRead = onMarkRead,
                        rowActions = { id ->
                            when (phases[id]) {
                                ReadPhase.Saving, ReadPhase.AwaitingSnapshot -> Unit
                                ReadPhase.Unknown -> Text("Read status is uncertain. Check the inbox again.")
                                ReadPhase.Failed -> Text("Could not mark as read. Tap the alert to retry.")
                                null -> Unit
                            }
                        })
                }
            }
        }
    }
}
