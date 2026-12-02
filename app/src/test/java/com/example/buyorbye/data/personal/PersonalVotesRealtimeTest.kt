package com.example.buyorbye.data.personal

import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.home.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class PersonalVotesRealtimeTest {
    private class Gateway : PersonalWishGateway {
        override fun observeReportedUserIds(userId: String) = kotlinx.coroutines.flow.flowOf(com.example.buyorbye.data.feed.read.ReadSnapshot(emptySet<String>(), false))
        override var authenticatedUserId: String? = "viewer"
        val mirrors = MutableStateFlow(ReadSnapshot(emptyList<VoteReadDocument>(), false))
        val parents = MutableStateFlow(ReadSnapshot(emptyList<WishReadDocument>(), false))
        var active = 0
        val requested = mutableListOf<List<String>>()
        override suspend fun liked(uid: String): List<WishReadDocument> = error("Unused")
        override suspend fun owned(uid: String) = emptyList<WishReadDocument>()
        override suspend fun votes(uid: String): List<VoteReadDocument> = error("Realtime mirror required")
        override suspend fun byIds(uid: String, ids: List<String>): List<WishReadDocument> = error("Realtime parents required")
        override fun observeVotes(uid: String) = mirrors
        override fun observeParents(uid: String, ids: List<String>): Flow<ReadSnapshot<List<WishReadDocument>>> = flow {
            requested += ids; active++
            try { emitAll(parents.map { it.copy(value = it.value.filter { row -> row.documentId in ids }) }) }
            finally { active-- }
        }
    }
    private fun wish(id: String, visibility: String = "ALL", author: String = "owner", buy: Long = 2, bye: Long = 3) =
        WishReadDocument(id, mapOf("title" to id, "authorId" to author, "visibility" to visibility,
            "price" to 100L, "createdAt" to 1L, "buyCount" to buy, "byeCount" to bye))
    private fun vote(id: String, choice: String, updated: Long = 1) = VoteReadDocument(id,
        mapOf("choice" to choice, "userId" to "viewer", "updatedAt" to updated))
    private suspend fun until(check: () -> Boolean) = withTimeout(2000) { while (!check()) delay(5) }

    @Test fun firstVoteSwitchAndSwitchBackUpdateOneRowAndConfirmedParentTotals() = runBlocking {
        val g = Gateway(); val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Me", points = 210), false))
        val state = MutableStateFlow<PersonalReadState>(PersonalReadState.Loading)
        val job = launch { PersonalWishReadRepository(g, { profile }).observe("viewer").collect { state.value = it } }
        fun current() = (state.value as? PersonalReadState.Content)?.voted?.singleOrNull()
        try {
            until { state.value is PersonalReadState.Content }
            g.parents.value = ReadSnapshot(listOf(wish("w", buy = 3, bye = 3)), false)
            g.mirrors.value = ReadSnapshot(listOf(vote("w", "BUY")), false)
            until { current()?.wish?.localVote == VoteChoice.Buy }
            assertEquals(6L, current()!!.wish.totalVotes)
            g.parents.value = ReadSnapshot(listOf(wish("w", buy = 2, bye = 4)), false)
            g.mirrors.value = ReadSnapshot(listOf(vote("w", "BYE", 2)), false)
            until { current()?.wish?.localVote == VoteChoice.Bye }
            assertEquals(2, current()!!.wish.buyVotes); assertEquals(4, current()!!.wish.byeVotes)
            assertEquals(6L, current()!!.wish.totalVotes)
            g.mirrors.value = ReadSnapshot(listOf(vote("w", "BUY", 3), vote("w", "BUY", 2)), false)
            g.parents.value = ReadSnapshot(listOf(wish("w", buy = 3, bye = 3)), false)
            until { current()?.wish?.localVote == VoteChoice.Buy && current()?.wish?.buyVotes == 3 }
            assertEquals(1, (state.value as PersonalReadState.Content).voted.size)
            assertEquals(210, (state.value as PersonalReadState.Content).profile.points)
        } finally { job.cancelAndJoin() }
        assertEquals(0, g.active); assertEquals(0, g.mirrors.subscriptionCount.value)
    }
    @Test fun externalUnfollowLocksHistoryRefollowUnlocksAndDeletedParentDisappears() = runBlocking {
        val g = Gateway(); g.parents.value = ReadSnapshot(listOf(wish("w", "FOLLOWERS", "friend")), false)
        g.mirrors.value = ReadSnapshot(listOf(vote("w", "BUY")), false)
        val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Me", followingIds = listOf("friend")), false))
        val state = MutableStateFlow<PersonalReadState>(PersonalReadState.Loading)
        val job = launch { PersonalWishReadRepository(g, { profile }).observe("viewer").collect { state.value = it } }
        fun current() = (state.value as? PersonalReadState.Content)?.voted?.singleOrNull()
        try {
            until { current()?.wish?.isAccessible == true }
            profile.value = ReadSnapshot(profile.value.value!!.copy(followingIds = emptyList()), false)
            until { current()?.wish?.isAccessible == false }
            assertEquals(VoteChoice.Buy, current()!!.wish.localVote)
            profile.value = ReadSnapshot(profile.value.value!!.copy(followingIds = listOf("friend")), false)
            until { current()?.wish?.isAccessible == true }
            g.parents.value = ReadSnapshot(emptyList(), false)
            until { (state.value as? PersonalReadState.Content)?.voted?.isEmpty() == true }
        } finally { job.cancelAndJoin() }
    }
    @Test fun pendingMirrorsWithdrawOldRowsAndChangingIdsReleasesOldParentListener() = runBlocking {
        val g = Gateway(); g.parents.value = ReadSnapshot(listOf(wish("a"), wish("b")), false)
        g.mirrors.value = ReadSnapshot(listOf(vote("a", "BUY")), false)
        val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Me"), false))
        val state = MutableStateFlow<PersonalReadState>(PersonalReadState.Loading)
        val job = launch { PersonalWishReadRepository(g, { profile }).observe("viewer").collect { state.value = it } }
        try {
            until { (state.value as? PersonalReadState.Content)?.voted?.singleOrNull()?.wish?.id == "a" }
            g.mirrors.value = ReadSnapshot(listOf(vote("b", "BYE")), false, true)
            until { state.value == PersonalReadState.Loading }
            until { g.active == 0 }
            g.mirrors.value = ReadSnapshot(listOf(vote("b", "BYE")), false)
            until { (state.value as? PersonalReadState.Content)?.voted?.singleOrNull()?.wish?.id == "b" }
            assertEquals(1, g.active); assertEquals(listOf("a"), g.requested.first()); assertEquals(listOf("b"), g.requested.last())
        } finally { job.cancelAndJoin() }
    }
    @Test fun authChangeCannotDisplayOldMirrorOrProfileContent() = runBlocking {
        val g = Gateway(); val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Me"), false))
        val state = MutableStateFlow<PersonalReadState>(PersonalReadState.Loading)
        val job = launch { PersonalWishReadRepository(g, { profile }).observe("viewer").collect { state.value = it } }
        try {
            until { state.value is PersonalReadState.Content }
            g.authenticatedUserId = "next"
            profile.value = ReadSnapshot(UserDto(uid = "next", nickname = "Next"), false)
            until { state.value == PersonalReadState.Error }
        } finally { job.cancelAndJoin() }
        assertEquals(0, profile.subscriptionCount.value)
    }
    @Test fun invalidMirrorNeverCreatesHistoryAndParentPendingIsLoading() = runBlocking {
        val g = Gateway(); g.mirrors.value = ReadSnapshot(listOf(vote("invalid", "WRONG")), false)
        val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Me"), false))
        assertTrue((withTimeout(2000) { PersonalWishReadRepository(g, { profile }).observe("viewer").first { it is PersonalReadState.Content } }
            as PersonalReadState.Content).voted.isEmpty())
        assertEquals(emptyList<String>(), g.requested.last())
    }
    @Test fun firebaseOwnWishRemainsInAllAndExcludedFromFollowingWithoutFilterRewrite() {
        val own = WishReadMapper.map(wish("own", author = "viewer"), "viewer", null)!!
        val other = WishReadMapper.map(wish("other", author = "friend"), "viewer", null)!!
        val feed = WishFeedReadState.Content(listOf(own, other), 0, followingIds = setOf("viewer", "friend"))
        val state = FirebaseHomeUiState(uid = "viewer", feed = feed)
        assertEquals(setOf("own", "other"), state.visibleItems.map { it.wish.id }.toSet())
        assertEquals(listOf("other"), state.copy(selectedTab = HomeTab.Following).visibleItems.map { it.wish.id })
    }
    @Test fun cachedOrPendingParentWithdrawsRowsUntilServerConfirmationReturns() = runBlocking {
        val g = Gateway(); val rows = listOf(wish("w"))
        g.parents.value = ReadSnapshot(rows, false); g.mirrors.value = ReadSnapshot(listOf(vote("w", "BUY")), false)
        val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Me"), false))
        val state = MutableStateFlow<PersonalReadState>(PersonalReadState.Loading)
        val job = launch { PersonalWishReadRepository(g, { profile }).observe("viewer").collect { state.value = it } }
        try {
            until { state.value is PersonalReadState.Content }
            g.parents.value = ReadSnapshot(rows, true)
            until { state.value == PersonalReadState.Loading }
            g.parents.value = ReadSnapshot(rows.map { it.copy(hasPendingWrites = true) }, false)
            delay(20); assertEquals(PersonalReadState.Loading, state.value)
            g.parents.value = ReadSnapshot(rows, false)
            until { state.value is PersonalReadState.Content }
            assertEquals(VoteChoice.Buy, (state.value as PersonalReadState.Content).voted.single().wish.localVote)
        } finally { job.cancelAndJoin() }
    }
}
