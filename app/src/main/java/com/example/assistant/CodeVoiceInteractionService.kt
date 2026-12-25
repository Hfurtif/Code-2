package com.example.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.example.security.InternalLaunchBridge

class CodeVoiceInteractionService : VoiceInteractionService()

class CodeVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return CodeVoiceInteractionSession(this)
    }
}

private class CodeVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // Lance Code via le canal interne de confiance (aucun extra lu depuis un Intent externe).
        InternalLaunchBridge.launchDirectly(context, InternalLaunchBridge.ACTION_LAUNCH_VOICE)
        hide()
    }
}
