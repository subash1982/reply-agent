package com.example.replyagent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Our own notifications: suggested replies (with Send / Edit buttons) and auto-reply receipts. */
object Notifier {
    private const val CH_SUGGEST = "suggestions"
    private const val CH_AUTO = "auto_replies"
    private const val CH_FORWARD = "forwards"
    const val EXTRA_ID = "id"
    const val KEY_EDITED = "edited_text"
    const val ACTION_SEND = "com.example.replyagent.SEND"
    const val ACTION_EDIT = "com.example.replyagent.EDIT"
    const val ACTION_DISMISS = "com.example.replyagent.DISMISS"

    data class Pending(val chat: String, val text: String, val action: Notification.Action)

    /** Suggestions waiting for a tap. Kept in memory: they expire if the app is killed. */
    val pending = ConcurrentHashMap<Int, Pending>()
    private val ids = AtomicInteger(1000)

    private fun manager(ctx: Context): NotificationManager {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_SUGGEST, "Suggested replies", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_AUTO, "Automatic replies sent", NotificationManager.IMPORTANCE_LOW)
        )
        return nm
    }

    fun suggest(ctx: Context, chat: String, text: String, waAction: Notification.Action) {
        val id = ids.incrementAndGet()
        pending[id] = Pending(chat, text, waAction)

        fun intent(action: String, mutable: Boolean): PendingIntent {
            val i = Intent(ctx, SuggestionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(ctx, id * 10 + action.length, i, flags)
        }

        val editInput = RemoteInput.Builder(KEY_EDITED).setLabel("Edit reply").build()
        val editAction = Notification.Action.Builder(null, "Edit & send", intent(ACTION_EDIT, true))
            .addRemoteInput(editInput)
            .build()

        val n = Notification.Builder(ctx, CH_SUGGEST)
            .setSmallIcon(R.drawable.ic_agent)
            .setContentTitle("Reply to $chat?")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .addAction(Notification.Action.Builder(null, "Send", intent(ACTION_SEND, false)).build())
            .addAction(editAction)
            .addAction(Notification.Action.Builder(null, "Dismiss", intent(ACTION_DISMISS, false)).build())
            .setAutoCancel(true)
            .build()
        manager(ctx).notify(id, n)
    }

    /** "Forward this message?" notification. Tapping opens WhatsApp with the text ready to send. */
    fun forwardPrompt(ctx: Context, waPackage: String, chat: String, number: String, text: String) {
        val nm = manager(ctx)
        nm.createNotificationChannel(
            NotificationChannel(CH_FORWARD, "Messages to forward", NotificationManager.IMPORTANCE_HIGH)
        )
        val id = ids.incrementAndGet()
        val open = Intent(ctx, ForwardActivity::class.java)
            .putExtra(ForwardActivity.EXTRA_NUMBER, number)
            .putExtra(ForwardActivity.EXTRA_TEXT, text)
            .putExtra(ForwardActivity.EXTRA_PACKAGE, waPackage)
            .putExtra(EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val forwardPi = PendingIntent.getActivity(
            ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val dismissPi = PendingIntent.getBroadcast(
            ctx, id,
            Intent(ctx, SuggestionReceiver::class.java).setAction(ACTION_DISMISS).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, CH_FORWARD)
            .setSmallIcon(R.drawable.ic_agent)
            .setContentTitle("Forward $chat's message to +$number?")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(forwardPi)
            .addAction(Notification.Action.Builder(null, "Forward", forwardPi).build())
            .addAction(Notification.Action.Builder(null, "Dismiss", dismissPi).build())
            .setAutoCancel(true)
            .build()
        nm.notify(id, n)
    }

    fun autoReplied(ctx: Context, chat: String, text: String) {
        val n = Notification.Builder(ctx, CH_AUTO)
            .setSmallIcon(R.drawable.ic_agent)
            .setContentTitle("Auto-replied to $chat")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        manager(ctx).notify(ids.incrementAndGet(), n)
    }

    fun cancel(ctx: Context, id: Int) = manager(ctx).cancel(id)
}
