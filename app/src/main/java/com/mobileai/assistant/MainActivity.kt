package com.mobileai.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mobileai.assistant.ui.AssistantScreen
import com.mobileai.assistant.ui.AssistantTheme
import com.mobileai.assistant.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startListening()
        else vm.onMicDenied()
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            AppRoot(onRequestMic = {
                if (hasMic()) vm.startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh permission status after returning from a system settings page.
        vm.refreshSettings()
    }

    private fun hasMic(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @Composable
    private fun AppRoot(onRequestMic: () -> Unit) {
        val state by vm.state.collectAsStateWithLifecycle()
        var showSettings by remember { mutableStateOf(false) }
        val snackbar = remember { SnackbarHostState() }

        LaunchedEffect(state.snackbar) {
            state.snackbar?.let { snackbar.showSnackbar(it); vm.snackbarHandled() }
        }

        val rtl = state.language == "ar"
        AssistantTheme(isArabic = rtl) {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    if (showSettings) {
                        SettingsScreen(
                            state = state,
                            onBack = { showSettings = false; vm.refreshSettings() },
                            onSaveKey = vm::saveApiKey,
                            onLanguage = vm::setLanguage,
                            onVoice = vm::setVoice,
                            onContinuous = vm::setContinuous,
                            onWakeWord = vm::setWakeWord,
                            onBackgroundService = vm::setBackgroundService,
                            onModel = vm::setModel,
                            onProvider = vm::setProvider,
                            onRefresh = vm::refreshSettings
                        )
                    } else {
                        AssistantScreen(
                            state = state,
                            onMic = onRequestMic,
                            onSend = vm::submit,
                            onSpeakAgain = vm::speakAgain,
                            onOpenSettings = { showSettings = true }
                        )
                    }
                    SnackbarHost(
                        snackbar,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(12.dp)
                    )
                    }
                }
            }
        }
    }
}
