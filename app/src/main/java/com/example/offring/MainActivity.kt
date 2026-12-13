package com.example.offring

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.offring.ui.MainViewModel
import com.example.offring.ui.OffRingApp
import com.example.offring.ui.rememberAndroidPlatformActions
import com.example.offring.ui.theme.OffRingTheme
import com.example.offring.ui.theme.systemAnimationsDisabled

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory((application as OffRingApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val reducedMotion = systemAnimationsDisabled(this)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            OffRingTheme(appearance = state.settings?.appearance, reducedMotion = reducedMotion) {
                val platform = rememberAndroidPlatformActions(
                    onRoleResult = viewModel::onRoleRequestResult,
                    onNotificationPermissionResult = viewModel::onNoticePermissionResult,
                    onCallLogPermissionResult = viewModel::onCallLogPermissionResult,
                    onTileResult = viewModel::onTileAddResult,
                )
                Box(Modifier.fillMaxSize().background(OffRingTheme.colors.background)) {
                    OffRingApp(viewModel, state, platform)
                }
            }
        }
    }
}
