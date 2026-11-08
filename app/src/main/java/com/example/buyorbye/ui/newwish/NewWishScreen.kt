package com.example.buyorbye.ui.newwish

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.CreateWishRequest
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.ui.theme.Inter
import java.time.Clock
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NewWishText = Color(0xFF111827)
private val NewWishLabel = Color(0xFF1F2937)
private val NewWishSecondary = Color(0xFF6B7280)
private val NewWishBorder = Color(0xFFD1D5DB)
private val NewWishInputBackground = Color(0xFFF9FAFB)
private val NewWishUnselected = Color(0xFFF3F4F6)
private val NewWishPhotoBorder = Color(0xFF9CA3AF)
private val NewWishPink = Color(0xFFFFE5F3)

@Composable
fun NewWishRoute(
    onBack: () -> Unit,
    onCreateWish: (CreateWishRequest) -> Wish,
    onWishCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NewWishViewModel = viewModel(factory = NewWishViewModel.Factory),
    clock: Clock = Clock.systemDefaultZone(),
    zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showEndTimeScreen by rememberSaveable { mutableStateOf(false) }
    val currentOnCreateWish by rememberUpdatedState(onCreateWish)
    val currentOnWishCreated by rememberUpdatedState(onWishCreated)
    val currentOnBack by rememberUpdatedState(onBack)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        viewModel.onPhotosSelected(uris.map(Uri::toString))
    }

    fun requestFormBack() {
        if (uiState.isDirty) showDiscardDialog = true else {
            viewModel.reset()
            currentOnBack()
        }
    }

    BackHandler {
        if (showEndTimeScreen) showEndTimeScreen = false else requestFormBack()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NewWishEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is NewWishEvent.Submit -> {
                    runCatching { currentOnCreateWish(event.request) }
                        .onSuccess { wish ->
                            viewModel.reset()
                            currentOnWishCreated(wish.id)
                        }
                        .onFailure {
                            viewModel.onSubmissionFailed("Could not create the wish.")
                        }
                }
            }
        }
    }

    if (showEndTimeScreen) {
        EndTimeRoute(
            confirmedEndTime = uiState.selectedEndTime,
            onBack = { showEndTimeScreen = false },
            onDone = { value ->
                viewModel.onEndTimeConfirmed(value)
                showEndTimeScreen = false
            },
            modifier = modifier,
            clock = clock,
            zoneId = zoneId,
            snackbarHostState = snackbarHostState,
        )
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = Color.White,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            NewWishScreen(
                uiState = uiState,
                onBack = ::requestFormBack,
                onAddPhotos = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onRemovePhoto = viewModel::onPhotoRemoved,
                onProductNameChange = viewModel::onProductNameChange,
                onPriceChange = viewModel::onPriceChange,
                onCategorySelected = viewModel::onCategorySelected,
                onDescriptionChange = viewModel::onDescriptionChange,
                onVisibilitySelected = viewModel::onVisibilitySelected,
                onNoEndTimeSelected = viewModel::onNoEndTimeSelected,
                onSetEndTimeSelected = { showEndTimeScreen = true },
                onPostWish = viewModel::submit,
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            )
        }
    }

    if (showDiscardDialog) {
        NewWishDiscardDialog(
            onCancel = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                viewModel.reset()
                currentOnBack()
            },
        )
    }
}

