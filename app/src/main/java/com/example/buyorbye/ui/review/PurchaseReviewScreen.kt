package com.example.buyorbye.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.example.buyorbye.data.review.PurchaseReviewInput
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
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
import com.example.buyorbye.ui.components.ConfirmationDialog
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.Inter
import kotlinx.coroutines.launch

private val Primary = Color(0xFF111827)
private val BackColor = Color(0xFF1F2937)
private val Secondary = Color(0xFF6B7280)
private val LabelColor = Color(0xFF374151)
private val Surface = Color(0xFFF9FAFB)
private val Border = Color(0xFFD1D5DB)
private val ImageBackground = Color(0xFFE5E7EB)
private val BoughtColor = Color(0xFFFF008C)
private val DidNotColor = Color.Black
private val StarColor = Color(0xFFF59E0B)

private enum class PurchaseChoice { Bought, DidNot }

@Composable
fun PurchaseReviewScreen(
    product: PurchaseReviewProduct,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initial: PurchaseReviewInput? = null,
    enabled: Boolean = true,
    message: String? = null,
    onSubmit: ((PurchaseReviewInput) -> Unit)? = null,
) {
    val initialChoice = initial?.let { if (it.bought) PurchaseChoice.Bought else PurchaseChoice.DidNot }
    var choice by rememberSaveable { mutableStateOf(initialChoice) }
    var rating by rememberSaveable { mutableFloatStateOf(initial?.rating ?: 0f) }
    var review by rememberSaveable { mutableStateOf(initial?.text.orEmpty()) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val requestBack = {
        if (!submitted && (choice != initialChoice || rating != (initial?.rating ?: 0f) || review != initial?.text.orEmpty())) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(onBack = requestBack)
    if (showDiscardDialog) {
        ConfirmationDialog(
            title = "Discard review?",
            message = "Your review changes will be lost.",
            cancelLabel = "Keep editing",
            confirmLabel = "Discard",
            onCancel = { showDiscardDialog = false },
            onConfirm = { showDiscardDialog = false; onBack() },
            dialogTag = "review_discard_dialog",
            cancelTag = "review_discard_cancel",
            confirmTag = "review_discard_confirm",
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.White,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            ReviewTopBar(requestBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(horizontal = 16.dp, vertical = 8.dp))
                    .testTag("review_content"),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProductSummary(product)
                message?.let { Text(it, color = Secondary) }
                PurchaseChoiceSection(choice, enabled = enabled && !submitted, onChoice = { choice = it })
                if (choice == PurchaseChoice.Bought) {
                    SatisfactionSection(rating, enabled = enabled && !submitted, onRating = { rating = it.toFloat() })
                    ReviewInput(review, enabled = enabled && !submitted, onReviewChange = { value -> review = value.limitCodePoints(200) })
                }
                SubmitButton(enabled = enabled && !submitted) {
                    val message = when {
                        choice == null -> "Choose whether you bought it."
                        choice == PurchaseChoice.Bought && rating !in 1f..5f -> "Select a satisfaction rating."
                        choice == PurchaseChoice.Bought && review.isBlank() -> "Write a review."
                        choice == PurchaseChoice.Bought && review.codePointCount(0, review.length) > 200 ->
                            "Shorten your review to 200 characters."
                        onSubmit != null -> {
                            val bought = choice == PurchaseChoice.Bought
                            onSubmit(PurchaseReviewInput(bought, if (bought) rating else 0f,
                                if (bought) review.trim() else ""))
                            focusManager.clearFocus()
                            null
                        }
                        else -> {
                            submitted = true
                            focusManager.clearFocus()
                            "Review submitted."
                        }
                    }
                    if (message != null) scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(message)
                    }
                }
            }
        }
    }
}

private fun String.limitCodePoints(max: Int): String =
    if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))

@Composable
private fun ReviewTopBar(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(48.dp)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" }
                .testTag("review_back"),
            contentAlignment = Alignment.Center,
        ) {
            Text("←", color = BackColor, style = reviewStyle(20, FontWeight.Medium))
        }
        Text("Review", color = Primary, style = reviewStyle(18, FontWeight.Bold))
    }
}

