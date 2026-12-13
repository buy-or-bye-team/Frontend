package com.example.buyorbye.ui.points

import androidx.compose.runtime.*
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.data.feed.comment.*
import com.example.buyorbye.data.feed.vote.*
import com.example.buyorbye.data.model.*
import com.example.buyorbye.data.personal.*
import com.example.buyorbye.ui.comment.*
import com.example.buyorbye.ui.vote.*
import com.example.buyorbye.ui.home.HomeFeedViewModel
import com.example.buyorbye.ui.my.toUi
import com.example.buyorbye.ui.c3Record
import com.example.buyorbye.ui.c3Screenshot
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.*

class IndependentRewardRuntimeTest {
    @get:Rule val rule=createComposeRule()
    private val now=Instant.parse("2026-12-01T01:00:00Z")
    private val clock=Clock.fixed(now,ZoneOffset.UTC)
    private class ObservedGateway : PersonalWishGateway,PersonalDataGateway {
        override val authenticatedUserId="viewer"
        val user=MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid="viewer",nickname="Viewer",points=200),false))
        val rows=MutableStateFlow(ReadSnapshot(emptyList<PointHistoryDto>(),false))
        override fun history(uid:String)=rows
        override fun observeReportedUserIds(userId:String)=flowOf(ReadSnapshot(emptySet<String>(),false))
        override suspend fun liked(uid:String)=emptyList<WishReadDocument>()
        override suspend fun owned(uid:String)=emptyList<WishReadDocument>()
        override suspend fun votes(uid:String)=emptyList<VoteReadDocument>()
        override suspend fun byIds(uid:String,ids:List<String>)=emptyList<WishReadDocument>()
        override suspend fun comments(uid:String)=emptyList<CommentReadItem>()
        override suspend fun hidden(uid:String)=emptyList<HiddenRecord>()
        fun publish(s:FakeParticipationStore) {
            user.value=ReadSnapshot(UserDto(uid="viewer",nickname="Viewer",points=s.points()),false)
            rows.value=ReadSnapshot(s.history().map { PointHistoryDto(it["historyId"] as String,(it["amount"] as Number).toInt(),it["reason"] as String,(it["createdAt"] as Number).toLong()) },false)
        }
    }
    @Test fun firebaseFakeCommentIdAndVoteUseObservedBalanceWithoutOptimisticDoubleCredit() {
        val s=FakeParticipationStore().apply { seed() };val observed=ObservedGateway()
        val repository=PersonalDataRepository(observed,observed,{ observed.user })
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        val comment=FirebaseCommentStateHolder(FirebaseCommentWriteRepository(CommentTransactionOperation(s,clock)),scope)
        val vote=FirebaseVoteStateHolder(FirebaseVoteWriteRepository(VoteTransactionOperation(s,clock)),scope,{ observed.publish(s);Result.success(Unit) },clock)
        rule.setContent { BuyOrByeTheme {
            val flow=remember { repository.points("viewer") };val state by flow.collectAsState(initial=PersonalDataState.Loading)
            when(val value=state) { is PersonalDataState.Content -> PointsScreen(value.value.toUi(now,ZoneOffset.UTC),{})
                else -> Text("Checking observed points") }
        } }
        try {
            rule.onNodeWithText("200 P").assertIsDisplayed()
            rule.runOnIdle { comment.bind("viewer","wish");comment.onDraftChange("  first  ");assertTrue(comment.submit("viewer","wish","Viewer","https://local.invalid/avatar.png")) }
            rule.waitUntil(5000) { comment.state.value.phase==FirebaseCommentPhase.Success }
            assertEquals(210,s.points());rule.onNodeWithText("200 P").assertIsDisplayed()
            assertFalse(comment.state.value.message.orEmpty().contains("+10P"))
            val expected=comment.state.value.expectedRead as CommentReadExpectation.Present
            assertTrue(s.docs.containsKey("wishes/wish/comments/${expected.id}"))
            rule.runOnIdle { observed.publish(s) };rule.waitUntil(5000) { rule.onAllNodesWithText("210 P").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Commented").assertIsDisplayed()
            val wish=checkNotNull(WishReadMapper.map(WishReadDocument("wish",s.docs["wishes/wish"]!!),"viewer",null)).wish
            rule.runOnIdle { vote.bind("viewer");vote.submit("viewer",wish,VoteChoice.Buy) }
            rule.waitUntil(5000) { vote.state.value.forWish("wish").phase==FirebaseVotePhase.Success && rule.onAllNodesWithText("220 P").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Voted").assertIsDisplayed();rule.onNodeWithText("Commented").assertIsDisplayed()
            rule.runOnIdle {
                val read=s.comments().map { (path,row) -> checkNotNull(CommentReadMapper.map(CommentReadDocument(path.substringAfterLast('/'),row),"wish","viewer")) }
                comment.acknowledgeRead("viewer","wish",CommentReadState.Content(read,0));comment.onDraftChange("second");assertTrue(comment.submit("viewer","wish","Viewer",""))
            }
            rule.waitUntil(5000) { comment.state.value.phase==FirebaseCommentPhase.Success }
            rule.runOnIdle { observed.publish(s) };rule.onNodeWithText("220 P").assertIsDisplayed();assertEquals(2,s.history().size)
            c3Record("pr9-observed-points-only",mapOf("commentReturnsRealId" to true,"balanceBeforeObservation" to 200,"balanceAfterIndependentActions" to s.points(),"historyReasons" to s.history().map { it["reason"] }.toString(),"commentOptimisticCredit" to false))
            c3Screenshot(rule,"pr9-observed-points")
        } finally { scope.cancel() }
    }
    @Test fun mockBothActionOrdersCrudUndoAndReplacementRetainExactlyTwentyPoints() {
        var home by mutableStateOf(HomeFeedViewModel(MockFeedRepository(clock)))
        rule.setContent { BuyOrByeTheme { val state by home.uiState.collectAsState();PointsScreen(state.points.toUi(now,ZoneOffset.UTC),{}) } }
        for (commentFirst in listOf(false,true)) {
            rule.runOnIdle { home=HomeFeedViewModel(MockFeedRepository(clock)) };rule.onNodeWithText("200 P").assertIsDisplayed()
            rule.runOnIdle {
                val id=MockFeedRepository.AIRPODS_ID
                if (commentFirst) { assertTrue(home.onCommentSubmit(id,"first"));home.onVote(id,VoteChoice.Buy) }
                else { home.onVote(id,VoteChoice.Buy);assertTrue(home.onCommentSubmit(id,"first")) }
                val created=home.uiState.value.visibleCommentsByWishId[id]!!.single { it.content=="first" }
                assertTrue(home.onCommentEdit(id,created.id,"edited"));val snapshot=home.onCommentDelete(id,created.id)!!
                assertTrue(home.onCommentSubmit(id,"replacement"));assertTrue(home.onCommentUndoDelete(snapshot));assertFalse(home.onCommentUndoDelete(snapshot))
                home.onVote(id,VoteChoice.Bye);home.onVote(id,VoteChoice.Bye)
                assertEquals(220,home.uiState.value.pointBalance);assertEquals(2,home.uiState.value.points.transactions.size)
            }
            rule.onNodeWithText("220 P").assertIsDisplayed();rule.onNodeWithText("Voted").assertIsDisplayed();rule.onNodeWithText("Commented").assertIsDisplayed()
            rule.onNodeWithText("Voted and commented").assertDoesNotExist()
        }
        c3Record("pr9-mock-independent-orders",mapOf("orders" to 2,"balance" to 220,"historyRows" to 2,"editDeleteUndoRewriteExtraReward" to 0))
        c3Screenshot(rule,"pr9-mock-orders-crud")
    }
    @Test fun legacyCombinedAndNewIndependentHistoryRemainVisibleWithObservedBalance() {
        val ledger=PointLedger(240,listOf(PointHistoryDto("legacy",20,"Voted and commented",now.toEpochMilli()),
            PointHistoryDto("vote",10,"Voted",now.toEpochMilli()),PointHistoryDto("comment",10,"Commented",now.toEpochMilli())))
        rule.setContent { BuyOrByeTheme { PointsScreen(ledger.toUi(now,ZoneOffset.UTC),{}) } }
        rule.onNodeWithText("240 P").assertIsDisplayed();rule.onNodeWithText("Voted and commented").assertIsDisplayed()
        rule.onNodeWithText("Voted").assertIsDisplayed();rule.onNodeWithText("Commented").assertIsDisplayed()
        rule.onAllNodesWithText("+10P").assertCountEquals(2);rule.onNodeWithText("+20P").assertIsDisplayed()
        c3Screenshot(rule,"pr9-legacy-history-preserved")
    }
    @Test fun firebaseFakeDeadlineAndPurchaseResultGuardsKeepMarkerAndPoints()=runBlocking {
        val s=FakeParticipationStore().apply { seed();docs["wishes/wish"]=docs["wishes/wish"]!!+("deadlineMillis" to now.toEpochMilli()) }
        val c=CommentTransactionOperation(s,clock);val v=VoteTransactionOperation(s,clock)
        assertTrue(v.submit(VoteWriteRequest("viewer","wish",VoteChoice.Buy)) is VoteWriteResult.ConfirmedFailure)
        val first=c.create("viewer","wish","Viewer","","after deadline") as CommentWriteResult.Created
        assertEquals(CommentWriteResult.Updated,c.update("viewer","wish",first.commentId,"edited"))
        val deleted=c.delete("viewer","wish",first.commentId) as CommentWriteResult.Deleted
        assertEquals(CommentWriteResult.Restored,c.restore("viewer",deleted.snapshot));assertEquals(210,s.points())
        val deletedAgain=c.delete("viewer","wish",first.commentId) as CommentWriteResult.Deleted
        s.docs["wishes/wish"]=s.docs["wishes/wish"]!!+("status" to "BOUGHT")
        assertEquals(CommentFailureReason.PurchaseResult,(c.restore("viewer",deletedAgain.snapshot) as CommentWriteResult.ConfirmedFailure).reason)
        assertEquals(CommentFailureReason.PurchaseResult,(c.create("viewer","wish","Viewer","","closed") as CommentWriteResult.ConfirmedFailure).reason)
        assertEquals(210,s.points());assertEquals(1,s.history().size);assertTrue(s.docs.containsKey(commentRewardPath("viewer","wish")))
        c3Record("pr9-expired-and-result-guards",mapOf("deadlineCommentCrudAllowed" to true,"resultCommentMutationDenied" to true,"balance" to s.points(),"markerPreserved" to true))
    }
}
