package com.example.buyorbye.ui.my

import androidx.compose.runtime.saveable.rememberSaveable
import com.example.buyorbye.data.feed.write.WishDeleteRepository

import com.example.buyorbye.ui.components.ReadStateFrame

import com.example.buyorbye.data.feed.votePercentages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.read.WishReadStatus
import com.example.buyorbye.data.personal.PersonalReadState
import com.example.buyorbye.data.personal.PersonalWishReadRepository
import com.example.buyorbye.ui.profile.UserProfileReviewUiData
import com.example.buyorbye.ui.friends.FriendsTab
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

@Composable
internal fun FirebaseMyPageRoute(
    uid: String,
    savedScreen: SaveableStateHolder,
    onBack: () -> Unit,
    onWish: (String) -> Unit,
    onReview: (String) -> Unit,
    onFriends: (FriendsTab) -> Unit,
    onSection: (PersonalSection) -> Unit,
    onLogout: () -> Unit,
    deleteRepository: WishDeleteRepository,
    sessionActive: (String) -> Boolean,
    onCanLeaveChanged: (() -> Boolean) -> Unit,
) {
    val repository = remember { PersonalWishReadRepository() }
    var managedWish by rememberSaveable(uid) { mutableStateOf<String?>(null) }
    val owner = LocalLifecycleOwner.current
    var attempt by remember(uid) { mutableIntStateOf(0) }
    var state by remember(uid, attempt, owner) { mutableStateOf<PersonalReadState>(PersonalReadState.Loading) }
    LaunchedEffect(uid, attempt, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                repository.observe(uid).collect { state = it }
                awaitCancellation()
            } finally {
                state = PersonalReadState.Loading
            }
        }
    }

    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        when (val current = state) {
            PersonalReadState.Loading -> {
                var timedOut by remember(uid, attempt) { mutableStateOf(false) }
                LaunchedEffect(uid, attempt) { delay(15_000); timedOut = true }
                ReadStateFrame("My", if (timedOut) "Could not load your profile in time. Please try again." else "Loading…",
                    loading = !timedOut, onBack = onBack,
                    onRetry = if (timedOut) ({ attempt++ }) else null)
            }
            PersonalReadState.Error -> ReadStateFrame("My", "Could not load your profile. Please try again.",
                onBack = onBack, onRetry = { attempt++ })
            is PersonalReadState.Content -> {
                val data = remember(current) { current.toMyPage() }
                savedScreen.SaveableStateProvider(uid) {
                    MyPageScreen(data, modifier = Modifier.weight(1f), showBottomNavigation = false,
                        onWishClick = onWish, onReviewClick = onReview, onLogoutClick = onLogout, showUnavailableActions = false,
                        onLikedClick = { onSection(PersonalSection.Liked) },
                        onPointsClick = { onSection(PersonalSection.Points) },
                        onMyCommentsClick = { onSection(PersonalSection.Comments) },
                        onNotInterestedClick = { onSection(PersonalSection.Hidden) },
                        onFollowersClick = { onFriends(FriendsTab.Followers) },
                        onFollowingClick = { onFriends(FriendsTab.Following) },
                        onDeleteWishClick = { id ->
                            if (sessionActive(uid) && current.owned.any { it.wish.id == id && it.wish.authorUserId == uid }) managedWish = id
                        })
                }
            }
        }
    }
    managedWish?.let { id ->
        val row = (state as? PersonalReadState.Content)?.owned?.firstOrNull { it.wish.id == id }
        FirebaseMyWishDelete(uid, id, row?.wish?.authorUserId, row != null,
            deleteRepository, sessionActive, onDismiss = { managedWish = null }, onCanLeaveChanged = onCanLeaveChanged)
    }

}

internal fun PersonalReadState.Content.toMyPage(): MyPageUiData {
    val wishes = owned.map { item ->
        val wish = item.wish
        MyPageWish(wish.id, wish.id, wish.title, "Buy ${wish.votePercentages().buy}% · ${wish.commentCount} comments", wish.photoUriStrings.firstOrNull())
    }
    val votes = voted.map { item ->
        val wish = item.wish
        val choice = when (checkNotNull(wish.localVote)) {
            VoteChoice.Buy -> MyPageVoteChoice.Buy
            VoteChoice.Bye -> MyPageVoteChoice.Bye
        }
        MyPageVote(wish.id, wish.id, wish.title, choice, wish.isAccessible)
    }
    val reviews = owned.mapNotNull { item ->
        val status = when (item.metadata.status) {
            WishReadStatus.Bought -> "Bought"
            WishReadStatus.NotBought -> "Did not buy"
            else -> return@mapNotNull null
        }
        UserProfileReviewUiData(item.wish.id, item.wish.title, status, item.metadata.purchaseReview.orEmpty())
    }
    return MyPageUiData(MyPageProfile(profile.nickname, "", profile.profileImageUrl.takeIf { it.isNotBlank() }), "${profile.points} P",
        followerCount, followingCount, wishes, votes, reviews)
}
