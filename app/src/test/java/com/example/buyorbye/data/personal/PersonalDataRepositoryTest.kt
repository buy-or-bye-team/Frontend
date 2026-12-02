package com.example.buyorbye.data.personal

import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.data.model.PointHistoryDto
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.my.toUi
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class PersonalDataRepositoryTest {
    private val uid = "viewer"
    private val profile = UserDto(uid = uid, nickname = "Viewer", points = 130)
    private val user = MutableStateFlow(ReadSnapshot<UserDto?>(profile, false))
    private val history = MutableStateFlow(ReadSnapshot(emptyList<PointHistoryDto>(), false))
    private val documents = mutableMapOf<String, WishReadDocument>()
    private var actor: String? = uid
    private var owned = emptyList<CommentReadItem>()
    private var records = emptyList<HiddenRecord>()
    private var deny = false
    private val store = object : PersonalWishGateway, PersonalDataGateway {
        override fun observeReportedUserIds(userId: String) = kotlinx.coroutines.flow.flowOf(com.example.buyorbye.data.feed.read.ReadSnapshot(emptySet<String>(), false))
        override val authenticatedUserId get() = actor
        override suspend fun liked(uid: String): List<WishReadDocument> {
            check(uid == actor && !deny)
            return documents.values.filter { (it.fields["likedUserIds"] as? List<*>)?.contains(uid) == true }
        }
        override suspend fun owned(uid: String): List<WishReadDocument> = error("Unexpected author query")
        override suspend fun votes(uid: String) = emptyList<VoteReadDocument>()
        override suspend fun byIds(uid: String, ids: List<String>) = ids.mapNotNull(documents::get)
        override fun history(uid: String) = history
        override suspend fun comments(uid: String) = owned.also { check(!deny && uid == actor) }
        override suspend fun hidden(uid: String) = records.also { check(!deny && uid == actor) }
    }
    private val repo = PersonalDataRepository(store, store, { user })

    private fun wish(id: String, visibility: String) {
        documents[id] = WishReadDocument(id, mapOf("authorId" to "owner", "title" to "secret $id",
            "visibility" to visibility, "price" to 100L, "createdAt" to 123L))
    }

    private fun comment(parent: String, time: Long, text: String = "content"): CommentReadItem =
        checkNotNull(CommentReadMapper.map(CommentReadDocument("same-id", mapOf("content" to text,
            "authorId" to uid, "createdAt" to time)), parent, uid))

    private suspend fun <T> Flow<PersonalDataState<T>>.settled(): PersonalDataState<T> =
        withTimeout(3000) { first { it != PersonalDataState.Loading } }
    private suspend fun <T> Flow<PersonalDataState<T>>.content(): T =
        (settled() as PersonalDataState.Content).value

    @Test fun likedQueryRetainsRestrictedRowsAndReentryReflectsUnlike() = runBlocking {
        for (id in listOf("z", "a", "b")) {
            wish(id, if (id == "z") "FRIENDS" else "ALL")
            val doc = documents.getValue(id)
            documents[id] = doc.copy(fields = doc.fields + mapOf("likedUserIds" to listOf(uid),
                "createdAt" to if (id == "z") 200L else 100L))
        }
        val first = repo.getLikedWishes(uid).getOrThrow()
        assertEquals(listOf("z", "a", "b"), first.map { it.id })
        assertTrue(first.all { it.isLikedByCurrentUser })
        assertFalse(first.first().isAccessible)
        user.value = ReadSnapshot(profile.copy(followingIds = listOf("owner")), false)
        assertTrue(repo.liked(uid).content().first().isAccessible)
        val old = documents.getValue("a")
        documents["a"] = old.copy(fields = old.fields + ("likedUserIds" to emptyList<String>()))
        assertEquals(listOf("z","b"), repo.liked(uid).content().map { it.id })
        actor = "other"
        assertTrue(repo.getLikedWishes(uid).isFailure)
    }

    @Test fun signedAmountsRealReasonAndMonthBoundaryDoNotDetermineBalance() = runBlocking {
        val now = Instant.parse("2026-11-02T00:00:00Z")
        fun entry(id: String, amount: Long, time: String) = decodePointHistory(id, mapOf(
            "amount" to amount, "createdAt" to Instant.parse(time).toEpochMilli(), "reason" to "Other server reason"))
        val old = entry("old", 100, "2026-10-31T12:00:00Z")
        val debit = entry("debit", -30, "2026-11-01T12:00:00Z")
        val credit = entry("credit", 20, "2026-11-01T13:00:00Z")
        history.value = ReadSnapshot(listOf(old, debit, credit), false)
        val actual = repo.points(uid).content()
        assertEquals(listOf("credit","debit","old"), actual.entries.map { it.historyId })
        val ui = actual.toUi(now, ZoneOffset.UTC)
        assertEquals("130 P", ui.balance)
        assertEquals("+20P", ui.earnedThisMonth)
        assertEquals("-30P", ui.spentThisMonth)
        assertEquals(listOf("+20P","-30P","+100P"), ui.history.map { it.amount })
        assertEquals("Other server reason", ui.history.first().event)
        assertTrue(ui.history.first().date.isNotBlank())
    }

    @Test fun historyRejectsSyntheticTimestampOrConflictingIdentity() {
        val fields = mapOf("amount" to 10L, "historyId" to "row")
        assertThrows(IllegalArgumentException::class.java) { decodePointHistory("mismatch", fields) }
        assertThrows(IllegalStateException::class.java) { decodePointHistory("row", fields) }
        assertThrows(IllegalArgumentException::class.java) {
            decodePointHistory("row", fields + ("amount" to Long.MAX_VALUE))
        }
    }

    @Test fun realtimeHistoryTransitionsAndListenerRelease() = runBlocking {
        history.value = ReadSnapshot(emptyList(), true)
        val events = Channel<PersonalDataState<PointLedger>>(Channel.UNLIMITED)
        val job = launch { repo.points(uid).collect { events.send(it) } }
        try {
            withTimeout(3000) {
                assertEquals(PersonalDataState.Loading, events.receive())
                assertEquals(PersonalDataState.Loading, events.receive())
                history.value = ReadSnapshot(emptyList(), false)
                assertTrue((events.receive() as PersonalDataState.Content).value.entries.isEmpty())
                history.value = ReadSnapshot(listOf(PointHistoryDto("one", 10, "Voted", 1)), false, true)
                assertEquals(PersonalDataState.Loading, events.receive())
                history.value = history.value.copy(hasPendingWrites = false)
                assertEquals(10, (events.receive() as PersonalDataState.Content).value.entries.single().amount)
                user.value = ReadSnapshot(profile.copy(uid = "next"), false)
                assertEquals(PersonalDataState.Error, events.receive())
            }
        } finally { job.cancelAndJoin() }
        assertEquals(0, history.subscriptionCount.value)
        assertEquals(0, user.subscriptionCount.value)
    }

    @Test fun commentsWithdrawPrivateRowsBeforeRenderingOnUnfollowAndHiddenChange() = runBlocking {
        wish("A","ALL")
        wish("F","친구")
        owned = listOf(comment("A", 1), comment("F", 2), comment("deleted", 3))
        user.value = ReadSnapshot(profile.copy(followingIds = listOf("owner")), true)
        val events = Channel<PersonalDataState<PersonalComments>>(Channel.UNLIMITED)
        val job = launch { repo.comments(uid, null).collect { events.send(it) } }
        try {
            withTimeout(3000) {
                assertEquals(PersonalDataState.Loading, events.receive())
                assertEquals(PersonalDataState.Loading, events.receive())
                user.value = user.value.copy(fromCache = false)
                val both = (events.receive() as PersonalDataState.Content).value.rows
                assertEquals(listOf("F","A"), both.map { it.wish.id })
                assertTrue(both.all { it.item.comment.id == "same-id" && it.item.authorUserId == uid })
                user.value = ReadSnapshot(profile, false, true)
                assertEquals(PersonalDataState.Loading, events.receive())
                user.value = ReadSnapshot(profile, false)
                val public = (events.receive() as PersonalDataState.Content).value
                assertEquals(setOf("A"), public.accessibleParents)
                assertEquals(listOf("F","A"), public.rows.map { it.item.comment.wishId })
                assertFalse(public.rows.first().wish.isAccessible)
                records = listOf(HiddenRecord("A", 1))
                assertEquals(listOf("A"), repo.comments(uid, null).content().rows.filter { it.wish.isAccessible }.map { it.wish.id })
            }
        } finally { job.cancelAndJoin() }
    }

    @Test fun requeryReflectsEditDeleteAndOriginalRestoredIdentity() = runBlocking {
        wish("A","ALL")
        val item = comment("A", 123, "updated")
        owned = listOf(item)
        assertEquals("updated", repo.comments(uid,null).content().rows.single().item.comment.content)
        owned = emptyList()
        assertEquals(setOf("A"), repo.comments(uid,"A").content().accessibleParents)
        assertTrue(repo.comments(uid,"A").content().rows.isEmpty())
        owned = listOf(item)
        assertEquals(item, repo.comments(uid,"A").content().rows.single().item)
        documents.clear()
        assertTrue(repo.comments(uid,"A").content().accessibleParents.isEmpty())
    }

    @Test fun hiddenReferencesRemainManageableWithoutRestrictedOrMissingContent() = runBlocking {
        wish("A","ALL")
        wish("F","FRIEND")
        records = listOf(HiddenRecord("deleted", 10), HiddenRecord("A", 20), HiddenRecord("F", 30))
        val rows = repo.hidden(uid).content()
        assertEquals(listOf("F","A","deleted"), rows.map { it.record.wishId })
        assertEquals(listOf(null,"A",null), rows.map { it.visibleWish?.id })
        user.value = ReadSnapshot(profile.copy(followingIds = listOf("owner")), false)
        assertEquals("F",repo.hidden(uid).content().first().visibleWish?.id)
        user.value = ReadSnapshot(profile,false)
        records = emptyList()
        owned = listOf(comment("F",1))
        assertTrue(repo.hidden(uid).content().isEmpty())
        val retained = repo.comments(uid,null).content()
        assertEquals("F", retained.rows.single().wish.id)
        assertFalse(retained.rows.single().wish.isAccessible)
        assertTrue(retained.writableParents.isEmpty())
    }

    @Test fun failedGroupReadWrongAuthorAndMissingProfileAreNotEmpty() = runBlocking {
        deny = true
        assertEquals(PersonalDataState.Error, repo.comments(uid,null).settled())
        assertEquals(PersonalDataState.Error, repo.hidden(uid).settled())
        deny = false
        owned = listOf(comment("A",1).copy(authorUserId = "other"))
        assertEquals(PersonalDataState.Error, repo.comments(uid,null).settled())
        user.value = ReadSnapshot(null,false)
        assertEquals(PersonalDataState.Error, repo.points(uid).settled())
        actor = null
        assertEquals(PersonalDataState.Error, repo.hidden(uid).settled())
    }

    @Test fun hiddenManagerWithdrawsDetailsWhenRelationshipProofChanges() = runBlocking {
        wish("F","FRIENDS")
        records = listOf(HiddenRecord("F",1))
        user.value = ReadSnapshot(profile.copy(followingIds = listOf("owner")),false)
        val events = Channel<PersonalDataState<List<HiddenEntry>>>(Channel.UNLIMITED)
        val job = launch { repo.hidden(uid).collect { events.send(it) } }
        try {
            withTimeout(3000) {
                assertEquals(PersonalDataState.Loading, events.receive())
                assertEquals("F",(events.receive() as PersonalDataState.Content).value.single().visibleWish?.id)
                user.value = user.value.copy(hasPendingWrites = true)
                assertEquals(PersonalDataState.Loading, events.receive())
                user.value = ReadSnapshot(profile,false)
                val protected = (events.receive() as PersonalDataState.Content).value.single()
                assertEquals("F",protected.record.wishId)
                assertNull(protected.visibleWish)
                user.value = ReadSnapshot(profile.copy(uid = "other"),false)
                assertEquals(PersonalDataState.Error, events.receive())
            }
        } finally { job.cancelAndJoin() }
    }
}
