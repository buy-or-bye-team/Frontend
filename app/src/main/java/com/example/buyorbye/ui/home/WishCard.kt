package com.example.buyorbye.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.read.WishReadMetadata
import com.example.buyorbye.data.feed.read.WishReadStatus
import com.example.buyorbye.data.feed.formatUsdPrice
import com.example.buyorbye.data.feed.votePercentages
import com.example.buyorbye.ui.theme.Inter
import com.example.buyorbye.ui.components.ActionMenuItem
import com.example.buyorbye.ui.components.ActionPopupMenu
import com.example.buyorbye.ui.components.VotedChip
import com.example.buyorbye.ui.components.WishLikeButton
import com.example.buyorbye.ui.components.WishEngagementMeta
import com.example.buyorbye.ui.components.voteButtonPresentation
import coil3.compose.AsyncImage
import java.time.Duration
import java.time.Instant

private val CardBorder = Color(0xFFE5E7EB)
private val CardText = Color(0xFF111827)
private val CardSecondaryText = Color(0xFF6B7280)
private val ImagePlaceholder = Color(0xFFF3F4F6)
private val VoteBuyPink = Color(0xFFFF008C)
private val VoteByeBlack = Color(0xFF000000)

private data class WishCardColors(
    val deadlineBackground: Color,
    val deadlineText: Color,
    val categoryBackground: Color,
    val categoryText: Color,
    val buyBar: Color,
    val byeBar: Color,
)

