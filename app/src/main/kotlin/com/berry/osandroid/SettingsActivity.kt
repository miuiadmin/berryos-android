package com.berry.osandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.berry.osandroid.ui.AppState
import com.berry.osandroid.ui.BerryTheme
import com.berry.osandroid.ui.SettingsScreen

/** Full-screen settings, Material 3 Expressive like the rest of the app. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppState.load(this)
        setContent {
            BerryTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                    SettingsScreen(onBack = { finish() })
                }
            }
        }
    }
}
