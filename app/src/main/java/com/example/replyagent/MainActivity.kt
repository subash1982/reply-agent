package com.example.replyagent

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var swEnabled: Switch
    private lateinit var etKey: EditText
    private lateinit var etContacts: EditText
    private lateinit var etKeywords: EditText
    private lateinit var swSuggest: Switch
    private lateinit var swGroups: Switch
    private lateinit var etCooldown: EditText
    private lateinit var etInstructions: EditText
    private lateinit var etModel: EditText
    private lateinit var etForward: EditText
    private lateinit var swAutoForward: Switch
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        status = findViewById(R.id.status)
        swEnabled = findViewById(R.id.swEnabled)
        etKey = findViewById(R.id.etKey)
        etContacts = findViewById(R.id.etContacts)
        etKeywords = findViewById(R.id.etKeywords)
        swSuggest = findViewById(R.id.swSuggest)
        swGroups = findViewById(R.id.swGroups)
        etCooldown = findViewById(R.id.etCooldown)
        etInstructions = findViewById(R.id.etInstructions)
        etModel = findViewById(R.id.etModel)
        etForward = findViewById(R.id.etForward)
        swAutoForward = findViewById(R.id.swAutoForward)
        log = findViewById(R.id.log)

        etKey.setText(prefs.apiKey)
        swEnabled.isChecked = prefs.enabled
        etContacts.setText(prefs.autoContacts)
        etKeywords.setText(prefs.autoKeywords)
        swSuggest.isChecked = prefs.suggestOthers
        swGroups.isChecked = prefs.includeGroups
        etCooldown.setText(prefs.cooldownMinutes.toString())
        etInstructions.setText(prefs.instructions)
        etModel.setText(prefs.modelOverride)
        etForward.setText(prefs.forwardRules)
        swAutoForward.isChecked = prefs.autoForward
        swAutoForward.setOnCheckedChangeListener { _, on ->
            prefs.autoForward = on
            if (on && !AutoSendService.isRunning) {
                Toast.makeText(this, "Now turn on \"Reply Agent auto-forward\" in Accessibility", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            refresh()
        }
        swEnabled.setOnCheckedChangeListener { _, on ->
            prefs.enabled = on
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
        prefs.apiKey = etKey.text.toString()
        prefs.autoContacts = etContacts.text.toString()
        prefs.autoKeywords = etKeywords.text.toString()
        prefs.suggestOthers = swSuggest.isChecked
        prefs.includeGroups = swGroups.isChecked
        prefs.cooldownMinutes = etCooldown.text.toString().toIntOrNull() ?: 2
        prefs.instructions = etInstructions.text.toString()
        prefs.modelOverride = etModel.text.toString()
        prefs.forwardRules = etForward.text.toString()
        refresh()
    }

    private fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        return enabled.contains(packageName)
    }

    private fun refresh() {
        val (text, color) = when {
            !hasNotificationAccess() -> "Step 1: tap the button below and allow notification access for Reply Agent." to "#FFF3CD"
            prefs.apiKey.isBlank() -> "Step 2: paste your free Gemini API key (from aistudio.google.com) and tap Save." to "#FFF3CD"
            !prefs.enabled -> "Ready. Turn the agent on to start." to "#E7F1FF"
            prefs.autoForward && !AutoSendService.isRunning ->
                "Auto-forward is on, but Accessibility access is off. Turn on \"Reply Agent auto-forward\" in Settings → Accessibility, or forwards will wait for your tap." to "#FFF3CD"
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