@Composable
internal fun WishCard(
    wish: Wish,
    referenceTime: Instant,
    onClick: () -> Unit,
    onVote: (VoteChoice) -> Unit,
    modifier: Modifier = Modifier,
    onAuthorClick: (String) -> Unit = {},
    isFollowing: Boolean = false,
    isLiked: Boolean = false,
    likeCount: Int = 0,
    menuExpanded: Boolean = false,
    onFollowToggle: () -> Unit = {},
    onMenuClick: () -> Unit = {},
    onMenuDismiss: () -> Unit = {},
    onLikeClick: () -> Unit = {},
    onHideClick: () -> Unit = {},
    onReportClick: () -> Unit = {},
    readOnly: Boolean = false,
    readMetadata: WishReadMetadata? = null,
    allowReadOnlyDetail: Boolean = false,
    voteEnabled: Boolean = !readOnly,
    voteMessage: String? = null,
    allowLikeInReadOnly: Boolean = false,
    likeEnabled: Boolean = false,
    likeMessage: String? = null,
    allowFollowInReadOnly: Boolean = false,
    followEnabled: Boolean = false,
    followMessage: String? = null,
    allowServerHide: Boolean = false,
    allowServerReport: Boolean = false,
    hideEnabled: Boolean = true,
    hideMessage: String? = null,
) {
    val colors = unifiedCardColors()
    val percentages = wish.votePercentages()
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color.White)
            .border(1.dp, CardBorder, cardShape)
            .clickable(enabled = !readOnly || allowReadOnlyDetail, onClick = onClick)
            .padding(12.dp)
            .testTag("wish_card_${wish.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WishCardHeader(
            wish = wish,
            referenceTime = referenceTime,
            colors = colors,
            onAuthorClick = onAuthorClick,
            isFollowing = isFollowing,
            menuExpanded = menuExpanded,
            onFollowToggle = onFollowToggle,
            onMenuClick = onMenuClick,
            onMenuDismiss = onMenuDismiss,
            onHideClick = onHideClick,
            onReportClick = onReportClick,
            readOnly = readOnly,
            authorProfileUrl = readMetadata?.authorProfileUrl,
            allowServerHide = allowServerHide,
            allowServerReport = allowServerReport,
            hideEnabled = hideEnabled,
            allowFollowInReadOnly = allowFollowInReadOnly,
            followEnabled = followEnabled,
        )
        hideMessage?.let { Text(it, color = CardSecondaryText) }
        if (readOnly) followMessage?.let { Text(it, color = CardSecondaryText) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ImagePlaceholder)
                .testTag("wish_image_${wish.id}"),
            contentAlignment = Alignment.Center,
        ) {
            val photoUri = wish.photoUriStrings.firstOrNull()
            var imageFailed by remember(photoUri, readOnly) { mutableStateOf(false) }
            if (photoUri == null) {
                Text(
                    text = stringResource(R.string.wish_product_image),
                    color = CardSecondaryText,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                    ),
                )
            } else if (readOnly && imageFailed) {
                Text("Image unavailable", color = CardSecondaryText)
            } else {
                AsyncImage(
                    model = photoUri,
                    contentDescription = stringResource(R.string.wish_product_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { if (readOnly) imageFailed = true },
                )
            }
            if (readOnly && allowLikeInReadOnly && readMetadata?.isLiked != null &&
                readMetadata.likeCount != null) {
                WishLikeButton(wish.title, readMetadata.isLiked, readMetadata.likeCount,
                    onLikeClick, "wish_like_${wish.id}",
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    enabled = likeEnabled)
            } else if (readOnly) {
                Text(
                    text = readMetadata?.likeCount?.let { count ->
                        if (readMetadata.isLiked == true) "Liked · $count" else "Likes · $count"
                    } ?: "Likes unavailable",
                    color = CardSecondaryText,
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .background(Color.White.copy(alpha = 0.94f), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                )
            } else {
                WishLikeButton(
                    wishTitle = wish.title,
                    liked = isLiked,
                    count = likeCount,
                    onClick = onLikeClick,
                    tag = "wish_like_${wish.id}",
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }
        if (readOnly) likeMessage?.let { Text(it, color = CardSecondaryText) }

        WishDetails(wish = wish, referenceTime = referenceTime, colors = colors,
            readOnly = readOnly, readMetadata = readMetadata)

        VoteResultBar(
            buyVotes = wish.buyVotes,
            byeVotes = wish.byeVotes,
            buyPercentage = percentages.buy,
            byePercentage = percentages.bye,
            colors = colors,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.wish_buy_percentage, percentages.buy),
                color = CardText,
                style = cardLabelStyle(),
            )
            Text(
                text = stringResource(R.string.wish_bye_percentage, percentages.bye),
                color = CardText,
                style = cardLabelStyle(),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val buyPresentation = voteButtonPresentation(VoteChoice.Buy, wish.localVote)
            val byePresentation = voteButtonPresentation(VoteChoice.Bye, wish.localVote)
            VoteButton(
                text = buyPresentation.label,
                selected = buyPresentation.selected,
                containerColor = buyPresentation.containerColor,
                contentColor = buyPresentation.contentColor,
                onClick = { onVote(VoteChoice.Buy) },
                enabled = voteEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vote_buy_${wish.id}"),
            )
            VoteButton(
                text = byePresentation.label,
                selected = byePresentation.selected,
                containerColor = byePresentation.containerColor,
                contentColor = byePresentation.contentColor,
                onClick = { onVote(VoteChoice.Bye) },
                enabled = voteEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vote_bye_${wish.id}"),
            )
        }
        if (voteMessage != null) Text(voteMessage, color = CardSecondaryText)
    }
}

