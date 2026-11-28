package com.example.buyorbye.ui.friends

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.buyorbye.data.social.follow.FriendsReadState
import com.example.buyorbye.ui.follow.FirebaseFollowViewModel

@Composable
fun FirebaseFriendsRoute(
    userId: String,
    viewModel: FirebaseFriendsViewModel,
    followViewModel: FirebaseFollowViewModel,
    isSessionActive: (String) -> Boolean,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    backLabel: String = "Back to feed",
    requestedTab: FriendsTab? = null,
    onTabHandled: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val observed by viewModel.state.collectAsStateWithLifecycle()
    val followState by followViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.bind(userId) }
    val read = if (observed.userId == userId) observed.read else FriendsReadState.Loading
    LaunchedEffect(userId, read, followState.targets) {
        if (read is FriendsReadState.Content)
            followViewModel.acknowledgeRead(userId, read.followingIds)
    }
    val content = read as? FriendsReadState.Content
    val users = content?.profiles?.map { profile ->
        FriendUser(profile.uid, profile.nickname,
            followsMe = profile.uid in content.followerIds,
            initiallyFollowing = profile.uid in content.followingIds,
            wishesCount = null)
    }.orEmpty()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Button(onClick = onBack) { Text(backLabel) }
            Button(onClick = onLogout) { Text("Log out") }
        }
        FriendsScreen(
            users = users,
            modifier = Modifier.weight(1f),
            showBottomNavigation = false,
            requestedTab = requestedTab,
            onRequestedTabHandled = onTabHandled,
            serverFollowingIds = content?.followingIds ?: emptySet(),
            serverFollowerCount = content?.followerIds?.size ?: 0,
            onServerFollowClick = { targetId ->
                if (content != null && isSessionActive(userId))
                    followViewModel.toggle(userId, targetId, targetId in content.followingIds)
            },
            followEnabledByUserId = users.associate { user -> user.id to
                (content != null && isSessionActive(userId) &&
                    followViewModel.canToggle(userId, user.id, user.id in content.followingIds)) },
            followMessagesByUserId = if (followState.userId == userId)
                followState.targets.mapValues { it.value.message } else emptyMap(),
            statusMessage = when (read) {
                FriendsReadState.Loading -> "Checking relationships on the server..."
                FriendsReadState.Error -> "Could not load people. Check your connection and try again."
                is FriendsReadState.Content -> if (read.unresolvedIds.isNotEmpty())
                    "Some related users could not be displayed." else null
            },
            onRetry = if (read == FriendsReadState.Error) viewModel::retry else null,
            allowUserClick = false, // Firebase profile data is outside this scoped screen.
            applySafeDrawing = false,
        )
    }
}
