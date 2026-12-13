package com.example.buyorbye.ui.signup

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import com.example.buyorbye.data.auth.MockSignUpRepository
import com.example.buyorbye.data.auth.NicknameAvailabilityResult
import com.example.buyorbye.data.auth.SignUpRepository
import com.example.buyorbye.data.auth.SignUpResult
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SignUpScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun passwordTogglesAreIndependentAndPreserveTextAndFocus() {
        var state by mutableStateOf(SignUpUiState())

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                SignUpScreen(
                    uiState = state,
                    onBack = {},
                    onAddPhotoClick = {},
                    onNicknameChange = { state = state.copy(nickname = it) },
                    onNicknameCheck = {},
                    onEmailChange = { state = state.copy(email = it) },
                    onPasswordChange = { state = state.copy(password = it) },
                    onConfirmPasswordChange = {
                        state = state.copy(confirmPassword = it)
                    },
                    onPasswordVisibilityChange = {
                        state = state.copy(isPasswordVisible = !state.isPasswordVisible)
                    },
                    onConfirmPasswordVisibilityChange = {
                        state = state.copy(
                            isConfirmPasswordVisible = !state.isConfirmPasswordVisible,
                        )
                    },
                    onCreateAccountClick = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Password")
            .performTextInput("password")
        composeRule.onNodeWithTag("signup_password_field_masked").fetchSemanticsNode()
        composeRule.onNodeWithTag("signup_password_eye_off", useUnmergedTree = true)
            .fetchSemanticsNode()

        composeRule.onAllNodesWithContentDescription("Show password")[0].performClick()

        composeRule.onNodeWithTag("signup_password_field_visible").fetchSemanticsNode()
        composeRule.onNodeWithTag("signup_password_eye", useUnmergedTree = true)
            .fetchSemanticsNode()
        composeRule.onNodeWithTag("signup_confirm_password_field_masked")
            .fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("Password").assertIsFocused()
        assertEquals("password", state.password)
        assertEquals(false, state.isConfirmPasswordVisible)

        composeRule.onNodeWithContentDescription("Confirm password")
            .performTextInput("password")
        composeRule.onNodeWithContentDescription("Show password").performClick()

        composeRule.onNodeWithTag("signup_confirm_password_field_visible")
            .fetchSemanticsNode()
        composeRule.onNodeWithTag("signup_confirm_password_eye", useUnmergedTree = true)
            .fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("Confirm password").assertIsFocused()
        assertEquals("password", state.confirmPassword)
        assertEquals(true, state.isPasswordVisible)

        composeRule.onAllNodesWithContentDescription("Hide password")[0].performClick()
        composeRule.onNodeWithTag("signup_password_field_masked").fetchSemanticsNode()
        assertEquals("password", state.password)
    }

    @Test
    fun loadingDisablesFormActions() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                SignUpScreen(
                    uiState = SignUpUiState(isLoading = true),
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

        composeRule.onNodeWithText("Add photo").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Nickname").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Email").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Password").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Confirm password").assertIsNotEnabled()
        composeRule.onNodeWithTag("nickname_check").assertIsNotEnabled()
        composeRule.onNodeWithTag("create_account").assertIsNotEnabled()
        composeRule.onAllNodesWithContentDescription("Show password")[0]
            .assertIsNotEnabled()
        composeRule.onAllNodesWithContentDescription("Show password")[1]
            .assertIsNotEnabled()
    }

    @Test
    fun callbacksAndResponsiveEdgesWork() {
        var screenWidth by mutableStateOf(432.dp)
        var backClicks = 0
        var photoClicks = 0

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                Box(
                    modifier = Modifier
                        .width(screenWidth)
                        .height(760.dp)
                        .testTag("signup_screen_container"),
                ) {
                    SignUpScreen(
                        uiState = SignUpUiState(),
                        onBack = { backClicks++ },
                        onAddPhotoClick = { photoClicks++ },
                        onNicknameChange = {},
                        onNicknameCheck = {},
                        onEmailChange = {},
                        onPasswordChange = {},
                        onConfirmPasswordChange = {},
                        onPasswordVisibilityChange = {},
                        onConfirmPasswordVisibilityChange = {},
                        onCreateAccountClick = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        composeRule.onNodeWithText("Add photo").performClick()
        assertEquals(1, photoClicks)
        assertFormEdges(minimumWidthRatio = 0.90f)

        composeRule.runOnIdle { screenWidth = 320.dp }
        composeRule.waitForIdle()
        assertFormEdges(minimumWidthRatio = 0.89f)

        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun nicknameCheckFeedbackIsDeterministicAndInvalidatedOnEdit() {
        val viewModel = SignUpViewModel(MockSignUpRepository(delayMillis = 0))

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                SignUpRoute(
                    onBack = {},
                    onSignUpSuccess = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Nickname")
            .performTextInput("freshname")
        composeRule.onNodeWithText("Check").performClick()
        waitForFeedback("nickname_feedback", SignUpViewModel.NICKNAME_AVAILABLE_MESSAGE)
        assertEquals(NicknameCheckStatus.Available, viewModel.uiState.value.nicknameCheckStatus)

        composeRule.onNodeWithContentDescription("Nickname")
            .performTextReplacement("takenuser")
        composeRule.onNodeWithContentDescription("Nickname").assertTextEquals("takenuser")
        composeRule.onNodeWithTag("nickname_feedback").assertDoesNotExist()
        composeRule.runOnIdle {
            assertEquals(
                NicknameCheckStatus.NotChecked,
                viewModel.uiState.value.nicknameCheckStatus,
            )
        }

        composeRule.onNodeWithText("Check").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.nicknameCheckStatus == NicknameCheckStatus.Unavailable
        }
        assertEquals(
            NicknameCheckStatus.Unavailable,
            viewModel.uiState.value.nicknameCheckStatus,
        )
        waitForFeedback("nickname_feedback", SignUpViewModel.NICKNAME_UNAVAILABLE_MESSAGE)
    }

    @Test
    fun validationAndMockSuccessUseOneTimeEvents() {
        val successCount = AtomicInteger(0)
        val viewModel = SignUpViewModel(MockSignUpRepository(delayMillis = 0))

        fun clickCreateAccount() {
            Espresso.closeSoftKeyboard()
            composeRule.onNodeWithTag("create_account").performScrollTo()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("create_account")
                .assertIsDisplayed()
                .assertIsEnabled()
                .assert(hasClickAction())
            composeRule.onNodeWithTag("create_account").performClick()
        }

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                SignUpRoute(
                    onBack = {},
                    onSignUpSuccess = { successCount.incrementAndGet() },
                    viewModel = viewModel,
                )
            }
        }

        clickCreateAccount()
        waitForFeedback("nickname_feedback", SignUpValidator.NICKNAME_REQUIRED)
        composeRule.onNodeWithTag("email_feedback").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Nickname").performTextInput("a")
        composeRule.onNodeWithTag("nickname_feedback").assertDoesNotExist()
        composeRule.onNodeWithTag("nickname_check").performScrollTo().performClick()
        waitForFeedback("nickname_feedback", SignUpValidator.NICKNAME_LENGTH)

        composeRule.onNodeWithContentDescription("Nickname").performTextReplacement("freshname")
        composeRule.onNodeWithTag("nickname_feedback").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Nickname").assertIsFocused()
        clickCreateAccount()
        composeRule.onNodeWithContentDescription("Nickname").assertIsNotFocused()
        composeRule.runOnIdle {
            val state = viewModel.uiState.value
            assertEquals("freshname", state.nickname)
            assertEquals(NicknameCheckStatus.NotChecked, state.nicknameCheckStatus)
            assertEquals(SignUpValidator.NICKNAME_CHECK_REQUIRED, state.nicknameError)
        }
        waitForFeedback("nickname_feedback", SignUpValidator.NICKNAME_CHECK_REQUIRED)

        composeRule.onNodeWithTag("nickname_check").performScrollTo().performClick()
        waitForFeedback("nickname_feedback", SignUpViewModel.NICKNAME_AVAILABLE_MESSAGE)
        clickCreateAccount()
        waitForFeedback("email_feedback", SignUpValidator.EMAIL_REQUIRED)

        composeRule.onNodeWithContentDescription("Email").performTextInput("bad")
        composeRule.onNodeWithTag("email_feedback").assertDoesNotExist()
        clickCreateAccount()
        waitForFeedback("email_feedback", SignUpValidator.INVALID_EMAIL)

        composeRule.onNodeWithContentDescription("Email")
            .performTextReplacement("user@example.com")
        composeRule.onNodeWithTag("email_feedback").assertDoesNotExist()
        clickCreateAccount()
        waitForFeedback("password_feedback", SignUpValidator.PASSWORD_REQUIRED)

        composeRule.onNodeWithContentDescription("Password").performTextInput("short")
        composeRule.onNodeWithTag("password_feedback").assertDoesNotExist()
        clickCreateAccount()
        waitForFeedback("password_feedback", SignUpValidator.PASSWORD_LENGTH)

        composeRule.onNodeWithContentDescription("Password").performTextReplacement("password")
        composeRule.onNodeWithTag("password_feedback").assertDoesNotExist()
        clickCreateAccount()
        waitForFeedback("confirm_password_feedback", SignUpValidator.CONFIRM_PASSWORD_REQUIRED)

        composeRule.onNodeWithContentDescription("Confirm password")
            .performTextInput("different")
        composeRule.onNodeWithTag("confirm_password_feedback").assertDoesNotExist()
        clickCreateAccount()
        waitForFeedback("confirm_password_feedback", SignUpValidator.PASSWORDS_DO_NOT_MATCH)

        composeRule.onNodeWithContentDescription("Confirm password")
            .performTextReplacement("password")
        composeRule.onNodeWithTag("confirm_password_feedback").assertDoesNotExist()
        clickCreateAccount()
        composeRule.waitUntil(timeoutMillis = 5_000) { successCount.get() == 1 }
        assertEquals(1, successCount.get())
        assertEquals(SignUpUiState(), viewModel.uiState.value)
    }

    @Test
    fun mockFailureShowsSnackbarAndRestoresEnabledState() {
        val viewModel = SignUpViewModel(MockSignUpRepository(delayMillis = 0))

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                SignUpRoute(
                    onBack = {},
                    onSignUpSuccess = {},
                    viewModel = viewModel,
                )
            }
        }

        prepareValidState(viewModel, email = MockSignUpRepository.MOCK_FAILURE_EMAIL)
        waitForFeedback("nickname_feedback", SignUpViewModel.NICKNAME_AVAILABLE_MESSAGE)
        composeRule.onNodeWithTag("create_account").performClick()
        waitForText(MockSignUpRepository.MOCK_FAILURE_MESSAGE)
        assertEquals(false, viewModel.uiState.value.isLoading)
    }

    @Test
    fun checkingAndNicknameRequestFailureUseDifferentFeedbackSurfaces() {
        val requestStarted = CompletableDeferred<String>()
        val nicknameResult = CompletableDeferred<NicknameAvailabilityResult>()
        val repository = object : SignUpRepository {
            override suspend fun checkNickname(nickname: String): NicknameAvailabilityResult {
                requestStarted.complete(nickname)
                return nicknameResult.await()
            }

            override suspend fun signUp(nickname: String, email: String, password: String, profileImageUri: android.net.Uri?): SignUpResult =
                error("Sign up is not expected in this test")
        }
        val viewModel = SignUpViewModel(repository)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                SignUpRoute(onBack = {}, onSignUpSuccess = {}, viewModel = viewModel)
            }
        }

        composeRule.onNodeWithContentDescription("Nickname").performTextInput("erroruser")
        composeRule.onNodeWithTag("nickname_check").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { requestStarted.isCompleted }
        assertEquals("erroruser", runBlocking { requestStarted.await() })
        assertEquals(NicknameCheckStatus.Checking, viewModel.uiState.value.nicknameCheckStatus)
        waitForFeedback("nickname_feedback", SignUpViewModel.NICKNAME_CHECKING_MESSAGE)
        composeRule.onNodeWithTag("nickname_check").assertIsNotEnabled()

        nicknameResult.complete(
            NicknameAvailabilityResult.Failure(MockSignUpRepository.MOCK_NICKNAME_CHECK_ERROR_MESSAGE),
        )
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.nicknameCheckStatus == NicknameCheckStatus.Error
        }
        composeRule.onNodeWithTag("nickname_feedback").assertDoesNotExist()
        waitForText(MockSignUpRepository.MOCK_NICKNAME_CHECK_ERROR_MESSAGE)
    }

    private fun prepareValidState(viewModel: SignUpViewModel, email: String) {
        composeRule.runOnIdle {
            viewModel.onNicknameChange("freshname")
            viewModel.onEmailChange(email)
            viewModel.onPasswordChange("password")
            viewModel.onConfirmPasswordChange("password")
            viewModel.checkNickname()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.nicknameCheckStatus == NicknameCheckStatus.Available
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun waitForFeedback(tag: String, message: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(tag).assertTextEquals(message).assertIsDisplayed()
    }

    private fun assertFormEdges(minimumWidthRatio: Float) {
        val screenBounds = composeRule.onNodeWithTag("signup_screen_container")
            .fetchSemanticsNode().boundsInRoot
        val emailBounds = composeRule.onNodeWithContentDescription("Email")
            .fetchSemanticsNode().boundsInRoot
        val passwordBounds = composeRule.onNodeWithContentDescription("Password")
            .fetchSemanticsNode().boundsInRoot
        val confirmBounds = composeRule.onNodeWithContentDescription("Confirm password")
            .fetchSemanticsNode().boundsInRoot
        val createBounds = composeRule.onNodeWithTag("create_account")
            .fetchSemanticsNode().boundsInRoot
        val checkBounds = composeRule.onNodeWithTag("nickname_check")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(emailBounds.width / screenBounds.width >= minimumWidthRatio)
        listOf(passwordBounds, confirmBounds, createBounds).forEach { bounds ->
            assertEquals(emailBounds.left, bounds.left, 1f)
            assertEquals(emailBounds.right, bounds.right, 1f)
        }
        assertEquals(emailBounds.right, checkBounds.right, 1f)
    }
}
