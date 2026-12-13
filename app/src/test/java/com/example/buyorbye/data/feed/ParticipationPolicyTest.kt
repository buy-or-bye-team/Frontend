package com.example.buyorbye.data.feed

import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadMapper
import com.example.buyorbye.data.social.shouldReceiveResultAlert
import com.example.buyorbye.ui.home.HomeFeedUiState
import com.example.buyorbye.ui.home.HomeTab
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class ParticipationPolicyTest {
    private val raw = mapOf("authorId" to "owner", "visibility" to "FRIENDS", "price" to 1L,
        "title" to "Product", "createdAt" to 1L, "deadlineMillis" to 100L)
    private val viewer = mapOf("uid" to "viewer", "followingIds" to listOf("owner"))
    private fun reason(action: Participation, at: Long, fields: Map<String, Any?> = raw,
        profile: Map<String, Any?> = viewer, restored: Boolean = false) =
        participationFailure(action, "w", fields, "viewer", profile, Instant.ofEpochMilli(at), restored)

    @Test fun confirmedLegacyAndExactDeadlineSeparateVoteFromAllFourCommentActions() {
        for (action in Participation.entries) {
            assertNull(reason(action, 99))
            if (action == Participation.Vote) assertEquals("Voting has ended for this wish.", reason(action, 100))
            else assertNull(reason(action, 100))
            for (status in listOf("BOUGHT", "NOT_BOUGHT"))
                assertEquals(action.closedMessage, reason(action, 50, raw + ("status" to status)))
            assertEquals("This wish is only visible to followers.", reason(action, 50, profile = mapOf("uid" to "viewer")))
            for (status in listOf("", "other", "voting", null))
                assertEquals("Wish state could not be verified.", reason(action, 50, raw + ("status" to status)))
        }
        assertNull(reason(Participation.Restore, 101, raw + ("status" to "BOUGHT"), restored = true))
        assertNotNull(reason(Participation.Restore, 101, raw + ("status" to "BOUGHT")))
    }

    @Test fun homeRemovesClosedWishesOnBothTabsButPreservesTheirDomainRecords() {
        val wish = WishReadMapper.map(WishReadDocument("w", raw), "viewer", null)!!.wish
        for (tab in HomeTab.entries) {
            val feed = HomeFeedUiState(selectedTab = tab, viewerId = "viewer", followingIds = setOf("owner"),
                allWishes = listOf(wish), referenceTime = Instant.ofEpochMilli(99))
            assertEquals(listOf(wish), feed.visibleWishes)
            assertTrue(feed.copy(referenceTime = Instant.ofEpochMilli(100)).visibleWishes.isEmpty())
            assertTrue(feed.copy(allWishes = listOf(wish.copy(purchaseStatus = PurchaseStatus.NotBought))).visibleWishes.isEmpty())
            assertTrue(feed.canRead(wish))
        }
    }

    @Test fun resultRecipientsUseCurrentAuthorFollowersAndNeverIncludeTheOwner() {
        val voters = listOf("owner", "follower", "former", "")
        fun recipients(scope: FeedScope) = voters.filter { shouldReceiveResultAlert(scope, "owner", it, setOf("follower")) }
        assertEquals(listOf("follower", "former"), recipients(FeedScope.Public))
        assertEquals(listOf("follower"), recipients(FeedScope.Friends))
        val votes = voters.map { it to "BUY" }
        fun effects(previous: PurchaseStatus) = com.example.buyorbye.data.social.reviewEffects(
            previous, FeedScope.Friends, "owner", setOf("follower"), votes, 15)
        assertEquals(15, effects(PurchaseStatus.Voting).reward)
        assertEquals(listOf("follower" to "BUY"), effects(PurchaseStatus.Voting).recipients)
        for (status in listOf(PurchaseStatus.Bought, PurchaseStatus.NotBought)) {
            assertEquals(0, effects(status).reward)
            assertTrue(effects(status).recipients.isEmpty())
        }
    }
}
