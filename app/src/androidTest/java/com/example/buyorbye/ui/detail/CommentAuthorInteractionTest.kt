package com.example.buyorbye.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.buyorbye.data.feed.WishComment
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.MockCommentRepository
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CommentAuthorInteractionTest {
    /** The explicit baseline argument measures the previous APK; final candidates default to 32dp. */
    @Test fun avatarVisualAndExpandedTouchBoundsKeepTextAndNeighborTargetsIndependent() {
        val expectedDp = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            .getString("qa_avatar_layout_dp", "32").toFloat()
        val targets = mutableListOf<String>()
        var edits = 0
        rule.setContent { BuyOrByeTheme {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier
                    .background(androidx.compose.ui.graphics.Color.White)
                    .fillMaxWidth().padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
            ) {
                repeat(2) { index ->
                    CommentItem(WishComment("visual$index", "wish", "author$index",
                        if (index == 0) "Short body" else "A longer comment preserves natural wrapping while the author and avatar keep their independent touch targets. ".repeat(3),
                        true, authorUserId = "visual-uid-$index"), { edits++ }, {},
                        onAuthorClick = { targets += it })
                }
            }
        } }
        val density = rule.density.density
        fun near(actual: Float, expected: Float) = org.junit.Assert.assertTrue(
            "actual=$actual expected=$expected px", kotlin.math.abs(actual - expected) <= 1.1f)
        fun bounds(tag: String): androidx.compose.ui.geometry.Rect {
            val node = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            val box = androidx.compose.ui.geometry.Rect(node.positionInRoot,
                androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
            com.example.buyorbye.ui.c3Record(tag, mapOf("density" to density,
                "fontScale" to rule.density.fontScale,
                "layoutPx" to listOf(box.left, box.top, box.right, box.bottom),
                "touchPx" to listOf(node.touchBoundsInRoot.left, node.touchBoundsInRoot.top,
                    node.touchBoundsInRoot.right, node.touchBoundsInRoot.bottom)))
            return box
        }
        com.example.buyorbye.ui.c3Screenshot(rule, "avatar-layout-${expectedDp.toInt()}")
        repeat(2) { index ->
            val avatar = rule.onNodeWithTag("comment_author_avatar_visual$index")
            val a = bounds("comment_author_avatar_visual$index")
            val name = bounds("comment_author_name_visual$index")
            val body = bounds("comment_body_visual$index")
            val row = bounds("detail_comment_visual$index")
            bounds("comment_menu_visual$index")
            near(a.width, expectedDp * density); near(a.height, expectedDp * density)
            near(name.left - a.left, (if (expectedDp == 48f) 50f else 42f) * density)
            near(body.left, name.left); near(body.top - name.bottom, 2f * density)
            org.junit.Assert.assertTrue(row.height >= 48f * density - 1f)
            val touch = avatar.fetchSemanticsNode().touchBoundsInRoot
            org.junit.Assert.assertTrue(touch.width >= 48f * density - 1f)
            org.junit.Assert.assertTrue(touch.height >= 48f * density - 1f)
            org.junit.Assert.assertTrue("Avatar touch must end before name", touch.right < name.left)
            val bitmap = avatar.captureToImage().asAndroidBitmap()
            var left = bitmap.width; var top = bitmap.height; var right = -1; var bottom = -1
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (android.graphics.Color.red(pixel) == 209 && android.graphics.Color.green(pixel) == 213 &&
                    android.graphics.Color.blue(pixel) == 219) {
                    left = minOf(left, x); top = minOf(top, y); right = maxOf(right, x); bottom = maxOf(bottom, y)
                }
            }
            near((right - left + 1).toFloat(), 32f * density)
            near((bottom - top + 1).toFloat(), 32f * density)
            com.example.buyorbye.ui.c3Record("avatar-pixel-frame-$index", mapOf(
                "grayImagePx" to listOf(left, top, right + 1, bottom + 1),
                "capturePx" to listOf(bitmap.width, bitmap.height), "expandedCornerHits" to 4,
                "pixelSamplingBeforeInput" to true))
            val points = listOf(Offset(touch.left + 1f, touch.top + 1f),
                Offset(touch.right - 1f, touch.top + 1f),
                Offset(touch.left + 1f, touch.bottom - 1f),
                Offset(touch.right - 1f, touch.bottom - 1f))
            points.forEach { point -> rule.onRoot().performTouchInput { click(point) } }
            rule.onNodeWithTag("comment_author_name_visual$index").performTouchInput { click(center) }
            rule.onNodeWithTag("comment_body_visual$index").assert(!hasClickAction())
                .performTouchInput { click(Offset(width / 2f, 1f)) }
            rule.runOnIdle { assertEquals(List((index + 1) * 5) { "visual-uid-${it / 5}" }, targets) }

        }
        rule.onNodeWithTag("comment_menu_visual0").performTouchInput { click(center) }
        rule.onNodeWithTag("comment_edit_visual0").performClick()
        rule.runOnIdle { assertEquals(1, edits); assertEquals(10, targets.size) }
    }

    @get:Rule val rule = createComposeRule()
    @Test fun adjacentRowsKeepCompactVisualGapAndIndependentPointerTargetsAtLargeFontScale() {
        val targets = mutableListOf<String>()
        rule.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 2f)
            ) { BuyOrByeTheme {
                Column {
                    repeat(2) { index ->
                        CommentItem(WishComment("large$index", "wish", "author$index", "Body $index", true,
                            authorUserId = "uid$index"), {}, {}, onAuthorClick = { targets += it })
                    }
                }
            } }
        }
        repeat(2) { index ->
            val name = rule.onNodeWithTag("comment_author_name_large$index")
            val body = rule.onNodeWithTag("comment_body_large$index")
            val n = name.getUnclippedBoundsInRoot(); val b = body.getUnclippedBoundsInRoot()
            org.junit.Assert.assertTrue(kotlin.math.abs((b.top - n.bottom - 2.dp).value) < 1f)
            name.assertHasClickAction().performTouchInput { click(center) }
            rule.onNodeWithTag("comment_author_avatar_large$index").assertHasClickAction()
                .performTouchInput { click(center) }
            body.assert(!hasClickAction()).performTouchInput { click(Offset(width / 2f, 1f)) }
            rule.onNodeWithTag("comment_menu_large$index").assertHasClickAction()
        }
        rule.runOnIdle { assertEquals(listOf("uid0", "uid0", "uid1", "uid1"), targets) }
    }
    @Test fun realDetailRowsUsePointerTargetsWithoutMakingBodyClickable() {
        val wish = MockFeedRepository().getWishes().first()
        val rows = MockCommentRepository().getVisibleComments(wish.id)
        val targets = mutableListOf<String>()
        rule.setContent { BuyOrByeTheme {
            WishDetailRoute(WishDetailUiState(wish, rows, java.time.Instant.now()), {}, {}, { false },
                onCommentAuthorClick = { targets += it }, onWishAuthorClick = null)
        } }
        val name = rule.onNodeWithTag("comment_author_name_airpods-jisoo").performScrollTo()
        name.assertWidthIsAtLeast(48.dp)
        val nameBounds = name.getUnclippedBoundsInRoot()
        val bodyBounds = rule.onNodeWithTag("comment_body_airpods-jisoo").getUnclippedBoundsInRoot()
        org.junit.Assert.assertTrue("Visual line must not retain a 32dp floor", (nameBounds.bottom - nameBounds.top) < 32.dp * rule.density.fontScale)
        org.junit.Assert.assertTrue(kotlin.math.abs((bodyBounds.top - nameBounds.bottom - 2.dp).value) < 1f)
        name.performTouchInput { click(Offset(2f, 2f)) }
        val avatar = rule.onNodeWithTag("comment_author_avatar_airpods-theo").performScrollTo()
        avatar.assertWidthIsEqualTo(32.dp).assertHeightIsEqualTo(32.dp)
        val touch = avatar.fetchSemanticsNode().touchBoundsInRoot
        org.junit.Assert.assertTrue(touch.width >= 48f * rule.density.density - 1f)
        org.junit.Assert.assertTrue(touch.height >= 48f * rule.density.density - 1f)
        com.example.buyorbye.ui.c3LikeBounds(avatar, "real-detail-avatar-layout-and-touch")
        avatar.performTouchInput { click(center) }
        rule.onNodeWithTag("comment_body_airpods-theo").performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(listOf("jisoo", "theo"), targets) }
    }
    @Test fun nicknameAndAvatarSendUidWhileBodyAndEditMenuStayIndependent() {
        val targets = mutableListOf<String>(); var edits = 0; var deletes = 0
        val comment = WishComment("c", "wish", "duplicate nickname", "Comment body stays independent", true,
            authorUserId = "exact-author-uid")
        rule.setContent { BuyOrByeTheme {
            CommentItem(comment, { edits++ }, { deletes++ }, onAuthorClick = { targets += it })
        } }
        rule.onNodeWithTag("comment_author_name_c").performClick()
        rule.onNodeWithTag("comment_author_avatar_c").performClick()
        rule.runOnIdle { assertEquals(listOf("exact-author-uid", "exact-author-uid"), targets) }
        rule.onNodeWithTag("comment_body_c").assert(!hasClickAction()).performTouchInput { click() }
        rule.onNodeWithTag("comment_menu_c").performClick()
        rule.onNodeWithTag("comment_edit_c").performClick()
        rule.onNodeWithTag("comment_menu_c").performClick()
        rule.onNodeWithTag("comment_delete_c").performClick()
        rule.runOnIdle { assertEquals(2, targets.size); assertEquals(1, edits); assertEquals(1, deletes) }
    }
    @Test fun missingAndInvalidUidNeverFallBackToMatchingNickname() {
        rule.setContent { BuyOrByeTheme {
            Column {
                listOf(null, "bad/id", " ").forEachIndexed { index, uid ->
                    CommentItem(WishComment("c$index", "wish", "mina", "body", authorUserId = uid), {}, {},
                        onAuthorClick = { error("Invalid UID must not navigate") })
                }
            }
        } }
        repeat(3) { index ->
            rule.onNodeWithTag("comment_author_name_c$index").assert(!hasClickAction())
            rule.onNodeWithTag("comment_author_avatar_c$index").assert(!hasClickAction())
            rule.onNodeWithTag("comment_body_c$index").assert(!hasClickAction())
        }
    }
    @Test fun firebaseWrapperUidOverridesAnyMockMetadataOnTheCommonComment() {
        var target: String? = null
        rule.setContent { BuyOrByeTheme {
            CommentItem(WishComment("c", "wish", "mina", "body", authorUserId = "wrong-mock-id"), {}, {},
                authorUserId = "firebase-wrapper-uid", onAuthorClick = { target = it })
        } }
        rule.onNodeWithTag("comment_author_name_c").performClick()
        rule.runOnIdle { assertEquals("firebase-wrapper-uid", target) }
    }
}
