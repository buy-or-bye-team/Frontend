package com.example.buyorbye.ui.navigation

import org.junit.Assert.*
import org.junit.Test

class FirebaseRootNavigationTest {
    @Test fun regularTabsReturnHomeAndPauseOnlyTheFeed() {
        val home = FirebaseRootNavigation()
        assertFalse(home.pauseHome)
        for (tab in listOf(MainTab.Friends, MainTab.Alerts, MainTab.My)) {
            val root = home.select(tab)
            assertEquals(tab, root.selectedTab)
            assertTrue(root.pauseHome)
            assertEquals(home, root.back())
        }
    }

    @Test fun myRelationshipShortcutReturnsToMyBeforeHome() {
        val people = FirebaseRootNavigation().select(MainTab.My).peopleFromMy()
        assertEquals(MainTab.Friends, people.selectedTab)
        assertEquals(MainTab.My, people.peopleReturnTab)
        assertEquals(MainTab.My, people.back().selectedTab)
        assertEquals(MainTab.Home, people.back().back().selectedTab)
    }

    @Test fun explicitTabSelectionDoesNotKeepAnOldShortcutOrigin() {
        val people = FirebaseRootNavigation().peopleFromMy()
        val alerts = people.select(MainTab.Alerts)
        val explicitPeople = alerts.select(MainTab.Friends)
        assertEquals(MainTab.Home, explicitPeople.peopleReturnTab)
        assertEquals(MainTab.Home, explicitPeople.back().selectedTab)
    }

    @Test fun independentRootStatesDoNotShareSelections() {
        val priorSession = FirebaseRootNavigation().select(MainTab.My)
        val newSession = FirebaseRootNavigation()
        assertEquals(MainTab.My, priorSession.selectedTab)
        assertEquals(MainTab.Home, newSession.selectedTab)
        assertEquals(MainTab.Home, newSession.peopleReturnTab)
    }
}
