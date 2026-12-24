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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeoutOrNull

data class OverlayConfirmationRequest(
    val title: String,
    val description: String
)

/**
 * Bulle flottante du Mode Agent et des confirmations hors application.
 * - Affiche toujours un gros bouton STOP visible.
 * - Permet de confirmer ou d'annuler une action sensible même lorsqu'une autre app est au premier plan.
 * - Sans réponse après 30 s, annule automatiquement l'action.
 */
class AgentOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var labelView: TextView? = null
    private var confirmContainer: LinearLayout? = null
    private var confirmTitleView: TextView? = null
    private var confirmDetailView: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                resolvePendingConfirmation(false)
                _stopRequests.tryEmit(Unit)
                removeBubble()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CONFIRM_YES -> {
                resolvePendingConfirmation(true)
                renderCurrentState(currentStepText)
                return START_NOT_STICKY
            }
            ACTION_CONFIRM_NO -> {
                resolvePendingConfirmation(false)
                renderCurrentState(currentStepText)
                return START_NOT_STICKY
            }
        }

        val stepText = intent?.getStringExtra(EXTRA_STEP_TEXT) ?: currentStepText
        currentStepText = stepText
        startForeground(NOTIF_ID, buildNotification(stepText, activeConfirmation.value))

        if (Settings.canDrawOverlays(this)) {
            mainHandler.post {
                ensureBubbleAttached()
                renderCurrentState(stepText)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        resolvePendingConfirmation(false)
        removeBubble()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureBubbleAttached() {
        if (bubbleView != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F1C19"))
                cornerRadius = 38f
                setStroke(3, Color.parseColor("#54E0A4"))
            }
        }

        // Ligne principale : état + bouton STOP toujours présent
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tv = TextView(this).apply {
            text = currentStepText
            setTextColor(Color.parseColor("#EAF5F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 18
            }
        }
        labelView = tv

        val stopBtn = Button(this).apply {
            text = "STOP"
            setTextColor(Color.parseColor("#07110F"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(28, 12, 28, 12)
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF7A66"))
                cornerRadius = 28f
            }
            setOnClickListener {
                resolvePendingConfirmation(false)
                _stopRequests.tryEmit(Unit)
                removeBubble()
                stopSelf()
            }
        }
        topRow.addView(tv)
        topRow.addView(stopBtn)
        root.addView(topRow)

        // Zone de confirmation sensible (affichée uniquement lorsqu'une confirmation est en attente)
        val confirmBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 14, 0, 0)
        }
        val cTitle = TextView(this).apply {
            setTextColor(Color.parseColor("#EAF5F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val cDetail = TextView(this).apply {
            setTextColor(Color.parseColor("#8CA69D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 4, 0, 12)
            maxLines = 4
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancelBtn = Button(this).apply {
            text = "Annuler"
            setTextColor(Color.parseColor("#FF7A66"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#162823"))
                cornerRadius = 28f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 12 }
            setOnClickListener {
                resolvePendingConfirmation(false)
                renderCurrentState(currentStepText)
            }
        }
        val confirmBtn = Button(this).apply {
            text = "Confirmer"
            setTextColor(Color.parseColor("#07110F"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#54E0A4"))
                cornerRadius = 28f
            }
            setOnClickListener {
                resolvePendingConfirmation(true)
                renderCurrentState(currentStepText)
            }
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(confirmBtn)
        confirmBox.addView(cTitle)
        confirmBox.addView(cDetail)
        confirmBox.addView(btnRow)
        root.addView(confirmBox)

        confirmContainer = confirmBox
        confirmTitleView = cTitle
        confirmDetailView = cDetail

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
            wm.addView(root, params)
            bubbleView = root
        }
    }

    private fun renderCurrentState(stepText: String) {
        labelView?.text = stepText
        val pending = activeConfirmation.value
        if (pending != null) {
            confirmTitleView?.text = pending.title
            confirmDetailView?.text = pending.description
            confirmContainer?.visibility = View.VISIBLE
        } else {
            confirmContainer?.visibility = View.GONE
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification(stepText, pending))
    }

    private fun removeBubble() {
        val view = bubbleView ?: return
        runCatching { windowManager?.removeView(view) }
        bubbleView = null
        labelView = null
        confirmContainer = null
        confirmTitleView = null
        confirmDetailView = null
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Mode agent Code", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun buildNotification(text: String, pending: OverlayConfirmationRequest?): Notification {
        val stopPi = PendingIntent.getService(
            this,
            0,
            Intent(this, AgentOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(pending?.title ?: "Code · Mode agent")
            .setContentText(pending?.description ?: text)
            .setOngoing(true)
            .setSilent(pending == null)
            .setPriority(if (pending != null) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)

        if (pending != null) {
            val yesPi = PendingIntent.getService(
                this,
                1,
                Intent(this, AgentOverlayService::class.java).setAction(ACTION_CONFIRM_YES),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val noPi = PendingIntent.getService(
                this,
                2,
                Intent(this, AgentOverlayService::class.java).setAction(ACTION_CONFIRM_NO),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_menu_send, "Confirmer", yesPi)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Annuler", noPi)
        }
        builder.addAction(android.R.drawable.ic_delete, "STOP", stopPi)
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "code_agent_overlay_v2"
        private const val NOTIF_ID = 4209
        private const val ACTION_STOP = "com.example.accessibility.AGENT_STOP"
        private const val ACTION_CONFIRM_YES = "com.example.accessibility.AGENT_CONFIRM_YES"
        private const val ACTION_CONFIRM_NO = "com.example.accessibility.AGENT_CONFIRM_NO"
        private const val EXTRA_STEP_TEXT = "extra_step_text"
        const val CONFIRMATION_TIMEOUT_MS = 30_000L

        @Volatile
        private var currentStepText: String = "Mode agent actif"

        @Volatile
        private var pendingDeferred: CompletableDeferred<Boolean>? = null

        private val _activeConfirmation = MutableStateFlow<OverlayConfirmationRequest?>(null)
        val activeConfirmation = _activeConfirmation

        private val _stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val stopRequests = _stopRequests.asSharedFlow()

        fun startOrUpdate(context: Context, stepText: String) {
            currentStepText = stepText
            val intent = Intent(context, AgentOverlayService::class.java).putExtra(EXTRA_STEP_TEXT, stepText)
            runCatching { context.startForegroundService(intent) }
        }

        /**
         * Affiche une confirmation dans la bulle flottante (même au-dessus d'une autre application).
         * Annule automatiquement après 30 s sans réponse.
         */
        suspend fun requestConfirmation(
            context: Context,
            title: String,
            description: String,
            timeoutMs: Long = CONFIRMATION_TIMEOUT_MS,
            stopOnFinish: Boolean = false
        ): Boolean {
            if (!Settings.canDrawOverlays(context)) {
                return false
            }
            val previousText = currentStepText
            val deferred = CompletableDeferred<Boolean>()
            pendingDeferred?.complete(false)
            pendingDeferred = deferred
            _activeConfirmation.value = OverlayConfirmationRequest(title, description)
            startOrUpdate(context, "Confirmation requise")

            val result = withTimeoutOrNull(timeoutMs) {
                deferred.await()
            } ?: false

            if (pendingDeferred === deferred) {
                pendingDeferred = null
                _activeConfirmation.value = null
            }
            if (stopOnFinish) {
                stop(context)
            } else {
                startOrUpdate(context, previousText)
            }
            return result
        }

        fun resolvePendingConfirmation(approved: Boolean) {
            val deferred = pendingDeferred
            pendingDeferred = null
            _activeConfirmation.value = null
            deferred?.complete(approved)
        }

        fun stop(context: Context) {
            resolvePendingConfirmation(false)
            runCatching { context.stopService(Intent(context, AgentOverlayService::class.java)) }
        }
    }
}
