package com.example.buyorbye.ui.newwish

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NewWishScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun selectedPhotoGroupIsCenteredWhenItFitsAndRemainsRemovable() {
        var state by mutableStateOf(NewWishUiState(selectedPhotoUris = listOf("content://photo")))
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                NewWishScreen(state, onBack = {}, onAddPhotos = {},
                    onRemovePhoto = { state = state.copy(selectedPhotoUris = state.selectedPhotoUris - it) },
                    onProductNameChange = {}, onPriceChange = {}, onCategorySelected = {},
                    onDescriptionChange = {}, onVisibilitySelected = {}, onNoEndTimeSelected = {},
                    onSetEndTimeSelected = {}, onPostWish = {})
            }
        }
        val strip = composeRule.onNodeWithTag("new_wish_photo_strip").fetchSemanticsNode().boundsInRoot
        val photo = composeRule.onNodeWithContentDescription("Selected product photo 1").fetchSemanticsNode().boundsInRoot
        // One76dp photo +8dp gap +76dp add tile are centered as a group.
        val add = composeRule.onNodeWithText("+").fetchSemanticsNode().boundsInRoot
        assertEquals(strip.center.x, (photo.left + add.center.x + photo.width / 2) / 2, 2f)
        composeRule.onNodeWithContentDescription("Remove photo 1").performClick()
        composeRule.onNodeWithTag("new_wish_add_photos").assertIsDisplayed()
    }

    @Test
    fun formInputsCategoryVisibilityAndPhotoControlsUpdateCallbacks() {
        var state by mutableStateOf(NewWishUiState())
        var addPhotoClicks by mutableIntStateOf(0)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                NewWishScreen(
                    uiState = state,
                    onBack = {},
                    onAddPhotos = { addPhotoClicks++ },
                    onRemovePhoto = { uri ->
                        state = state.copy(selectedPhotoUris = state.selectedPhotoUris - uri)
                    },
                    onProductNameChange = { state = state.copy(productName = it) },
                    onPriceChange = { state = state.copy(priceInput = it) },
                    onCategorySelected = { state = state.copy(category = it) },
                    onDescriptionChange = { state = state.copy(description = it) },
                    onVisibilitySelected = { state = state.copy(visibility = it) },
                    onNoEndTimeSelected = { state = state.copy(endTimeMode = EndTimeMode.NoEndTime) },
                    onSetEndTimeSelected = {},
                    onPostWish = {},
                )
            }
        }

        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Camera")
        composeRule.onNodeWithTag("new_wish_price").performTextInput("149.99")
        composeRule.onNodeWithTag("new_wish_category_Other").performClick().assertIsSelected()
        composeRule.onNodeWithText("Followers").performClick().assertIsSelected()
        composeRule.onNodeWithTag("new_wish_add_photos").performClick()

        composeRule.runOnIdle {
            assertEquals("Camera", state.productName)
            assertEquals("149.99", state.priceInput)
            assertEquals(WishCategory.Other, state.category)
            assertEquals(FeedScope.Friends, state.visibility)
            assertEquals(1, addPhotoClicks)
            state = state.copy(selectedPhotoUris = listOf("content://photo"))
        }
        composeRule.onNodeWithContentDescription("Selected product photo 1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Remove photo 1").performClick()
        composeRule.runOnIdle { assertEquals(emptyList<String>(), state.selectedPhotoUris) }
    }

    @Test
    fun dirtyBackShowsStyledDialogAndCancelPreservesDraft() {
        val viewModel = NewWishViewModel(clock)
        var backCount = 0
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                NewWishRoute(
                    onBack = { backCount++ },
                    onCreateWish = { error("Wish creation is not expected") },
                    onWishCreated = {},
                    viewModel = viewModel,
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Camera")
        composeRule.onNodeWithContentDescription("Back").performClick()

        composeRule.onNodeWithTag("new_wish_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Discard this wish?").assertIsDisplayed()
        composeRule.onNodeWithText("Your changes will be lost.").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_discard_cancel")
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithTag("new_wish_discard_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("new_wish_product_name").assertTextContains("Camera")
        composeRule.runOnIdle {
            assertEquals("Camera", viewModel.uiState.value.productName)
            assertEquals(0, backCount)
        }
    }

    @Test
    fun systemBackDismissesDialogWithoutDiscardingDraft() {
        val viewModel = NewWishViewModel(clock)
        var backCount = 0
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                NewWishRoute(
                    onBack = { backCount++ },
                    onCreateWish = { error("Wish creation is not expected") },
                    onWishCreated = {},
                    viewModel = viewModel,
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Camera")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("new_wish_discard_dialog").assertIsDisplayed()

        pressBack()

        composeRule.onNodeWithTag("new_wish_discard_dialog").assertDoesNotExist()
        composeRule.runOnIdle {
            assertEquals("Camera", viewModel.uiState.value.productName)
            assertEquals(0, backCount)
        }
    }

    @Test
    fun untouchedBackReturnsWithoutShowingDialog() {
        val viewModel = NewWishViewModel(clock)
        var backCount = 0
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                NewWishRoute(
                    onBack = { backCount++ },
                    onCreateWish = { error("Wish creation is not expected") },
                    onWishCreated = {},
                    viewModel = viewModel,
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Back").performClick()

        composeRule.onNodeWithTag("new_wish_discard_dialog").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, backCount) }
    }
}