@Composable
private fun ProductSummary(product: PurchaseReviewProduct) {
    Row(
        modifier = Modifier.fillMaxWidth().height(80.dp)
            .background(Surface, RoundedCornerShape(12.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(56.dp).background(ImageBackground, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("IMG", color = Secondary, style = reviewStyle(12, FontWeight.Medium))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(product.name, color = Primary, style = reviewStyle(14, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(product.result, color = Secondary, style = reviewStyle(12, FontWeight.Normal))
        }
    }
}

@Composable
private fun PurchaseChoiceSection(choice: PurchaseChoice?, enabled: Boolean, onChoice: (PurchaseChoice) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Did you buy it?", color = LabelColor, style = reviewStyle(13, FontWeight.Medium))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceButton("Bought it", PurchaseChoice.Bought, choice == PurchaseChoice.Bought, BoughtColor, Modifier.weight(1f), enabled, onChoice)
            ChoiceButton("Didn't", PurchaseChoice.DidNot, choice == PurchaseChoice.DidNot, DidNotColor, Modifier.weight(1f), enabled, onChoice)
        }
    }
}

@Composable
private fun ChoiceButton(
    label: String,
    value: PurchaseChoice,
    selected: Boolean,
    selectedColor: Color,
    modifier: Modifier,
    enabled: Boolean,
    onChoice: (PurchaseChoice) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier.height(32.dp)
            .background(if (selected) selectedColor else Color.White, shape)
            .border(1.dp, if (selected) selectedColor else Border, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onChoice(value) })
            .testTag("review_choice_${value.name}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Color.White else LabelColor, style = reviewStyle(13, FontWeight.Medium))
    }
}

@Composable
private fun SatisfactionSection(rating: Float, enabled: Boolean, onRating: (Int) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().height(93.dp)
            .background(Surface, RoundedCornerShape(12.dp)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Satisfaction", color = LabelColor, style = reviewStyle(13, FontWeight.Medium))
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (score in 1..5) {
                Box(
                    modifier = Modifier.size(36.dp)
                        .selectable(selected = rating == score.toFloat(), enabled = enabled, role = Role.RadioButton, onClick = { onRating(score) })
                        .testTag("review_star_$score"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (score <= rating) "★" else "☆", color = if (score <= rating) StarColor else Secondary, style = reviewStyle(28, FontWeight.Normal))
                }
            }
        }
        val ratingLabel = if (rating == rating.toInt().toFloat()) rating.toInt().toString() else rating.toString()
        Text("$ratingLabel / 5", color = Secondary, style = reviewStyle(12, FontWeight.Normal))
    }
}

@Composable
private fun ReviewInput(value: String, enabled: Boolean, onReviewChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("One-line review", color = LabelColor, style = reviewStyle(12, FontWeight.Medium))
        BasicTextField(
            value = value,
            onValueChange = onReviewChange,
            enabled = enabled,
            singleLine = false,
            textStyle = reviewStyle(14, FontWeight.Normal).copy(color = Primary),
            keyboardOptions = KeyboardOptions.Default,
            modifier = Modifier.fillMaxWidth().height(90.dp).testTag("review_input")
                .semantics { contentDescription = "One-line review input" },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(Surface, RoundedCornerShape(10.dp))
                        .border(1.dp, Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.TopStart,
                ) {
                    if (value.isEmpty()) Text("Share how you feel after buying", color = Secondary, style = reviewStyle(14, FontWeight.Normal))
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun SubmitButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(46.dp)
            .background(Primary, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag("review_submit"),
        contentAlignment = Alignment.Center,
    ) {
        Text("Submit review", color = Color.White, style = reviewStyle(15, FontWeight.Medium))
    }
}

private fun reviewStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontSize = size.sp,
    fontWeight = weight,
)

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun PurchaseReviewPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        PurchaseReviewScreen(PurchaseReviewMockData.product, onBack = {})
    }
}
