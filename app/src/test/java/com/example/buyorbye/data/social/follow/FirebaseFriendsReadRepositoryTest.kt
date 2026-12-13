package com.example.buyorbye.data.social.follow

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseFriendsReadRepositoryTest {
    @Test fun resolvesOnlyRelationshipIdsAndKeepsOneWayDirection() = runBlocking {
        val gateway = FakeGateway(RelationshipSnapshot(setOf("alice"), setOf("bob")))
        val content = FirebaseFriendsReadRepository(gateway).observe("viewer")
            .first { it is FriendsReadState.Content } as FriendsReadState.Content
        assertEquals(listOf("alice", "bob"), gateway.requested)
        assertEquals(setOf("alice"), content.followingIds)
        assertEquals(setOf("bob"), content.followerIds)
        assertEquals(setOf("alice", "bob"), content.profiles.map { it.uid }.toSet())
    }

    @Test fun cacheAndPendingAreNotConfirmedRelationships() = runBlocking {
        val cache = FakeGateway(RelationshipSnapshot(setOf("alice"), emptySet(), fromCache = true))
        assertEquals(FriendsReadState.Loading,
            FirebaseFriendsReadRepository(cache).observe("viewer").drop(1).first())
        val pending = FakeGateway(RelationshipSnapshot(setOf("alice"), emptySet(), hasPendingWrites = true))
        assertEquals(FriendsReadState.Loading,
            FirebaseFriendsReadRepository(pending).observe("viewer").drop(1).first())
        assertTrue(cache.requested.isEmpty())
        assertTrue(pending.requested.isEmpty())
    }

    @Test fun missingProfileIsReportedWithoutInventingAUser() = runBlocking {
        val gateway = FakeGateway(RelationshipSnapshot(setOf("alice", "missing"), emptySet()))
        gateway.missing = "missing"
        val content = FirebaseFriendsReadRepository(gateway).observe("viewer")
            .first { it is FriendsReadState.Content } as FriendsReadState.Content
        assertEquals(setOf("missing"), content.unresolvedIds)
        assertEquals(listOf("alice"), content.profiles.map { it.uid })
    }

    @Test fun invalidRelationshipIdAndWrongAuthFailClosed() = runBlocking {
        val gateway = FakeGateway(RelationshipSnapshot(setOf("bad/id"), emptySet()))
        assertEquals(FriendsReadState.Error,
            FirebaseFriendsReadRepository(gateway).observe("viewer").first { it != FriendsReadState.Loading })
        assertEquals(FriendsReadState.Error,
            FirebaseFriendsReadRepository(gateway).observe("other").first())
        assertTrue(gateway.requested.isEmpty())
    }

    @Test fun relationshipChangeHidesOldListWhileNewProfilesLoad() = runBlocking {
        val gateway = FakeGateway(RelationshipSnapshot(emptySet(), emptySet()))
        val outputs = Channel<FriendsReadState>(Channel.UNLIMITED)
        val job = launch { FirebaseFriendsReadRepository(gateway).observe("viewer").collect { outputs.send(it) } }
        withTimeout(2000) {
            while (outputs.receive() !is FriendsReadState.Content) Unit
        }
        val pending = CompletableDeferred<Unit>()
        gateway.pending = pending
        gateway.relation.value = RelationshipSnapshot(setOf("alice"), emptySet())
        assertEquals(FriendsReadState.Loading, withTimeout(2000) { outputs.receive() })
        pending.complete(Unit)
        assertEquals(setOf("alice"), (withTimeout(2000) { outputs.receive() }
            as FriendsReadState.Content).followingIds)
        job.cancel()
    }

    private class FakeGateway(initial: RelationshipSnapshot) : FriendsReadGateway {
        override val authenticatedUserId = "viewer"
        val relation = MutableStateFlow(initial)
        val requested = mutableListOf<String>()
        var missing: String? = null
        var pending: CompletableDeferred<Unit>? = null
        override fun observeRelationships(userId: String): Flow<RelationshipSnapshot> = relation
        override suspend fun getUsersByIds(userIds: List<String>): List<FriendProfile> {
            requested += userIds
            pending?.await()
            return userIds.filterNot { it == missing }.map { FriendProfile(it, "@$it") }
        }
    }
}
