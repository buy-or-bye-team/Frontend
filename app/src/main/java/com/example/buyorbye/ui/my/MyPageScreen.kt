package com.example.buyorbye.ui.my

import com.example.buyorbye.ui.components.EmptyMessageStyle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.BalanceCardBackground
import com.example.buyorbye.ui.theme.Inter
import com.example.buyorbye.ui.components.ActionMenuItem
import com.example.buyorbye.ui.components.ActionPopupMenu

private val Primary = Color(0xFF111827)
private val Secondary = Color(0xFF6B7280)
private val Muted = Color(0xFF9CA3AF)
private val LightBorder = Color(0xFFE5E7EB)
private val StatsBackground = Color(0xFFF9FAFB)
private val Pink = Color(0xFFFF008C)

internal enum class MyPageTab(val label: String) { Wishes("My wishes"), Votes("My votes") }

internal fun restoredMyPageTab(name: String): MyPageTab =
    MyPageTab.entries.firstOrNull { it.name == name } ?: MyPageTab.Wishes
private enum class BottomItem { Home, Friends, Alerts, My }

@Composable
fun MyPageScreen(
    data: MyPageUiData,
    modifier: Modifier = Modifier,
    showBottomNavigation: Boolean = true,
    onPointsClick: (() -> Unit)? = null,
    onReviewClick: ((String) -> Unit)? = null,
    onWishClick: ((String) -> Unit)? = null,
    onLogoutClick: (() -> Unit)? = null,
    onMyCommentsClick: (() -> Unit)? = null,
    onLikedClick: (() -> Unit)? = null,
    onNotInterestedClick: (() -> Unit)? = null,
    onFollowersClick: (() -> Unit)? = null,
    onFollowingClick: (() -> Unit)? = null,
    showUnavailableActions: Boolean = true,
    onDeleteWishClick: ((String) -> Unit)? = null,
) {
    MyPageContent(data, modifier, MyPageTab.Wishes, showBottomNavigation, onPointsClick, onReviewClick,
        onWishClick, onLogoutClick, onMyCommentsClick, onLikedClick, onNotInterestedClick,
        onFollowersClick, onFollowingClick, showUnavailableActions, onDeleteWishClick)
}

@Composable
private fun MyPageContent(
    data: MyPageUiData,
    modifier: Modifier,
    initialTab: MyPageTab,
    showBottomNavigation: Boolean,
    onPointsClick: (() -> Unit)?,
    onReviewClick: ((String) -> Unit)?,
    onWishClick: ((String) -> Unit)?,
    onLogoutClick: (() -> Unit)?,
    onMyCommentsClick: (() -> Unit)?,
    onLikedClick: (() -> Unit)?,
    onNotInterestedClick: (() -> Unit)?,
    onFollowersClick: (() -> Unit)? = null,
    onFollowingClick: (() -> Unit)? = null,
    showUnavailableActions: Boolean = true,
    onDeleteWishClick: ((String) -> Unit)? = null,
) {
    var selectedTabName by rememberSaveable { mutableStateOf(initialTab.name) }
    val selectedTab = restoredMyPageTab(selectedTabName)

    Column(
        modifier = modifier.fillMaxSize().background(Color.White)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("my_page_screen"),
    ) {
        MyAppBar(onLogoutClick, onMyCommentsClick, onLikedClick, onNotInterestedClick)
        val emptyText = when (selectedTab) {
            MyPageTab.Wishes -> "No wishes".takeIf { data.wishes.isEmpty() }
            MyPageTab.Votes -> "No votes".takeIf { data.votes.isEmpty() }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            var headerHeightPx by remember { mutableIntStateOf(0) }
            val emptyHeight = (maxHeight - with(LocalDensity.current) { headerHeightPx.toDp() }).coerceAtLeast(64.dp)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(horizontal = 16.dp).testTag("my_page_content"),
        ) {
            Column(Modifier.fillMaxWidth().onSizeChanged { headerHeightPx = it.height }) {
            Spacer(Modifier.height(8.dp))
            MyProfile(data.profile)
            Spacer(Modifier.height(12.dp))
            MyStats(data, onFollowersClick, onFollowingClick)
            Spacer(Modifier.height(12.dp))
            MyPointShortcut(data.balance, onPointsClick, showUnavailableActions || onPointsClick != null)
            Spacer(Modifier.height(12.dp))
            MyTabs(selectedTab, onSelect = { selectedTabName = it.name })
            Spacer(Modifier.height(12.dp))
            }
            if (emptyText != null) {
                Box(Modifier.fillMaxWidth().height(emptyHeight)
                    .testTag("my_empty_region"), contentAlignment = Alignment.Center) {
                    Text(emptyText, color = Secondary, style = EmptyMessageStyle, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp).testTag("my_empty_message"))
                }
            } else if (selectedTab == MyPageTab.Wishes) {
                data.wishes.forEachIndexed { index, wish ->
                    MyPageWishRow(wish,
                        showReview = showUnavailableActions || onReviewClick != null,
                        onDeleteClick = onDeleteWishClick?.let { callback -> { callback(wish.id) } },
                        onReviewClick = onReviewClick?.let { callback -> { callback(wish.id) } },
                        onWishClick = onWishClick?.let { callback -> { callback(wish.feedWishId) } })
                    if (index < data.wishes.lastIndex) Spacer(Modifier.height(12.dp))
                }
            } else {
                data.votes.forEachIndexed { index, vote ->
                    MyPageVoteRow(vote,
                        onWishClick?.takeIf { vote.isAccessible }?.let { callback -> { callback(vote.feedWishId) } })
                    if (index < data.votes.lastIndex) Spacer(Modifier.height(12.dp))
                }
            }
            if (emptyText == null) Spacer(Modifier.height(12.dp))
        }
        }
        if (showBottomNavigation) MyBottomNavigation()
    }
}

