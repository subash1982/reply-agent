package com.example.replyagent

import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * Invisible screen opened from the "Forward" button. It opens WhatsApp's chat with the
 * target number, with the message already typed. You press Send in WhatsApp.
 */
class ForwardActivity : Activity() {

    companion object {
        const val EXTRA_NUMBER = "number"
        const val EXTRA_TEXT = "text"
        const val EXTRA_PACKAGE = "package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent.getStringExtra(EXTRA_NUMBER).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val pkg = intent.getStringExtra(EXTRA_PACKAGE)
        getSystemService(NotificationManager::class.java)
            .cancel(intent.getIntExtra(Notifier.EXTRA_ID, -1))

        // WhatsApp's official "click to chat" link.
        val uri = Uri.parse("https://wa.me/$number?text=" + Uri.encode(text))
        // Try the WhatsApp the message came from, then the other one, then any app (e.g. browser).
        val targets: List<String?> = listOfNotNull(pkg, "com.whatsapp", "com.whatsapp.w4b").distinct() + listOf(null)
        val opened = targets.any { target ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri).apply { target?.let { setPackage(it) } })
                    true
                } catch (e: ActivityNotFoundException) {
                    false
                }
            }

        Prefs(this).addLog(if (opened) "Opened WhatsApp to forward to +$number" else "Could not open WhatsApp for +$number")
        if (!opened) Toast.makeText(this, "Couldn't open WhatsApp", Toast.LENGTH_LONG).show()
        finish()
    }
}
