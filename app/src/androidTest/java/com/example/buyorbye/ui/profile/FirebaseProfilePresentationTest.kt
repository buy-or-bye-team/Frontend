package com.example.buyorbye.ui.profile

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import com.example.buyorbye.data.profile.PublicUserProfile
import com.example.buyorbye.data.profile.UserProfileReadState
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

class FirebaseProfilePresentationTest {
    @get:Rule val rule = createComposeRule()
    @Test fun emptyReviewsReuseTheWishEmptyTypographyAndRegion() {
        val data = UserProfileReadState.Content(PublicUserProfile("empty-profile", "Nickname", null,
            emptySet(), emptySet()), emptySet(), emptyList()).toUi()
        rule.setContent { BuyOrByeTheme { UserProfileScreen(data, false, {}, {}, showFollow = false) } }
        val wishLayouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("user_profile_wishes_empty").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(wishLayouts) }
        val region = rule.onNodeWithTag("profile_empty_region").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("user_profile_tab_Reviews").performClick()
        rule.onNodeWithText("No reviews").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_wishes_empty").assertDoesNotExist()
        val reviewLayouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("user_profile_reviews_empty").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(reviewLayouts) }
        assertEquals(wishLayouts.single().layoutInput.style, reviewLayouts.single().layoutInput.style)
        assertEquals(region, rule.onNodeWithTag("profile_empty_region").getUnclippedBoundsInRoot())
    }
    @Test fun confirmedPublicProfileShowsActualNicknameEmptyCountAndNoBioOrPrivateFields() {
        val data = UserProfileReadState.Content(PublicUserProfile("actual-uid", "Server Nickname", null,
            setOf("a", "b"), setOf("c")), emptySet(), emptyList()).toUi()
        rule.setContent { BuyOrByeTheme {
            UserProfileScreen(data, false, {}, {}, showFollow = false)
        } }
        rule.onNodeWithText("Server Nickname").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_wishes_empty").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_follow").assertDoesNotExist()
        rule.onNodeWithTag("user_profile_bio").assertDoesNotExist()
        rule.onNodeWithText("Add a short bio").assertDoesNotExist()
        rule.onNodeWithText("@mina").assertDoesNotExist()
    }
}
