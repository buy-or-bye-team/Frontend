package com.example.buyorbye.ui.friends

import com.example.buyorbye.data.social.follow.FriendProfile
import com.example.buyorbye.data.social.follow.FriendsReadRepository
import com.example.buyorbye.data.social.follow.FriendsReadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseFriendsStateHolderTest {
    @Test fun updatesRelationshipListAndClearsOnAccountChange() = runBlocking {
        val repo = FakeRepository()
        val holder = FirebaseFriendsStateHolder(repo,
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        holder.bind("viewer")
        repo.flow.value = FriendsReadState.Content(setOf("alice"), emptySet(),
            listOf(FriendProfile("alice", "Alice")))
        assertEquals(setOf("alice"),
            (holder.state.value.read as FriendsReadState.Content).followingIds)
        repo.flow.value = FriendsReadState.Content(emptySet(), setOf("alice"),
            listOf(FriendProfile("alice", "Alice")))
        assertEquals(emptySet<String>(),
            (holder.state.value.read as FriendsReadState.Content).followingIds)
        repo.flow.value = FriendsReadState.Loading
        holder.bind("other")
        assertEquals("other", holder.state.value.userId)
        assertEquals(FriendsReadState.Loading, holder.state.value.read)
        holder.clear()
        assertEquals(null, holder.state.value.userId)
    }

    @Test fun stalledReadTimesOutAndRetryResubscribes() = runBlocking {
        val repo = FakeRepository()
        val holder = FirebaseFriendsStateHolder(repo,
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), serverWaitMillis = 25)
        holder.bind("viewer")
        delay(50)
        assertEquals(FriendsReadState.Error, holder.state.value.read)
        holder.retry()
        assertTrue(repo.starts >= 2)
        repo.flow.value = FriendsReadState.Content(emptySet(), emptySet(), emptyList())
        assertTrue(holder.state.value.read is FriendsReadState.Content)
        holder.clear()
    }

    private class FakeRepository : FriendsReadRepository {
        val flow = MutableStateFlow<FriendsReadState>(FriendsReadState.Loading)
        var starts = 0
        override fun observe(userId: String): Flow<FriendsReadState> {
            starts++
            return flow
        }
    }
}
