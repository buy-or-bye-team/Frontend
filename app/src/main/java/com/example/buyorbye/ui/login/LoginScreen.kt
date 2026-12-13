package com.example.buyorbye.ui.login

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.contentDescription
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
import com.example.buyorbye.R
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.NotoSansKr

private val ScreenBackground = Color(0xFFFFFFFF)
private val PrimaryBlack = Color(0xFF000000)
private val InputBackground = Color(0xFFF9FAFB)
private val BorderColor = Color(0xFFD1D5DB)
private val PrimaryText = Color(0xFF111827)
private val LabelColor = Color(0xFF1F2937)
private val SecondaryText = Color(0xFF4B5563)
private val PlaceholderColor = Color(0xFF6B7280)
private val SignUpLink = Color(0xFF4F46E5)

@Composable
fun LoginRoute(
    onLoginSuccess: () -> Unit,
    onSignUpClick: () -> Unit,
    onGoogleLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnLoginSuccess by rememberUpdatedState(onLoginSuccess)

    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is LoginEvent.ShowError -> snackbarHostState.showSnackbar(event.message)
                    LoginEvent.LoginSucceeded -> currentOnLoginSuccess()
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
        LoginScreen(
            showGoogleLogin = androidx.compose.ui.res.booleanResource(R.bool.google_login_visible),
            uiState = uiState,
            onEmailChange = viewModel::onEmailChange,
            onPasswordChange = viewModel::onPasswordChange,
            onPasswordVisibilityChange = viewModel::onPasswordVisibilityChange,
            onLoginClick = viewModel::submitLogin,
            onSignUpClick = onSignUpClick,
            onGoogleLoginClick = onGoogleLoginClick,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        )
    }
}

@Composable
fun LoginScreen(
    uiState: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordVisibilityChange: () -> Unit,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onGoogleLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
    showGoogleLogin: Boolean = true,
) {
    val focusManager = LocalFocusManager.current
    val passwordFocusRequester = remember { FocusRequester() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .heightIn(min = 606.dp)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
        ) {
            LoginBranding()

            LoginTextField(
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
            )

            LoginTextField(
                label = stringResource(R.string.password_label),
                placeholder = stringResource(R.string.password_placeholder),
                value = uiState.password,
                onValueChange = onPasswordChange,
                enabled = !uiState.isLoading,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        onLoginClick()
                    },
                ),
                focusRequester = passwordFocusRequester,
                isPassword = true,
                isPasswordVisible = uiState.isPasswordVisible,
                onPasswordVisibilityChange = onPasswordVisibilityChange,
                modifier = Modifier.testTag(
                    if (uiState.isPasswordVisible) {
                        "password_field_visible"
                    } else {
                        "password_field_masked"
                    },
                ),
            )

            LoginButton(
                enabled = !uiState.isLoading,
                onClick = {
                    focusManager.clearFocus()
                    onLoginClick()
                },
            )

            SignUpPrompt(onSignUpClick = onSignUpClick)

            if (showGoogleLogin) {
                GoogleLoginButton(
                    enabled = !uiState.isLoading,
                    onClick = onGoogleLoginClick,
                )
            }
        }
    }
}

@Composable
private fun LoginBranding() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.bb_app_icon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(107.dp)
                .clip(RoundedCornerShape(20.dp)),
        )
        Image(
            painter = painterResource(R.drawable.buyorbye_wordmark),
            contentDescription = stringResource(R.string.buyorbye_wordmark_description),
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 196.dp, height = 66.dp),
        )
        Text(
            text = stringResource(R.string.login_tagline),
            color = SecondaryText,
            style = TextStyle(
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 17.sp,
            ),
        )
    }
}

@Composable
private fun LoginTextField(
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
) {
    var isFocused by remember { mutableStateOf(false) }
    val fieldModifier = if (focusRequester != null) {
        Modifier.focusRequester(focusRequester)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 63.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            color = LabelColor,
            style = TextStyle(
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 14.sp,
            ),
        )

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = fieldModifier
                .fillMaxWidth()
                .height(43.dp)
                .onFocusChanged { isFocused = it.isFocused }
                .semantics { contentDescription = label },
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = PrimaryText,
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.Medium,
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
                        .fillMaxSize()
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
                                    fontFamily = NotoSansKr,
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
                            onClick = onPasswordVisibilityChange,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun PasswordVisibilityButton(
    isPasswordVisible: Boolean,
    enabled: Boolean,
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
                        "password_eye"
                    } else {
                        "password_eye_off"
                    },
                ),
        )
    }
}

@Composable
private fun LoginButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimaryBlack,
            contentColor = Color.White,
            disabledContainerColor = PrimaryBlack.copy(alpha = 0.45f),
            disabledContentColor = Color.White.copy(alpha = 0.75f),
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) {
        Text(
            text = stringResource(R.string.login_action),
            style = TextStyle(
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 18.sp,
            ),
        )
    }
}

@Composable
private fun SignUpPrompt(onSignUpClick: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.heightIn(min = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.sign_up_prompt),
            color = SecondaryText,
            style = TextStyle(
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 16.sp,
            ),
        )
        Text(
            text = stringResource(R.string.sign_up_action),
            color = SignUpLink,
            style = TextStyle(
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                lineHeight = 16.sp,
            ),
            modifier = Modifier
                .clickable(
                    role = Role.Button,
                    onClick = onSignUpClick,
                )
                .testTag("login_sign_up"),
        )
    }
}

@Composable
private fun GoogleLoginButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = ScreenBackground,
            contentColor = PrimaryText,
            disabledContentColor = PrimaryText.copy(alpha = 0.45f),
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.google_login_action),
            style = TextStyle(
                fontFamily = NotoSansKr,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 18.sp,
            ),
        )
    }
}

@Preview(widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun LoginScreenPreview() {
    BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
        LoginScreen(
            uiState = LoginUiState(),
            onEmailChange = {},
            onPasswordChange = {},
            onPasswordVisibilityChange = {},
            onLoginClick = {},
            onSignUpClick = {},
            onGoogleLoginClick = {},
        )
    }
}
