package com.example.replyagent

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** Handles the Send / Edit & send / Dismiss buttons on a suggested reply. */
class SuggestionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(Notifier.EXTRA_ID, -1)
        val item = Notifier.pending.remove(id)
        Notifier.cancel(context, id)
        if (intent.action == Notifier.ACTION_DISMISS) return

        if (item == null) {
            Toast.makeText(context, "This suggestion expired. Reply in WhatsApp.", Toast.LENGTH_LONG).show()
            return
        }

        val text = if (intent.action == Notifier.ACTION_EDIT) {
            RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_EDITED)?.toString()
        } else {
            item.text
        }
        if (text.isNullOrBlank()) return

        val prefs = Prefs(context)
        if (WhatsAppReply.send(context, item.action, text)) {
            prefs.addLog("SENT → ${item.chat}: $text")
        } else {
            prefs.addLog("Could not send to ${item.chat} (WhatsApp notification gone)")
            Toast.makeText(context, "Couldn't send: open WhatsApp to reply.", Toast.LENGTH_LONG).show()
        }
    }
}
