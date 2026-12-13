package com.example.buyorbye.ui.my

import com.example.buyorbye.ui.components.ReadStateFrame
import com.example.buyorbye.ui.components.RecoveryButton

import com.example.buyorbye.ui.components.visibleFeedback

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.data.feed.read.FirebaseWishDetailReadRepository
import com.example.buyorbye.data.feed.read.FirestoreCommentReadGateway
import com.example.buyorbye.data.feed.read.FirestoreWishReadGateway
import com.example.buyorbye.data.personal.*
import com.example.buyorbye.ui.comment.FirebaseCommentPhase
import com.example.buyorbye.ui.comment.FirebaseCommentViewModel
import com.example.buyorbye.ui.points.PointHistoryItem
import com.example.buyorbye.ui.points.PointsScreen
import com.example.buyorbye.ui.points.PointsUiData
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

internal enum class PersonalSection(val title: String) {
    Points("My points"), Comments("My comments"), Hidden("Not interested"), Liked("Liked")
}

@Composable
internal fun FirebasePersonalDataRoute(
    uid: String,
    section: PersonalSection,
    comments: FirebaseCommentViewModel,
    unhide: UnhideStateHolder,
    hides: HideStateHolder,
    isSessionActive: (String) -> Boolean,
    onWish: (String) -> Unit,
    onBack: () -> Unit,
) {
    val repo = remember(uid) { PersonalDataRepository.create() }
    var retry by remember(uid, section) { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    when (section) {
        PersonalSection.Points -> {
            val state = personalState(uid, retry) { repo.points(uid) }
            ReadContent(state, section, onBack, { retry++ }) { ledger ->
                PointsScreen(ledger.toUi(Instant.now(), ZoneId.systemDefault()), onBack)
            }
        }
        PersonalSection.Comments -> CommentsRoute(uid, repo, comments, isSessionActive, onWish, onBack)
        PersonalSection.Liked -> {
            val state = personalState(uid, retry) { repo.liked(uid) }
            ReadContent(state, section, onBack, { retry++ }) { rows ->
                LikedScreen(rows, Instant.now(), onBack) { id ->
                    if (isSessionActive(uid) && rows.any { it.id == id && it.isAccessible }) onWish(id)
                }
            }
        }
        PersonalSection.Hidden -> {
            val actions by unhide.state.collectAsStateWithLifecycle()
            val hideState by hides.state.collectAsStateWithLifecycle()
            val state = personalState(uid, Triple(retry, actions.revision, hideState.revision)) { repo.hidden(uid) }
            ReadContent(state, section, onBack, { retry++ }) { entries ->
                LaunchedEffect(entries) {
                    unhide.acknowledge(entries.map { it.record }.toSet())
                    hides.acknowledge(entries.map { it.record.wishId }.toSet())
                }
                val operations = actions.operations
                val message = when {
                    UnhideResult.Unknown in operations.values -> "Unhide result is uncertain. Check server state before trying again."
                    UnhideResult.Saving in operations.values -> null
                    UnhideResult.Failed in operations.values -> "Could not unhide the wish."
                    UnhideResult.Removed in operations.values -> null
                    else -> null
                }
                HiddenWishesContent(entries, onBack,
                    onRestore = { if (isSessionActive(uid)) unhide.submit(it) },
                    enabled = actions::canSubmit, message = message)
            }
        }
    }
}

@Composable
private fun CommentsRoute(
    uid: String, repo: PersonalDataRepository, model: FirebaseCommentViewModel,
    isSessionActive: (String) -> Boolean, onWish: (String) -> Unit, onBack: () -> Unit,
) {
    var attempt by remember(uid) { mutableIntStateOf(0) }
    var target by rememberSaveable(uid) { mutableStateOf<String?>(null) }
    val state = personalState(uid, attempt to target) { repo.comments(uid, target) }
    val observed by model.state.collectAsStateWithLifecycle()
    val mutation = observed.takeIf { target != null && it.userId == uid && it.wishId == target }
    val allowed = (state as? PersonalDataState.Content)?.value?.accessibleParents.orEmpty()
    val writable = (state as? PersonalDataState.Content)?.value?.writableParents.orEmpty()
    val targetId = target
    LaunchedEffect(targetId, state, mutation?.phase) {
        if (targetId != null && state is PersonalDataState.Content && targetId !in writable && mutation != null)
            model.withdrawActions()
    }
    val expected = mutation?.expectedRead
    var ackFailed by remember(targetId, expected, attempt) { mutableStateOf(false) }
    // Only a confirmed, currently readable parent may acquire the existing per-Wish read for acknowledgement.
    LaunchedEffect(uid, targetId, targetId in allowed, expected, attempt) {
        if (targetId == null || targetId !in allowed || expected == null) return@LaunchedEffect
        val reader = FirebaseWishDetailReadRepository(FirestoreWishReadGateway(), FirestoreCommentReadGateway())
        val last = reader.observeComments(uid, targetId).first {
            model.acknowledgeRead(uid, targetId, it)
            it is CommentReadState.Error || model.state.value.expectedRead == null
        }
        if (last is CommentReadState.Error) ackFailed = true else attempt++
    }
    val back = { if (mutation?.phase != FirebaseCommentPhase.Submitting) onBack() }
    BackHandler(onBack = back)
    ReadContent(state, PersonalSection.Comments, back, { attempt++ }) { page ->
        Column {
            if (ackFailed) RecoveryButton("Retry comment verification", { attempt++ })
            val rows = page.rows.map { row ->
                OwnedCommentUiData(row.item.comment.id, row.wish, row.item.comment.content)
            }
            val canUndo = mutation?.undoSnapshot != null && targetId in writable && expected == null &&
                mutation.phase == FirebaseCommentPhase.Success
            MyCommentsScreen(rows, onBack = back,
                onCommentClick = { if (model.canLeave() && isSessionActive(uid) && it in allowed) onWish(it) },
                serverDelete = { row ->
                    val actual = page.rows.firstOrNull { it.wish.id == row.wish.id && it.item.comment.id == row.commentId }
                    if (actual != null && row.wish.id in writable && isSessionActive(uid) && model.canLeave()) {
                        target = row.wish.id
                        model.bind(uid, row.wish.id)
                        model.delete(uid, row.wish.id, actual.item.comment, actual.wish)
                    }
                },
                deleteEnabled = { row -> row.wish.id in writable && mutation?.phase != FirebaseCommentPhase.Submitting &&
                    (row.wish.id != targetId || mutation?.phase != FirebaseCommentPhase.OutcomeUnknown) &&
                    (expected == null || targetId !in allowed) },
                serverMessage = mutation?.visibleFeedback(),
                undoSequence = if (canUndo) mutation?.deleteSequence else null,
                serverUndo = { if (targetId != null && targetId in writable && isSessionActive(uid)) model.restore(uid, targetId) },
                expireUndo = model::dismissUndo,
                restrictionSequence = mutation?.restrictionSequence)
        }
    }
}

/** Drop old contents on lifecycle stop, retry or account change, including the frame before recollection. */
@Composable
private fun <T> personalState(uid: String, request: Any, read: () -> Flow<PersonalDataState<T>>): PersonalDataState<T> {
    val owner = LocalLifecycleOwner.current
    var state by remember(uid, request, owner) { mutableStateOf<PersonalDataState<T>>(PersonalDataState.Loading) }
    val latest by rememberUpdatedState(read)
    LaunchedEffect(uid, request, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                latest().collect { state = it }
                awaitCancellation()
            } finally { state = PersonalDataState.Loading }
        }
    }
    return state
}

