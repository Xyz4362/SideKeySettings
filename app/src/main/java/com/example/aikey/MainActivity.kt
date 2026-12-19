package com.example.aikey

import android.app.ActivityManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.data.AppPrefs
import com.example.aikey.service.AiKeyService
import com.example.aikey.ui.AiKeyTheme
import com.example.aikey.ui.MainScreen
import com.example.aikey.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShizukuManager.init(this)
        if (AppPrefs(this).serviceEnabled) {
            AiKeyService.start(this)
        }
        applyHideFromRecents()
        setContent {
            AiKeyTheme {
                MainScreen(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemState()
        applyHideFromRecents()
    }

    private fun applyHideFromRecents() {
        val hide = AppPrefs(this).hideFromRecents
        val activityManager = getSystemService(ActivityManager::class.java) ?: return
        runCatching {
            activityManager.appTasks.forEach { task ->
                task.setExcludeFromRecents(hide)
            }
        }
    }
}
