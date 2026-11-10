package com.example.buyorbye.ui.follow

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** Create once above Friends and Profile, then pass the same instance to both screens. */
class FollowState(
    initialFollowingIds: Set<String>,
    restoredFollowingIds: Set<String> = initialFollowingIds,
) {
    val initialFollowingIds: Set<String> = initialFollowingIds.toSet()

    var followingIds by mutableStateOf(restoredFollowingIds.toSet())
        private set

    fun isFollowing(userId: String): Boolean = userId in followingIds

    fun toggle(userId: String) {
        followingIds = if (isFollowing(userId)) followingIds - userId else followingIds + userId
    }

    /** Mock followers already includes the initial relationship with this viewer. */
    fun displayFollowers(userId: String, mockFollowers: Int): Int {
        val delta = isFollowing(userId).compareTo(userId in initialFollowingIds)
        return (mockFollowers + delta).coerceAtLeast(0)
    }
}

@Composable
fun rememberFollowState(initialFollowingIds: Set<String>): FollowState {
    val initial = initialFollowingIds.toSet()
    val saver = listSaver<FollowState, String>(
        save = { it.followingIds.toList() },
        restore = { FollowState(initial, it.toSet()) },
    )
    return rememberSaveable(initial, saver = saver) { FollowState(initial) }
}
