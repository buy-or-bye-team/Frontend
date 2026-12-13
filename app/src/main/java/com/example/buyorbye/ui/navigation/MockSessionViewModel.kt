package com.example.buyorbye.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.home.HomeFeedViewModel
import com.example.buyorbye.ui.home.WishInteractionState

/** One in-memory login session. The Activity ViewModelStore, not a Composition, owns it. */
class MockSessionState {
    val home = HomeFeedViewModel(MockFeedRepository(), MockCommentRepository())
    val follow = FollowState(FriendsMockData.initialFollowingIds)
    val interactions = WishInteractionState()

    internal fun close() {
        home.endSession()
        interactions.clear()
    }
}

class MockSessionViewModel : ViewModel() {
    var session by mutableStateOf(MockSessionState())
        private set

    fun logout() {
        session.close()
        session = MockSessionState()
    }

    override fun onCleared() { session.close() }
}