@Composable
private fun <T> ReadContent(state: PersonalDataState<T>, section: PersonalSection, onBack: () -> Unit,
    retry: () -> Unit, content: @Composable (T) -> Unit) {
    if (state is PersonalDataState.Content) {
        content(state.value)
    } else {
        ReadStateFrame(section.title,
            if (state == PersonalDataState.Loading) "Loading…" else "Could not load your data. Please try again.",
            loading = state == PersonalDataState.Loading, onBack = onBack,
            onRetry = if (state == PersonalDataState.Error) retry else null)
    }
}

internal fun PointLedger.toUi(now: Instant, zone: ZoneId): PointsUiData {
    val month = YearMonth.from(now.atZone(zone))
    val date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(zone)
    var earned = 0L
    var spent = 0L
    val history = entries.map { row ->
        val instant = Instant.ofEpochMilli(row.createdAt)
        if (YearMonth.from(instant.atZone(zone)) == month) {
            if (row.amount > 0) earned += row.amount else spent += row.amount
        }
        val signed = if (row.amount > 0) "+${row.amount}" else row.amount.toString()
        PointHistoryItem(row.reason, date.format(instant), "${signed}P", historyId = row.historyId)
    }
    return PointsUiData("$balance P", "+${earned}P", "${spent}P", history)
}
