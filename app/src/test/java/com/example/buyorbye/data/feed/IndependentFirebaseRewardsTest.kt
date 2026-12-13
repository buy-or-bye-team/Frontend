package com.example.buyorbye.data.feed

import com.example.buyorbye.data.feed.vote.*
import com.example.buyorbye.data.feed.comment.*
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class IndependentFirebaseRewardsTest {
    private val clock=Clock.fixed(Instant.ofEpochMilli(1000),ZoneOffset.UTC)
    private fun store()=FakeParticipationStore().apply { seed() }
    private fun comments(s:FakeParticipationStore)=CommentTransactionOperation(s,clock)
    private fun votes(s:FakeParticipationStore)=VoteTransactionOperation(s,clock)
    private suspend fun comment(s:FakeParticipationStore, wish:String="wish", text:String="  first  ")=
        comments(s).create(s.authenticatedUserId!!,wish,"Viewer","https://local.invalid/profile.png",text)
    private suspend fun vote(s:FakeParticipationStore, choice:VoteChoice=VoteChoice.Buy)=
        votes(s).submit(VoteWriteRequest(s.authenticatedUserId!!,"wish",choice))
    private fun assertHistory(s:FakeParticipationStore,vararg reasons:String) {
        assertEquals(reasons.toList(),s.history().map { it["reason"] });assertTrue(s.history().all { (it["amount"] as Number).toInt()==10 })
    }
    @Test fun firstVoteSwitchAndSameVoteKeepCommentsCacheMirrorAndFirstAlert()=runBlocking {
        val s=store();s.legacyComment();val original=s.comments().toMap()
        assertEquals(VoteWriteResult.Success(10),vote(s));assertEquals(210,s.points());assertHistory(s,"Voted")
        assertEquals(4,s.docs["wishes/wish"]!!["buyCount"]);assertEquals(2,s.docs["wishes/wish"]!!["byeCount"])
        assertEquals(s.docs["wishes/wish/votes/viewer"],s.docs["users/viewer/userVotes/wish"])
        assertEquals(0L,s.docs["wishes/wish/votes/viewer"]!!["updatedAt"])
        assertEquals(original,s.comments());assertEquals(42L,s.docs["wishes/wish"]!!["aiSummaryUpdatedAt"])
        assertEquals(1,s.docs.keys.count { it.startsWith("users/owner/alerts/") })
        assertEquals(VoteWriteResult.Success(0),vote(s,VoteChoice.Bye));assertEquals(VoteWriteResult.Success(0),vote(s,VoteChoice.Bye))
        assertEquals(3,s.docs["wishes/wish"]!!["buyCount"]);assertEquals(3,s.docs["wishes/wish"]!!["byeCount"])
        assertEquals(1000L,s.docs["wishes/wish/votes/viewer"]!!["createdAt"]);assertEquals(1000L,s.docs["wishes/wish/votes/viewer"]!!["updatedAt"])
        assertEquals(s.docs["wishes/wish/votes/viewer"],s.docs["users/viewer/userVotes/wish"])
        assertEquals(210,s.points());assertHistory(s,"Voted");assertEquals(original,s.comments());assertEquals(1,s.docs.keys.count { it.startsWith("users/owner/alerts/") })
        assertTrue(s.traces.last().all { it.startsWith("get:") })
    }
    @Test fun firstCommentReturnsIdAndPreservesAuthorUrlWithoutCreatingVote()=runBlocking {
        val s=store();val result=comment(s) as CommentWriteResult.Created;val row=s.docs["wishes/wish/comments/${result.commentId}"]!!
        assertEquals("first",row["content"]);assertEquals("viewer",row["authorId"]);assertEquals("Viewer",row["authorNickname"])
        assertEquals("https://local.invalid/profile.png",row["authorProfileUrl"]);assertEquals("",row["voteChoice"])
        assertEquals(210,s.points());assertHistory(s,"Commented");assertEquals(1L,s.docs["wishes/wish"]!!["commentCount"])
        assertEquals(0L,s.docs["wishes/wish"]!!["aiSummaryUpdatedAt"]);assertEquals(3,s.docs["wishes/wish"]!!["buyCount"]);assertEquals(2,s.docs["wishes/wish"]!!["byeCount"])
        assertFalse(s.docs.keys.any { "/votes/" in it || "/userVotes/" in it || "/alerts/" in it })
        assertEquals(mapOf("wishId" to "wish","usedAt" to 1000L),s.docs["users/viewer/commentRewards/wish"])
    }
    @Test fun bothOrdersCreateExactlyTwoIndependentTenPointHistories()=runBlocking {
        for (commentFirst in listOf(false,true)) {
            val s=store()
            if (commentFirst) { comment(s);vote(s) } else { vote(s);comment(s) }
            assertEquals(220,s.points());assertHistory(s,*(if(commentFirst) arrayOf("Commented","Voted") else arrayOf("Voted","Commented")))
            assertEquals(1,s.comments().size);assertEquals(1,s.docs.keys.count { "/votes/" in it });assertEquals(1,s.docs.keys.count { "/commentRewards/" in it })
        }
    }
    @Test fun repeatedCommentsEditDeleteRecreateAndUndoNeverPayAgain()=runBlocking {
        val s=store();val c=comments(s);val a=(comment(s) as CommentWriteResult.Created).commentId;val b=(comment(s,text="second") as CommentWriteResult.Created).commentId
        val marker=s.docs[commentRewardPath("viewer","wish")]
        assertEquals(CommentWriteResult.Updated,c.update("viewer","wish",a,"edited"))
        val snapshot=(c.delete("viewer","wish",a) as CommentWriteResult.Deleted).snapshot;c.delete("viewer","wish",b)
        assertEquals(0,s.comments().size);comment(s,text="replacement")
        assertEquals(CommentWriteResult.Restored,c.restore("viewer",snapshot));assertEquals(CommentWriteResult.AlreadyRestored,c.restore("viewer",snapshot))
        assertEquals(2,s.comments().size);assertEquals(2L,s.docs["wishes/wish"]!!["commentCount"])
        assertEquals(marker,s.docs[commentRewardPath("viewer","wish")]);assertEquals(210,s.points());assertHistory(s,"Commented")
        assertFalse(s.traces.flatten().any { it.startsWith("delete:users/viewer/commentRewards") })
    }
    @Test fun userAndWishPairsRemainIndependentAcrossNewRepositoryInstances()=runBlocking {
        val s=store();comment(s);comment(s,text="another");comment(s,"other")
        assertEquals(220,s.points());assertEquals(2,s.history().size)
        s.authenticatedUserId="second";comment(s);assertEquals(210,s.points("second"));assertEquals(1,s.history("second").size)
        assertTrue(s.docs.containsKey(commentRewardPath("second","wish")))
        s.authenticatedUserId="viewer";comment(s);assertEquals(220,s.points())
    }
    @Test fun ownCommentConsumesMarkerWithoutPointsAndOwnVoteIsBlocked()=runBlocking {
        val s=store();s.authenticatedUserId="owner";assertTrue(comment(s) is CommentWriteResult.Created)
        assertEquals(200,s.points("owner"));assertTrue(s.history("owner").isEmpty());assertTrue(s.docs.containsKey(commentRewardPath("owner","wish")))
        assertTrue(vote(s) is VoteWriteResult.ConfirmedFailure);assertFalse(s.docs.keys.any { "/votes/" in it })
    }
    @Test fun deadlineOnlyBlocksVoteButAllowsCommentCrudAndUndo()=runBlocking {
        val s=store();s.docs["wishes/wish"]=s.docs["wishes/wish"]!!+("deadlineMillis" to 1000L)
        assertTrue(vote(s) is VoteWriteResult.ConfirmedFailure)
        val c=comments(s);val id=(comment(s) as CommentWriteResult.Created).commentId
        assertEquals(CommentWriteResult.Updated,c.update("viewer","wish",id,"edited"))
        val snap=(c.delete("viewer","wish",id) as CommentWriteResult.Deleted).snapshot
        assertEquals(CommentWriteResult.Restored,c.restore("viewer",snap));assertEquals(210,s.points());assertHistory(s,"Commented")
    }
    @Test fun bothPurchaseResultsRejectAllCommentActionsAndVoteWithoutWrites()=runBlocking {
        for (status in listOf("BOUGHT","NOT_BOUGHT")) {
            val s=store();val c=comments(s);val a=(comment(s) as CommentWriteResult.Created).commentId
            val snap=(c.delete("viewer","wish",a) as CommentWriteResult.Deleted).snapshot;val b=(comment(s) as CommentWriteResult.Created).commentId
            s.docs["wishes/wish"]=s.docs["wishes/wish"]!!+("status" to status);val before=s.docs.toMap()
            for (result in listOf(comment(s),c.update("viewer","wish",b,"edited"),c.delete("viewer","wish",b),c.restore("viewer",snap))) {
                assertTrue(result is CommentWriteResult.ConfirmedFailure);assertEquals(CommentFailureReason.PurchaseResult,(result as CommentWriteResult.ConfirmedFailure).reason)
            }
            assertTrue(vote(s) is VoteWriteResult.ConfirmedFailure);assertEquals(before,s.docs)
        }
    }
    @Test fun legacyCommentWithoutMarkerCreatesMarkerButNoRetroactiveReward()=runBlocking {
        val s=store();s.legacyComment();s.docs["users/viewer"]=s.docs["users/viewer"]!!+("points" to 240)
        val legacy=mapOf("historyId" to "legacy","amount" to 20,"reason" to "Voted and commented","createdAt" to 1L)
        s.docs["users/viewer/pointHistory/legacy"]=legacy
        assertTrue(comment(s) is CommentWriteResult.Created);assertEquals(240,s.points());assertEquals(listOf(legacy),s.history())
        assertTrue(s.docs.containsKey(commentRewardPath("viewer","wish")))
    }
    @Test fun deletingLegacyLastCommentCreatesMarkerInSameTransactionAndPreventsRewriteReward()=runBlocking {
        val s=store();s.legacyComment();val deleted=comments(s).delete("viewer","wish","legacy") as CommentWriteResult.Deleted
        assertEquals("BUY",deleted.snapshot.data["voteChoice"]);assertEquals(0,s.comments().size)
        assertTrue(s.traces.last().contains("set:users/viewer/commentRewards/wish"));assertTrue(s.traces.last().contains("delete:wishes/wish/comments/legacy"))
        assertEquals(200,s.points());assertTrue(s.history().isEmpty());comment(s);assertEquals(200,s.points());assertTrue(s.history().isEmpty())
    }
    @Test fun failedLegacyLookupCannotBecomeEmptyAndCannotWriteAnything()=runBlocking {
        val s=store();s.queryFailure=true;val before=s.docs.toMap()
        assertEquals(CommentWriteResult.OutcomeUnknown,comment(s));assertEquals(before,s.docs);assertTrue(s.traces.isEmpty())
    }
    @Test fun blankCommentNeverQueriesOrRunsTransaction()=runBlocking {
        val s=store();s.queryFailure=true;val before=s.docs.toMap()
        assertEquals(CommentWriteResult.ConfirmedFailure("Please enter a comment."),comment(s,text="  "))
        assertEquals(before,s.docs);assertTrue(s.traces.isEmpty())
    }
    @Test fun callbackReplayPersistsOneMarkerRewardAndHistoryWithStableIds()=runBlocking {
        val s=store();s.replayNext=true;assertTrue(comment(s) is CommentWriteResult.Created)
        assertEquals(2,s.traces.size);assertEquals(1,s.comments().size);assertEquals(210,s.points());assertHistory(s,"Commented")
        assertEquals(s.traces[0],s.traces[1])
        s.replayNext=true;assertEquals(VoteWriteResult.Success(10),vote(s));assertEquals(220,s.points());assertHistory(s,"Commented","Voted")
        assertEquals(1,s.docs.keys.count { "/alerts/" in it })
    }
    @Test fun simultaneousFirstCommentQueriesStillConsumeOneTransactionalMarker()=runBlocking {
        val s=store();s.queryBarrier=CompletableDeferred()
        val a=async { comment(s,text="a") };val b=async { comment(s,text="b") }
        assertTrue(a.await() is CommentWriteResult.Created);assertTrue(b.await() is CommentWriteResult.Created)
        assertEquals(2,s.comments().size);assertEquals(210,s.points());assertHistory(s,"Commented")
        assertTrue(s.traces.all { "get:users/viewer/commentRewards/wish" in it })
    }
    @Test fun fakeAtomicCommitRejectionCannotPartiallyWriteCommentPointsOrMarker()=runBlocking {
        val s=store();s.failCommit=true;val before=s.docs.toMap();assertEquals(CommentWriteResult.OutcomeUnknown,comment(s));assertEquals(before,s.docs)
        assertEquals(VoteWriteResult.OutcomeUnknown,vote(s));assertEquals(before,s.docs)
    }
    @Test fun committedButLostCommentAckLocksReplayAndServerMarkerProtectsLaterRepository()=runBlocking {
        val s=store();s.loseAcknowledgement=true;val repo=FirebaseCommentWriteRepository(comments(s))
        assertEquals(CommentWriteResult.OutcomeUnknown,repo.create("viewer","wish","Viewer","","one"));val calls=s.traces.size
        assertEquals(CommentWriteResult.OutcomeUnknown,repo.create("viewer","wish","Viewer","","two"));assertEquals(calls,s.traces.size)
        assertTrue(comment(s,text="later repository") is CommentWriteResult.Created);assertEquals(210,s.points());assertHistory(s,"Commented")
    }
    @Test fun negativeRewardHelpersClampAndFirstVoteStillRecordsWithoutReward()=runBlocking {
        assertEquals(0,commentPointsFor("owner","viewer",false,-10));assertEquals(0,commentPointsFor("viewer","viewer",false,10));assertEquals(0,commentPointsFor("owner","viewer",true,10))
        val s=store();assertEquals(VoteWriteResult.Success(0),votes(s).submit(VoteWriteRequest("viewer","wish",VoteChoice.Buy,voteRewardPoints=-10)))
        assertEquals(200,s.points());assertTrue(s.history().isEmpty());assertTrue(s.docs.containsKey("wishes/wish/votes/viewer"))
    }
    @Test fun followersAndIdentityGuardsKeepReportedUsersSeparateFromDirectAccess()=runBlocking {
        val s=store();s.docs["wishes/wish"]=s.docs["wishes/wish"]!!+("visibility" to "FRIENDS")
        s.docs["users/viewer/reportedUsers/owner"]=mapOf("userId" to "owner")
        assertEquals(VoteWriteResult.Success(10),vote(s));assertTrue(comment(s) is CommentWriteResult.Created)
        s.docs["users/viewer"]=s.docs["users/viewer"]!!+("followingIds" to emptyList<String>())
        val before=s.docs.toMap();assertTrue(vote(s,VoteChoice.Bye) is VoteWriteResult.ConfirmedFailure);assertTrue(comment(s) is CommentWriteResult.ConfirmedFailure);assertEquals(before,s.docs)
        assertTrue(votes(s).submit(VoteWriteRequest("other-user","wish",VoteChoice.Buy)) is VoteWriteResult.ConfirmedFailure)
    }
}