@Composable
internal fun MyAppBar(
    onLogoutClick: (() -> Unit)?,
    onMyCommentsClick: (() -> Unit)?,
    onLikedClick: (() -> Unit)?,
    onNotInterestedClick: (() -> Unit)?,
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("My", color = Primary, style = myStyle(18, FontWeight.Bold))
        Spacer(Modifier.weight(1f))
        Box {
            Column(
                modifier = Modifier.size(28.dp).clickable(role = Role.Button) {
                    menuExpanded = !menuExpanded
                }.testTag("my_menu_button"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                repeat(2) { index ->
                    Box(Modifier.size(width = 17.dp, height = 2.dp).background(Primary))
                    if (index == 0) Spacer(Modifier.height(4.dp))
                }
            }
            if (menuExpanded) {
                ActionPopupMenu(
                    items = listOf(
                        ActionMenuItem("My comments", "my_menu_comments", {
                            menuExpanded = false; onMyCommentsClick?.invoke()
                        }, subtitle = "Comments you've written", enabled = onMyCommentsClick != null),
                        ActionMenuItem("Liked", "my_menu_liked", {
                            menuExpanded = false; onLikedClick?.invoke()
                        }, subtitle = "Wishes you hearted", enabled = onLikedClick != null),
                        ActionMenuItem("Not interested", "my_menu_not_interested", {
                            menuExpanded = false; onNotInterestedClick?.invoke()
                        }, subtitle = "Wishes you hid from your feed", enabled = onNotInterestedClick != null),
                        ActionMenuItem("Log out", "my_logout", {
                            menuExpanded = false; onLogoutClick?.invoke()
                        }, destructive = true, enabled = onLogoutClick != null),
                    ),
                    onDismiss = { menuExpanded = false },
                    popupTag = "my_menu_popup",
                )
            }
        }
    }
}

@Composable
private fun MyProfile(profile: MyPageProfile) {
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).testTag("my_profile"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(64.dp).background(LightBorder, CircleShape)
                .testTag("my_profile_avatar"),
            contentAlignment = Alignment.Center,
        ) {
            var imageFailed by remember(profile.profileImageUrl) { mutableStateOf(false) }
            if (!profile.profileImageUrl.isNullOrBlank() && !imageFailed) {
                coil3.compose.AsyncImage(model = profile.profileImageUrl, contentDescription = "Profile photo",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape).testTag("my_profile_image"),
                    onError = { imageFailed = true })
            } else Canvas(Modifier.size(40.dp).testTag("my_profile_placeholder")) {
                drawCircle(Muted, radius = size.width * .14f,
                    center = Offset(size.width * .5f, size.height * .32f))
                drawArc(Muted, startAngle = 180f, sweepAngle = 180f, useCenter = true,
                    topLeft = Offset(size.width * .16f, size.height * .48f),
                    size = Size(size.width * .68f, size.height * .44f))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(profile.nickname, color = Primary, style = myStyle(18, FontWeight.Bold))
        }
    }
}

@Composable
private fun MyStats(
    data: MyPageUiData,
    onFollowersClick: (() -> Unit)?,
    onFollowingClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(StatsBackground, RoundedCornerShape(12.dp))
            .height(64.dp).testTag("my_stats"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MyStat(data.wishesCount, "Wishes", Modifier.weight(1f), "my_stat_wishes")
        MyStat(data.followersCount, "Followers", Modifier.weight(1f), "my_stat_followers", onFollowersClick)
        MyStat(data.followingCount, "Following", Modifier.weight(1f), "my_stat_following", onFollowingClick)
    }
}

