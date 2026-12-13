package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.WishCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishReadMapperTest {
    private val base = mapOf<String, Any?>(
        "authorId" to "author", "title" to "Camera", "visibility" to "ALL",
        "price" to 1299.6, "createdAt" to 1234L,
    )

    private fun map(vararg fields: Pair<String, Any?>) =
        WishReadMapper.map(WishReadDocument("wish-1", base + fields), "viewer", VoteChoice.Buy)

    @Test fun mapsMinorUnitsAndMetadataWithoutAssumingMissingLikeData() {
        val item = map("currencyCode" to "KRW", "category" to "전자", "isUrgent" to true,
            "deadlineMillis" to 3456L, "status" to "BOUGHT", "likedUserIds" to listOf("viewer", "other"),
            "authorProfileUrl" to "https://example.test/avatar", "aiSummaryUpdatedAt" to 9876L)!!
        assertEquals("wish-1", item.wish.id)
        assertEquals(1300L, item.wish.priceMinorUnits)
        assertEquals("KRW", item.wish.currencyCode)
        assertEquals(WishCategory.Electronics, item.wish.category)
        assertEquals(WishCardVariant.AccentContrast, item.wish.cardVariant)
        assertEquals(3456L, item.wish.endsAt!!.toEpochMilli())
        assertEquals(VoteChoice.Buy, item.wish.localVote)
        assertEquals(WishReadStatus.Bought, item.metadata.status)
        assertEquals(2, item.metadata.likeCount)
        assertEquals(true, item.metadata.isLiked)
        assertEquals(9876L, item.metadata.aiSummaryUpdatedAtMillis)
        val legacy = map()!!
        assertNull(legacy.metadata.likeCount)
        assertNull(legacy.metadata.isLiked)
        assertEquals(WishReadStatus.Voting, legacy.metadata.status)
        assertEquals("USD", legacy.wish.currencyCode)
        assertNull(legacy.wish.endsAt)
    }

    @Test fun usesLegacyImageWhenArrayOnlyHasBlanksAndCapsValidArrayAtFive() {
        assertEquals(listOf("legacy"), map("imageUrls" to listOf("", " "), "imageUrl" to "legacy")!!.wish.photoUriStrings)
        assertEquals(listOf("1", "2", "3", "4", "5"),
            map("imageUrls" to listOf("1", "", "2", "3", "4", "5", "6"), "imageUrl" to "legacy")!!.wish.photoUriStrings)
        assertTrue(map("imageUrls" to emptyList<String>())!!.wish.photoUriStrings.isEmpty())
        assertNull(map("imageUrls" to listOf(1)))
    }

    @Test fun rejectsUnsafeIdentityVisibilityPriceCountsAndTime() {
        assertNull(map("wishId" to "other"))
        assertNull(map("wishId" to 7))
        assertNull(map("authorId" to ""))
        assertNull(map("title" to ""))
        assertNull(map("visibility" to "PRIVATE"))
        assertNull(map("visibility" to null))
        assertNull(map("price" to -1.0))
        assertNull(map("price" to Double.NaN))
        assertNull(map("price" to Double.POSITIVE_INFINITY))
        assertNull(map("price" to 1e30))
        assertNull(map("buyCount" to -1))
        assertNull(map("createdAt" to -1L))
        assertNull(map("createdAt" to 1.5))
        assertNull(WishReadMapper.map(WishReadDocument("wish-1", base - "createdAt"), "viewer", null))
    }

    @Test fun categoryFallbackAndLegacyVisibilityAreExplicit() {
        assertEquals(WishCategory.Other, map("category" to "unknown")!!.wish.category)
        assertEquals(FeedScope.Friends, map("visibility" to "FRIEND")!!.wish.scope)
        assertEquals(FeedScope.Friends, map("visibility" to "친구")!!.wish.scope)
        assertNull(map("status" to "UNKNOWN"))
        assertNull(map("likedUserIds" to listOf(7)))
    }

    @Test fun votesRejectInvalidChoiceOrOtherUser() {
        assertEquals(VoteChoice.Bye, WishReadMapper.vote(VoteReadDocument("wish-1", mapOf("choice" to " bye ", "userId" to "viewer")), "viewer"))
        assertNull(WishReadMapper.vote(VoteReadDocument("wish-1", mapOf("choice" to "MAYBE")), "viewer"))
        assertNull(WishReadMapper.vote(VoteReadDocument("wish-1", mapOf("choice" to "BUY", "userId" to "other")), "viewer"))
    }
}
