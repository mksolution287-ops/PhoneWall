package com.lumora.wallpapers

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumora.wallpapers.data.prefs.UserSettings
import com.lumora.wallpapers.ui.LumoraRoot
import com.lumora.wallpapers.ui.theme.LumoraTheme

/** AppCompatActivity so per-app language (AppCompatDelegate.setApplicationLocales) works below API 33. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = (application as PhoneWall).container.preferences
        setContent {
            val settings by preferences.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
            LumoraTheme(themeMode = settings.themeMode) {
                LumoraRoot()
            }
        }
    }
}