@Composable
private fun NewWishDiscardDialog(
    onCancel: () -> Unit,
    onDiscard: () -> Unit,
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("new_wish_discard_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.new_wish_discard_title),
                    color = NewWishText,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                    ),
                )
                Text(
                    text = stringResource(R.string.new_wish_discard_message),
                    color = NewWishSecondary,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("new_wish_discard_cancel"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NewWishBorder),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF374151),
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.cancel_action),
                            style = TextStyle(
                                fontFamily = Inter,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                            ),
                        )
                    }
                    Button(
                        onClick = onDiscard,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("new_wish_discard_confirm"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NewWishText,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.new_wish_discard_action),
                            style = TextStyle(
                                fontFamily = Inter,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewWishScreen(
    uiState: NewWishUiState,
    onBack: () -> Unit,
    onAddPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onProductNameChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onCategorySelected: (WishCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onVisibilitySelected: (FeedScope) -> Unit,
    onNoEndTimeSelected: () -> Unit,
    onSetEndTimeSelected: () -> Unit,
    onPostWish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val productFocus = remember { FocusRequester() }
    val priceFocus = remember { FocusRequester() }
    val descriptionFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(uiState.validationError) {
        when (uiState.validationError?.field) {
            NewWishField.ProductName -> productFocus.requestFocus()
            NewWishField.Price -> priceFocus.requestFocus()
            else -> Unit
        }
    }

    Column(modifier.fillMaxSize().background(Color.White).testTag("new_wish_screen")) {
        NewWishAppBar(title = stringResource(R.string.new_wish_title), onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PhotoSection(
                photoUris = uiState.selectedPhotoUris,
                enabled = !uiState.isSubmitting,
                onAddPhotos = onAddPhotos,
                onRemovePhoto = onRemovePhoto,
            )
            LabeledInput(
                label = stringResource(R.string.new_wish_product_name),
                value = uiState.productName,
                onValueChange = onProductNameChange,
                placeholder = stringResource(R.string.new_wish_product_name_placeholder),
                enabled = !uiState.isSubmitting,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { priceFocus.requestFocus() }),
                modifier = Modifier.focusRequester(productFocus).testTag("new_wish_product_name"),
            )
            LabeledInput(
                label = stringResource(R.string.new_wish_price),
                value = uiState.priceInput,
                onValueChange = onPriceChange,
                placeholder = stringResource(R.string.new_wish_price_placeholder),
                enabled = !uiState.isSubmitting,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { descriptionFocus.requestFocus() }),
                modifier = Modifier.focusRequester(priceFocus).testTag("new_wish_price"),
            )

            FieldLabel(stringResource(R.string.new_wish_category))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WishCategory.entries.forEach { category ->
                    SelectionChip(
                        text = category.newWishLabel(),
                        selected = uiState.category == category,
                        enabled = !uiState.isSubmitting,
                        onClick = { onCategorySelected(category) },
                        modifier = Modifier
                            .testTag("new_wish_category_${category.name}")
                            .semantics { contentDescription = "Category ${category.name}" },
                    )
                }
            }

            LabeledInput(
                label = stringResource(R.string.new_wish_description),
                value = uiState.description,
                onValueChange = onDescriptionChange,
                placeholder = stringResource(R.string.new_wish_description_placeholder),
                enabled = !uiState.isSubmitting,
                singleLine = false,
                minHeight = 56.dp,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.focusRequester(descriptionFocus).testTag("new_wish_description"),
            )

            FieldLabel(stringResource(R.string.new_wish_visibility))
            SegmentedRow(
                firstText = stringResource(R.string.scope_public),
                secondText = stringResource(R.string.new_wish_friends_only),
                firstSelected = uiState.visibility == FeedScope.Public,
                enabled = !uiState.isSubmitting,
                onFirst = { onVisibilitySelected(FeedScope.Public) },
                onSecond = { onVisibilitySelected(FeedScope.Friends) },
            )

            FieldLabel(stringResource(R.string.new_wish_end_time))
            SegmentedRow(
                firstText = stringResource(R.string.new_wish_no_end_time),
                secondText = stringResource(R.string.new_wish_set_end_time),
                firstSelected = uiState.endTimeMode == EndTimeMode.NoEndTime,
                enabled = !uiState.isSubmitting,
                onFirst = onNoEndTimeSelected,
                onSecond = onSetEndTimeSelected,
            )
            Text(
                text = if (uiState.endTimeMode == EndTimeMode.NoEndTime) {
                    stringResource(R.string.new_wish_no_end_explanation)
                } else {
                    uiState.selectedEndTime?.let { endTime ->
                        stringResource(R.string.new_wish_selected_end, formatEndTime(endTime))
                    } ?: stringResource(R.string.new_wish_set_end_time)
                },
                color = NewWishSecondary,
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NewWishPink, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(R.string.new_wish_points_title),
                    color = NewWishText,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
                )
                Text(
                    stringResource(R.string.new_wish_points_balance),
                    color = NewWishSecondary,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
                )
            }

            Button(
                onClick = onPostWish,
                enabled = !uiState.isSubmitting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Black,
                    contentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("new_wish_post"),
            ) {
                Text(
                    stringResource(R.string.new_wish_post),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp),
                )
            }
        }
    }
}

