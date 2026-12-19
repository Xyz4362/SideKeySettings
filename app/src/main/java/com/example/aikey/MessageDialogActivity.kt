package com.example.aikey

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

class MessageDialogActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "提示"
        val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("确定") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .setCancelable(true)
            .show()
    }

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
    }
}
