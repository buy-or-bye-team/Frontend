package com.example.buyorbye.ui.my

import org.junit.Assert.assertEquals
import org.junit.Test

class MyPageTabRestorationTest {
    @Test fun originalTwoTabsKeepTheirOrderAndLabels() {
        assertEquals(listOf("My wishes", "My votes"), MyPageTab.entries.map { it.label })
    }
    @Test fun staleReviewsSelectionFallsBackToWishes() {
        assertEquals(MyPageTab.Wishes, restoredMyPageTab("Reviews"))
    }
    @Test fun currentVoteSelectionSurvivesRestoration() {
        assertEquals(MyPageTab.Votes, restoredMyPageTab("Votes"))
    }
    @Test fun unknownSelectionFallsBackWithoutAffectingBusinessData() {
        assertEquals(MyPageTab.Wishes, restoredMyPageTab("unknown"))
        assertEquals(MyPageTab.Wishes, restoredMyPageTab(""))
    }
}
