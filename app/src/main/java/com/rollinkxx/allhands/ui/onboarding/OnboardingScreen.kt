package com.rollinkxx.allhands.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rollinkxx.allhands.R
import com.rollinkxx.allhands.data.repository.AuthRepository
import com.rollinkxx.allhands.data.repository.SignInOutcome
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import com.rollinkxx.allhands.ui.toUserMessage
import kotlinx.coroutines.launch

object OnboardingTestTags {
    const val Screen = "onboarding_screen"
    const val ApiKeyField = "onboarding_api_key_field"
    const val ContinueButton = "onboarding_continue_button"
    const val Error = "onboarding_error"
    const val Progress = "onboarding_progress"
}

@Composable
fun OnboardingRoute(
    authRepository: AuthRepository,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var apiKey by rememberSaveable { mutableStateOf("") }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    OnboardingScreen(
        apiKey = apiKey,
        onApiKeyChange = {
            apiKey = it
            errorMessage = null
        },
        onContinue = {
            if (!isSubmitting) {
                scope.launch {
                    isSubmitting = true
                    errorMessage = null
                    when (val outcome = authRepository.signIn(apiKey)) {
                        is SignInOutcome.Success -> {
                            apiKey = ""
                            onSignedIn()
                        }

                        is SignInOutcome.Failure -> errorMessage = outcome.error.toUserMessage()
                        SignInOutcome.EmptyKey -> errorMessage = "Enter an API key to continue."
                    }
                    isSubmitting = false
                }
            }
        },
        isSubmitting = isSubmitting,
        errorMessage = errorMessage,
        modifier = modifier,
    )
}

@Composable
fun OnboardingScreen(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag(OnboardingTestTags.Screen),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_subtitle),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(OnboardingTestTags.ApiKeyField),
            label = { Text(stringResource(R.string.onboarding_api_key_label)) },
            placeholder = { Text(stringResource(R.string.onboarding_api_key_hint)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = !isSubmitting,
        )
        errorMessage?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag(OnboardingTestTags.Error),
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onContinue,
            enabled = apiKey.isNotBlank() && !isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(OnboardingTestTags.ContinueButton),
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .height(18.dp)
                        .testTag(OnboardingTestTags.Progress),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.onboarding_signing_in))
            } else {
                Text(stringResource(R.string.onboarding_continue))
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.onboarding_footer),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    AllHandsTheme {
        OnboardingScreen(apiKey = "", onApiKeyChange = {}, onContinue = {})
    }
}
