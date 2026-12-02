package com.example.buyorbye.ui.detail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.read.CommentReadState
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadMetadata
import com.example.buyorbye.ui.home.MockViewerId
import com.example.buyorbye.ui.home.WishCard
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant

/** Compiled here; execution requires a separately approved instrumented-test session. */
class SharedDetailRevisionTest {
    @get:Rule val rule = createComposeRule()
    private val now = Instant.now()

    private fun assertOwnerButtons(calls: () -> Int) {
        for (tag in listOf("detail_vote_buy", "detail_vote_bye")) {
            val node = rule.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled()
            val pixels = node.captureToImage().toPixelMap()
            assertEquals(Color(0xFFFFE5F3).toArgb(), pixels[pixels.width / 2, pixels.height / 8].toArgb())
            node.performTouchInput { click() }
        }
        rule.runOnIdle { assertEquals(0, calls()) }
    }

    @Test fun mockOwnerButtonsKeepDisabledBehaviorWithPalePinkBackground() {
        val wish = MockFeedRepository().getWishes().first().copy(authorUserId = MockViewerId)
        var calls = 0
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishDetailScreen(WishDetailUiState(wish, emptyList(), now), "", {}, { false }, {}, { calls++ }, onWishAuthorClick = null)
            }
        }
        assertOwnerButtons { calls }
    }

    @Test fun firebaseOwnerColorDoesNotSpreadToOtherDisabledReasons() {
        val wish = MockFeedRepository().getWishes().first().copy(authorUserId = "owner")
        var owner by mutableStateOf(true)
        var calls = 0
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                FirebaseWishDetailContent(
                    WishReadItem(wish, WishReadMetadata(null, 0, false, wish.purchaseStatus, null, null, null, null)),
                    CommentReadState.Content(emptyList(), 0), onBack = {}, onLogout = {}, onRetryComments = {},
                    isOwner = owner, voteEnabled = false, onVote = { calls++ },
                 onWishAuthorClick = null)
            }
        }
        assertOwnerButtons { calls }
        rule.runOnIdle { owner = false }
        val node = rule.onNodeWithTag("detail_vote_buy").performScrollTo().assertIsNotEnabled()
        val pixels = node.captureToImage().toPixelMap()
        assertNotEquals(Color(0xFFFFE5F3).toArgb(), pixels[pixels.width / 2, pixels.height / 8].toArgb())
        node.performTouchInput { click() }
        rule.runOnIdle { assertEquals(0, calls) }
    }

    private fun borderedSquare(): String {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(android.graphics.Color.RED)
            drawRect(20f, 20f, 180f, 180f, Paint().apply { color = android.graphics.Color.BLUE })
        }
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "fit-square.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return android.net.Uri.fromFile(file).toString()
    }

    private fun assertWholeSquare(tag: String) {
        rule.waitUntil(5000) {
            val pixels = rule.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().toPixelMap()
            val center = pixels[pixels.width / 2, pixels.height / 2]
            // borderedSquare() draws a BLUE center; the gray placeholder also has high blue.
            center.blue > 0.9f && center.red < 0.1f && center.green < 0.1f
        }
        val pixels = rule.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().toPixelMap()
        // A square fitted into a wide frame retains both original horizontal red borders.
        for (y in listOf(pixels.height / 20, pixels.height * 19 / 20)) {
            val color = pixels[pixels.width / 2, y]
            assertTrue(color.red > 0.9f && color.blue < 0.1f)
        }
    }

    @Test fun homeKeepsItsFrameAndDisplaysBothEdgesOfSquarePhoto() {
        val wish = MockFeedRepository().getWishes().first().copy(photoUriStrings = listOf(borderedSquare()))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishCard(wish, now, onClick = {}, onVote = {}, modifier = Modifier.width(360.dp))
            }
        }
        rule.onNodeWithTag("wish_image_${wish.id}", useUnmergedTree = true).assertHeightIsEqualTo(110.dp)
        assertWholeSquare("wish_image_${wish.id}")
    }

    @Test fun detailExpandsItsFrameWithoutCroppingSquarePhoto() {
        val wish = MockFeedRepository().getWishes().first().copy(photoUriStrings = listOf(borderedSquare()))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishDetailScreen(WishDetailUiState(wish, emptyList(), now), "", {}, { false }, {}, {},
                    modifier = Modifier.width(360.dp), onWishAuthorClick = null)
            }
        }
        val image = rule.onNodeWithTag("detail_product_image", useUnmergedTree = true)
        val bounds = image.getUnclippedBoundsInRoot()
        val expectedHeight = ((bounds.right - bounds.left) * 0.75f).coerceIn(180.dp, 320.dp)
        image.assertHeightIsEqualTo(expectedHeight)
        assertWholeSquare("detail_product_image")
    }
}
