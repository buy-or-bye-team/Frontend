package com.example.buyorbye.ui.signup

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.example.buyorbye.R
import com.example.buyorbye.data.auth.*
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.c3Record
import com.example.buyorbye.ui.c3Screenshot
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SignupPhotoIntegrationTest {
    @get:Rule val rule=createComposeRule()
    private class Fake : FirebaseSessionGateway {
        var selected: Uri? = null
        var calls=0
        var uid: String? = null
        var failure: String? = null
        var wait: CompletableDeferred<Unit>? = null
        override suspend fun signUpWithEmail(email:String,password:String,nickname:String,profileImageUri:Uri?):Result<UserDto> {
            calls++;selected=profileImageUri;wait?.await()
            failure?.let { return Result.failure(IllegalStateException(it)) }
            uid="new";return Result.success(UserDto(uid="new",nickname=nickname,points=200,profileImageUrl=if(profileImageUri==null) "" else "https://local.invalid/profile.png"))
        }
        override suspend fun checkNickname(nickname:String)=Result.success(true)
        override suspend fun signInWithEmail(email:String,password:String):Result<UserDto> = error("Not expected")
        override suspend fun getCurrentUserProfile():Result<UserDto?> = error("Not expected")
        override fun getCurrentUserId()=uid
        override fun signOut() { uid=null }
        override fun observeCurrentUser()=flowOf<UserDto?>(null)
    }
    private fun start(vm:SignUpViewModel) {
        rule.setContent { BuyOrByeTheme { SignUpRoute(onBack={},onSignUpSuccess={},viewModel=vm) } }
        rule.runOnIdle { vm.onNicknameChange("freshname");vm.onEmailChange("fixture@local.invalid");vm.onPasswordChange("fixture-password");vm.onConfirmPasswordChange("fixture-password");vm.checkNickname() }
        rule.waitUntil(5000) { vm.uiState.value.nicknameCheckStatus==NicknameCheckStatus.Available }
    }
    @Test fun selectedUriReachesSessionAdapterAndFailureKeepsInputsShowsBackendError() {
        val f=Fake().apply { failure=FirebaseSignupWorkflow.PROFILE_UPLOAD_FAILED };val session=FirebaseAuthSession(f);val vm=SignUpViewModel(session)
        start(vm);val uri=Uri.parse("content://local-fixture/exact-selected.png")
        rule.runOnIdle { vm.onPhotoSelected(uri);vm.submitSignUp() }
        rule.waitUntil(5000) { f.calls==1 && !vm.uiState.value.isLoading }
        assertEquals(uri,f.selected);assertEquals(uri,vm.uiState.value.photoUri);assertEquals("freshname",vm.uiState.value.nickname)
        assertEquals("fixture-password",vm.uiState.value.password);assertEquals(FirebaseSessionState.SignedOut,session.state.value)
        rule.onNodeWithText(FirebaseSignupWorkflow.PROFILE_UPLOAD_FAILED).assertIsDisplayed()
        c3Record("signup-uri-full-chain-error",mapOf("uriForwarded" to (uri==f.selected),"calls" to f.calls,"inputRetained" to true,"state" to session.state.value.toString()))
        c3Screenshot(rule,"signup-upload-error")
    }
    @Test fun optionalPhotoSuccessReturnsSignedOutRatherThanMain() {
        val f=Fake();val session=FirebaseAuthSession(f);val vm=SignUpViewModel(session);start(vm)
        rule.runOnIdle { vm.submitSignUp() }
        rule.waitUntil(5000) { f.calls==1 && vm.uiState.value==SignUpUiState() }
        assertNull(f.selected);assertEquals(FirebaseSessionState.SignedOut,session.state.value);assertNull(f.uid)
    }
    @Test fun photoCanChangeOrClearAndInFlightSubmissionCannotDuplicate() {
        val f=Fake().apply { wait=CompletableDeferred() };val vm=SignUpViewModel(FirebaseAuthSession(f));start(vm)
        val first=Uri.parse("content://local/first.png");val second=Uri.parse("content://local/second.webp")
        rule.runOnIdle { vm.onPhotoSelected(first);vm.onPhotoSelected(null) };assertNull(vm.uiState.value.photoUri)
        rule.runOnIdle { vm.onPhotoSelected(second);vm.submitSignUp();vm.submitSignUp();vm.onPhotoSelected(first) }
        rule.waitUntil(5000) { f.calls==1 };assertEquals(second,f.selected);assertEquals(second,vm.uiState.value.photoUri)
        rule.onNodeWithTag("create_account").assertIsNotEnabled();rule.onNodeWithText("Add photo").assertIsNotEnabled()
        f.wait!!.complete(Unit);rule.waitUntil(5000) { !vm.uiState.value.isLoading };assertEquals(1,f.calls)
    }
    @Test fun selectedLocalPhotoPreviewActuallyRendersAndPickerCallbackRemains() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=java.io.File.createTempFile("qa-preview-", ".png",context.cacheDir)
        val bitmap=android.graphics.Bitmap.createBitmap(40,40,android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.GREEN) }
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        val vm=SignUpViewModel(MockSignUpRepository(delayMillis=0));start(vm)
        rule.runOnIdle { vm.onPhotoSelected(Uri.fromFile(file)) }
        val description=context.getString(R.string.profile_photo_description)
        rule.waitUntil(5000) {
            val pixel=rule.onNodeWithContentDescription(description).captureToImage().asAndroidBitmap().let { it.getPixel(it.width/2,it.height/2) }
            android.graphics.Color.green(pixel)>240 && android.graphics.Color.red(pixel)<15
        }
        rule.onNodeWithText("Add photo").assertHasClickAction().assertIsEnabled()
        c3Record("signup-preview-render",mapOf("localFixture" to true,"greenCenterPixel" to true,"pickerActionRetained" to true))
        c3Screenshot(rule,"signup-local-photo-preview")
    }
}
