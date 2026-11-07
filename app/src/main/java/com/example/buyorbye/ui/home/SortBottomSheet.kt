package com.example.buyorbye.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.ui.theme.Inter

private val SheetText = Color(0xFF111827)
private val SheetSecondaryText = Color(0xFF4B5563)
private val SheetDivider = Color(0xFFF3F4F6)
private val SheetHandle = Color(0xFFD1D5DB)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortBottomSheet(
    appliedSort: FeedSortOption,
    onApply: (FeedSortOption) -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingSort by remember(appliedSort) { mutableStateOf(appliedSort) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        contentColor = SheetText,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null,
        modifier = Modifier.testTag("sort_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 12.dp),
        ) {
            Spacer(
                modifier = Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .align(Alignment.CenterHorizontally)
                    .background(SheetHandle, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.sort_sheet_title),
                color = SheetText,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Column(Modifier.semantics { selectableGroup() }) {
                FeedSortOption.entries.forEachIndexed { index, option ->
                    val selected = pendingSort == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { pendingSort = option },
                            )
                            .testTag("sort_option_${option.name}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = option.label(),
                            color = if (selected) SheetText else SheetSecondaryText,
                            style = TextStyle(
                                fontFamily = Inter,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                            ),
                        )
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = SheetText,
                                unselectedColor = SheetHandle,
                            ),
                        )
                    }
                    if (index != FeedSortOption.entries.lastIndex) {
                        HorizontalDivider(color = SheetDivider)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onApply(pendingSort) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("sort_apply"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SheetText,
                    contentColor = Color.White,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.sort_apply),
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun FeedSortOption.label(): String = stringResource(
    when (this) {
        FeedSortOption.EndingSoon -> R.string.sort_ending_soon
        FeedSortOption.Newest -> R.string.sort_newest
        FeedSortOption.MostVotes -> R.string.sort_most_votes
        FeedSortOption.FewestVotes -> R.string.sort_fewest_votes
        FeedSortOption.PriceHighToLow -> R.string.sort_price_high_to_low
        FeedSortOption.PriceLowToHigh -> R.string.sort_price_low_to_high
    },
)
