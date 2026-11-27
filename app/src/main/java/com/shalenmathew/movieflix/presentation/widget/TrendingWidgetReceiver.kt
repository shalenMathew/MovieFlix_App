package com.shalenmathew.movieflix.presentation.widget

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.shalenmathew.movieflix.core.background.TrendingWidgetWorker

class TrendingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TrendingWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TrendingWidgetWorker.schedulePeriodicSync(context)
        TrendingWidgetWorker.syncNow(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        TrendingWidgetWorker.schedulePeriodicSync(context)
    }
}
