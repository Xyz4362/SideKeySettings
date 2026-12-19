package com.example.aikey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.aikey.data.AppPrefs
import com.example.aikey.service.AiKeyService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = AppPrefs(context)
        if (prefs.serviceEnabled && prefs.autoStartEnabled) {
            AiKeyService.start(context)
        }
    }
}
