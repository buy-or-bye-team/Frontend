package com.example.buyorbye.ui.newwish

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EndTimeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun initialStateUsesOneWeekNineThirtyAndTodayOutlineRemainsUnselected() {
        var confirmed: Instant? = null
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = null,
                    onBack = {},
                    onDone = { confirmed = it },
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithText("In 1 week").assertIsSelected()
        composeRule.onNodeWithContentDescription("Today, 2026-11-08").assertIsNotSelected()
        composeRule.onNodeWithTag("end_time_date_2026-11-15").assertIsSelected()
        composeRule.onNodeWithText("Ends Sun, Nov 15, 2026 · 9:30 PM").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_done").performClick()
        composeRule.runOnIdle {
            assertEquals(Instant.parse("2026-11-15T21:30:00Z"), confirmed)
        }
    }

    @Test
    fun quickPickAndNoEndModeProduceExpectedDoneValues() {
        var confirmed: Instant? = Instant.EPOCH
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = null,
                    onBack = {},
                    onDone = { confirmed = it },
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithText("Tomorrow").performClick().assertIsSelected()
        composeRule.onNodeWithText("Ends Mon, Nov 9, 2026 · 9:30 PM").assertIsDisplayed()
        composeRule.onNodeWithText("No end time").performClick().assertIsSelected()
        composeRule.onAllNodesWithText("Quick pick").assertCountEquals(0)
        composeRule.onNodeWithTag("end_time_done").performClick()
        composeRule.runOnIdle { assertEquals(null, confirmed) }
    }

    @Test
    fun calendarDatesUseLargeClickTargetsAndRemainSelectableAfterMonthNavigation() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = null,
                    onBack = {},
                    onDone = {},
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Today, 2026-11-08")
            .assertHasClickAction()
            .assertWidthIsAtLeast(44.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
            .assertIsSelected()

        composeRule.onNodeWithContentDescription("Next month").performClick()
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_date_2026-12-01")
            .assertHasClickAction()
            .performClick()
            .assertIsSelected()
    }

    @Test
    fun pastDatesAreDisabledAndCannotChangeTheSelectedDate() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = null,
                    onBack = {},
                    onDone = {},
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithTag("end_time_date_2026-11-07")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
            .assertIsNotSelected()
            .performTouchInput { click() }
        composeRule.onNodeWithTag("end_time_date_2026-11-15").assertIsSelected()
        composeRule.onNodeWithText("Ends Sun, Nov 15, 2026 · 9:30 PM").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Previous month").performClick()
        composeRule.onNodeWithText("October 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_date_2026-10-31")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
    }

    @Test
    fun todayPastTimeShowsSnackbarAndStaysOnEndTime() {
        val past = Instant.parse("2026-11-08T09:00:00Z")
        var confirmed: Instant? = null
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = past,
                    onBack = {},
                    onDone = { confirmed = it },
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithText("Ends Sun, Nov 8, 2026 · 9:00 AM").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_done").performClick()

        composeRule.onNodeWithText("End time must be in the future.").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_screen").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(null, confirmed) }
    }

    @Test
    fun todayCurrentTimeIsRejectedWithoutOverwritingConfirmedValue() {
        val current = Instant.parse("2026-11-08T10:00:00Z")
        var callbackValue: Instant? = Instant.EPOCH
        var callbackCount = 0
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = current,
                    onBack = {},
                    onDone = {
                        callbackValue = it
                        callbackCount++
                    },
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithText("Ends Sun, Nov 8, 2026 · 10:00 AM").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_done").performClick()

        composeRule.onNodeWithText("End time must be in the future.").assertIsDisplayed()
        composeRule.onNodeWithTag("end_time_screen").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(0, callbackCount)
            assertEquals(Instant.EPOCH, callbackValue)
        }
    }

    @Test
    fun todayFutureTimeIsAccepted() {
        val future = Instant.parse("2026-11-08T10:30:00Z")
        var confirmed: Instant? = null
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = future,
                    onBack = {},
                    onDone = { confirmed = it },
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }

        composeRule.onNodeWithTag("end_time_done").performClick()
        composeRule.runOnIdle {
            assertEquals(Instant.parse("2026-11-08T10:30:00Z"), confirmed)
        }
    }

    @Test
    fun tomorrowTimeIsAccepted() {
        val tomorrow = Instant.parse("2026-11-09T09:00:00Z")
        var confirmed: Instant? = null
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                EndTimeRoute(
                    confirmedEndTime = tomorrow,
                    onBack = {},
                    onDone = { confirmed = it },
                    clock = clock,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }
        composeRule.onNodeWithTag("end_time_done").performClick()
        composeRule.runOnIdle {
            assertEquals(Instant.parse("2026-11-09T09:00:00Z"), confirmed)
        }
    }
}
