package com.rollinkxx.allhands

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rollinkxx.allhands.ui.OpenHandsApp
import com.rollinkxx.allhands.ui.theme.OpenHandsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OpenHandsTheme {
                OpenHandsApp()
            }
        }
    }
}
