package com.example.buyorbye.ui.my

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.data.personal.PersonalReadState
import com.example.buyorbye.ui.c3Record
import com.example.buyorbye.ui.c3Screenshot
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ProfileImageBindingTest {
    @get:Rule val rule=createComposeRule()
    @Test fun firebaseProfileDownloadUrlProjectsToMyPageWithoutChangingLayout() {
        val url="https://local.invalid/profile.png"
        val projected=PersonalReadState.Content(UserDto(uid="uid",nickname="Tester",points=200,profileImageUrl=url),0,0,emptyList(),emptyList()).toMyPage()
        assertEquals(url,projected.profile.profileImageUrl);assertEquals("200 P",projected.balance)
        assertNull(PersonalReadState.Content(UserDto(uid="uid",nickname="Tester"),0,0,emptyList(),emptyList()).toMyPage().profile.profileImageUrl)
    }
    @Test fun currentProfileActuallyRendersLocalFixtureThenUsesPlaceholderWhenCleared() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=java.io.File.createTempFile("qa-profile-", ".png",context.cacheDir)
        val bmp=android.graphics.Bitmap.createBitmap(40,40,android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.GREEN) }
        file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        var data by mutableStateOf(MyPageMockData.sample.copy(profile=MyPageProfile("Tester","",android.net.Uri.fromFile(file).toString())))
        rule.setContent { BuyOrByeTheme { MyPageScreen(data,showBottomNavigation=false) } }
        rule.waitUntil(5000) {
            val bitmap=rule.onNodeWithTag("my_profile_image").captureToImage().asAndroidBitmap()
            val px=bitmap.getPixel(bitmap.width/2,bitmap.height/2)
            android.graphics.Color.green(px)>240 && android.graphics.Color.red(px)<15
        }
        val node=rule.onNodeWithTag("my_profile_image").fetchSemanticsNode()
        assertEquals(64f,node.boundsInRoot.width/node.layoutInfo.density.density,1f)
        c3Record("my-profile-render",mapOf("localFixture" to true,"greenCenterPixel" to true,"widthDp" to 64))
        c3Screenshot(rule,"my-profile-render")
        rule.runOnIdle { data=data.copy(profile=data.profile.copy(profileImageUrl=null)) }
        rule.onNodeWithTag("my_profile_image").assertDoesNotExist();rule.onNodeWithTag("my_profile_placeholder").assertIsDisplayed()
    }
    @Test fun failedProfileImageRetainsExistingPlaceholder() {
        rule.setContent { BuyOrByeTheme { MyPageScreen(MyPageMockData.sample.copy(profile=MyPageProfile("Tester","","file:///not-present/local-profile.png")),showBottomNavigation=false) } }
        rule.waitUntil(5000) { rule.onAllNodesWithTag("my_profile_placeholder").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("my_profile_placeholder").assertIsDisplayed();rule.onNodeWithTag("my_profile_image").assertDoesNotExist()
    }
}
