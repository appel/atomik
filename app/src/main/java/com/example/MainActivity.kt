package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AtomicClockScreen
import com.example.ui.AtomicClockViewModel
import com.example.ui.theme.AtomicClockTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AtomicClockViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val keepScreenOn = uiState.settings.keepScreenOn
            DisposableEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            AtomicClockTheme {
                AtomicClockScreen(
                    uiState = uiState,
                    onSyncNow = { viewModel.syncNow() },
                    onSelectClockFaceStyle = viewModel::setClockFaceStyle,
                    onToggle24Hour = viewModel::setUse24HourFormat,
                    onToggleMilliseconds = viewModel::setShowMilliseconds,
                    onToggleUtc = viewModel::setShowUtcReference,
                    onToggleKeepScreenOn = viewModel::setKeepScreenOn,
                    onToggleTickSound = viewModel::setTickSoundEnabled,
                    onSelectServer = viewModel::setSelectedServer
                )
            }
        }
    }
}
