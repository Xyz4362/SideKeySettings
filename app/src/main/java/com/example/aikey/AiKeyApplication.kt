package com.example.aikey

import android.app.Application
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.data.AppPrefs
import com.example.aikey.input.KeyLogStore
import com.example.aikey.nfc.NfcController
import com.example.aikey.shortcuts.ShortcutController

class AiKeyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ShizukuManager.init(this)
        NfcController.init(this)
        ShortcutController.init(this)
        KeyLogStore.enabled = AppPrefs(this).logExportEnabled
    }
}
