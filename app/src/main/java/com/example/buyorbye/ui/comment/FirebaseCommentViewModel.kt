package com.example.buyorbye.ui.comment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.WishComment
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.comment.CommentFailureReason
import com.example.buyorbye.data.feed.comment.purchaseResultDeleteMessage
import com.example.buyorbye.data.feed.comment.PURCHASE_RESULT_COMMENT_DELETE_MESSAGE
import com.example.buyorbye.data.feed.comment.CommentWriteRepository
import com.example.buyorbye.data.feed.comment.CommentWriteResult
import com.example.buyorbye.data.feed.comment.DeletedFirebaseComment
import com.example.buyorbye.data.feed.read.CommentReadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirebaseCommentPhase { Idle, Submitting, Success, ConfirmedFailure, OutcomeUnknown }

sealed interface CommentReadExpectation {
    data class Present(val id: String, val content: String, val createdAt: Long? = null) : CommentReadExpectation
    data class Absent(val id: String) : CommentReadExpectation
}

data class FirebaseCommentUiState(
    val userId: String? = null,
    val wishId: String? = null,
    val draft: String = "",
    val editingCommentId: String? = null,
    val draftBeforeEdit: String = "",
    val phase: FirebaseCommentPhase = FirebaseCommentPhase.Idle,
    val message: String? = null,
    val expectedRead: CommentReadExpectation? = null,
    val undoSnapshot: DeletedFirebaseComment? = null,
    val deleteSequence: Int = 0,
    val restrictionSequence: Int = 0,
)

