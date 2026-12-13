package com.example.buyorbye.ui.review

import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.data.personal.PersonalReadState
import com.example.buyorbye.data.review.OwnerReviewRead
import com.example.buyorbye.data.review.PurchaseReviewInput
import com.example.buyorbye.data.review.ownerReview
import com.example.buyorbye.ui.my.toMyPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class PurchaseReviewIntegrationTest {
    private val uid = "author"
    private val id = "real-wish"
    private val input = PurchaseReviewInput(true, 4f, "Good")
    private fun doc(status: String? = "VOTING", scope: String = "ALL", deadline: Long = 0L): WishReadDocument {
        val fields = mutableMapOf<String, Any>("wishId" to id, "authorId" to uid, "title" to "Product",
            "visibility" to scope, "price" to 1L, "createdAt" to 1L, "deadlineMillis" to deadline)
        if (status != null) fields["status"] = status
        return WishReadDocument(id, fields)
    }
    private fun snapshot(document: WishReadDocument?) = ReadSnapshot(document, false)
    private fun read(document: WishReadDocument) = ownerReview(uid, id, snapshot(document)) as OwnerReviewRead.Content

    @Test fun absentReviewAndBothResultsUseStoredStatusRatingAndText() {
        assertNull(read(doc()).existing)
        val bought = doc("BOUGHT")
        val fields = bought.fields + mapOf("satisfactionRating" to 3.5, "purchaseReview" to "Useful")
        assertEquals(PurchaseReviewInput(true, 3.5f, "Useful"), read(bought.copy(fields = fields)).existing)
        assertEquals(PurchaseReviewInput(false, 0f, ""), read(doc("NOT_BOUGHT")).existing)
        assertTrue(read(doc(null)).canSave)
        assertEquals(OwnerReviewRead.Error, ownerReview(uid, id, snapshot(doc("UNRECOGNIZED"))))
    }

    @Test fun onlyConfirmedOwnerDocumentCanOpenAnEditor() {
        val wish = doc()
        assertEquals(OwnerReviewRead.Loading, ownerReview(uid, id, ReadSnapshot(wish, true)))
        assertEquals(OwnerReviewRead.Loading, ownerReview(uid, id, ReadSnapshot(wish, false, true)))
        assertEquals(OwnerReviewRead.Loading, ownerReview(uid, id, snapshot(wish.copy(hasPendingWrites = true))))
        assertEquals(OwnerReviewRead.Unavailable, ownerReview("other", id, snapshot(wish)))
        assertEquals(OwnerReviewRead.Unavailable, ownerReview(uid, "another", snapshot(wish)))
        assertEquals(OwnerReviewRead.Unavailable, ownerReview(uid, id, snapshot(null)))
    }

    @Test fun noDeadlineFutureDeadlineAndPastDeadlineAllowOwnerRegistration() {
        listOf(0L, 1L, 4_000_000_000_000L).forEach { assertTrue(read(doc(deadline = it)).canSave) }
    }

    @Test fun followersFirstAndExistingEditsCanBeSaved() {
        assertTrue(read(doc(scope = "FRIENDS")).canSave)
        for (status in listOf("BOUGHT", "NOT_BOUGHT")) assertTrue(read(doc(status, "FRIENDS")).canSave)
    }

    @Test fun onlyVerifiedVotingOpensNewParticipationIncludingChangesAndCombinedVotes() {
        assertTrue(read(doc()).item.acceptsNewParticipation)
        assertTrue(read(doc(null)).item.acceptsNewParticipation)
        for (status in listOf("BOUGHT", "NOT_BOUGHT"))
            assertFalse(read(doc(status)).item.acceptsNewParticipation)
    }

    @Test fun profileReviewsComeFromFinalOwnedRowsAndBalanceComesFromUser() {
        val bought = doc("BOUGHT")
        val item = read(bought.copy(fields = bought.fields + ("purchaseReview" to "Saved on server"))).item
        val profile = UserDto(uid = uid, nickname = "Owner", points = 25)
        val ui = PersonalReadState.Content(profile, 0, 0, listOf(item, read(doc()).item), emptyList()).toMyPage()
        assertEquals("25 P", ui.balance)
        assertEquals("Saved on server", ui.reviews!!.single().review)
        assertEquals(id, ui.reviews.single().id)
    }

    private fun holder(scope: CoroutineScope, doc: WishReadDocument = doc(), account: () -> String? = { uid },
        save: suspend (String, String, PurchaseReviewInput) -> Result<Int>) =
        PurchaseReviewStateHolder(uid, id, scope, account, { flowOf(snapshot(doc)) }, save)

    @Test fun firstSubmitUsesRealIdsOnceAndReportsReturnedReward() = runBlocking {
        val done = CompletableDeferred<Result<Int>>()
        val calls = mutableListOf<Triple<String, String, PurchaseReviewInput>>()
        val editor = holder(this) { wish, owner, draft -> calls += Triple(wish, owner, draft); done.await() }
        editor.submit(input)
        editor.observe(0)
        editor.submit(input)
        editor.submit(input)
        editor.refresh()
        yield()
        assertEquals(listOf(Triple(id, uid, input)), calls)
        assertEquals(ReviewAction.Saving, editor.state.value.action)
        done.complete(Result.success(15)); yield()
        assertEquals(ReviewAction.Saved(15), editor.state.value.action)
        editor.submit(input); yield()
        assertEquals(1, calls.size)
    }

    @Test fun finalizedFollowersEditAcceptsZeroAsSaved() = runBlocking {
        val editor = holder(this, doc("BOUGHT", "FRIENDS")) { _, _, draft ->
            assertEquals("NOT_BOUGHT", draft.finalStatus)
            Result.success(0)
        }
        editor.observe(0)
        editor.submit(PurchaseReviewInput(false, 0f, "")); yield()
        assertEquals(ReviewAction.Saved(0), editor.state.value.action)
    }

    @Test fun followersFirstDispatchesOnceWhileStaleOwnershipAndInvalidPayloadPreventDispatch() = runBlocking {
        var calls = 0
        val first = holder(this, doc(scope = "FRIENDS")) { _, _, _ -> calls++; Result.success(15) }
        first.observe(0); first.submit(input); yield()
        assertEquals(1, calls)
        var signedIn = uid
        val public = holder(this, account = { signedIn }) { _, _, _ -> calls++; Result.success(15) }
        public.observe(0)
        listOf(input.copy(rating = Float.NaN), input.copy(text = " "), input.copy(text = "😀".repeat(201)),
            input.copy(bought = false)).forEach(public::submit)
        assertTrue(input.copy(text = "😀".repeat(200)).valid())
        signedIn = "other"
        public.submit(input); yield()
        assertEquals(1, calls)
    }

    @Test fun unknownRequiresExplicitFreshServerReadAndManualResubmission() = runBlocking {
        var calls = 0
        var current = snapshot(doc())
        val editor = PurchaseReviewStateHolder(uid, id, this, { uid }, { flowOf(current) }) { _, _, _ ->
            if (++calls == 1) throw java.io.IOException() else Result.success(0)
        }
        editor.observe(0); editor.submit(input); yield()
        assertEquals(ReviewAction.Unknown, editor.state.value.action)
        editor.submit(input); editor.observe(0)
        assertEquals(ReviewAction.Unknown, editor.state.value.action)
        editor.refresh()
        current = ReadSnapshot(doc("BOUGHT"), true)
        editor.observe(1); editor.submit(input)
        assertEquals(ReviewAction.Rechecking, editor.state.value.action)
        current = snapshot(doc("NOT_BOUGHT"))
        editor.observe(1)
        assertEquals(ReviewAction.Rechecked, editor.state.value.action)
        assertFalse((editor.state.value.read as OwnerReviewRead.Content).existing!!.bought)
        assertEquals(1, calls)
        editor.submit(input); yield()
        assertEquals(ReviewAction.Saved(0), editor.state.value.action)
    }

    @Test fun failedReadAndRejectedWriteHaveSeparateRecovery() = runBlocking {
        val failed = PurchaseReviewStateHolder(uid, id, this, { uid }, { flow { throw java.io.IOException() } }) {
            _, _, _ -> error("Unexpected write")
        }
        failed.observe(0); failed.submit(input)
        assertEquals(OwnerReviewRead.Error, failed.state.value.read)
        var attempts = 0
        val editor = holder(this) { _, _, _ ->
            if (++attempts == 1) Result.failure(IllegalArgumentException()) else Result.success(15)
        }
        editor.observe(0); editor.submit(input); yield()
        assertTrue(editor.state.value.action is ReviewAction.Failed)
        assertEquals(1, attempts)
        editor.submit(input); yield()
        assertEquals(ReviewAction.Saved(15), editor.state.value.action)
    }

    @Test fun lifecycleWithdrawalAndNewSessionRejectOldCompletion() = runBlocking {
        var account = uid
        val reply = CompletableDeferred<Result<Int>>()
        var calls = 0
        val stream = MutableStateFlow(snapshot(doc()))
        val editor = PurchaseReviewStateHolder(uid, id, this, { account }, { stream }) { _, _, _ -> calls++; reply.await() }
        val observer = launch { editor.observe(0) }
        yield()
        observer.cancelAndJoin()
        assertEquals(OwnerReviewRead.Loading, editor.state.value.read)
        editor.submit(input); yield()
        assertEquals(0, calls)
        val again = launch { editor.observe(0) }
        yield(); editor.submit(input); yield()
        account = "other"; editor.endSession(); account = uid
        reply.complete(Result.success(15)); yield()
        assertEquals(ReviewAction.Ready, editor.state.value.action)
        assertEquals(OwnerReviewRead.Loading, editor.state.value.read)
        again.cancelAndJoin()
    }
}
