package com.example.buyorbye.ui

import android.os.Bundle
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertTrue
import kotlin.math.roundToInt

/** Test-only, numeric/layout evidence for the explicitly approved C-3 diagnostics. */
internal fun c3Record(label: String, values: Map<String, Any?>) {
    val data = JSONObject().put("label", label)
    values.forEach { (key, value) -> data.put(key, value ?: JSONObject.NULL) }
    InstrumentationRegistry.getInstrumentation().sendStatus(2,
        Bundle().apply { putString("qa_observation", data.toString()) })
}

internal fun c3Screenshot(rule: ComposeContentTestRule, label: String) {
    val target = InstrumentationRegistry.getInstrumentation().targetContext
    val file = java.io.File.createTempFile("qa-c3-$label-", ".png", target.cacheDir)
    val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    InstrumentationRegistry.getInstrumentation().sendStatus(2,
        Bundle().apply { putString("qa_screenshot_path", file.absolutePath) })
}

internal fun c3LikeBounds(node: SemanticsNodeInteraction, label: String) {
    val n = node.fetchSemanticsNode()
    val density = n.layoutInfo.density
    c3Record(label, mapOf(
        "density" to density.density, "fontScale" to density.fontScale,
        "deviceDensityDpi" to InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.densityDpi,
        "requiredDp" to 48, "requiredRoundPx" to with(density) { 48.dp.roundToPx() },
        "semanticsClippedPx" to n.boundsInRoot.toString(),
        "unclippedPositionPx" to n.positionInRoot.toString(), "unclippedSizePx" to n.size.toString(),
        "unclippedDp" to node.getUnclippedBoundsInRoot().toString(),
        "touchBoundsPx" to n.touchBoundsInRoot.toString(),
        "layoutSizePx" to "${n.layoutInfo.width}x${n.layoutInfo.height}",
        "parentMeasuredPx" to "${n.layoutInfo.parentInfo?.width}x${n.layoutInfo.parentInfo?.height}",
        "viewMinimumTouchDp" to n.layoutInfo.viewConfiguration.minimumTouchTargetSize.toString()
    ))
}

/** Same pixel conversion as layout, plus physical corner taps inside the reported touch region. */
internal fun c3CheckLikeTouch(rule: ComposeContentTestRule, node: SemanticsNodeInteraction,
    initiallySelected: Boolean = false, afterClick: () -> Unit = {}) {
    val n = node.fetchSemanticsNode()
    val required = with(n.layoutInfo.density) { 48.dp.roundToPx() }
    assertTrue(n.size.width >= required && n.size.height >= required)
    assertTrue(n.boundsInRoot.width.roundToInt() >= required && n.boundsInRoot.height.roundToInt() >= required)
    val touch = n.touchBoundsInRoot
    assertTrue(touch.width.roundToInt() >= required && touch.height.roundToInt() >= required)
    val points = listOf(Offset(touch.left + .5f, touch.top + .5f),
        Offset(touch.right - .5f, touch.top + .5f),
        Offset(touch.left + .5f, touch.bottom - .5f),
        Offset(touch.right - .5f, touch.bottom - .5f))
    points.forEachIndexed { index, point ->
        rule.onRoot().performTouchInput { click(point) }
        if (initiallySelected.xor(index % 2 == 0)) node.assertIsSelected() else node.assertIsNotSelected()
        afterClick()
    }
    c3Record("like-corner-hit-results", mapOf("pointsPx" to points.toString(), "hits" to 4,
        "requiredRoundPx" to required, "restoredInitialSelection" to true))
}
