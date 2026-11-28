package com.example.buyorbye.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.Inter

private val Primary = Color(0xFF111827)
private val Secondary = Color(0xFF6B7280)
private val Muted = Color(0xFF9CA3AF)
private val Border = Color(0xFFD1D5DB)
private val LightBorder = Color(0xFFE5E7EB)
private val StatsBackground = Color(0xFFF9FAFB)
private val Pink = Color(0xFFFF008C)
private val PalePink = Color(0xFFFFE5F3)

private enum class ProfileTab { Wishes, Reviews }

@Composable
fun UserProfileScreen(
    data: UserProfileUiData,
    isFollowing: Boolean,
    onFollowToggle: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    displayFollowersCount: Int = data.followersCount,
) {
    var selectedTab by rememberSaveable(data.userId) { mutableStateOf(ProfileTab.Wishes) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("user_profile_screen"),
    ) {
        ProfileTopBar(onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("user_profile_content"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileHeader(data)
            FollowButton(isFollowing = isFollowing, onClick = { onFollowToggle(data.userId) })
            ProfileStats(data, displayFollowersCount)
            ProfileTabs(selectedTab = selectedTab, onSelect = { selectedTab = it })
            if (selectedTab == ProfileTab.Wishes) {
                data.wishes.forEach { wish -> ProfileWishRow(wish) }
            } else {
                data.reviews.forEach { review -> ProfileReviewRow(review) }
            }
        }
    }
}

@Composable
private fun ProfileTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" }
                .testTag("user_profile_back"),
            contentAlignment = Alignment.Center,
        ) {
            Text("←", color = Primary, style = profileStyle(20, FontWeight.Medium))
        }
        Text("Profile", color = Primary, style = profileStyle(18, FontWeight.Bold))
    }
}

@Composable
private fun ProfileHeader(data: UserProfileUiData) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("user_profile_header"),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xFFD1D5DB))
                .testTag("user_profile_avatar"),
            contentAlignment = Alignment.Center,
        ) {
            data.avatarLabel?.let { label ->
                Text(label, color = Primary, style = profileStyle(18, FontWeight.Medium))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                data.nickname,
                color = Primary,
                style = profileStyle(18, FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("user_profile_nickname"),
            )
            Text(
                data.bio,
                color = Muted,
                style = profileStyle(12, FontWeight.Normal),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("user_profile_bio"),
            )
        }
    }
}

@Composable
private fun FollowButton(isFollowing: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(if (isFollowing) Color.White else Primary)
            .then(if (isFollowing) Modifier.border(1.dp, Border, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("user_profile_follow"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (isFollowing) "Following" else "Follow",
            color = if (isFollowing) Primary else Color.White,
            style = profileStyle(14, FontWeight.Medium),
        )
    }
}

@Composable
private fun ProfileStats(data: UserProfileUiData, displayFollowersCount: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StatsBackground, RoundedCornerShape(12.dp))
            .padding(vertical = 12.dp)
            .testTag("user_profile_stats"),
    ) {
        ProfileStat(data.wishesCount, "Wishes", Modifier.weight(1f))
        ProfileStat(displayFollowersCount, "Followers", Modifier.weight(1f))
        ProfileStat(data.followingCount, "Following", Modifier.weight(1f))
    }
}

@Composable
private fun ProfileStat(count: Int, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count.toString(), color = Primary, style = profileStyle(16, FontWeight.Bold))
        Spacer(Modifier.height(2.dp))
        Text(label, color = Secondary, style = profileStyle(11, FontWeight.Normal))
    }
}

@Composable
private fun ProfileTabs(selectedTab: ProfileTab, onSelect: (ProfileTab) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("user_profile_tabs")) {
        ProfileTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(39.dp)
                    .border(1.dp, if (selected) Primary else LightBorder)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) })
                    .testTag("user_profile_tab_${tab.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tab.name,
                    color = if (selected) Primary else Muted,
                    style = profileStyle(14, if (selected) FontWeight.Bold else FontWeight.Normal),
                )
            }
        }
    }
}

@Composable
private fun ProfileWishRow(wish: UserProfileWishUiData) {
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp).testTag("user_profile_wish_${wish.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileThumbnail()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(wish.name, color = Primary, style = profileStyle(14, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(wish.summary, color = Secondary, style = profileStyle(12, FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val shape = RoundedCornerShape(10.dp)
        Box(
            modifier = Modifier
                .width(76.dp)
                .height(31.dp)
                .background(if (wish.isVoted) PalePink else Color.White, shape)
                .then(if (wish.isVoted) Modifier else Modifier.border(1.dp, Border, shape))
                .testTag("user_profile_vote_${wish.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (wish.isVoted) "✓ Voted" else "Vote",
                color = if (wish.isVoted) Pink else Secondary,
                style = profileStyle(12, FontWeight.Medium),
            )
        }
    }
}

@Composable
internal fun ProfileReviewRow(review: UserProfileReviewUiData) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("user_profile_review_${review.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ProfileThumbnail()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(review.productName, color = Primary, style = profileStyle(14, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(review.purchaseStatus, color = Secondary, style = profileStyle(12, FontWeight.Medium))
            Text(review.review, color = Secondary, style = profileStyle(12, FontWeight.Normal), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ProfileThumbnail() {
    Box(
        modifier = Modifier.size(56.dp).background(LightBorder, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text("IMG", color = Muted, style = profileStyle(10, FontWeight.Normal))
    }
}

private fun profileStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontSize = size.sp,
    fontWeight = weight,
)

@Composable
private fun UserProfilePreviewContent(initiallyFollowing: Boolean) {
    val state = remember {
        FollowState(
            initialFollowingIds = setOf("mina"),
            restoredFollowingIds = if (initiallyFollowing) setOf("mina") else emptySet(),
        )
    }
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        UserProfileScreen(
            data = UserProfileMockData.mina,
            isFollowing = state.isFollowing("mina"),
            onFollowToggle = state::toggle,
            onBack = {},
            displayFollowersCount = state.displayFollowers("mina", UserProfileMockData.mina.followersCount),
        )
    }
}

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun UserProfileFollowPreview() {
    UserProfilePreviewContent(initiallyFollowing = false)
}

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun UserProfileFollowingPreview() {
    UserProfilePreviewContent(initiallyFollowing = true)
}