@Composable
private fun WishCardHeader(
    wish: Wish,
    referenceTime: Instant,
    colors: WishCardColors,
    onAuthorClick: (String) -> Unit,
    isFollowing: Boolean,
    menuExpanded: Boolean,
    onFollowToggle: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuDismiss: () -> Unit,
    onHideClick: () -> Unit,
    onReportClick: () -> Unit,
    readOnly: Boolean,
    authorProfileUrl: String?,
    allowServerHide: Boolean,
    allowServerReport: Boolean,
    hideEnabled: Boolean,
    allowFollowInReadOnly: Boolean = false,
    followEnabled: Boolean = false,
) {
    val authorModifier = wish.authorUserId?.takeUnless { readOnly }?.let { userId ->
        Modifier.clickable(role = Role.Button) { onAuthorClick(userId) }
    } ?: Modifier
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (readOnly && !authorProfileUrl.isNullOrBlank()) {
            AsyncImage(
                model = authorProfileUrl,
                contentDescription = null,
                error = painterResource(R.drawable.ic_signup_default_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(28.dp).clip(CircleShape)
                    .testTag("wish_author_avatar_${wish.id}"),
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_signup_default_avatar),
                contentDescription = null,
                modifier = authorModifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .testTag("wish_author_avatar_${wish.id}"),
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = if (wish.scope == FeedScope.Friends)
                stringResource(R.string.wish_author_scope, wish.authorNickname, stringResource(R.string.visibility_followers))
            else "@${wish.authorNickname}",
            color = CardText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
            modifier = Modifier.weight(1f).then(authorModifier)
                .testTag("wish_author_name_${wish.id}"),
        )
        if ((!readOnly || allowFollowInReadOnly) && wish.authorUserId != null &&
            (readOnly || wish.authorUserId != "mock-user-me")) {
            Text(
                text = if (isFollowing) "Following" else "Follow",
                color = if (isFollowing) CardText else Color.White,
                style = cardLabelStyle(),
                modifier = Modifier
                    .background(if (isFollowing) ImagePlaceholder else CardText, RoundedCornerShape(8.dp))
                    .clickable(enabled = !readOnly || followEnabled,
                        role = Role.Button, onClick = onFollowToggle)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("wish_follow_${wish.id}"),
            )
            Spacer(Modifier.size(8.dp))
        }
        if (!readOnly || allowServerHide || allowServerReport) Box {
            Column(
                modifier = Modifier.size(24.dp)
                    .clickable(role = Role.Button, onClick = onMenuClick)
                    .testTag("wish_menu_${wish.id}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(width = 16.dp, height = 2.dp).background(CardText))
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(width = 16.dp, height = 2.dp).background(CardText))
            }
            if (menuExpanded) {
                ActionPopupMenu(
                    items = listOf(
                        ActionMenuItem("Not interested", "wish_not_interested_${wish.id}", onHideClick, enabled = hideEnabled),
                    ) + if (readOnly && !allowServerReport) emptyList() else listOf(
                        ActionMenuItem("Report", "wish_report_${wish.id}", onReportClick,
                            subtitle = "Spam, scam or inappropriate", destructive = true),
                    ),
                    onDismiss = onMenuDismiss,
                    popupTag = "wish_menu_popup_${wish.id}",
                )
            }
        }
    }
}