@Composable
private fun MyStat(count: Int, label: String, modifier: Modifier, tag: String,
    onClick: (() -> Unit)? = null) {
    Column(
        modifier = modifier.fillMaxHeight()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(count.toString(), color = Primary, style = myStyle(16, FontWeight.Bold))
        Text(label, color = Secondary, style = myStyle(11, FontWeight.Normal))
    }
}

@Composable
private fun MyPointShortcut(balance: String, onPointsClick: (() -> Unit)?, showHistory: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().height(65.dp)
            .background(BalanceCardBackground, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(onPointsClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            .testTag("my_point_shortcut"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Balance", color = Secondary, style = myStyle(11, FontWeight.Normal))
            Text(balance, color = Primary, style = myStyle(18, FontWeight.Bold),
                modifier = Modifier.testTag("my_balance"))
        }
        Spacer(Modifier.weight(1f))
        if (showHistory) Text("History >", color = Primary, style = myStyle(12, FontWeight.Medium),
            modifier = Modifier.testTag("my_history"))
    }
}

@Composable
private fun MyTabs(selected: MyPageTab, onSelect: (MyPageTab) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("my_tabs")) {
        MyPageTab.entries.forEach { tab ->
            val isSelected = selected == tab
            Box(
                modifier = Modifier.weight(1f).height(39.dp)
                    .border(1.dp, if (isSelected) Primary else LightBorder)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) })
                    .testTag("my_tab_${tab.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tab.label,
                    color = if (isSelected) Primary else Muted,
                    style = myStyle(14, if (isSelected) FontWeight.Bold else FontWeight.Normal),
                )
            }
        }
    }
}

@Composable
private fun MyPageVoteRow(vote: MyPageVote, onWishClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp)
            .then(onWishClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            .testTag("my_vote_row_${vote.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MyPageThumbnail()
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(vote.name, color = Primary, style = myStyle(14, FontWeight.Bold),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("My vote: ${vote.choice.name}" + if (vote.isAccessible) "" else " · Locked", color = Secondary,
                style = myStyle(12, FontWeight.Normal))
        }
    }
}

@Composable
private fun MyBottomNavigation() {
    Row(
        modifier = Modifier.fillMaxWidth().height(62.dp).border(1.dp, LightBorder)
            .testTag("my_bottom_navigation"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomItem.entries.forEach { item ->
            val active = item == BottomItem.My
            val color = if (active) Pink else Muted
            Column(
                modifier = Modifier.weight(1f).semantics { selected = active }
                    .testTag("my_bottom_${item.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BottomIcon(item, color)
                Text(if (item == BottomItem.Friends) "People" else item.name, color = color,
                    style = myStyle(11, if (active) FontWeight.SemiBold else FontWeight.Normal))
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
                drawCircle(color, radius = size.width * .11f,
                    center = Offset(size.width * .68f, size.height * .28f), style = Stroke(stroke))
                val backShoulders = Path().apply {
                    moveTo(size.width * .58f, size.height * .52f)
                    cubicTo(size.width * .78f, size.height * .48f, size.width * .89f, size.height * .61f,
                        size.width * .89f, size.height * .82f)
                }
                drawPath(backShoulders, color, style = Stroke(stroke, cap = StrokeCap.Round))
                drawCircle(color, radius = size.width * .13f,
                    center = Offset(size.width * .34f, size.height * .34f), style = Stroke(stroke))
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
                    Size(size.width * .6f, size.height * .6f), style = Stroke(stroke))
                drawLine(color, Offset(size.width * .2f, size.height * .5f),
                    Offset(size.width * .12f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .8f, size.height * .5f),
                    Offset(size.width * .88f, size.height * .78f), stroke)
                drawLine(color, Offset(size.width * .12f, size.height * .78f),
                    Offset(size.width * .88f, size.height * .78f), stroke)
                drawCircle(color, radius = stroke, center = Offset(center, size.height * .88f))
            }
            BottomItem.My -> {
                drawCircle(color, radius = size.width * .17f,
                    center = Offset(center, size.height * .33f), style = Stroke(stroke))
                drawArc(color, 180f, 180f, false, Offset(size.width * .14f, size.height * .5f),
                    Size(size.width * .72f, size.height * .45f), style = Stroke(stroke))
            }
        }
    }
}

private fun myStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
)

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun MyPageWishesPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        MyPageScreen(MyPageMockData.sample)
    }
}

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun MyPageVotesPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        MyPageContent(MyPageMockData.sample, Modifier, initialTab = MyPageTab.Votes,
            showBottomNavigation = true, onPointsClick = null, onReviewClick = null,
            onWishClick = null,
            onLogoutClick = null, onMyCommentsClick = null, onLikedClick = null,
            onNotInterestedClick = null)
    }
}
