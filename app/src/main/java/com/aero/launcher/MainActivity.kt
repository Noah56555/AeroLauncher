package com.aero.launcher

import android.content.Intent
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aero.launcher.ui.AeroTheme
import com.aero.launcher.ui.LauncherScreen

class MainActivity : ComponentActivity() {

    private var homeSignal by mutableIntStateOf(0)
    private var backgroundActive by mutableStateOf(true)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.aero.launcher.AeroLocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            AeroTheme {
                LauncherScreen(
                    homeSignal = homeSignal,
                    backgroundActive = backgroundActive
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        backgroundActive = true
    }

    override fun onStop() {
        backgroundActive = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homeSignal++
        }
    }
}