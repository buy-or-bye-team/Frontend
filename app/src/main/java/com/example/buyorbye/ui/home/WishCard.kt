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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.votePercentages
import com.example.buyorbye.ui.theme.Inter
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Currency
import java.util.Locale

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
    val buyButton: Color,
    val buyButtonText: Color,
    val byeButton: Color,
    val byeButtonText: Color,
    val voteBarHeight: Dp,
    val imageHeight: Dp,
)

@Composable
internal fun WishCard(
    wish: Wish,
    referenceTime: Instant,
    onClick: () -> Unit,
    onVote: (VoteChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = wish.cardColors()
    val percentages = wish.votePercentages()
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color.White)
            .border(1.dp, CardBorder, cardShape)
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("wish_card_${wish.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WishCardHeader(
            wish = wish,
            referenceTime = referenceTime,
            colors = colors,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(colors.imageHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(ImagePlaceholder)
                .testTag("wish_image_${wish.id}"),
            contentAlignment = Alignment.Center,
        ) {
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
        }

        WishDetails(wish = wish, colors = colors)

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

        VoteResultBar(
            buyVotes = wish.buyVotes,
            byeVotes = wish.byeVotes,
            buyPercentage = percentages.buy,
            byePercentage = percentages.bye,
            variant = wish.cardVariant,
            colors = colors,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VoteButton(
                text = stringResource(R.string.vote_buy),
                selected = wish.localVote == VoteChoice.Buy,
                containerColor = colors.buyButton,
                contentColor = colors.buyButtonText,
                onClick = { onVote(VoteChoice.Buy) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("vote_buy_${wish.id}"),
            )
            VoteButton(
                text = stringResource(R.string.vote_bye),
                selected = wish.localVote == VoteChoice.Bye,
                containerColor = colors.byeButton,
                contentColor = colors.byeButtonText,
                onClick = { onVote(VoteChoice.Bye) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("vote_bye_${wish.id}"),
            )
        }
    }
}

@Composable
private fun WishCardHeader(
    wish: Wish,
    referenceTime: Instant,
    colors: WishCardColors,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_signup_default_avatar),
            contentDescription = null,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = stringResource(
                R.string.wish_author_scope,
                wish.authorNickname,
                wish.scope.label(),
            ),
            color = CardText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = deadlineLabel(wish.endsAt, referenceTime),
            color = colors.deadlineText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            modifier = Modifier
                .background(colors.deadlineBackground, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun WishDetails(
    wish: Wish,
    colors: WishCardColors,
) {
    if (wish.cardVariant == WishCardVariant.AccentContrast) {
        CategoryTag(wish.category, colors)
        Text(
            text = wish.title,
            color = CardText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = cardTitleStyle(),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.wish_comments, wish.commentCount),
                color = CardSecondaryText,
                style = cardBodyStyle(),
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = wish.formattedPrice(),
                color = CardText,
                style = cardPriceStyle(),
            )
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CategoryTag(wish.category, colors)
            Spacer(Modifier.weight(1f))
            Text(
                text = wish.formattedPrice(),
                color = CardText,
                style = cardPriceStyle(),
            )
        }
        Text(
            text = wish.title,
            color = CardText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = cardTitleStyle(),
        )
        Text(
            text = stringResource(R.string.wish_comments, wish.commentCount),
            color = CardSecondaryText,
            style = cardBodyStyle(),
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
    variant: WishCardVariant,
    colors: WishCardColors,
) {
    val total = buyVotes + byeVotes
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(colors.voteBarHeight)
            .clip(RoundedCornerShape(colors.voteBarHeight / 2))
            .background(CardBorder)
            .testTag("wish_variant_${variant.name}")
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
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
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
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
        )
    }
}

private fun Wish.cardColors(): WishCardColors = when (cardVariant) {
    WishCardVariant.AccentContrast -> WishCardColors(
        deadlineBackground = Color(0xFFFEE2E2),
        deadlineText = Color(0xFFB91C1C),
        categoryBackground = Color(0xFFEEF2FF),
        categoryText = Color(0xFF4338CA),
        buyBar = VoteBuyPink,
        byeBar = VoteByeBlack,
        buyButton = VoteBuyPink,
        buyButtonText = Color.White,
        byeButton = VoteByeBlack,
        byeButtonText = Color.White,
        voteBarHeight = 12.dp,
        imageHeight = 110.dp,
    )

    WishCardVariant.SoftDualTone -> WishCardColors(
        deadlineBackground = Color(0xFFF3F4F6),
        deadlineText = Color(0xFF4B5563),
        categoryBackground = Color(0xFFF3F4F6),
        categoryText = Color(0xFF374151),
        buyBar = VoteBuyPink,
        byeBar = VoteByeBlack,
        buyButton = VoteBuyPink,
        buyButtonText = Color.White,
        byeButton = VoteByeBlack,
        byeButtonText = Color.White,
        voteBarHeight = 8.dp,
        imageHeight = 96.dp,
    )
}

@Composable
private fun deadlineLabel(endsAt: Instant, referenceTime: Instant): String {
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

private fun Wish.formattedPrice(): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.US).apply {
        currency = Currency.getInstance(currencyCode)
        minimumFractionDigits = 0
        maximumFractionDigits = 0
    }
    return formatter.format(priceMinorUnits / 100.0)
}

@Composable
private fun FeedScope.label(): String = stringResource(
    when (this) {
        FeedScope.Public -> R.string.scope_public
        FeedScope.Friends -> R.string.scope_friends
    },
)

@Composable
private fun WishCategory.label(): String = stringResource(
    when (this) {
        WishCategory.Electronics -> R.string.category_electronics
        WishCategory.Beauty -> R.string.category_beauty
        WishCategory.Fashion -> R.string.category_fashion
        WishCategory.Home -> R.string.category_home
        WishCategory.Food -> R.string.category_food
        WishCategory.Hobby -> R.string.category_hobby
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

private fun cardBodyStyle() = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 15.sp,
)

private fun cardLabelStyle() = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 15.sp,
)
