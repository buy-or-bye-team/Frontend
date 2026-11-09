package com.example.buyorbye.ui.signup

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.buyorbye.R
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.Inter
import kotlinx.coroutines.launch

private val ScreenBackground = Color(0xFFFFFFFF)
private val PrimaryText = Color(0xFF111827)
private val BackArrowColor = Color(0xFF1F2937)
private val LabelColor = Color(0xFF374151)
private val InputBackground = Color(0xFFF9FAFB)
private val BorderColor = Color(0xFFD1D5DB)
private val PlaceholderColor = Color(0xFF9CA3AF)
private val SecondaryText = Color(0xFF6B7280)
private val AccentColor = Color(0xFF4F46E5)
private val TipBackground = Color(0xFFFFE5F3)
private val FeedbackErrorColor = Color(0xFFB91C1C)
private val FeedbackSuccessColor = Color(0xFF15803D)

@Composable
fun SignUpRoute(
    onBack: () -> Unit,
    onSignUpSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SignUpViewModel = viewModel(factory = SignUpViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnSignUpSuccess by rememberUpdatedState(onSignUpSuccess)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.onPhotoSelected(uri)
        }
    }

    val handleBack = {
        viewModel.reset()
        currentOnBack()
    }

    BackHandler(onBack = handleBack)

    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is SignUpEvent.ShowMessage -> launch {
                        snackbarHostState.showSnackbar(event.message)
                    }
                    SignUpEvent.SignUpSucceeded -> currentOnSignUpSuccess()
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        SignUpScreen(
            uiState = uiState,
            onBack = handleBack,
            onAddPhotoClick = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onNicknameChange = viewModel::onNicknameChange,
            onNicknameCheck = viewModel::checkNickname,
            onEmailChange = viewModel::onEmailChange,
            onPasswordChange = viewModel::onPasswordChange,
            onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
            onPasswordVisibilityChange = viewModel::onPasswordVisibilityChange,
            onConfirmPasswordVisibilityChange = viewModel::onConfirmPasswordVisibilityChange,
            onCreateAccountClick = viewModel::submitSignUp,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        )
    }
}

