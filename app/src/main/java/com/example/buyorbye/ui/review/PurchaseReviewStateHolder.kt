package com.example.buyorbye.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.read.FirestoreWishReadGateway
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.review.OwnerReviewRead
import com.example.buyorbye.data.review.PurchaseReviewInput
import com.example.buyorbye.data.review.ownerReview
import com.example.buyorbye.data.social.FirebaseSocialRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface ReviewAction {
    data object Ready : ReviewAction
    data object Saving : ReviewAction
    data class Saved(val points: Int) : ReviewAction
    data class Failed(val message: String) : ReviewAction
    data object Unknown : ReviewAction
    data object Rechecking : ReviewAction
    data object Rechecked : ReviewAction
}

internal data class ReviewEditorState(
    val read: OwnerReviewRead = OwnerReviewRead.Loading,
    val action: ReviewAction = ReviewAction.Ready,
    val attempt: Int = 0,
)

internal class PurchaseReviewStateHolder(
    private val uid: String,
    private val id: String,
    private val scope: CoroutineScope,
    private val currentUid: () -> String?,
    private val snapshots: (String) -> Flow<ReadSnapshot<WishReadDocument?>>,
    private val save: suspend (String, String, PurchaseReviewInput) -> Result<Int>,
) {
    private val mutable = MutableStateFlow(ReviewEditorState())
    val state = mutable.asStateFlow()
    private var generation = 0L

    suspend fun observe(attempt: Int) {
        val ticket = generation
        fun active() = generation == ticket && mutable.value.attempt == attempt
        if (!active()) return
        try {
            require(uid.isNotBlank() && currentUid() == uid && id.isNotBlank() && '/' !in id)
            snapshots(id).collect { snapshot ->
                if (active()) {
                    val read = if (currentUid() == uid) ownerReview(uid, id, snapshot) else OwnerReviewRead.Unavailable
                    val old = mutable.value
                    val action = if (old.action == ReviewAction.Rechecking && read is OwnerReviewRead.Content)
                        ReviewAction.Rechecked else old.action
                    mutable.value = old.copy(read = read, action = action)
                }
            }
        } catch (cancelled: CancellationException) {
            if (active()) mutable.value = mutable.value.copy(read = OwnerReviewRead.Loading)
            throw cancelled
        } catch (_: Exception) {
            if (active()) mutable.value = mutable.value.copy(read = OwnerReviewRead.Error)
        }
    }

    fun refresh() {
        val old = mutable.value
        if (old.action == ReviewAction.Saving) return
        val phase = if (old.action == ReviewAction.Unknown || old.action == ReviewAction.Rechecking)
            ReviewAction.Rechecking else ReviewAction.Ready
        mutable.value = ReviewEditorState(action = phase, attempt = old.attempt + 1)
    }

    fun submit(input: PurchaseReviewInput) {
        val old = mutable.value
        val content = old.read as? OwnerReviewRead.Content ?: return
        if (currentUid() != uid || !content.canSave || !input.valid()) return
        if (old.action != ReviewAction.Ready && old.action != ReviewAction.Rechecked && old.action !is ReviewAction.Failed) return
        val ticket = generation
        mutable.value = old.copy(action = ReviewAction.Saving)
        scope.launch {
            if (ticket != generation) return@launch
            if (currentUid() != uid) { endSession(); return@launch }
            val result = try { save(id, uid, input) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (e: Exception) { Result.failure(e) }
            if (ticket != generation) return@launch
            if (currentUid() != uid) { endSession(); return@launch }
            val action = result.fold({ ReviewAction.Saved(it) }, { failure ->
                when {
                    failure is FirebaseFirestoreException && failure.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        ReviewAction.Failed("Permission denied. Check your account before trying again.")
                    failure is IllegalArgumentException || (failure is FirebaseFirestoreException &&
                        failure.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT) ->
                        ReviewAction.Failed("This review could not be saved. Check the latest wish.")
                    else -> ReviewAction.Unknown
                }
            })
            mutable.value = mutable.value.copy(action = action)
        }
    }

    fun endSession() {
        generation++
        mutable.value = ReviewEditorState(attempt = mutable.value.attempt + 1)
    }
}

internal class PurchaseReviewViewModel(uid: String, id: String) : ViewModel() {
    private val gateway = FirestoreWishReadGateway()
    private val backend = FirebaseSocialRepository()
    val editor = PurchaseReviewStateHolder(uid, id, viewModelScope, { gateway.authenticatedUserId },
        gateway::observeWishById) { wishId, authorId, input ->
        backend.completePurchaseReview(wishId, authorId, input.rating, input.text, finalStatus = input.finalStatus)
    }
    fun active(uid: String) = gateway.authenticatedUserId == uid
    companion object {
        fun factory(uid: String, id: String) = viewModelFactory { initializer { PurchaseReviewViewModel(uid, id) } }
    }
}
