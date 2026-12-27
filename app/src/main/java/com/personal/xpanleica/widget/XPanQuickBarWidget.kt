package com.personal.xpanleica.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.personal.xpanleica.MainActivity
import com.personal.xpanleica.R

class XPanQuickBarWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_bar)
            views.setOnClickPendingIntent(R.id.wb_xpan, makeLaunchIntent(context, "XPAN", 101))
            views.setOnClickPendingIntent(R.id.wb_leica, makeLaunchIntent(context, "LEICA", 102))
            views.setOnClickPendingIntent(R.id.wb_x2d, makeLaunchIntent(context, "X2D", 103))
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun makeLaunchIntent(context: Context, bodyMode: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_LAUNCH_BODY, bodyMode)
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val EXTRA_LAUNCH_BODY = "extra_launch_body"
    }
}
