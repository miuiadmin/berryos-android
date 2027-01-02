package com.berry.osandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.berry.osandroid.ui.AppState
import com.berry.osandroid.ui.BerryTheme
import com.berry.osandroid.ui.Prism
import com.berry.osandroid.ui.SettingsScreen

/** Full-screen settings, prism_ui style like the rest of the app. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppState.load(this)
        setContent {
            BerryTheme {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Prism.colors.page)) {
                    SettingsScreen(onBack = { finish() })
                }
            }
        }
    }
}