@Composable
fun SignUpScreen(
    uiState: SignUpUiState,
    onBack: () -> Unit,
    onAddPhotoClick: () -> Unit,
    onNicknameChange: (String) -> Unit,
    onNicknameCheck: () -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onPasswordVisibilityChange: () -> Unit,
    onConfirmPasswordVisibilityChange: () -> Unit,
    onCreateAccountClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val nicknameFeedback = uiState.nicknameError ?: when (uiState.nicknameCheckStatus) {
        NicknameCheckStatus.Checking -> SignUpViewModel.NICKNAME_CHECKING_MESSAGE
        NicknameCheckStatus.Available -> SignUpViewModel.NICKNAME_AVAILABLE_MESSAGE
        NicknameCheckStatus.Unavailable -> SignUpViewModel.NICKNAME_UNAVAILABLE_MESSAGE
        NicknameCheckStatus.NotChecked, NicknameCheckStatus.Error -> null
    }
    val nicknameFeedbackColor = when {
        uiState.nicknameError != null -> FeedbackErrorColor
        uiState.nicknameCheckStatus == NicknameCheckStatus.Available -> FeedbackSuccessColor
        uiState.nicknameCheckStatus == NicknameCheckStatus.Unavailable -> FeedbackErrorColor
        else -> SecondaryText
    }
    val emailFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }
    val confirmPasswordFocusRequester = remember { FocusRequester() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBackground),
    ) {
        SignUpAppBar(onBack = onBack)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProfilePhotoPicker(
                    photoUri = uiState.photoUri,
                    enabled = !uiState.isLoading,
                    onAddPhotoClick = onAddPhotoClick,
                )

                NicknameInputRow(
                    value = uiState.nickname,
                    onValueChange = onNicknameChange,
                    enabled = !uiState.isLoading,
                    checkEnabled = !uiState.isLoading &&
                        uiState.nicknameCheckStatus != NicknameCheckStatus.Checking,
                    feedbackMessage = nicknameFeedback,
                    feedbackColor = nicknameFeedbackColor,
                    onCheckClick = onNicknameCheck,
                    keyboardActions = KeyboardActions(
                        onNext = { emailFocusRequester.requestFocus() },
                    ),
                )

                SignUpTextField(
                    label = stringResource(R.string.email_label),
                    placeholder = stringResource(R.string.email_placeholder),
                    value = uiState.email,
                    onValueChange = onEmailChange,
                    enabled = !uiState.isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { passwordFocusRequester.requestFocus() },
                    ),
                    focusRequester = emailFocusRequester,
                    feedbackMessage = uiState.emailError,
                    feedbackTag = "email_feedback",
                )

                SignUpTextField(
                    label = stringResource(R.string.password_label),
                    placeholder = stringResource(R.string.signup_password_placeholder),
                    value = uiState.password,
                    onValueChange = onPasswordChange,
                    enabled = !uiState.isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { confirmPasswordFocusRequester.requestFocus() },
                    ),
                    focusRequester = passwordFocusRequester,
                    isPassword = true,
                    isPasswordVisible = uiState.isPasswordVisible,
                    onPasswordVisibilityChange = onPasswordVisibilityChange,
                    visibilityTagPrefix = "signup_password",
                    feedbackMessage = uiState.passwordError,
                    feedbackTag = "password_feedback",
                )

                SignUpTextField(
                    label = stringResource(R.string.confirm_password_label),
                    placeholder = stringResource(R.string.confirm_password_placeholder),
                    value = uiState.confirmPassword,
                    onValueChange = onConfirmPasswordChange,
                    enabled = !uiState.isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onCreateAccountClick()
                        },
                    ),
                    focusRequester = confirmPasswordFocusRequester,
                    isPassword = true,
                    isPasswordVisible = uiState.isConfirmPasswordVisible,
                    onPasswordVisibilityChange = onConfirmPasswordVisibilityChange,
                    visibilityTagPrefix = "signup_confirm_password",
                    feedbackMessage = uiState.confirmPasswordError,
                    feedbackTag = "confirm_password_feedback",
                )

                SignUpTip()

                CreateAccountButton(
                    enabled = !uiState.isLoading,
                    onClick = {
                        focusManager.clearFocus()
                        onCreateAccountClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun SignUpAppBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    role = Role.Button,
                    onClick = onBack,
                )
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "←",
                color = BackArrowColor,
                style = TextStyle(
                    fontFamily = Inter,
                    fontWeight = FontWeight.Normal,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                ),
            )
        }

        Text(
            text = stringResource(R.string.signup_title),
            color = PrimaryText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 22.sp,
            ),
        )
    }
}

@Composable
private fun ProfilePhotoPicker(
    photoUri: Uri?,
    enabled: Boolean,
    onAddPhotoClick: () -> Unit,
) {
    val avatarPainter = painterResource(R.drawable.ic_signup_default_avatar)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (photoUri == null) {
            Image(
                painter = avatarPainter,
                contentDescription = stringResource(R.string.profile_photo_description),
                modifier = Modifier.size(96.dp),
            )
        } else {
            AsyncImage(
                model = photoUri,
                contentDescription = stringResource(R.string.profile_photo_description),
                placeholder = avatarPainter,
                error = avatarPainter,
                fallback = avatarPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape),
            )
        }

        Text(
            text = stringResource(R.string.add_photo_action),
            color = if (enabled) AccentColor else SecondaryText,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onAddPhotoClick,
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun NicknameInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    checkEnabled: Boolean,
    feedbackMessage: String?,
    feedbackColor: Color,
    onCheckClick: () -> Unit,
    keyboardActions: KeyboardActions,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FieldLabel(text = stringResource(R.string.nickname_label))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignUpInput(
                label = stringResource(R.string.nickname_label),
                placeholder = stringResource(R.string.nickname_placeholder),
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = keyboardActions,
                modifier = Modifier.weight(1f),
            )

            Button(
                onClick = onCheckClick,
                enabled = checkEnabled,
                modifier = Modifier
                    .width(70.dp)
                    .heightIn(min = 42.dp)
                    .testTag("nickname_check"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryText,
                    contentColor = Color.White,
                    disabledContainerColor = BorderColor,
                    disabledContentColor = SecondaryText,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.nickname_check_action),
                    style = TextStyle(
                        fontFamily = Inter,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                    ),
                )
            }
        }
        if (feedbackMessage != null) {
            InlineFeedback(feedbackMessage, feedbackColor, "nickname_feedback")
        }
    }
}

