package com.calvinhoang.tieline

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasTestTag
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class TieLineAppTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun awaitHome() {
        compose.waitUntilAtLeastOneExists(hasTestTag("home-screen"), timeoutMillis = 30_000)
        compose.onNodeWithTag("home-screen").assertIsDisplayed()
    }

    @Test fun homeExposesSourceMenuAndFunctionalSettings() {
        awaitHome()
        compose.onNodeWithText("TIE-LINE").assertIsDisplayed()
        compose.onNodeWithTag("start-button").assertIsDisplayed()

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNodeWithText("Reduce motion").assertIsDisplayed()
        compose.onNodeWithText("Left-handed controls").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close panel").performClick()
        compose.onNodeWithTag("home-screen").assertIsDisplayed()
    }

    @Test fun difficultyAndRulesAreReachableWithoutStartingARound() {
        awaitHome()
        compose.onNodeWithTag("next-difficulty").performClick()
        compose.onNodeWithText("Hard").assertIsDisplayed()
        compose.onNodeWithContentDescription("Rules").performClick()
        compose.onNodeWithText("Read, classify, then label").assertIsDisplayed()
        compose.onNodeWithText("Compatibility triangles").assertIsDisplayed()
    }
}
