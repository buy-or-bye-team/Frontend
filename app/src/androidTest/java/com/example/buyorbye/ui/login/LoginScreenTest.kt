package com.example.buyorbye.ui.login

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import com.example.buyorbye.data.auth.MockAuthRepository
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class LoginScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun firebaseRootShellUsesBottomTabsWithoutTemporaryHeader() {
        composeRule.setContent {
            BuyOrByeTheme {
                com.example.buyorbye.ui.navigation.MainNavigationShell(
                    selectedTab = com.example.buyorbye.ui.navigation.MainTab.Home,
                    showBottomBar = true, onSelect = {},
                ) { androidx.compose.material3.Text("Home content") }
            }
        }
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
        composeRule.onNodeWithText("People").assertIsDisplayed()
        composeRule.onNodeWithText("Backend", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Log out").assertDoesNotExist()
    }

    @Test
    fun demonstrationHidesUnconnectedGoogleActionAndKeepsEmailLogin() {
        composeRule.setContent {
            LoginScreen(
                uiState = LoginUiState(),
                onEmailChange = {}, onPasswordChange = {},
                onPasswordVisibilityChange = {}, onLoginClick = {},
                onSignUpClick = {}, onGoogleLoginClick = {},
                showGoogleLogin = false,
            )
        }
        composeRule.onNodeWithText("Continue with Google").assertDoesNotExist()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
    }

    @Test
    fun inputsVisibilityAndCallbacksWork() {
        var state by mutableStateOf(LoginUiState())
        var loginClicks = 0
        var signUpClicks = 0
        var googleClicks = 0

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                LoginScreen(
                    uiState = state,
                    onEmailChange = { state = state.copy(email = it) },
                    onPasswordChange = { state = state.copy(password = it) },
                    onPasswordVisibilityChange = {
                        state = state.copy(isPasswordVisible = !state.isPasswordVisible)
                    },
                    onLoginClick = { loginClicks++ },
                    onSignUpClick = { signUpClicks++ },
                    onGoogleLoginClick = { googleClicks++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Email")
            .performTextInput("user@example.com")
        composeRule.onNodeWithContentDescription("Email").performImeAction()
        composeRule.onNodeWithContentDescription("Password").assertIsFocused()
        composeRule.onNodeWithContentDescription("Password")
            .performTextInput("secret")

        composeRule.onNodeWithTag("password_field_masked").fetchSemanticsNode()
        composeRule.onNodeWithTag("password_eye_off", useUnmergedTree = true)
            .fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("Show password").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show password").performClick()
        composeRule.onNodeWithContentDescription("Hide password").assertIsDisplayed()
        composeRule.onNodeWithTag("password_field_visible").fetchSemanticsNode()
        composeRule.onNodeWithTag("password_eye", useUnmergedTree = true)
            .fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("Password").assertIsFocused()
        assertEquals("secret", state.password)

        composeRule.onNodeWithContentDescription("Hide password").performClick()
        composeRule.onNodeWithContentDescription("Show password").assertIsDisplayed()
        composeRule.onNodeWithTag("password_field_masked").fetchSemanticsNode()
        composeRule.onNodeWithTag("password_eye_off", useUnmergedTree = true)
            .fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("Password").assertIsFocused()
        assertEquals("secret", state.password)

        composeRule.onNodeWithContentDescription("Password").performImeAction()
        composeRule.onNodeWithText("Sign up").performClick()
        composeRule.onNodeWithText("Continue with Google").performClick()

        assertEquals(1, loginClicks)
        assertEquals(1, signUpClicks)
        assertEquals(1, googleClicks)
    }

    @Test
    fun formUsesAvailablePhoneWidthAndKeepsEdgesAligned() {
        var screenWidth by mutableStateOf(432.dp)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                Box(
                    modifier = Modifier
                        .width(screenWidth)
                        .height(760.dp)
                        .testTag("screen_container"),
                ) {
                    LoginScreen(
                        uiState = LoginUiState(),
                        onEmailChange = {},
                        onPasswordChange = {},
                        onPasswordVisibilityChange = {},
                        onLoginClick = {},
                        onSignUpClick = {},
                        onGoogleLoginClick = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        assertFormWidthAndAlignment(minimumWidthRatio = 0.85f)

        composeRule.runOnIdle {
            screenWidth = 320.dp
        }
        composeRule.waitForIdle()

        assertFormWidthAndAlignment(minimumWidthRatio = 0.84f)
    }

    @Test
    fun narrowScreenWithLargeFontKeepsLoginTextReadableAndScrollable() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.3f)) {
                BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                    Box(
                        modifier = Modifier
                            .width(360.dp)
                            .height(760.dp),
                    ) {
                        LoginScreen(
                            uiState = LoginUiState(),
                            onEmailChange = {},
                            onPasswordChange = {},
                            onPasswordVisibilityChange = {},
                            onLoginClick = {},
                            onSignUpClick = {},
                            onGoogleLoginClick = {},
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        listOf("Email", "Password", "Login", "Sign up", "Continue with Google")
            .forEach { text ->
                composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
            }
        assertTrue(
            composeRule.onNodeWithText("Email").fetchSemanticsNode().boundsInRoot.height >= 16f,
        )
        assertTrue(
            composeRule.onNodeWithText("Password").fetchSemanticsNode().boundsInRoot.height >= 16f,
        )
    }

    @Test
    fun loadingDisablesInputsAndActions() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                LoginScreen(
                    uiState = LoginUiState(isLoading = true),
                    onEmailChange = {},
                    onPasswordChange = {},
                    onPasswordVisibilityChange = {},
                    onLoginClick = {},
                    onSignUpClick = {},
                    onGoogleLoginClick = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Email").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Password").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Show password").assertIsNotEnabled()
        composeRule.onNodeWithText("Login").assertIsNotEnabled()
        composeRule.onNodeWithText("Continue with Google").assertIsNotEnabled()
    }

    @Test
    fun emptyEmailShowsValidationSnackbar() {
        val viewModel = LoginViewModel(
            authRepository = MockAuthRepository(delayMillis = 0),
        )

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                LoginRoute(
                    onLoginSuccess = {},
                    onSignUpClick = {},
                    onGoogleLoginClick = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithText("Login").performClick()
        composeRule.onNodeWithText(LoginValidator.EMAIL_REQUIRED).assertIsDisplayed()
    }

    @Test
    fun mockFailureShowsSnackbar() {
        val viewModel = LoginViewModel(
            authRepository = MockAuthRepository(delayMillis = 0),
        )

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                LoginRoute(
                    onLoginSuccess = {},
                    onSignUpClick = {},
                    onGoogleLoginClick = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Email")
            .performTextInput(MockAuthRepository.MOCK_FAILURE_EMAIL)
        composeRule.onNodeWithContentDescription("Password")
            .performTextInput("not-a-real-password")
        composeRule.onNodeWithText("Login").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(MockAuthRepository.MOCK_FAILURE_MESSAGE)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(MockAuthRepository.MOCK_FAILURE_MESSAGE)
            .assertIsDisplayed()
    }

    @Test
    fun mockSuccessInvokesCallbackOnce() {
        val successCount = AtomicInteger(0)
        val viewModel = LoginViewModel(
            authRepository = MockAuthRepository(delayMillis = 0),
        )

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                LoginRoute(
                    onLoginSuccess = { successCount.incrementAndGet() },
                    onSignUpClick = {},
                    onGoogleLoginClick = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Email")
            .performTextInput("user@example.com")
        composeRule.onNodeWithContentDescription("Password")
            .performTextInput("not-a-real-password")
        composeRule.onNodeWithText("Login").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            successCount.get() == 1
        }
        composeRule.waitForIdle()
        assertEquals(1, successCount.get())
    }

    private fun assertFormWidthAndAlignment(minimumWidthRatio: Float) {
        val screenBounds = composeRule.onNodeWithTag("screen_container")
            .fetchSemanticsNode().boundsInRoot
        val emailBounds = composeRule.onNodeWithContentDescription("Email")
            .fetchSemanticsNode().boundsInRoot
        val passwordBounds = composeRule.onNodeWithContentDescription("Password")
            .fetchSemanticsNode().boundsInRoot
        val loginBounds = composeRule.onNodeWithText("Login")
            .fetchSemanticsNode().boundsInRoot
        val googleBounds = composeRule.onNodeWithText("Continue with Google")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(emailBounds.width / screenBounds.width >= minimumWidthRatio)
        listOf(passwordBounds, loginBounds, googleBounds).forEach { bounds ->
            assertEquals(emailBounds.left, bounds.left, 1f)
            assertEquals(emailBounds.right, bounds.right, 1f)
            assertTrue(bounds.left >= screenBounds.left)
            assertTrue(bounds.right <= screenBounds.right)
        }
    }
}
