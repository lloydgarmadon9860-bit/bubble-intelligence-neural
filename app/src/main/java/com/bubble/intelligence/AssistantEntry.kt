package com.bubble.intelligence

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

class AssistEntry : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!getSystemService(KeyguardManager::class.java).isDeviceLocked) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        finish()
    }
}

class BubbleVoiceService : VoiceInteractionService()

class BubbleVoiceSessions : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        object : VoiceInteractionSession(this) {
            override fun onCreate() {
                super.onCreate()
                setUiEnabled(false)
                setDisabledShowContext(SHOW_WITH_ASSIST or SHOW_WITH_SCREENSHOT)
            }

            override fun onShow(args: Bundle?, showFlags: Int) {
                super.onShow(args, showFlags)
                if (!this@BubbleVoiceSessions.getSystemService(KeyguardManager::class.java).isDeviceLocked) {
                    runCatching { startAssistantActivity(Intent(this@BubbleVoiceSessions, MainActivity::class.java)) }
                }
                hide()
            }
        }
}
