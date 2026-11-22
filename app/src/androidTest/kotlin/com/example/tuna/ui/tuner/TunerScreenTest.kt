package com.example.tuna.ui.tuner

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.TuningMode
import com.example.tuna.tuner.TuningStatus
import com.example.tuna.ui.theme.TunaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TunerScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun permissionPrompt_isDisplayedWhenMicPermissionMissing() {
        composeTestRule.setContent {
            TunaTheme {
                TunerScreen(
                    uiState = TunerUiState(hasMicPermission = false),
                    onToggleListening = {},
                    onModeSelected = {},
                    onStringTapped = {},
                    onResetTunedStrings = {},
                    onRequestPermission = {},
                    onOpenSettings = {},
                    onRetryAudio = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Tuna").assertIsDisplayed()
        composeTestRule.onNodeWithText("Mikrofon İzni").assertIsDisplayed()
        composeTestRule.onNodeWithText("İzin Ver").assertIsDisplayed()
    }

    @Test
    fun standardStringsAndInTuneScale_areDisplayedAndPegClickTriggersCallback() {
        var tappedString: GuitarString? = null

        composeTestRule.setContent {
            TunaTheme {
                TunerScreen(
                    uiState = TunerUiState(
                        hasMicPermission = true,
                        isListening = true,
                        mode = TuningMode.AUTO,
                        activeString = GuitarString.A,
                        detectedFrequencyHz = 110.0,
                        centsOffset = 0.0,
                        tuningUnits = 0.0,
                        displayUnits = 0,
                        status = TuningStatus.IN_TUNE,
                    ),
                    onToggleListening = {},
                    onModeSelected = {},
                    onStringTapped = { tappedString = it },
                    onResetTunedStrings = {},
                    onRequestPermission = {},
                    onOpenSettings = {},
                    onRetryAudio = {},
                )
            }
        }

        composeTestRule.onNodeWithText("-10").assertIsDisplayed()
        composeTestRule.onNodeWithText("+10").assertIsDisplayed()
        composeTestRule.onNodeWithText("Akortlu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tuner_unit_indicator").assertTextEquals("0")

        GuitarString.standardOrder.forEach { string ->
            composeTestRule.onNodeWithTag("string_peg_${string.name}").assertIsDisplayed()
        }

        composeTestRule.onNodeWithTag("string_peg_G").performClick()
        assertEquals(GuitarString.G, tappedString)
    }

    @Test
    fun flatStatus_displaysNegativeUnitsAndTightenLabel() {
        composeTestRule.setContent {
            TunaTheme {
                TunerScreen(
                    uiState = TunerUiState(
                        hasMicPermission = true,
                        isListening = true,
                        activeString = GuitarString.D,
                        detectedFrequencyHz = 145.1,
                        centsOffset = -20.0,
                        tuningUnits = -2.0,
                        displayUnits = -2,
                        status = TuningStatus.FLAT,
                    ),
                    onToggleListening = {},
                    onModeSelected = {},
                    onStringTapped = {},
                    onResetTunedStrings = {},
                    onRequestPermission = {},
                    onOpenSettings = {},
                    onRetryAudio = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("tuner_unit_indicator").assertTextEquals("-2")
        composeTestRule.onNodeWithText("Teli sık").assertIsDisplayed()
    }

    @Test
    fun sharpStatus_displaysPositiveUnitsAndLoosenLabel() {
        composeTestRule.setContent {
            TunaTheme {
                TunerScreen(
                    uiState = TunerUiState(
                        hasMicPermission = true,
                        isListening = true,
                        activeString = GuitarString.B,
                        detectedFrequencyHz = 251.2,
                        centsOffset = 30.0,
                        tuningUnits = 3.0,
                        displayUnits = 3,
                        status = TuningStatus.SHARP,
                    ),
                    onToggleListening = {},
                    onModeSelected = {},
                    onStringTapped = {},
                    onResetTunedStrings = {},
                    onRequestPermission = {},
                    onOpenSettings = {},
                    onRetryAudio = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("tuner_unit_indicator").assertTextEquals("+3")
        composeTestRule.onNodeWithText("Teli gevşet").assertIsDisplayed()
    }
}
