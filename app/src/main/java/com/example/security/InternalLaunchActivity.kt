package com.example.security

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TrustedLaunchDirective(
    val launchVoice: Boolean = false,
    val launchWrite: Boolean = false,
    val openBrief: Boolean = false,
    val nonce: Long = 0L
)

/**
 * Canal interne en mémoire entre les composants système/privés de l'application
 * (session VoiceInteraction, widget, tuile rapide, notification de brief)
 * et MainActivity. MainActivity ne lit ainsi aucun extra provenant d'un Intent externe.
 */
object InternalLaunchBridge {
    private val _directive = MutableStateFlow(TrustedLaunchDirective())
    val directive: StateFlow<TrustedLaunchDirective> = _directive.asStateFlow()

    fun dispatch(launchVoice: Boolean = false, launchWrite: Boolean = false, openBrief: Boolean = false) {
        if (!launchVoice && !launchWrite && !openBrief) return
        _directive.value = TrustedLaunchDirective(
            launchVoice = launchVoice,
            launchWrite = launchWrite,
            openBrief = openBrief,
            nonce = System.nanoTime()
        )
    }

    fun consume() {
        _directive.value = TrustedLaunchDirective()
    }

    fun buildPendingIntent(
        context: Context,
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, InternalLaunchActivity::class.java).apply {
            this.action = action
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun launchDirectly(context: Context, action: String) {
        when (action) {
            ACTION_LAUNCH_VOICE -> dispatch(launchVoice = true)
            ACTION_LAUNCH_WRITE -> dispatch(launchWrite = true)
            ACTION_OPEN_BRIEF -> dispatch(openBrief = true)
            else -> return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { context.startActivity(intent) }
    }

    const val ACTION_LAUNCH_VOICE = "com.lemillion.code.internal.LAUNCH_VOICE"
    const val ACTION_LAUNCH_WRITE = "com.lemillion.code.internal.LAUNCH_WRITE"
    const val ACTION_OPEN_BRIEF = "com.lemillion.code.internal.OPEN_BRIEF"
}

/**
 * Activité interne non exportée (`android:exported="false"`).
 * Reçoit uniquement les PendingIntent immuables créés par les composants de Code
 * (widget, tuile de réglages rapides, notifications de brief) afin qu'aucune application
 * tierce ne puisse déclencher le microphone.
 */
class InternalLaunchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = IntentDataValidator.sanitizeAction(intent?.action)
        when (action) {
            InternalLaunchBridge.ACTION_LAUNCH_VOICE ->
                InternalLaunchBridge.dispatch(launchVoice = true)
            InternalLaunchBridge.ACTION_LAUNCH_WRITE ->
                InternalLaunchBridge.dispatch(launchWrite = true)
            InternalLaunchBridge.ACTION_OPEN_BRIEF ->
                InternalLaunchBridge.dispatch(openBrief = true)
        }
        val mainIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(mainIntent) }
        finish()
    }
}
