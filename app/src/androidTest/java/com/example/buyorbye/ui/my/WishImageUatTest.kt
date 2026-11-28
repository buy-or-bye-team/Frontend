package com.example.buyorbye.ui.my

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.platform.app.InstrumentationRegistry
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.review.PurchaseReviewProduct
import com.example.buyorbye.ui.review.PurchaseReviewScreen
import org.junit.Rule
import org.junit.Test

class WishImageUatTest {
    @get:Rule val rule = createComposeRule()

    private val photo: String get() = "android.resource://" +
        InstrumentationRegistry.getInstrumentation().targetContext.packageName +
        "/drawable/ic_signup_default_avatar"

    private fun assertCenteredPlaceholder() {
        val slot = rule.onNodeWithTag("image_slot").fetchSemanticsNode().boundsInRoot
        val text = rule.onNodeWithText("Product image").fetchSemanticsNode().boundsInRoot
        assertEquals(slot.center.x, text.center.x, 1f)
        assertEquals(slot.center.y, text.center.y, 1f)
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Product image").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        assertEquals(TextAlign.Center, layouts.single().layoutInput.style.textAlign)
    }

    @Test fun emptyPlaceholderCentersWrappedTextInSmallTile() {
        rule.setContent { WishImage(null, Modifier.size(56.dp).testTag("image_slot")) }
        assertCenteredPlaceholder()
    }

    @Test fun failedImageUsesSameCenteredPlaceholder() {
        rule.setContent { WishImage("content://invalid-uat-image/missing",
            Modifier.size(56.dp).testTag("image_slot")) }
        rule.waitUntil(5000) {
            rule.onAllNodesWithText("Product image").fetchSemanticsNodes().isNotEmpty()
        }
        assertCenteredPlaceholder()
    }

    @Test fun personalRowPassesPhotoToImageRenderer() {
        rule.setContent { MyPageWishRow(MyPageWish("one", "one", "Photo wish", "Voting", photo)) }
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        rule.onNodeWithText("IMG").assertDoesNotExist()
    }

    @Test fun reviewPassesPhotoToImageRenderer() {
        rule.setContent { PurchaseReviewScreen(PurchaseReviewProduct("Photo wish", "Buy 1", photo), onBack = {}) }
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        rule.onNodeWithText("IMG").assertDoesNotExist()
    }

    @Test fun revokedAccessRemovesImageNode() {
        var wish by mutableStateOf(MockFeedRepository().getWishes().first().copy(photoUriStrings = listOf(photo)))
        rule.setContent { WishThumbnail(wish, 56.dp) }
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        rule.runOnIdle { wish = wish.copy(isAccessible = false) }
        rule.onNodeWithContentDescription("Product image").assertDoesNotExist()
        rule.onNodeWithText("Product image").assertIsDisplayed()
    }
}
