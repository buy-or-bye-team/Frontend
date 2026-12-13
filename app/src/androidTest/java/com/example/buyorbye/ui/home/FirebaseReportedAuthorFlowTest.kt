package com.example.buyorbye.ui.home

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import kotlinx.coroutines.flow.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Real read repository and Home renderer, entirely Fake gateway; never constructs Firebase SDK objects. */
class FirebaseReportedAuthorFlowTest {
    @get:Rule val rule = createComposeRule()

    @Test fun unknownAndFailedReportedReadsDoNotExposeAuthorRowsAsAnEmptyReportSet() {
        val reports = MutableStateFlow(ReadSnapshot(emptySet<String>(), true))
        var fail = false
        var active = 0
        fun doc(id: String, author: String) = WishReadDocument(id, mapOf("title" to id, "authorId" to author,
            "visibility" to "ALL", "price" to 100L, "createdAt" to 1L, "status" to "VOTING"))
        val gateway = object : WishReadGateway {
            override val authenticatedUserId = "viewer"
            override fun observeWishes() = flowOf(ReadSnapshot(listOf(doc("a1", "author"), doc("a2", "author"), doc("b", "other")), false))
            override fun observeUserVotes(userId: String) = flowOf(ReadSnapshot(emptyList<VoteReadDocument>(), false))
            override fun observeFollowingIds(userId: String) = flowOf(ReadSnapshot(setOf("author"), false))
            override fun observeHiddenWishIds(userId: String) = flowOf(ReadSnapshot(emptySet<String>(), false))
            override fun observeWishById(wishId: String) = error("No Detail SDK path expected")
            override fun observeReportedUserIds(userId: String): Flow<ReadSnapshot<Set<String>>> = flow {
                active++
                try { reports.collect { check(!fail); emit(it) } } finally { active-- }
            }
        }
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            val repository = remember { FirebaseWishReadRepository(gateway) }
            val flow = remember { repository.observeFeed("viewer") }
            val read by flow.collectAsState(WishFeedReadState.Loading)
            val state = FirebaseHomeUiState(uid = "viewer", feed = read)
            HomeFeedScreen(state.homeFeed(), null, null, {}, {}, {}, null, readOnly = true,
                readDisplay = state.display, serverUserId = "viewer")
        } }
        rule.onNodeWithText("Checking feed on the server...").assertIsDisplayed()
        rule.onNodeWithTag("wish_card_a1").assertDoesNotExist()
        rule.runOnIdle { reports.value = ReadSnapshot(emptySet(), false) }
        rule.waitUntil(5000) { rule.onAllNodesWithTag("wish_card_a1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("wish_feed").performScrollToKey("a2")
        rule.onNodeWithTag("wish_card_a2").assertIsDisplayed()
        rule.runOnIdle { reports.value = ReadSnapshot(setOf("author"), false) }
        rule.waitUntil(5000) { rule.onAllNodesWithTag("wish_card_a2").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("wish_card_a1").assertDoesNotExist()
        rule.onNodeWithTag("wish_feed").performScrollToKey("b")
        rule.onNodeWithTag("wish_card_b").assertIsDisplayed()
        rule.runOnIdle { fail = true; reports.value = ReadSnapshot(setOf("author"), false, true) }
        rule.waitUntil(5000) { rule.onAllNodesWithText("Could not load the feed. Check your connection and try again.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("wish_card_a1").assertDoesNotExist()
        rule.onNodeWithTag("home_empty_text").assertDoesNotExist()
        rule.runOnIdle { assertEquals(0, active) }
        com.example.buyorbye.ui.c3Screenshot(rule, "pr5-reported-read-error-not-empty")
    }
}
