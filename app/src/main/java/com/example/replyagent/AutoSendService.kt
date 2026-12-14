package com.example.replyagent

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque

/**
 * Optional fully automatic forwarding. Opens WhatsApp's chat with the target number
 * (message already typed via the wa.me link), checks the typed text is ours, and
 * presses Send. Falls back to the tap-to-forward notification if anything goes wrong.
 */
class AutoSendService : AccessibilityService() {

    data class Job(val number: String, val text: String, val waPackage: String, val chat: String)

    companion object {
        private var instance: AutoSendService? = null
        private val main = Handler(Looper.getMainLooper())
        private const val TIMEOUT_MS = 15_000L

        val isRunning: Boolean get() = instance != null

        /** Queues an automatic forward. Returns false if auto-send isn't possible right now. */
        fun enqueue(job: Job): Boolean {
            val svc = instance ?: return false
            val keyguard = svc.getSystemService(KeyguardManager::class.java)
            if (keyguard.isKeyguardLocked) return false
            main.post { svc.queue.add(job); svc.startNext() }
            return true
        }
    }

    private val queue = ArrayDeque<Job>()
    private var current: Job? = null
    private val timeout = Runnable { giveUp("WhatsApp didn't show the chat in time") }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    private fun startNext() {
        if (current != null) return
        val job = queue.poll() ?: return
        current = job
        val uri = Uri.parse("https://wa.me/${job.number}?text=" + Uri.encode(job.text))
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .setPackage(job.waPackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            startActivity(intent)
            main.postDelayed(timeout, TIMEOUT_MS)
        } catch (e: ActivityNotFoundException) {
            giveUp("WhatsApp not found")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val job = current ?: return
        if (event?.packageName?.toString() != job.waPackage) return
        val root = rootInActiveWindow ?: return

        // Safety: only press Send when our message is the text in the box.
        val snippet = job.text.take(20)
        if (!containsText(root, snippet)) return

        val send = root.findAccessibilityNodeInfosByViewId("${job.waPackage}:id/send").firstOrNull()
            ?: findByDescription(root, "Send")
            ?: return
        var clickable: AccessibilityNodeInfo? = send
        while (clickable != null && !clickable.isClickable) clickable = clickable.parent
        if (clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) return

        main.removeCallbacks(timeout)
        current = null
        Prefs(this).addLog("AUTO-FORWARDED ${job.chat} → +${job.number}: ${job.text}")
        // Leave WhatsApp after the message goes out, then do the next one.
        main.postDelayed({
            performGlobalAction(GLOBAL_ACTION_HOME)
            startNext()
        }, 1_200)
    }

    private fun giveUp(reason: String) {
        val job = current ?: return
        main.removeCallbacks(timeout)
        current = null
        Prefs(this).addLog("Auto-forward failed ($reason). Tap the notification to forward.")
        Notifier.forwardPrompt(this, job.waPackage, job.chat, job.number, job.text)
        startNext()
    }

    private fun containsText(node: AccessibilityNodeInfo, snippet: String): Boolean {
        if (node.text?.toString()?.contains(snippet) == true) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (containsText(child, snippet)) return true
        }
        return false
    }

    private fun findByDescription(node: AccessibilityNodeInfo, desc: String): AccessibilityNodeInfo? {
        if (node.contentDescription?.toString().equals(desc, ignoreCase = true)) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findByDescription(child, desc)?.let { return it }
        }
        return null
    }
}
