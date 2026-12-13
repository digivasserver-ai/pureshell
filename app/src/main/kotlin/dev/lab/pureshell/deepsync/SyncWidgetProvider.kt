package dev.lab.pureshell.deepsync

import dev.lab.pureshell.R

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Home screen widget — Dextop pattern (AppWidgetProvider).
 * Shows sync health at a glance; tap to open the app.
 */
class SyncWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.sync_widget)

            // Tap opens MainActivity
            val launchIntent = Intent(context, DashboardActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(context, 0, launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            // Read shizuku status for the widget text
            val shizuku = try {
                val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "ps -A 2>/dev/null | grep -c shizuku_server"))
                val output = java.io.BufferedReader(java.io.InputStreamReader(process.inputStream))
                    .readText().trim()
                process.waitFor()
                if ((output.toIntOrNull() ?: 0) > 0) "Shizuku: UP" else "Shizuku: down"
            } catch (_: Exception) {
                "Shizuku: unknown"
            }

            views.setTextViewText(R.id.widget_status, "Deepsync\n$shizuku")

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }
}
