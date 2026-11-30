package com.netagent.ai

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.netagent.ai.ui.nav.AppNav
import com.netagent.ai.ui.theme.NetAgentTheme
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val settingsRepo = (application as NetAgentApp).settings
        setContent {
            // design.md §12: user-selectable mode (dark / light / system).
            val mode by settingsRepo.settings.map { it.themeMode }
                .collectAsState(initial = "dark")
            val systemDark = isSystemInDarkTheme()
            val dark = when (mode) {
                "light" -> false
                "system" -> systemDark
                else -> true // Midnight Signal is the brand default
            }
            NetAgentTheme(darkTheme = dark) {
                AppNav()
            }
        }
    }
}