@Composable
private fun SignUpTextField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    focusRequester: FocusRequester? = null,
    isPassword: Boolean = false,
    isPasswordVisible: Boolean = false,
    onPasswordVisibilityChange: () -> Unit = {},
    visibilityTagPrefix: String = "",
    feedbackMessage: String? = null,
    feedbackTag: String = "",
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FieldLabel(text = label)
        SignUpInput(
            label = label,
            placeholder = placeholder,
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            focusRequester = focusRequester,
            isPassword = isPassword,
            isPasswordVisible = isPasswordVisible,
            onPasswordVisibilityChange = onPasswordVisibilityChange,
            visibilityTagPrefix = visibilityTagPrefix,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isPassword) {
                        Modifier.testTag(
                            if (isPasswordVisible) {
                                "${visibilityTagPrefix}_field_visible"
                            } else {
                                "${visibilityTagPrefix}_field_masked"
                            },
                        )
                    } else {
                        Modifier
                    },
                ),
        )
        if (feedbackMessage != null) {
            InlineFeedback(feedbackMessage, FeedbackErrorColor, feedbackTag)
        }
    }
}

@Composable
private fun InlineFeedback(message: String, color: Color, tag: String) {
    Text(
        text = message,
        color = color,
        style = TextStyle(
            fontFamily = Inter,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        color = LabelColor,
        style = TextStyle(
            fontFamily = Inter,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 14.sp,
        ),
    )
}

@Composable
private fun SignUpInput(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    isPassword: Boolean = false,
    isPasswordVisible: Boolean = false,
    onPasswordVisibilityChange: () -> Unit = {},
    visibilityTagPrefix: String = "",
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusModifier = if (focusRequester != null) {
        Modifier.focusRequester(focusRequester)
    } else {
        Modifier
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .then(focusModifier)
            .heightIn(min = 43.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { contentDescription = label },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(
            color = PrimaryText,
            fontFamily = Inter,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 17.sp,
        ),
        cursorBrush = SolidColor(PrimaryText),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = if (isPassword && !isPasswordVisible) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 43.dp)
                    .background(InputBackground, RoundedCornerShape(10.dp))
                    .border(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = if (isFocused) PrimaryText else BorderColor,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .padding(start = 14.dp, end = if (isPassword) 2.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = PlaceholderColor,
                            style = TextStyle(
                                fontFamily = Inter,
                                fontWeight = FontWeight.Normal,
                                fontSize = 14.sp,
                                lineHeight = 17.sp,
                            ),
                        )
                    }
                    innerTextField()
                }

                if (isPassword) {
                    PasswordVisibilityButton(
                        isPasswordVisible = isPasswordVisible,
                        enabled = enabled,
                        tagPrefix = visibilityTagPrefix,
                        onClick = onPasswordVisibilityChange,
                    )
                }
            }
        },
    )
}

@Composable
private fun PasswordVisibilityButton(
    isPasswordVisible: Boolean,
    enabled: Boolean,
    tagPrefix: String,
    onClick: () -> Unit,
) {
    val description = stringResource(
        if (isPasswordVisible) R.string.hide_password else R.string.show_password,
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .width(40.dp)
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(
                if (isPasswordVisible) {
                    R.drawable.ic_visibility
                } else {
                    R.drawable.ic_visibility_off
                },
            ),
            contentDescription = null,
            tint = SecondaryText,
            modifier = Modifier
                .size(20.dp)
                .testTag(
                    if (isPasswordVisible) {
                        "${tagPrefix}_eye"
                    } else {
                        "${tagPrefix}_eye_off"
                    },
                ),
        )
    }
}

@Composable
private fun SignUpTip() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(TipBackground, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("signup_tip"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.signup_tip),
            color = Color.Black,
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
        )
    }
}

@Composable
private fun CreateAccountButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .testTag("create_account"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimaryText,
            contentColor = Color.White,
            disabledContainerColor = BorderColor,
            disabledContentColor = SecondaryText,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.create_account_action),
            style = TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 18.sp,
            ),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun SignUpScreenPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        SignUpScreen(
            uiState = SignUpUiState(),
            onBack = {},
            onAddPhotoClick = {},
            onNicknameChange = {},
            onNicknameCheck = {},
            onEmailChange = {},
            onPasswordChange = {},
            onConfirmPasswordChange = {},
            onPasswordVisibilityChange = {},
            onConfirmPasswordVisibilityChange = {},
            onCreateAccountClick = {},
        )
    }
}
