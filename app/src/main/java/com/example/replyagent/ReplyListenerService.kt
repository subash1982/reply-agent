package com.example.replyagent

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Watches WhatsApp notifications. For chosen contacts/keywords it replies automatically;
 * for everyone else it shows a suggested reply you can send with one tap.
 */
class ReplyListenerService : NotificationListenerService() {

    companion object {
        private val worker = Executors.newSingleThreadExecutor()

        /** chat name -> fingerprint of the last message we handled, so we never answer twice. */
        private val lastHandled = ConcurrentHashMap<String, String>()

        /** chat name -> time of the last automatic reply, for the cooldown. */
        private val lastAutoReply = ConcurrentHashMap<String, Long>()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in WhatsAppReply.PACKAGES) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val prefs = Prefs(this)
        if (!prefs.enabled) return

        val chat = WhatsAppReply.chatName(n) ?: return
        val isGroup = WhatsAppReply.isGroup(n)

        val conversation = WhatsAppReply.readConversation(n)
        val latest = conversation.lastOrNull() ?: return
        // Last message is yours (e.g. right after the agent replied): nothing to answer.
        if (latest.sender == null) return

        val fingerprint = "${latest.sender}|${latest.text}"
        if (lastHandled.put(chat, fingerprint) == fingerprint) return

        // Forwarding: no AI needed, works even without an API key.
        prefs.forwardTargets(chat, latest.text).forEach { target ->
            val text = if (isGroup) "Fwd from $chat (${latest.sender}): ${latest.text}"
            else "Fwd from $chat: ${latest.text}"
            val auto = prefs.autoForward &&
                AutoSendService.enqueue(AutoSendService.Job(target, text, sbn.packageName, chat))
            if (auto) {
                prefs.addLog("Auto-forwarding $chat → +$target")
            } else {
                Notifier.forwardPrompt(this, sbn.packageName, chat, target, text)
                prefs.addLog("Forward ready: $chat → +$target")
            }
        }

        // AI replies (optional, off by default)
        if (!prefs.aiReplies || prefs.apiKey.isBlank()) return
        val action = WhatsAppReply.findReplyAction(n) ?: return
        if (isGroup && !prefs.includeGroups) return

        val keyword = prefs.matchingKeyword(latest.text)
        val autoMatch = prefs.isAutoContact(chat) || keyword != null
        val cooldownMs = prefs.cooldownMinutes * 60_000L
        val coolingDown = System.currentTimeMillis() - (lastAutoReply[chat] ?: 0L) < cooldownMs
        val autoSend = autoMatch && !coolingDown

        if (!autoSend && !prefs.suggestOthers) return

        val apiKey = prefs.apiKey
        val instructions = prefs.instructions
        val preferredModel = prefs.preferredModel
        worker.execute {
            val result = GeminiReplier(apiKey, preferredModel).draft(instructions, chat, isGroup, conversation)
            when (result) {
                is DraftResult.Reply -> prefs.lastModel = result.model
                is DraftResult.NoReplyNeeded -> prefs.lastModel = result.model
                is DraftResult.Failed -> {}
            }
            when (result) {
                is DraftResult.Reply -> {
                    if (autoSend) {
                        if (WhatsAppReply.send(this, action, result.text)) {
                            lastAutoReply[chat] = System.currentTimeMillis()
                            prefs.addLog("AUTO → $chat: ${result.text}")
                            Notifier.autoReplied(this, chat, result.text)
                        } else {
                            prefs.addLog("Could not send to $chat (notification gone)")
                        }
                    } else {
                        Notifier.suggest(this, chat, result.text, action)
                        prefs.addLog("Suggested for $chat: ${result.text}")
                    }
                }
                is DraftResult.NoReplyNeeded -> prefs.addLog("No reply needed: $chat")
                is DraftResult.Failed -> prefs.addLog("Error for $chat: ${result.reason}")
            }
        }
    }
}