@Composable
private fun WishDetails(
    wish: Wish,
    referenceTime: Instant,
    colors: WishCardColors,
    readOnly: Boolean,
    readMetadata: WishReadMetadata?,
) {
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CategoryTag(wish.category, colors)
        if (readOnly && wish.cardVariant == WishCardVariant.AccentContrast) {
            Text("Urgent", color = colors.deadlineText, style = cardLabelStyle())
        }
        if (readOnly) {
            val status = when (readMetadata?.status) {
                WishReadStatus.Voting -> "Voting"
                WishReadStatus.Bought -> "Bought"
                WishReadStatus.NotBought -> "Not bought"
                null -> null
            }
            if (status != null) Text(status, color = CardSecondaryText, style = cardLabelStyle())
        }
        if (wish.localVote != null) {
            VotedChip(wish.localVote, modifier = Modifier.testTag("wish_voted_${wish.id}"))
        }
        Spacer(Modifier.weight(1f))
        val noEndTime = wish.endsAt == null
        Text(deadlineLabel(wish.endsAt, referenceTime),
            color = if (noEndTime) CardSecondaryText else colors.deadlineText,
            style = cardLabelStyle(),
            modifier = Modifier.background(
                if (noEndTime) ImagePlaceholder else colors.deadlineBackground,
                RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
    }
    Text(
        text = wish.title,
        color = CardText,
        style = cardTitleStyle(),
    )
    if (readOnly && wish.description.isNotBlank()) {
        Text(text = wish.description, color = CardSecondaryText, maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = cardLabelStyle())
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        WishEngagementMeta(
            commentCount = wish.commentCount,
            totalVotes = wish.buyVotes + wish.byeVotes,
            modifier = Modifier.weight(1f).testTag("wish_engagement_meta_${wish.id}"),
            commentsTag = "wish_comment_count_${wish.id}",
            separatorTag = "wish_meta_separator_${wish.id}",
            votesTag = "wish_total_votes_${wish.id}",
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = if (readOnly) formatReadPrice(wish.priceMinorUnits, wish.currencyCode)
                else formatUsdPrice(wish.priceMinorUnits),
            color = CardText,
            style = cardPriceStyle(),
            maxLines = 1,
        )
    }
}

@Composable
private fun CategoryTag(category: WishCategory, colors: WishCardColors) {
    Text(
        text = category.label(),
        color = colors.categoryText,
        style = TextStyle(
            fontFamily = Inter,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        ),
        modifier = Modifier
            .background(colors.categoryBackground, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun VoteResultBar(
    buyVotes: Int,
    byeVotes: Int,
    buyPercentage: Int,
    byePercentage: Int,
    colors: WishCardColors,
) {
    val total = buyVotes.toLong() + byeVotes.toLong()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(CardBorder)
            .testTag("wish_unified_style")
            .semantics {
                contentDescription = "Buy $buyPercentage percent, Bye $byePercentage percent"
            },
    ) {
        if (total > 0) {
            if (buyVotes > 0) {
                Spacer(
                    modifier = Modifier
                        .weight(buyVotes.toFloat())
                        .fillMaxHeight()
                        .background(colors.buyBar),
                )
            }
            if (byeVotes > 0) {
                Spacer(
                    modifier = Modifier
                        .weight(byeVotes.toFloat())
                        .fillMaxHeight()
                        .background(colors.byeBar),
                )
            }
        }
    }
}

@Composable
private fun VoteButton(
    text: String,
    selected: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(32.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(9.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
        )
    }
}

private fun unifiedCardColors() = WishCardColors(
    deadlineBackground = Color(0xFFFEE2E2),
    deadlineText = Color(0xFFB91C1C),
    categoryBackground = Color(0xFFEEF2FF),
    categoryText = Color(0xFF4338CA),
    buyBar = VoteBuyPink,
    byeBar = VoteByeBlack,
)

@Composable
private fun deadlineLabel(endsAt: Instant?, referenceTime: Instant): String {
    if (endsAt == null) return stringResource(R.string.wish_no_end_time)
    val remainingMinutes = Duration.between(referenceTime, endsAt).toMinutes()
    if (remainingMinutes <= 0) return stringResource(R.string.wish_ended)

    val days = remainingMinutes / (24 * 60)
    val hours = (remainingMinutes % (24 * 60)) / 60
    val minutes = remainingMinutes % 60
    return when {
        days > 0 -> stringResource(R.string.wish_ends_days, days)
        hours > 0 && minutes > 0 -> stringResource(
            R.string.wish_ends_hours_minutes,
            hours,
            minutes,
        )
        hours > 0 -> stringResource(R.string.wish_ends_hours, hours)
        else -> stringResource(R.string.wish_ends_minutes, minutes)
    }
}


@Composable
private fun WishCategory.label(): String = stringResource(
    when (this) {
        WishCategory.Electronics -> R.string.category_electronics
        WishCategory.Beauty -> R.string.category_beauty
        WishCategory.Fashion -> R.string.category_fashion
        WishCategory.Home -> R.string.category_home
        WishCategory.Food -> R.string.category_food
        WishCategory.Hobby -> R.string.category_hobby
        WishCategory.Other -> R.string.category_other
    },
)

private fun cardTitleStyle() = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.Bold,
    fontSize = 16.sp,
    lineHeight = 20.sp,
)

private fun cardPriceStyle() = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.Bold,
    fontSize = 15.sp,
    lineHeight = 19.sp,
)

private fun cardLabelStyle() = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    lineHeight = 15.sp,
)