/** A single Detail state owner; server-confirmed CommentReadState remains the displayed list. */
class FirebaseCommentStateHolder(
    private val repository: CommentWriteRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(FirebaseCommentUiState())
    val state = _state.asStateFlow()
    private var generation = 0L
    private var mutation: Job? = null

    fun bind(userId: String, wishId: String) {
        if (userId.isBlank() || wishId.isBlank()) { clear(); return }
        if (_state.value.userId == userId && _state.value.wishId == wishId) return
        clear()
        _state.value = FirebaseCommentUiState(userId = userId, wishId = wishId)
    }

    fun clear() {
        generation++
        mutation?.cancel()
        mutation = null
        _state.value = FirebaseCommentUiState()
    }

    fun canLeave(): Boolean = _state.value.phase != FirebaseCommentPhase.Submitting

    fun canMutate(userId: String, wishId: String): Boolean =
        _state.value.userId == userId && _state.value.wishId == wishId &&
            repository.authenticatedUserId == userId &&
            _state.value.phase !in setOf(FirebaseCommentPhase.Submitting, FirebaseCommentPhase.OutcomeUnknown) &&
            _state.value.expectedRead == null

    fun withdrawActions() {
        if (!canLeave()) return
        if (_state.value.editingCommentId != null) cancelEdit()
        dismissUndo()
    }

    fun onDraftChange(value: String) {
        if (canEditDraft()) _state.update { it.copy(draft = value, message = null) }
    }

    fun startEdit(comment: WishComment) {
        val s = _state.value
        if (!comment.isOwnedByCurrentUser || comment.wishId != s.wishId ||
            !canMutate(s.userId.orEmpty(), s.wishId.orEmpty())) return
        _state.value = s.copy(editingCommentId = comment.id, draftBeforeEdit = s.draft,
            draft = comment.content, message = null)
    }

    fun cancelEdit() {
        if (!canEditDraft()) return
        _state.update { it.copy(draft = it.draftBeforeEdit, editingCommentId = null,
            draftBeforeEdit = "", message = null) }
    }

    fun submit(userId: String, wishId: String, nickname: String, profileUrl: String): Boolean {
        if (!canMutate(userId, wishId)) return false
        val prior = _state.value
        val content = prior.draft.trim()
        if (content.isEmpty()) { fail("Please enter a comment."); return false }
        val editId = prior.editingCommentId
        if (editId != null && content == prior.draftBeforeEdit.trim()) return false
        run(userId, wishId, prior) {
            if (editId == null) repository.create(userId, wishId, nickname, profileUrl, content)
            else repository.update(userId, wishId, editId, content)
        }
        return true
    }

    fun delete(userId: String, wishId: String, comment: WishComment, parent: Wish? = null) {
        if (!comment.isOwnedByCurrentUser || comment.wishId != wishId ||
            !canMutate(userId, wishId)) return
        val prior = _state.value
        if (parent != null && (parent.id != wishId || !parent.isAccessible)) return
        if (purchaseResultDeleteMessage(parent) != null) {
            _state.value = prior.copy(phase = FirebaseCommentPhase.ConfirmedFailure,
                message = PURCHASE_RESULT_COMMENT_DELETE_MESSAGE, undoSnapshot = null,
                restrictionSequence = prior.restrictionSequence + 1)
            return
        }
        run(userId, wishId, prior, deleteAttempt = true) { repository.delete(userId, wishId, comment.id) }
    }

    fun restore(userId: String, wishId: String) {
        val prior = _state.value
        val snapshot = prior.undoSnapshot ?: return
        if (prior.userId != userId || prior.wishId != wishId || snapshot.wishId != wishId ||
            repository.authenticatedUserId != userId ||
            prior.phase in setOf(FirebaseCommentPhase.Submitting, FirebaseCommentPhase.OutcomeUnknown)) return
        run(userId, wishId, prior) { repository.restore(userId, snapshot) }
    }

    fun dismissUndo() {
        if (_state.value.phase != FirebaseCommentPhase.Submitting)
            _state.update { it.copy(undoSnapshot = null) }
    }

    /** Only the hardened repository's server-confirmed Content may acknowledge a mutation. */
    fun acknowledgeRead(userId: String, wishId: String, read: CommentReadState) {
        val s = _state.value
        if (s.userId != userId || s.wishId != wishId || read !is CommentReadState.Content) return
        val expected = s.expectedRead ?: return
        val matched = when (expected) {
            is CommentReadExpectation.Present -> read.items.any {
                it.comment.id == expected.id && it.comment.content == expected.content &&
                    (expected.createdAt == null || it.createdAtMillis == expected.createdAt)
            }
            is CommentReadExpectation.Absent -> !read.hasPendingWrites &&
                read.rejectedDocumentCount == 0 && read.items.none { it.comment.id == expected.id }
        }
        if (matched) _state.update { it.copy(expectedRead = null) }
    }

    private fun run(userId: String, wishId: String, prior: FirebaseCommentUiState, deleteAttempt: Boolean = false,
        action: suspend () -> CommentWriteResult) {
        val ticket = generation
        _state.value = prior.copy(phase = FirebaseCommentPhase.Submitting,
            message = "Saving comment...")
        mutation = scope.launch {
            try {
                val result = action()
                if (ticket != generation || _state.value.userId != userId ||
                    _state.value.wishId != wishId) return@launch
                when (result) {
                    is CommentWriteResult.Created -> {
                        if (result.commentId.isBlank() || '/' in result.commentId) { unknown(); return@launch }
                        _state.value = prior.copy(draft = "", editingCommentId = null,
                            draftBeforeEdit = "", phase = FirebaseCommentPhase.Success,
                            message = "Comment saved. Waiting for server update.", undoSnapshot = null,
                            expectedRead = CommentReadExpectation.Present(result.commentId, prior.draft.trim()))
                    }
                    CommentWriteResult.Updated -> _state.value = prior.copy(draft = "",
                        editingCommentId = null, draftBeforeEdit = "", phase = FirebaseCommentPhase.Success,
                        message = "Comment updated. Waiting for server update.", undoSnapshot = null,
                        expectedRead = CommentReadExpectation.Present(
                            requireNotNull(prior.editingCommentId), prior.draft.trim()))
                    is CommentWriteResult.Deleted -> {
                        val snapshot = result.snapshot
                        if (snapshot.wishId != wishId || snapshot.data["authorId"] != userId ||
                            snapshot.commentId.isBlank() || snapshot.data["commentId"] != snapshot.commentId ||
                            snapshot.data["createdAt"] !is Number) { unknown(); return@launch }
                        _state.value = prior.copy(phase = FirebaseCommentPhase.Success,
                            message = "Comment deleted. Waiting for server update.",
                            expectedRead = CommentReadExpectation.Absent(snapshot.commentId),
                            undoSnapshot = snapshot, deleteSequence = prior.deleteSequence + 1)
                    }
                    CommentWriteResult.AlreadyRestored -> _state.value = prior.copy(
                        phase = FirebaseCommentPhase.Success, expectedRead = null, undoSnapshot = null,
                        message = "Comment is already restored.")
                    CommentWriteResult.Restored -> {
                        val snapshot = prior.undoSnapshot
                        if (snapshot == null) { unknown(); return@launch }
                        _state.value = prior.copy(phase = FirebaseCommentPhase.Success,
                            message = "Comment restored. Waiting for server update.", undoSnapshot = null,
                            expectedRead = CommentReadExpectation.Present(snapshot.commentId,
                                snapshot.data["content"] as? String ?: "",
                                (snapshot.data["createdAt"] as? Number)?.toLong()))
                    }
                    is CommentWriteResult.ConfirmedFailure -> {
                        val restricted = deleteAttempt && result.reason == CommentFailureReason.PurchaseResult
                        _state.value = prior.copy(phase = FirebaseCommentPhase.ConfirmedFailure,
                            message = if (restricted) PURCHASE_RESULT_COMMENT_DELETE_MESSAGE else result.message,
                            undoSnapshot = if (restricted) null else prior.undoSnapshot,
                            restrictionSequence = prior.restrictionSequence + if (restricted) 1 else 0)
                    }
                    CommentWriteResult.OutcomeUnknown -> unknown()
                    CommentWriteResult.AlreadyInProgress -> _state.value = prior.copy(
                        phase = FirebaseCommentPhase.Submitting, message = "Saving comment...")
                }
            } catch (cancelled: CancellationException) {
                if (ticket == generation) unknown()
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation) unknown()
            } finally {
                mutation = null
            }
        }
    }

    private fun canEditDraft(): Boolean = _state.value.phase !in
        setOf(FirebaseCommentPhase.Submitting, FirebaseCommentPhase.OutcomeUnknown)

    private fun fail(message: String) {
        _state.update { it.copy(phase = FirebaseCommentPhase.ConfirmedFailure, message = message) }
    }
    private fun unknown() {
        _state.update { it.copy(phase = FirebaseCommentPhase.OutcomeUnknown,
            message = "Comment result is uncertain. Check server state before trying again.",
            undoSnapshot = null) }
    }
}

