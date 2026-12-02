package com.garminwidget

import android.app.Application
import com.garminwidget.worker.GarminSyncWorker

class GarminWidgetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        GarminSyncWorker.ensureScheduled(this)
    }
}
