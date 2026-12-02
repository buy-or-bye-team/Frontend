package com.example.buyorbye.ui.profile

import com.example.buyorbye.ui.components.ReadStateFrame

import com.example.buyorbye.data.feed.votePercentages

import com.example.buyorbye.ui.components.visibleFeedback

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.buyorbye.data.profile.UserProfileReadState
import com.example.buyorbye.ui.follow.FirebaseFollowViewModel
import kotlinx.coroutines.awaitCancellation

@Composable
internal fun FirebaseUserProfileRoute(viewer: String, target: String, model: FirebaseUserProfileViewModel,
    follow: FirebaseFollowViewModel, savedScreen: SaveableStateHolder,
    isSessionActive: (String) -> Boolean, onWish: (String) -> Unit, onBack: () -> Unit,
    savedScreenKey: String = target) {
    val owner = LocalLifecycleOwner.current
    val observed by model.state.collectAsStateWithLifecycle()
    val followState by follow.state.collectAsStateWithLifecycle()
    val read = if (observed.viewer == viewer && observed.target == target && isSessionActive(viewer))
        observed.read else UserProfileReadState.Loading
    LaunchedEffect(viewer, target, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.bind(viewer, target)
            try { awaitCancellation() } finally { model.clearIfBoundTo(viewer, target) }
        }
    }
    BackHandler(onBack = onBack)
    LaunchedEffect(viewer, read) {
        if (read is UserProfileReadState.Content) follow.acknowledgeRead(viewer, read.viewerFollowingIds)
    }
    if (read is UserProfileReadState.Content) {
        savedScreen.SaveableStateProvider(savedScreenKey) {
            UserProfileScreen(read.toUi(), target in read.viewerFollowingIds,
                onFollowToggle = {
                    if (isSessionActive(viewer)) follow.toggle(viewer, target, target in read.viewerFollowingIds)
                }, onBack = onBack,
                showFollow = viewer != target,
                followEnabled = isSessionActive(viewer) && follow.canToggle(viewer, target, target in read.viewerFollowingIds),
                followMessage = followState.takeIf { it.userId == viewer }?.forTarget(target)?.visibleFeedback(),
                onWishClick = { id ->
                    val latest = model.state.value
                    val content = latest.read as? UserProfileReadState.Content
                    if (isSessionActive(viewer) && latest.viewer == viewer && latest.target == target &&
                        content?.wishes?.any { it.wish.id == id && it.wish.isAccessible } == true) onWish(id)
                })
        }
    } else {
        ReadStateFrame("Profile", when (read) {
            UserProfileReadState.Loading -> "Loading profile…"
            UserProfileReadState.Unavailable -> "This user is no longer available."
            else -> "Could not load this profile. Please try again."
        }, loading = read == UserProfileReadState.Loading, onBack = onBack,
            onRetry = if (read == UserProfileReadState.Error) model::retry else null)
    }
}

internal fun UserProfileReadState.Content.toUi(): UserProfileUiData {
    val rows = wishes.map { item ->
        UserProfileWishUiData(item.wish.id, item.wish.title, "Buy ${item.wish.votePercentages().buy}% · ${item.wish.commentCount} comments",
            item.wish.localVote != null, item.wish.id)
    }
    val reviews = wishes.mapNotNull { item ->
        val review = item.metadata.purchaseReview ?: return@mapNotNull null
        val result = when (item.metadata.status) {
            com.example.buyorbye.data.feed.PurchaseStatus.Bought -> "Bought"
            com.example.buyorbye.data.feed.PurchaseStatus.NotBought -> "Did not buy"
            else -> return@mapNotNull null
        }
        UserProfileReviewUiData(item.wish.id, item.wish.title, result, review)
    }
    return UserProfileUiData(profile.uid, profile.nickname, "", null, rows.size, profile.followerIds.size,
        profile.followingIds.size, rows, reviews, profile.avatarUrl)
}
