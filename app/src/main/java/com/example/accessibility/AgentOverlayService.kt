package com.example.accessibility

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Bulle flottante du Mode Agent affichant l'étape en cours avec un gros bouton STOP.
 * Se replie proprement sur une notification permanente si la superposition n'est pas accordée.
 */
class AgentOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var labelView: TextView? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            _stopRequests.tryEmit(Unit)
            removeBubble()
            stopSelf()
            return START_NOT_STICKY
        }

        val stepText = intent?.getStringExtra(EXTRA_STEP_TEXT) ?: "Mode agent actif"
        startForeground(NOTIF_ID, buildNotification(stepText))

        if (Settings.canDrawOverlays(this)) {
            showOrUpdateBubble(stepText)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        removeBubble()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showOrUpdateBubble(text: String) {
        if (bubbleView != null) {
            labelView?.text = text
            return
        }
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 20, 20, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E616151B"))
                cornerRadius = 64f
                setStroke(2, Color.parseColor("#8E93C9"))
            }
        }

        val tv = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor("#F2EFE8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 20
            }
        }
        labelView = tv

        val stopBtn = Button(this).apply {
            this.text = "STOP"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(28, 12, 28, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D94A4A"))
                cornerRadius = 40f
            }
            setOnClickListener {
                _stopRequests.tryEmit(Unit)
                removeBubble()
                stopSelf()
            }
        }

        container.addView(tv)
        container.addView(stopBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
        }

        runCatching {
            wm.addView(container, params)
            bubbleView = container
        }
    }

    private fun removeBubble() {
        val view = bubbleView ?: return
        runCatching { windowManager?.removeView(view) }
        bubbleView = null
        labelView = null
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Mode agent Code", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val stopPi = PendingIntent.getService(
            this,
            0,
            Intent(this, AgentOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Code · Mode agent")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "STOP", stopPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "code_agent_overlay"
        private const val NOTIF_ID = 4209
        private const val ACTION_STOP = "com.example.accessibility.AGENT_STOP"
        private const val EXTRA_STEP_TEXT = "extra_step_text"

        private val _stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val stopRequests = _stopRequests.asSharedFlow()

        fun startOrUpdate(context: Context, stepText: String) {
            val intent = Intent(context, AgentOverlayService::class.java).putExtra(EXTRA_STEP_TEXT, stepText)
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, AgentOverlayService::class.java)) }
        }
    }
}
