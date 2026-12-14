package com.example.replyagent

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var swEnabled: Switch
    // Forwarding
    private lateinit var etFwdWords: EditText
    private lateinit var etFwdNumber: EditText
    private lateinit var swAutoForward: Switch
    private lateinit var etForward: EditText
    // AI replies
    private lateinit var swAi: Switch
    private lateinit var aiSection: LinearLayout
    private lateinit var etKey: EditText
    private lateinit var etContacts: EditText
    private lateinit var etKeywords: EditText
    private lateinit var swSuggest: Switch
    private lateinit var swGroups: Switch
    private lateinit var etCooldown: EditText
    private lateinit var etInstructions: EditText
    private lateinit var etModel: EditText
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        status = findViewById(R.id.status)
        swEnabled = findViewById(R.id.swEnabled)
        etFwdWords = findViewById(R.id.etFwdWords)
        etFwdNumber = findViewById(R.id.etFwdNumber)
        swAutoForward = findViewById(R.id.swAutoForward)
        etForward = findViewById(R.id.etForward)
        swAi = findViewById(R.id.swAi)
        aiSection = findViewById(R.id.aiSection)
        etKey = findViewById(R.id.etKey)
        etContacts = findViewById(R.id.etContacts)
        etKeywords = findViewById(R.id.etKeywords)
        swSuggest = findViewById(R.id.swSuggest)
        swGroups = findViewById(R.id.swGroups)
        etCooldown = findViewById(R.id.etCooldown)
        etInstructions = findViewById(R.id.etInstructions)
        etModel = findViewById(R.id.etModel)
        log = findViewById(R.id.log)

        swEnabled.isChecked = prefs.enabled
        etFwdWords.setText(prefs.forwardWords)
        etFwdNumber.setText(prefs.forwardNumber)
        swAutoForward.isChecked = prefs.autoForward
        etForward.setText(prefs.forwardRules)
        swAi.isChecked = prefs.aiReplies
        etKey.setText(prefs.apiKey)
        etContacts.setText(prefs.autoContacts)
        etKeywords.setText(prefs.autoKeywords)
        swSuggest.isChecked = prefs.suggestOthers
        swGroups.isChecked = prefs.includeGroups
        etCooldown.setText(prefs.cooldownMinutes.toString())
        etInstructions.setText(prefs.instructions)
        etModel.setText(prefs.modelOverride)

        swEnabled.setOnCheckedChangeListener { _, on ->
            prefs.enabled = on
            refresh()
        }
        swAutoForward.setOnCheckedChangeListener { _, on ->
            prefs.autoForward = on
            if (on && !AutoSendService.isRunning) {
                Toast.makeText(this, "Now turn on \"Reply Agent auto-forward\" in Accessibility", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            refresh()
        }
        swAi.setOnCheckedChangeListener { _, on ->
            prefs.aiReplies = on
            refresh()
        }
        findViewById<Button>(R.id.btnAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btnSave).setOnClickListener {
            save()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnTest).setOnClickListener { testDraft() }
        findViewById<Button>(R.id.btnClear).setOnClickListener {
            prefs.clearLog()
            refresh()
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    private fun save() {
        prefs.forwardWords = etFwdWords.text.toString()
        prefs.forwardNumber = etFwdNumber.text.toString()
        prefs.forwardRules = etForward.text.toString()
        prefs.apiKey = etKey.text.toString()
        prefs.autoContacts = etContacts.text.toString()
        prefs.autoKeywords = etKeywords.text.toString()
        prefs.suggestOthers = swSuggest.isChecked
        prefs.includeGroups = swGroups.isChecked
        prefs.cooldownMinutes = etCooldown.text.toString().toIntOrNull() ?: 2
        prefs.instructions = etInstructions.text.toString()
        prefs.modelOverride = etModel.text.toString()
        refresh()
    }

    private fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        return enabled.contains(packageName)
    }

    private fun refresh() {
        aiSection.visibility = if (prefs.aiReplies) View.VISIBLE else View.GONE
        val hasForward = prefs.forwardWords.isNotBlank() && prefs.forwardNumber.any { it.isDigit() }
        val (text, color) = when {
            !hasNotificationAccess() -> "Step 1: tap \"Allow notification access\" and switch on Reply Agent." to "#FFF3CD"
            !hasForward && prefs.forwardRules.isBlank() && !prefs.aiReplies ->
                "Step 2: type the word and the number to forward to, then tap Save." to "#FFF3CD"
            prefs.aiReplies && prefs.apiKey.isBlank() -> "AI replies need your Gemini API key." to "#FFF3CD"
            !prefs.enabled -> "Ready. Turn the agent on to start." to "#E7F1FF"
            prefs.autoForward && !AutoSendService.isRunning ->
                "Agent is on, but automatic sending needs Accessibility: Settings → Accessibility → Reply Agent auto-forward. Until then, forwards wait for your tap." to "#FFF3CD"
            hasForward ->
                "Agent is ON. Messages containing \"${prefs.forwardWords}\" go to ${prefs.forwardNumber}" +
                    (if (prefs.autoForward) " automatically." else " when you tap Forward.") to "#D1F2DD"
            else -> "Agent is ON and watching WhatsApp." to "#D1F2DD"
        }
        status.text = text
        status.setBackgroundColor(Color.parseColor(color))
        log.text = prefs.log.joinToString("\n\n").ifEmpty { "Nothing yet." }
    }

    private fun testDraft() {
        save()
        if (prefs.apiKey.isBlank()) {
            Toast.makeText(this, "Add your API key first", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Asking Gemini…", Toast.LENGTH_SHORT).show()
        val key = prefs.apiKey
        val instructions = prefs.instructions
        val preferredModel = prefs.preferredModel
        Thread {
            val sample = listOf(
                ChatLine("Alex", "Hey! Are you coming to dinner on Friday?"),
                ChatLine("Alex", "We're thinking 7:30 at the usual place"),
            )
            val result = GeminiReplier(key, preferredModel).draft(instructions, "Alex", false, sample)
            val msg = when (result) {
                is DraftResult.Reply -> "Sample reply to Alex (${result.model}):\n${result.text}"
                is DraftResult.NoReplyNeeded -> "Gemini decided no reply was needed."
                is DraftResult.Failed -> "Test failed: ${result.reason}"
            }
            when (result) {
                is DraftResult.Reply -> prefs.lastModel = result.model
                is DraftResult.NoReplyNeeded -> prefs.lastModel = result.model
                is DraftResult.Failed -> {}
            }
            runOnUiThread {
                prefs.addLog("TEST: $msg")
                refresh()
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }.start()
    }
}
