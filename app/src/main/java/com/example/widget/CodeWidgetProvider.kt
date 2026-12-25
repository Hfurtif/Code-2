package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.example.R
import com.example.security.InternalLaunchBridge

class CodeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_code)

            val voicePi = InternalLaunchBridge.buildPendingIntent(
                context = context,
                requestCode = 1001,
                action = InternalLaunchBridge.ACTION_LAUNCH_VOICE
            )

            val writePi = InternalLaunchBridge.buildPendingIntent(
                context = context,
                requestCode = 1002,
                action = InternalLaunchBridge.ACTION_LAUNCH_WRITE
            )

            views.setOnClickPendingIntent(R.id.widget_btn_voice, voicePi)
            views.setOnClickPendingIntent(R.id.widget_btn_write, writePi)
            views.setOnClickPendingIntent(R.id.widget_title, writePi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