@Composable
internal fun NewWishAppBar(title: String, onBack: () -> Unit) {
    val backDescription = stringResource(R.string.back_action)
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = backDescription },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "←",
                color = NewWishText,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Normal,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                ),
            )
        }
        Text(
            title,
            color = NewWishText,
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp),
        )
    }
}

@Composable
private fun PhotoSection(
    photoUris: List<String>,
    enabled: Boolean,
    onAddPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
) {
    if (photoUris.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(12.dp))
                .drawBehind {
                    drawRoundRect(
                        color = NewWishPhotoBorder,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                        ),
                    )
                }
                .testTag("new_wish_add_photos")
                .clickable(enabled = enabled, role = Role.Button, onClick = onAddPhotos),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.new_wish_add_photos),
                    color = NewWishText,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
                )
                Text(
                    stringResource(R.string.new_wish_up_to_five),
                    color = NewWishSecondary,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            photoUris.forEachIndexed { index, uri ->
                Box(Modifier.size(76.dp)) {
                    AsyncImage(
                        model = uri,
                        contentDescription = stringResource(R.string.new_wish_photo_description, index + 1),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(28.dp)
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled) { onRemovePhoto(uri) }
                            .semantics {
                                role = Role.Button
                                contentDescription = "Remove photo ${index + 1}"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("×", color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            if (photoUris.size < 5) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .border(1.dp, NewWishPhotoBorder, RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled, role = Role.Button, onClick = onAddPhotos),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "+",
                        color = NewWishText,
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 24.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: androidx.compose.ui.unit.Dp = 43.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FieldLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = NewWishText,
                lineHeight = 18.sp,
            ),
            cursorBrush = Brush.verticalGradient(listOf(NewWishText, NewWishText)),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minHeight)
                        .background(NewWishInputBackground, RoundedCornerShape(10.dp))
                        .border(1.dp, NewWishBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            color = NewWishSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 18.sp),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        color = NewWishLabel,
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
    )
}

@Composable
private fun SelectionChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = if (selected) Color.White else NewWishSecondary,
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
        modifier = modifier
            .heightIn(min = 29.dp)
            .background(if (selected) NewWishText else Color.White, RoundedCornerShape(14.dp))
            .then(if (selected) Modifier else Modifier.border(1.dp, NewWishBorder, RoundedCornerShape(14.dp)))
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun SegmentedRow(
    firstText: String,
    secondText: String,
    firstSelected: Boolean,
    enabled: Boolean,
    onFirst: () -> Unit,
    onSecond: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Segment(firstText, firstSelected, enabled, onFirst, Modifier.weight(1f))
        Segment(secondText, !firstSelected, enabled, onSecond, Modifier.weight(1f))
    }
}

@Composable
private fun Segment(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .background(if (selected) NewWishText else NewWishUnselected, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.White else NewWishText,
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun WishCategory.newWishLabel(): String = stringResource(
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

private fun formatEndTime(instant: java.time.Instant): String =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · h:mm a", Locale.US)
        .withZone(ZoneId.systemDefault())
        .format(instant)
