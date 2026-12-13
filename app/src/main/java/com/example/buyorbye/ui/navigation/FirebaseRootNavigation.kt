package com.example.buyorbye.ui.navigation

/** Root tab state only. Child screens retain their existing guarded Back handlers. */
internal data class FirebaseRootNavigation(
    val selectedTab: MainTab = MainTab.Home,
    val peopleReturnTab: MainTab = MainTab.Home,
) {
    val pauseHome: Boolean get() = selectedTab != MainTab.Home

    fun select(tab: MainTab) = FirebaseRootNavigation(tab)

    fun peopleFromMy() = FirebaseRootNavigation(MainTab.Friends, MainTab.My)

    fun back() = select(if (selectedTab == MainTab.Friends) peopleReturnTab else MainTab.Home)
}
