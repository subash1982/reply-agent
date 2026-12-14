package com.example.replyagent

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle

/** Helpers for reading WhatsApp notifications and answering through their inline "Reply" action. */
object WhatsAppReply {

    val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    /** The notification's "Reply" action: the one that takes free text. */
    fun findReplyAction(n: Notification): Notification.Action? =
        n.actions?.firstOrNull { action ->
            action.remoteInputs?.any { it.allowFreeFormInput } == true
        }

    /** Chat name: the group name for groups, else the contact's name. */
    fun chatName(n: Notification): String? {
        val extras = n.extras
        val raw = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: return null
        // WhatsApp sometimes appends " (3 messages)" or "Group: Sender"-style decorations.
        return raw.toString()
            .replace(Regex("""\s*\(\d+\s+\S+\)$"""), "")
            .substringBefore(": ")
            .trim()
            .ifEmpty { null }
    }

    fun isGroup(n: Notification): Boolean =
        n.extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)

    /** Messages shown in the notification, oldest first. Sender is null for your own messages. */
    fun readConversation(n: Notification): List<ChatLine> {
        val extras = n.extras
        val parcels = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (parcels != null) {
            val messages = Notification.MessagingStyle.Message.getMessagesFromBundleArray(parcels)
            val lines = messages.mapNotNull { m ->
                val text = m.text?.toString()?.trim().orEmpty()
                if (text.isEmpty()) return@mapNotNull null
                val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    m.senderPerson?.name?.toString()
                } else {
                    @Suppress("DEPRECATION") m.sender?.toString()
                }
                ChatLine(sender, text)
            }
            if (lines.isNotEmpty()) return lines
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Contact"
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return emptyList()
        return listOf(ChatLine(title, text))
    }

    /** Fills WhatsApp's reply box with [text] and sends it. Returns false if the action expired. */
    fun send(context: Context, action: Notification.Action, text: String): Boolean {
        val inputs = action.remoteInputs ?: return false
        val results = Bundle().apply {
            inputs.forEach { putCharSequence(it.resultKey, text) }
        }
        val fillIn = Intent()
        RemoteInput.addResultsToIntent(inputs, fillIn, results)
        return try {
            action.actionIntent.send(context, 0, fillIn)
            true
        } catch (e: PendingIntent.CanceledException) {
            false
        }
    }
}
