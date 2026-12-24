package dev.pixelslim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.pixelslim.ui.navigation.PixelSlimNavHost
import dev.pixelslim.ui.screens.settings.SettingsViewModel
import dev.pixelslim.ui.theme.PixelSlimTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

            PixelSlimTheme(
                themeMode = settingsState.settings.themeMode,
                dynamicColor = settingsState.settings.dynamicColor,
            ) {
                PixelSlimNavHost(
                    settingsViewModel = settingsViewModel,
                )
            }
        }
    }
}
