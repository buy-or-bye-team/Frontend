package com.example.buyorbye.ui.navigation

import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.example.buyorbye.data.feed.write.WishDeleteRepository
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.comment.FirebaseCommentViewModel
import com.example.buyorbye.ui.detail.FirebaseDetailRoute
import com.example.buyorbye.ui.detail.FirebaseDetailViewModel
import com.example.buyorbye.ui.follow.FirebaseFollowViewModel
import com.example.buyorbye.ui.like.FirebaseLikeViewModel
import com.example.buyorbye.ui.profile.FirebaseUserProfileRoute
import com.example.buyorbye.ui.profile.FirebaseUserProfileViewModel
import com.example.buyorbye.ui.vote.FirebaseVoteViewModel

/** Reuses existing screens. Same-Wish entries share read/AI state but retain their own UI position. */
@Composable
internal fun FirebaseAuthorNavigation(profile: UserDto, initialWishId: String?, initialProfileId: String?,
    vote: FirebaseVoteViewModel, comments: FirebaseCommentViewModel, like: FirebaseLikeViewModel,
    follow: FirebaseFollowViewModel, deleteRepository: WishDeleteRepository, savedProfiles: SaveableStateHolder,
    isSessionActive: (String) -> Boolean, onExit: () -> Unit, onLogout: () -> Unit, onDeleted: () -> Unit) {
    val nav = rememberNavController()
    fun wishRoute(id: String) = "wish/${Uri.encode(id)}"
    fun profileRoute(id: String) = "profile/${Uri.encode(id)}"
    val start = remember { initialWishId?.let(::wishRoute) ?: profileRoute(requireNotNull(initialProfileId)) }
    val sessions = remember { AuthorNavigationSessions(::ViewModelStore) { it.clear() } }
    val observers = remember { mutableMapOf<String, Pair<Lifecycle, LifecycleEventObserver>>() }
    fun back() { if (!nav.popBackStack()) onExit() }
    fun observeEntry(entry: androidx.navigation.NavBackStackEntry) {
        if (entry.id in observers) return
        val observer = LifecycleEventObserver { source, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                sessions.release(entry.id)
                observers.remove(entry.id)?.let { source.lifecycle.removeObserver(it.second) }
            }
        }
        observers[entry.id] = entry.lifecycle to observer
        entry.lifecycle.addObserver(observer)
    }
    DisposableEffect(sessions) {
        onDispose {
            observers.values.toList().forEach { (lifecycle, observer) -> lifecycle.removeObserver(observer) }
            observers.clear()
            sessions.clear()
            nav.popBackStack(start, inclusive = true)
        }
    }
    NavHost(nav, startDestination = start) {
        composable("wish/{wishId}", listOf(navArgument("wishId") { type = NavType.StringType })) { entry ->
            val id = requireNotNull(entry.arguments?.getString("wishId"))
            val store = sessions.retain("${profile.uid}/wish/$id", entry.id)
            val detail = remember(store) {
                ViewModelProvider(store, FirebaseDetailViewModel.factory(isSessionActive))[FirebaseDetailViewModel::class.java]
            }
            val comment = remember(store) { ViewModelProvider(store, comments.sharedFactory())[FirebaseCommentViewModel::class.java] }
            DisposableEffect(entry) { observeEntry(entry); onDispose { /* Entry ownership lasts until pop, not cover. */ } }
            FirebaseDetailRoute(profile.uid, id, detail, vote, comment, like, profile.nickname, profile.profileImageUrl,
                onBack = ::back, onLogout = onLogout, deleteRepository = deleteRepository,
                isSessionActive = isSessionActive, onDeleted = { back(); onDeleted() }, retainReadSessionOnDispose = true,
                sessionStore = store,
                onWishAuthorClick = { uid ->
                    if (isSessionActive(profile.uid) && commentAuthorUid(uid) != null)
                        nav.navigate(profileRoute(uid)) { launchSingleTop = true }
                },
                onCommentAuthorClick = { uid ->
                    if (isSessionActive(profile.uid) && commentAuthorUid(uid) != null)
                        nav.navigate(profileRoute(uid)) { launchSingleTop = true }
                })
        }
        composable("profile/{userId}", listOf(navArgument("userId") { type = NavType.StringType })) { entry ->
            val id = requireNotNull(entry.arguments?.getString("userId"))
            val store = sessions.retain("${profile.uid}/profile/${entry.id}", entry.id)
            val model = remember(store) { ViewModelProvider(store, FirebaseUserProfileViewModel.Factory)[FirebaseUserProfileViewModel::class.java] }
            DisposableEffect(entry) { observeEntry(entry); onDispose { } }
            FirebaseUserProfileRoute(profile.uid, id, model, follow, savedProfiles, isSessionActive,
                onWish = { wish -> if (isSessionActive(profile.uid)) nav.navigate(wishRoute(wish)) { launchSingleTop = true } },
                onBack = ::back, savedScreenKey = entry.id)
        }
    }
}
