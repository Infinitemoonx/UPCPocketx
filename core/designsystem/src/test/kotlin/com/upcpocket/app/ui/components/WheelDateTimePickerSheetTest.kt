package com.upcpocket.app.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import com.upcpocket.app.designsystem.DarkMode
import com.upcpocket.app.designsystem.ThemePreset
import com.upcpocket.app.designsystem.UiStyle
import com.upcpocket.app.ui.theme.LocalUiStyle
import com.upcpocket.app.ui.theme.UpcPocketTheme
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp")
class WheelDateTimePickerSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun defaultsToTimeWheelAndSwitchesBetweenTimeAndDateCapsules() {
        var confirmedDate: LocalDate? = null
        var confirmedTime: LocalTime? = null

        composeRule.setContent {
            UpcPocketTheme(darkMode = DarkMode.LIGHT, preset = ThemePreset.BLUE) {
                CampusDateTimeWheelSheet(
                    visible = true,
                    title = "选择截止时间",
                    rowLabel = "截止",
                    initialDate = LocalDate.of(2026, 12, 3),
                    initialTime = LocalTime.of(9, 53),
                    onDismissRequest = {},
                    onConfirm = { d, t ->
                        confirmedDate = d
                        confirmedTime = t
                    },
                    confirmTestTag = "confirm_btn",
                    cancelTestTag = "cancel_btn",
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择截止时间").assertIsDisplayed()
        composeRule.onNodeWithText("截止").assertIsDisplayed()
        composeRule.onNodeWithTag("wheel_picker_date_capsule")
            .assertTextEquals("2026年12月3日")
            .assertIsNotSelected()
        composeRule.onNodeWithTag("wheel_picker_time_capsule")
            .assertTextEquals("09:53")
            .assertIsSelected()
        composeRule.onNodeWithTag("wheel_picker_hour").assertIsDisplayed()
        composeRule.onNodeWithTag("wheel_picker_minute").assertIsDisplayed()

        // Tap adjacent row in hour wheel ("10") and minute wheel ("54").
        composeRule.onNodeWithText("10").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("54").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wheel_picker_time_capsule").assertTextEquals("10:54")

        // Switch to date capsule and verify year/month/day wheels appear.
        composeRule.onNodeWithTag("wheel_picker_date_capsule")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wheel_picker_date_capsule").assertIsSelected()
        composeRule.onNodeWithTag("wheel_picker_time_capsule").assertIsNotSelected()
        composeRule.onNodeWithTag("wheel_picker_year").assertIsDisplayed()
        composeRule.onNodeWithTag("wheel_picker_month").assertIsDisplayed()
        composeRule.onNodeWithTag("wheel_picker_day").assertIsDisplayed()

        // Tap adjacent day ("4日") and confirm.
        composeRule.onNodeWithText("4日").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wheel_picker_date_capsule").assertTextEquals("2026年12月4日")

        composeRule.onNodeWithTag("confirm_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2026, 12, 4), confirmedDate)
        assertEquals(LocalTime.of(10, 54), confirmedTime)
    }

    @Test
    fun clampsDayWhenSwitchingToShorterMonth() {
        var confirmedDate: LocalDate? = null

        composeRule.setContent {
            UpcPocketTheme(darkMode = DarkMode.LIGHT, preset = ThemePreset.BLUE) {
                CampusDateTimeWheelSheet(
                    visible = true,
                    title = "选择截止时间",
                    rowLabel = "截止",
                    initialDate = LocalDate.of(2026, 1, 31),
                    initialTime = LocalTime.of(8, 15),
                    onDismissRequest = {},
                    onConfirm = { d, _ -> confirmedDate = d },
                    confirmTestTag = "confirm_btn",
                )
            }
        }

        composeRule.onNodeWithTag("wheel_picker_date_capsule")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        // Tap adjacent "2月" in month wheel; 2026-01-31 should clamp to 2026-02-28.
        composeRule.onNodeWithText("2月").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wheel_picker_date_capsule").assertTextEquals("2026年2月28日")

        composeRule.onNodeWithTag("confirm_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2026, 2, 28), confirmedDate)
    }

    @Test
    fun rendersAcrossUpcAndGlassThemesInLightAndDarkModes() {
        val configs = listOf(
            UiStyle.MATERIAL3 to DarkMode.DARK,
            UiStyle.UPC to DarkMode.LIGHT,
            UiStyle.UPC to DarkMode.DARK,
            UiStyle.LIQUID_GLASS to DarkMode.LIGHT,
            UiStyle.LIQUID_GLASS to DarkMode.DARK,
        )
        var activeStyle by mutableStateOf(configs.first().first)
        var activeDark by mutableStateOf(configs.first().second)
        var confirmCount = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalUiStyle provides activeStyle) {
                UpcPocketTheme(
                    darkMode = activeDark,
                    preset = ThemePreset.BLUE,
                    uiStyle = activeStyle,
                ) {
                    CampusDateTimeWheelSheet(
                        visible = true,
                        title = "选择截止时间",
                        rowLabel = "截止",
                        initialDate = LocalDate.of(2026, 12, 3),
                        initialTime = LocalTime.of(23, 59),
                        onDismissRequest = {},
                        onConfirm = { _, _ -> confirmCount++ },
                        confirmTestTag = "confirm_btn",
                    )
                }
            }
        }

        configs.forEachIndexed { idx, (style, darkMode) ->
            composeRule.runOnIdle {
                activeStyle = style
                activeDark = darkMode
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("wheel_picker_hour").performScrollToNode(hasText("00"))
            composeRule.onAllNodesWithText("00")[0].assertIsDisplayed()
            composeRule.onNodeWithTag("confirm_btn").performSemanticsAction(SemanticsActions.OnClick)
            composeRule.waitForIdle()
            assertEquals(idx + 1, confirmCount)
        }
    }
}