class FirebaseCommentViewModel(private val repository: CommentWriteRepository) : ViewModel() {
    private val holder = FirebaseCommentStateHolder(repository, viewModelScope)
    val state = holder.state
    fun bind(userId: String, wishId: String) = holder.bind(userId, wishId)
    fun clear() = holder.clear()
    /** Child Details share the same session's write/Unknown guard, not independent mutation gateways. */
    fun sharedFactory(): ViewModelProvider.Factory = factory(repository)
    fun canLeave() = holder.canLeave()
    fun canMutate(userId: String, wishId: String) = holder.canMutate(userId, wishId)
    fun withdrawActions() = holder.withdrawActions()
    fun onDraftChange(value: String) = holder.onDraftChange(value)
    fun startEdit(comment: WishComment) = holder.startEdit(comment)
    fun cancelEdit() = holder.cancelEdit()
    fun submit(userId: String, wishId: String, nickname: String, profileUrl: String) =
        holder.submit(userId, wishId, nickname, profileUrl)
    fun delete(userId: String, wishId: String, comment: WishComment, parent: Wish? = null) =
        holder.delete(userId, wishId, comment, parent)
    fun restore(userId: String, wishId: String) = holder.restore(userId, wishId)
    fun dismissUndo() = holder.dismissUndo()
    fun acknowledgeRead(userId: String, wishId: String, read: CommentReadState) =
        holder.acknowledgeRead(userId, wishId, read)
    override fun onCleared() { holder.clear() }

    companion object {
        fun factory(repository: CommentWriteRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { FirebaseCommentViewModel(repository) }
        }
    }
}
