package com.example.buyorbye.ui.friends

import com.example.buyorbye.ui.components.RecoveryButton

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.follow.rememberFollowState
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.Inter
import java.util.Locale

private val Primary = Color(0xFF111827)
private val Secondary = Color(0xFF374151)
private val Muted = Color(0xFF9CA3AF)
private val SearchBackground = Color(0xFFF3F4F6)
private val LightBorder = Color(0xFFE5E7EB)
private val FollowingBorder = Color(0xFFD1D5DB)
private val Pink = Color(0xFFFF008C)

enum class FriendsTab { Following, Followers }
private enum class BottomItem { Home, Friends, Alerts, My }

internal fun filteredFriendUsers(users: List<FriendUser>, tab: FriendsTab,
    followingIds: Set<String>, searchQuery: String): List<FriendUser> {
    val query = searchQuery.trim().removePrefix("@").lowercase(Locale.ROOT)
    return users.filter { user ->
        if (tab == FriendsTab.Following) user.id in followingIds else user.followsMe
    }.filter { user ->
        user.nickname.removePrefix("@").lowercase(Locale.ROOT).contains(query)
    }
}

@Composable
fun FriendsScreen(
    users: List<FriendUser>,
    modifier: Modifier = Modifier,
    followState: FollowState? = null,
    onUserClick: (String) -> Unit = {},
    showBottomNavigation: Boolean = true,
    requestedTab: FriendsTab? = null,
    onRequestedTabHandled: () -> Unit = {},
    serverFollowingIds: Set<String>? = null,
    serverFollowerCount: Int? = null,
    onServerFollowClick: ((String) -> Unit)? = null,
    followEnabledByUserId: Map<String, Boolean> = emptyMap(),
    followMessagesByUserId: Map<String, String?> = emptyMap(),
    statusMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    allowUserClick: Boolean = true,
    applySafeDrawing: Boolean = true,
) {
    var selectedTabName by rememberSaveable { mutableStateOf(FriendsTab.Following.name) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(requestedTab) {
        requestedTab?.let { tab ->
            selectedTabName = tab.name
            onRequestedTabHandled()
        }
    }
    val state = followState ?: rememberFollowState(users.filter { it.initiallyFollowing }.map { it.id }.toSet())
    val followingIds = serverFollowingIds ?: state.followingIds
    val selectedTab = requestedTab ?: FriendsTab.valueOf(selectedTabName)
    val followerCount = serverFollowerCount ?: users.count { it.followsMe }
    val query = searchQuery.trim().removePrefix("@").lowercase(Locale.ROOT)
    val visibleUsers = filteredFriendUsers(users, selectedTab, followingIds, searchQuery)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .then(if (applySafeDrawing) Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                else Modifier)
            .imePadding()
            .testTag("friends_screen"),
    ) {
        Box(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            Text("People", color = Primary, style = friendStyle(18, FontWeight.Bold))
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        var headerHeight by remember { mutableIntStateOf(0) }
        val emptyHeight = (maxHeight - 12.dp - with(LocalDensity.current) { headerHeight.toDp() }).coerceAtLeast(0.dp)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).testTag("friends_content"),
        ) {
            Column(Modifier.fillMaxWidth().onSizeChanged { headerHeight = it.height }) {
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().height(39.dp)
                    .background(SearchBackground, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp).testTag("friends_search"),
                singleLine = true,
                textStyle = friendStyle(14, FontWeight.Normal).copy(color = Primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) Text("Search by nickname", color = Muted, style = friendStyle(14, FontWeight.Normal))
                        innerTextField()
                    }
                },
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                FriendsTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Box(
                        modifier = Modifier.weight(1f).height(39.dp)
                            .border(1.dp, if (selected) Primary else LightBorder)
                            .selectable(selected = selected, role = Role.Tab, onClick = { selectedTabName = tab.name })
                            .testTag("friends_tab_${tab.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${tab.name} ${if (tab == FriendsTab.Following) followingIds.size else followerCount}",
                            color = if (selected) Primary else Muted,
                            style = friendStyle(14, if (selected) FontWeight.Bold else FontWeight.Normal),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            statusMessage?.let { message ->
                Text(message, color = Secondary, style = friendStyle(13, FontWeight.Normal))
                if (onRetry != null) RecoveryButton("Retry", onRetry)
                Spacer(Modifier.height(12.dp))
            }
            }
            if (visibleUsers.isEmpty()) {
                val message = when {
                    statusMessage != null -> null
                    query.isNotEmpty() -> "No users found"
                    selectedTab == FriendsTab.Following -> "Not following anyone yet"
                    else -> "No followers yet"
                }
                if (message != null) Box(Modifier.fillMaxWidth().heightIn(min = emptyHeight).testTag("people_empty_region"), contentAlignment = Alignment.Center) {
                    Text(message, color = Muted, style = friendStyle(14, FontWeight.Normal), modifier = Modifier.testTag("people_empty_text"))
                }
            } else {
                visibleUsers.forEachIndexed { index, user ->
                    FriendRow(
                        user = user,
                        isFollowing = user.id in followingIds,
                        onUserClick = { if (allowUserClick) onUserClick(user.id) },
                        onFollowClick = { if (onServerFollowClick != null) onServerFollowClick(user.id)
                            else state.toggle(user.id) },
                        followEnabled = onServerFollowClick == null || followEnabledByUserId[user.id] == true,
                        userClickEnabled = allowUserClick,
                        followMessage = followMessagesByUserId[user.id],
                    )
                    if (index < visibleUsers.lastIndex) Spacer(Modifier.height(12.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        }
        if (showBottomNavigation) FriendsBottomNavigation()
    }
}

@Composable
private fun FriendRow(
    user: FriendUser,
    isFollowing: Boolean,
    onUserClick: () -> Unit,
    onFollowClick: () -> Unit,
    followEnabled: Boolean = true,
    userClickEnabled: Boolean = true,
    followMessage: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("friend_row_${user.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(SearchBackground, CircleShape)
                .clickable(enabled = userClickEnabled, role = Role.Button, onClick = onUserClick)
                .testTag("friend_avatar_${user.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(30.dp)) {
                drawCircle(Muted, radius = size.minDimension * 0.16f, center = Offset(size.width / 2, size.height * 0.32f))
                drawArc(Muted, startAngle = 180f, sweepAngle = 180f, useCenter = true,
                    topLeft = Offset(size.width * 0.16f, size.height * 0.45f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.68f, size.height * 0.46f))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier.weight(1f).clickable(enabled = userClickEnabled, role = Role.Button, onClick = onUserClick)
                .testTag("friend_identity_${user.id}"),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(user.nickname, color = Primary, style = friendStyle(14, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            user.wishesCount?.let { count -> Text("$count wishes",
                color = Muted, style = friendStyle(11, FontWeight.Normal)) }
            followMessage?.let { Text(it, color = Muted, style = friendStyle(10, FontWeight.Normal)) }
        }
        Box(
            modifier = Modifier.width(87.dp).height(40.dp)
                .clickable(enabled = followEnabled, role = Role.Button, onClick = onFollowClick)
                .testTag("friend_follow_${user.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(30.dp)
                    .background(if (isFollowing) Color.White else Primary, RoundedCornerShape(10.dp))
                    .then(if (isFollowing) Modifier.border(1.dp, FollowingBorder, RoundedCornerShape(10.dp)) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (isFollowing) "Following" else "Follow", color = if (isFollowing) Secondary else Color.White,
                    style = friendStyle(12, FontWeight.Medium))
            }
        }
    }
}

@Composable
private fun FriendsBottomNavigation() {
    Row(
        modifier = Modifier.fillMaxWidth().height(62.dp).border(width = 1.dp, color = LightBorder)
            .testTag("friends_bottom_navigation"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomItem.entries.forEach { item ->
            val active = item == BottomItem.Friends
            val color = if (active) Pink else Muted
            Column(
                modifier = Modifier.weight(1f).semantics { selected = active }
                    .testTag("friends_bottom_${item.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BottomIcon(item, color)
                Text(if (item == BottomItem.Friends) "People" else item.name, color = color, style = friendStyle(10, if (active) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
    }
}

@Composable
private fun BottomIcon(item: BottomItem, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.8.dp.toPx()
        val center = size.width / 2
        when (item) {
            BottomItem.Home -> {
                val roof = Path().apply {
                    moveTo(size.width * .12f, size.height * .46f)
                    lineTo(center, size.height * .12f)
                    lineTo(size.width * .88f, size.height * .46f)
                }
                drawPath(roof, color, style = Stroke(stroke, cap = StrokeCap.Round))
                val house = Path().apply {
                    moveTo(size.width * .22f, size.height * .42f)
                    lineTo(size.width * .22f, size.height * .88f)
                    lineTo(size.width * .78f, size.height * .88f)
                    lineTo(size.width * .78f, size.height * .42f)
                }
                drawPath(house, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            BottomItem.Friends -> {
                drawCircle(color, radius = size.width * .11f, center = Offset(size.width * .68f, size.height * .28f), style = Stroke(stroke))
                val backShoulders = Path().apply {
                    moveTo(size.width * .58f, size.height * .52f)
                    cubicTo(size.width * .78f, size.height * .48f, size.width * .89f, size.height * .61f,
                        size.width * .89f, size.height * .82f)
                }
                drawPath(backShoulders, color, style = Stroke(stroke, cap = StrokeCap.Round))
                drawCircle(color, radius = size.width * .13f, center = Offset(size.width * .34f, size.height * .34f), style = Stroke(stroke))
                val frontShoulders = Path().apply {
                    moveTo(size.width * .10f, size.height * .83f)
                    cubicTo(size.width * .10f, size.height * .65f, size.width * .19f, size.height * .57f,
                        size.width * .34f, size.height * .57f)
                    cubicTo(size.width * .49f, size.height * .57f, size.width * .58f, size.height * .65f,
                        size.width * .58f, size.height * .83f)
                }
                drawPath(frontShoulders, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            BottomItem.Alerts -> {
                drawArc(color, 180f, 180f, false, Offset(size.width * .2f, size.height * .18f),
                    androidx.compose.ui.geometry.Size(size.width * .6f, size.height * .6f), style = Stroke(stroke))
                drawLine(color, Offset(size.width * .2f, size.height * .5f), Offset(size.width * .12f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .8f, size.height * .5f), Offset(size.width * .88f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .12f, size.height * .78f), Offset(size.width * .88f, size.height * .78f), stroke)
                drawCircle(color, radius = stroke, center = Offset(center, size.height * .88f))
            }
            BottomItem.My -> {
                drawCircle(color, radius = size.width * .17f, center = Offset(center, size.height * .33f), style = Stroke(stroke))
                drawArc(color, 180f, 180f, false, Offset(size.width * .14f, size.height * .5f),
                    androidx.compose.ui.geometry.Size(size.width * .72f, size.height * .45f), style = Stroke(stroke))
            }
        }
    }
}

private fun friendStyle(size: Int, weight: FontWeight) = TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp)

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun FriendsScreenPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        FriendsScreen(FriendsMockData.users)
    }
}
