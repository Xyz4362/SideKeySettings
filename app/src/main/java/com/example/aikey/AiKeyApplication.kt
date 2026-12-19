package com.example.aikey

import android.app.Application
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.data.AppPrefs
import com.example.aikey.input.KeyLogStore

class AiKeyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ShizukuManager.init(this)
        KeyLogStore.enabled = AppPrefs(this).logExportEnabled
    }
}
