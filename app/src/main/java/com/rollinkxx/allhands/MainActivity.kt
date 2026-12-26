package com.rollinkxx.allhands

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.rollinkxx.allhands.ui.onboarding.OnboardingRoute
import com.rollinkxx.allhands.ui.theme.AllHandsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AllHandsTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OnboardingRoute()
                }
            }
        }
    }
}
