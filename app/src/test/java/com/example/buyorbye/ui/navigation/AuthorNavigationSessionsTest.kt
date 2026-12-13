package com.example.buyorbye.ui.navigation

import org.junit.Assert.*
import org.junit.Test

class AuthorNavigationSessionsTest {
    private class Resource(var cleared: Int = 0)
    @Test fun sameWishAcrossNestedEntriesUsesOneSessionUntilBothArePopped() {
        var created = 0
        val sessions = AuthorNavigationSessions({ created++; Resource() }, { it.cleared++ })
        val original = sessions.retain("uid/wish", "detail-original")
        assertSame(original, sessions.retain("uid/wish", "detail-from-profile"))
        assertEquals(1, created)
        sessions.release("detail-from-profile")
        assertEquals(0, original.cleared)
        assertSame(original, sessions.retain("uid/wish", "detail-original"))
        sessions.release("detail-original")
        assertEquals(1, original.cleared)
    }
    @Test fun scopeClearDisposesAllSessionsAndLateOldEntryReleaseCannotClearNewOne() {
        val sessions = AuthorNavigationSessions(::Resource) { it.cleared++ }
        val old = sessions.retain("old/wish", "old-entry")
        val other = sessions.retain("old/other", "other-entry")
        sessions.clear()
        assertEquals(1, old.cleared); assertEquals(1, other.cleared)
        val next = sessions.retain("new/wish", "new-entry")
        sessions.release("old-entry")
        assertEquals(0, next.cleared)
        sessions.clear(); sessions.clear()
        assertEquals(1, next.cleared)
    }
    @Test fun replacingAnEntryKeyReleasesOnlyItsPreviousResource() {
        val sessions = AuthorNavigationSessions(::Resource) { it.cleared++ }
        val before = sessions.retain("before", "entry")
        val after = sessions.retain("after", "entry")
        assertEquals(1, before.cleared); assertEquals(0, after.cleared)
        sessions.release("entry"); sessions.release("entry")
        assertEquals(1, after.cleared)
    }
}
