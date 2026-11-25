package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.FeedScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WishReadPolicyTest {
    @Test fun normalizesConfirmedValuesAndFailsClosedOnUnknownOrMissing() {
        assertEquals(FeedScope.Public, WishVisibilityNormalizer.normalize(" all "))
        for (raw in listOf("FRIENDS", "friend", "친구"))
            assertEquals(FeedScope.Friends, WishVisibilityNormalizer.normalize(raw))
        assertEquals(null, WishVisibilityNormalizer.normalize("PUBLIC"))
        assertEquals(null, WishVisibilityNormalizer.normalize(null))
    }

    @Test fun samePolicySupportsFeedAndFutureDetailWithoutCategoryOrSort() {
        fun allowed(scope: FeedScope?, author: String?, following: Set<String> = emptySet(), hidden: Set<String> = emptySet()) =
            WishReadAccessPolicy.canRead(scope, author, "viewer", following, hidden, "wish-1")
        assertTrue(allowed(FeedScope.Public, "other"))
        assertTrue(allowed(FeedScope.Friends, "viewer"))
        assertTrue(allowed(FeedScope.Friends, "other", setOf("other")))
        assertFalse(allowed(FeedScope.Friends, "other"))
        assertFalse(allowed(FeedScope.Public, "other", hidden = setOf("wish-1")))
        assertFalse(allowed(FeedScope.Friends, "viewer", hidden = setOf("wish-1")))
        assertFalse(allowed(null, "other"))
        assertFalse(allowed(FeedScope.Public, ""))
        assertFalse(WishReadAccessPolicy.canRead(FeedScope.Public, "other", null, emptySet(), emptySet(), "wish-1"))
    }
}
