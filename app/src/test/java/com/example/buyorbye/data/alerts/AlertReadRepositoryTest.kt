package com.example.buyorbye.data.alerts

import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.ui.alerts.AlertKind
import com.example.buyorbye.ui.alerts.toItem
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class AlertReadRepositoryTest {
    private val uid = "viewer"
    private val format = DateTimeFormatter.ISO_INSTANT
    private val fields = mapOf("alertId" to "result", "targetUserId" to uid, "type" to "RESULT",
        "wishId" to "wish", "actorId" to "owner", "actorNickname" to "Jamie", "wishTitle" to "Private title",
        "message" to "Jamie posted a result for Private title", "voterChoice" to "BUY",
        "resultStatus" to "BOUGHT", "satisfactionRating" to 4.5, "purchaseReview" to "Private review",
        "createdAt" to 1234L, "isRead" to false)
    private fun alert(changes: Map<String, Any?> = emptyMap()): InboxAlert {
        val f = fields + changes
        return decodeAlert(uid, f["alertId"] as String, f)
    }
    private fun parent(author: String = "owner", visibility: String = "FRIENDS") = WishReadDocument("wish",
        mapOf("authorId" to author, "visibility" to visibility, "title" to "Private title", "price" to 10L, "createdAt" to 1L))
    private class Wishes : WishReadGateway {
        override fun observeReportedUserIds(userId: String) = kotlinx.coroutines.flow.flowOf(com.example.buyorbye.data.feed.read.ReadSnapshot(emptySet<String>(), false))
        override var authenticatedUserId: String? = "viewer"
        val following = MutableStateFlow(ReadSnapshot(setOf("owner"), false))
        val hidden = MutableStateFlow(ReadSnapshot(emptySet<String>(), false))
        val doc = MutableStateFlow(ReadSnapshot<WishReadDocument?>(null, false))
        var parentStarts = 0
        var parentStops = 0
        var failParent = false
        override fun observeFollowingIds(userId: String) = following
        override fun observeHiddenWishIds(userId: String) = hidden
        override fun observeWishById(wishId: String) = doc.onStart { parentStarts++ }
            .map { check(!failParent); it }.onCompletion { parentStops++ }
        override fun observeWishes(): Flow<ReadSnapshot<List<WishReadDocument>>> = error("unexpected feed query")
        override fun observeUserVotes(userId: String): Flow<ReadSnapshot<List<VoteReadDocument>>> = error("unexpected votes query")
    }
    private val wishes = Wishes()
    private val rows = MutableStateFlow(ReadSnapshot(listOf(alert()), false))
    private var failInbox = false
    private val queries = mutableListOf<String>()
    private val repo = AlertReadRepository({ user ->
        queries += user
        rows.map { check(!failInbox); it }
    }, wishes)

    private class Probe(val events: Channel<InboxState>) {
        suspend fun next(): InboxState = withTimeout(4000) { events.receive() }
        suspend fun content(check: (List<InboxAlert>) -> Boolean): List<InboxAlert> {
            while (true) {
                val state = next()
                if (state is InboxState.Content && check(state.alerts)) return state.alerts
            }
        }
        suspend fun exposed() = content { it.size == 1 && it.single().accessibleWishId != null }.single()
        suspend fun protected() = content { it.size == 1 && it.single().accessibleWishId == null }.single().also {
            assertEquals("Private review", it.body?.review)
        }
    }
    private suspend fun CoroutineScope.watch(block: suspend Probe.() -> Unit) {
        val events = Channel<InboxState>(Channel.UNLIMITED)
        val collector = launch { repo.observe(uid).collect { events.send(it) } }
        try { Probe(events).block() } finally { collector.cancelAndJoin() }
    }

    @Test fun validatedDocumentIdentityRecipientTimestampAndReadFieldAreMandatory() {
        for (patch in listOf(mapOf("alertId" to "different"), mapOf("targetUserId" to "other"),
            mapOf("createdAt" to null), mapOf("createdAt" to -1L), mapOf("isRead" to null),
            mapOf("isRead" to "false"))) {
            assertTrue(runCatching { decodeAlert(uid, "result", fields + patch) }.isFailure)
        }
    }

    @Test fun resultRendersExactStoredMessageTimeReviewVoteAndFractionalRating() = runBlocking {
        wishes.doc.value = ReadSnapshot(parent(), false)
        watch {
            assertEquals(InboxState.Loading, next())
            val saved = protected().toItem(format)
            assertEquals(AlertKind.Result, saved.kind)
            assertEquals(fields["message"], saved.message)
            assertEquals("Private review", saved.resultDetail?.review)
            val item = exposed().toItem(format)
            assertEquals(AlertKind.Result, item.kind)
            assertEquals(fields["message"], item.message)
            assertEquals("Jamie", item.actorNickname)
            assertEquals("1970-01-01T00:00:01.234Z", item.timeLabel)
            assertTrue(item.initiallyUnread)
            val detail = requireNotNull(item.resultDetail)
            assertTrue(detail.bought && detail.isVoteMatch)
            assertEquals(4.5, detail.rating)
            assertEquals("Private review", detail.review)
        }
    }

    @Test fun missingResultRatingHidesOnlyTheRatingAndKeepsTheSnapshot() {
        for (status in listOf("BOUGHT", "NOT_BOUGHT")) {
            for (score in listOf(null, 0.0, 1.0, 4.5, 5.0)) {
                val stored = (fields - "satisfactionRating") + ("resultStatus" to status)
                val receipt = decodeAlert(uid, "result",
                    if (score == null) stored else stored + ("satisfactionRating" to score))
                val item = receipt.toItem(format)
                val detail = requireNotNull(item.resultDetail)
                assertEquals(score, receipt.body?.rating)
                assertEquals(score?.takeIf { it > 0.0 }, detail.displayRating?.toDouble())
                assertEquals(status == "BOUGHT", detail.bought)
                assertEquals("Private review", detail.review)
                assertEquals(fields["message"], item.message)
                assertTrue(item.initiallyUnread)
                assertNull(receipt.accessibleWishId)
            }
        }
    }

    @Test fun voteToOwnerIsSortedWithNewReceiptsAndReadChangeReusesParentListener() = runBlocking {
        wishes.doc.value = ReadSnapshot(parent(uid), false)
        val vote = alert(mapOf("alertId" to "vote", "type" to "VOTE", "actorId" to "voter", "message" to "First Buy"))
        rows.value = ReadSnapshot(listOf(vote), false)
        watch {
            val item = exposed().toItem(format)
            assertEquals(AlertKind.Vote, item.kind)
            assertEquals("First Buy", item.message)
            assertNull(item.resultDetail)
            val second = vote.copy(receipt = vote.receipt.copy(id = "new", createdAt = 3000))
            rows.value = ReadSnapshot(listOf(vote.copy(receipt = vote.receipt.copy(isRead = true)), second), false)
            val updated = content { it.size == 2 && it.all { row -> row.body != null } }
            assertEquals(listOf("new", "vote"), updated.map { it.receipt.id })
            assertEquals(1, updated.count { !it.receipt.isRead })
            assertFalse(updated.last().toItem(format).initiallyUnread)
            assertEquals(listOf(uid), queries)
            assertEquals(1, wishes.parentStarts)
        }
        assertEquals(1, wishes.parentStops)
    }

    @Test fun endingUsesSystemMessageAndOnlyOpensConfirmedOwnersWish() = runBlocking {
        rows.value = ReadSnapshot(listOf(alert(mapOf("type" to "ENDING", "actorId" to "",
            "message" to "Your wish ends in 12 minutes", "isRead" to false))), false)
        wishes.doc.value = ReadSnapshot(parent(uid, "ALL"), false)
        watch {
            val item = exposed()
            assertEquals(AlertKind.Ending, item.toItem(format).kind)
            assertEquals("Your wish ends in 12 minutes", item.body?.message)
            assertFalse(item.receipt.isRead)
            wishes.doc.value = ReadSnapshot(parent("different", "ALL"), false)
            val revoked = content { it.single().accessibleWishId == null }.single()
            assertNull(revoked.body)
        }
    }

    @Test fun unknownTypesAndMissingTargetsStartNoQueriesAndOnlyResultsKeepSnapshots() = runBlocking {
        val changes = listOf(mapOf("type" to "ENDING"), mapOf("type" to "OTHER"), mapOf("wishId" to ""),
            mapOf("wishId" to "invalid/path"), mapOf("actorId" to uid))
        rows.value = ReadSnapshot(changes.mapIndexed { n, patch -> alert(patch + ("alertId" to "id$n")) }, false)
        watch {
            val byId = content { it.size == changes.size }.associateBy { it.receipt.id }
            for (id in listOf("id0", "id1", "id4")) {
                assertNull(byId.getValue(id).body)
                assertEquals(AlertKind.Alert, byId.getValue(id).toItem(format).kind)
            }
            for (id in listOf("id2", "id3")) {
                assertEquals("Private review", byId.getValue(id).body?.review)
                assertNull(byId.getValue(id).accessibleWishId)
            }
        }
        assertEquals(0, wishes.parentStarts)
    }

    @Test fun unfollowAndDeletionCloseResultLinkWhileSavedSnapshotSurvives() = runBlocking {
        wishes.doc.value = ReadSnapshot(parent(), false)
        watch {
            exposed()
            wishes.following.value = ReadSnapshot(setOf("owner"), true)
            protected()
            wishes.following.value = ReadSnapshot(setOf("owner"), false)
            exposed()
            wishes.following.value = ReadSnapshot(emptySet(), false)
            protected()
            wishes.hidden.value = ReadSnapshot(setOf("wish"), false, true)
            wishes.following.value = ReadSnapshot(setOf("owner"), false)
            assertEquals("wish", exposed().accessibleWishId)
            wishes.doc.value = ReadSnapshot(null, false)
            val remaining = protected()
            assertEquals("result", remaining.receipt.id)
            assertFalse(remaining.receipt.isRead)
        }
    }

    @Test fun cachedPendingMismatchedOrFailedParentClosesLinkAndPreservesResult() = runBlocking {
        wishes.doc.value = ReadSnapshot(parent(), false)
        watch {
            for (bad in listOf<ReadSnapshot<WishReadDocument?>>(ReadSnapshot(parent(), true), ReadSnapshot(parent(), false, true),
                ReadSnapshot(parent().copy(hasPendingWrites = true), false),
                ReadSnapshot(parent().copy(documentId = "other"), false),
                ReadSnapshot(parent("different", "ALL"), false))) {
                exposed()
                wishes.doc.value = bad
                protected()
                wishes.doc.value = ReadSnapshot(parent(), false)
            }
            exposed()
            wishes.failParent = true
            wishes.doc.value = ReadSnapshot(parent(visibility = "ALL"), false)
            protected()
        }
    }

    @Test fun pendingAndCachedInboxClearRowsAndFailureIsDistinctFromEmpty() = runBlocking {
        wishes.doc.value = ReadSnapshot(parent(), false)
        watch {
            exposed()
            rows.value = ReadSnapshot(listOf(alert(mapOf("isRead" to true))), false, true)
            assertEquals(InboxState.Loading, next())
            rows.value = ReadSnapshot(emptyList(), true)
            rows.value = ReadSnapshot(emptyList(), false)
            assertTrue(content { it.isEmpty() }.isEmpty())
            failInbox = true
            rows.value = ReadSnapshot(listOf(alert()), false)
            assertEquals(InboxState.Error, next())
        }
    }

    @Test fun wrongSessionNeverStartsQueryAndLateEventsCannotExposePreviousAccount() = runBlocking {
        assertEquals(InboxState.Error, repo.observe("other").first())
        assertTrue(queries.isEmpty())
        wishes.doc.value = ReadSnapshot(parent(), false)
        watch {
            exposed()
            wishes.authenticatedUserId = null
            rows.value = ReadSnapshot(listOf(alert(mapOf("isRead" to true))), false)
            assertEquals(InboxState.Error, next())
        }
        wishes.authenticatedUserId = "new"
        assertEquals(InboxState.Error, repo.observe(uid).first())
        assertEquals(1, wishes.parentStops)
    }
}
