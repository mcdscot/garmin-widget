package com.garminwidget.data

import android.content.Context
import com.garminwidget.data.api.GarminAuthException
import com.garminwidget.data.api.GarminPersonalApiClient
import com.garminwidget.data.model.DashboardSnapshot
import com.garminwidget.data.storage.SecurePreferences
import com.garminwidget.data.storage.WidgetSettings
import java.util.concurrent.TimeUnit

class GarminRepository(
    context: Context,
    private val prefs: SecurePreferences = SecurePreferences(context.applicationContext),
    private val apiClient: GarminPersonalApiClient = GarminPersonalApiClient(),
) {
    suspend fun getSettings(): WidgetSettings = prefs.getSettings()

    suspend fun saveSettings(settings: WidgetSettings) = prefs.saveSettings(settings)

    suspend fun getCachedSnapshot(): DashboardSnapshot? = prefs.getSnapshot()

    suspend fun loadDemoSnapshot(): DashboardSnapshot {
        val settings = prefs.getSettings()
        val demo = DashboardSnapshot.demo(stepGoal = settings.stepGoal)
        prefs.saveSnapshot(demo)
        return demo
    }

    suspend fun refreshDashboard(): Result<DashboardSnapshot> {
        val settings = prefs.getSettings()
        if (settings.apiKey.isBlank()) {
            return Result.failure(IllegalStateException("Add your Garmin Personal API Key in the app first."))
        }

        return runCatching {
            val jwt = getValidJwt(settings, forceRefresh = false)
            try {
                apiClient.fetchTodayDashboard(
                    jwt = jwt,
                    region = settings.region,
                    stepGoal = settings.stepGoal,
                )
            } catch (_: GarminAuthException) {
                prefs.clearJwt()
                val freshJwt = getValidJwt(settings, forceRefresh = true)
                apiClient.fetchTodayDashboard(
                    jwt = freshJwt,
                    region = settings.region,
                    stepGoal = settings.stepGoal,
                )
            }
        }.onSuccess { snapshot ->
            prefs.saveSnapshot(snapshot)
        }.onFailure { err ->
            val existing = prefs.getSnapshot() ?: DashboardSnapshot(stepGoal = settings.stepGoal)
            prefs.saveSnapshot(existing.copy(errorMessage = err.message ?: "Sync failed"))
        }
    }

    private suspend fun getValidJwt(settings: WidgetSettings, forceRefresh: Boolean): String {
        val safetyWindowMs = TimeUnit.MINUTES.toMillis(5)
        if (!forceRefresh) {
            val cached = prefs.getCachedJwt()
            if (cached != null && cached.second - safetyWindowMs > System.currentTimeMillis()) {
                return cached.first
            }
        }
        val fresh = apiClient.exchangeApiKeyForJwt(settings.apiKey, settings.region)
        prefs.saveJwt(fresh.token, fresh.expiresAtEpochMs)
        return fresh.token
    }
}
