package com.rollinkxx.allhands.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.MainActivity
import com.rollinkxx.allhands.ui.onboarding.OnboardingTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun onboardingScreenIsDisplayedOnLaunch() {
        composeRule.onNodeWithTag(OnboardingTestTags.Screen).assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.ApiKeyField).assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.ContinueButton).assertIsDisplayed()
    }

    @Test
    fun continueIsDisabledUntilApiKeyIsEntered() {
        composeRule.onNodeWithTag(OnboardingTestTags.ContinueButton).assertIsNotEnabled()

        composeRule.onNodeWithTag(OnboardingTestTags.ApiKeyField).performTextInput("phase-2-smoke-key")

        composeRule.onNodeWithTag(OnboardingTestTags.ContinueButton).assertIsEnabled()
    }
}
