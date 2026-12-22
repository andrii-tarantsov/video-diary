package dev.videodiary

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Opens the app on the record screen, where the recording starts by itself. Also used by the app shortcut. */
const val ACTION_RECORD = "dev.videodiary.action.RECORD"

/** A one-button widget for the home screen. */
class RecordWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_RECORD)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val views = RemoteViews(context.packageName, R.layout.widget_record)
        views.setOnClickPendingIntent(
            R.id.widget_record,
            PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE),
        )
        manager.updateAppWidget(ids, views)
    }

    companion object {
        /** Asks the launcher to add the widget. Returns false if the launcher cannot do that. */
        fun pin(context: Context): Boolean {
            val manager = context.getSystemService(AppWidgetManager::class.java)
            return manager.isRequestPinAppWidgetSupported &&
                manager.requestPinAppWidget(ComponentName(context, RecordWidget::class.java), null, null)
        }
    }
}
