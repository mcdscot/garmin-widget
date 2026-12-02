package com.garminwidget.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.garminwidget.worker.GarminSyncWorker

class GarminWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GarminDashboardWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        GarminSyncWorker.ensureScheduled(context)
        GarminSyncWorker.triggerImmediateSync(context)
    }
}
