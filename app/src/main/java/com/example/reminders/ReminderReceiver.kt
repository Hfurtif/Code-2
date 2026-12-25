package com.example.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.security.IntentDataValidator
import com.example.security.InternalLaunchBridge
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val title = IntentDataValidator.sanitizeTitle(intent.getStringExtra(EXTRA_TITLE))
        val isMorningBrief = intent.getBooleanExtra(EXTRA_IS_BRIEF, false)
        val fallbackId = (System.currentTimeMillis() and 0xFFFFFF).toInt()
        val notifId = IntentDataValidator.sanitizeNotifId(
            intent.getIntExtra(EXTRA_NOTIF_ID, 0),
            fallbackId
        )
        ensureChannel(context)

        val openIntent = if (isMorningBrief) {
            InternalLaunchBridge.buildPendingIntent(
                context = context,
                requestCode = notifId,
                action = InternalLaunchBridge.ACTION_OPEN_BRIEF
            )
        } else {
            PendingIntent.getActivity(
                context,
                notifId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val text = if (isMorningBrief) {
            "Touchez pour écouter votre brief du matin (agenda, météo, actus et tâches)."
        } else {
            title
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(if (isMorningBrief) "Brief du matin · Code" else "Rappel · Code")
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openIntent)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.notify(notifId, notification)

        // Si c'est le brief quotidien, reprogrammer pour le lendemain
        if (isMorningBrief) {
            val hour = IntentDataValidator.sanitizeHour(intent.getIntExtra(EXTRA_HOUR, 7))
            val minute = IntentDataValidator.sanitizeMinute(intent.getIntExtra(EXTRA_MINUTE, 30))
            ReminderScheduler.scheduleMorningBrief(context, hour, minute)
        }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Rappels et brief du matin",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications pour vos rappels locaux et le brief quotidien."
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "code_reminders"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_IS_BRIEF = "extra_is_brief"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_OPEN_BRIEF = "extra_open_brief"
    }
}

object ReminderScheduler {
    private const val BRIEF_REQUEST_CODE = 8801

    fun scheduleReminder(context: Context, title: String, triggerAtMillis: Long): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val id = (triggerAtMillis xor title.hashCode().toLong()).toInt()
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_NOTIF_ID, id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }.onFailure { return false }
        return true
    }

    fun scheduleMorningBrief(context: Context, hour: Int, minute: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_IS_BRIEF, true)
            putExtra(ReminderReceiver.EXTRA_NOTIF_ID, BRIEF_REQUEST_CODE)
            putExtra(ReminderReceiver.EXTRA_HOUR, hour)
            putExtra(ReminderReceiver.EXTRA_MINUTE, minute)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            BRIEF_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    fun cancelMorningBrief(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            BRIEF_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }
}
