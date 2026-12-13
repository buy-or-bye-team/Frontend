package com.example.buyorbye.ui.my

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.platform.app.InstrumentationRegistry
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.review.PurchaseReviewProduct
import com.example.buyorbye.ui.review.PurchaseReviewScreen
import org.junit.Rule
import org.junit.Test

class WishImageUatTest {
    private fun observeImage(label: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = android.net.Uri.parse(photo)
        val resourceId = context.resources.getIdentifier("ic_signup_default_avatar", "drawable", context.packageName)
        val readable = runCatching { context.contentResolver.openInputStream(uri)?.use { it.read() >= 0 } }.getOrDefault(false)
        val result = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            coil3.SingletonImageLoader.get(context).execute(coil3.request.ImageRequest.Builder(context).data(photo).build())
        }
        val image = rule.onAllNodesWithContentDescription("Product image").fetchSemanticsNodes()
        com.example.buyorbye.ui.c3Record(label, mapOf("model" to photo, "resourceId" to resourceId,
            "resourceReadable" to readable, "coilResult" to result.javaClass.simpleName,
            "coilError" to (result as? coil3.request.ErrorResult)?.throwable?.toString(),
            "imageNodeCount" to image.size, "imageBoundsPx" to image.firstOrNull()?.boundsInRoot?.toString(),
            "placeholderCount" to rule.onAllNodesWithText("Product image").fetchSemanticsNodes().size))
        org.junit.Assert.assertTrue("Same local drawable must decode", result is coil3.request.SuccessResult)
        rule.waitUntil(5_000) {
            runCatching { rule.onNodeWithContentDescription("Product image").isDisplayed() }.getOrDefault(false)
        }
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        com.example.buyorbye.ui.c3Record("image-visible", mapOf(
            "boundsPx" to rule.onNodeWithContentDescription("Product image").fetchSemanticsNode().boundsInRoot.toString(),
            "model" to photo, "decoded" to true))
        com.example.buyorbye.ui.c3Screenshot(rule, label)
    }
    @get:Rule val rule = createComposeRule()

    private val photo: String get() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Same drawable as before. Coil 3 requires a numeric android.resource path;
        // the former /drawable/name URI was readable by ContentResolver but rejected by Coil.
        val id = context.resources.getIdentifier("ic_signup_default_avatar", "drawable", context.packageName)
        org.junit.Assert.assertTrue(id != 0)
        return "android.resource://${context.packageName}/$id"
    }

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
        observeImage("personalRowPassesPhotoToImageRenderer")
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        rule.onNodeWithText("IMG").assertDoesNotExist()
    }

    @Test fun reviewPassesPhotoToImageRenderer() {
        rule.setContent { PurchaseReviewScreen(PurchaseReviewProduct("Photo wish", "Buy 1", photo), onBack = {}) }
        observeImage("reviewPassesPhotoToImageRenderer")
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        rule.onNodeWithText("IMG").assertDoesNotExist()
    }

    @Test fun revokedAccessRemovesImageNode() {
        var wish by mutableStateOf(MockFeedRepository().getWishes().first().copy(photoUriStrings = listOf(photo)))
        rule.setContent { WishThumbnail(wish, 56.dp) }
        observeImage("revokedAccessRemovesImageNode")
        rule.onNodeWithContentDescription("Product image").assertIsDisplayed()
        rule.runOnIdle { wish = wish.copy(isAccessible = false) }
        rule.onNodeWithContentDescription("Product image").assertDoesNotExist()
        rule.onNodeWithText("Product image").assertIsDisplayed()
    }
}
