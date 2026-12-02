package com.garminwidget.data.model

import kotlinx.serialization.Serializable

@Serializable
data class DashboardSnapshot(
    val calendarDate: String = "",
    val bodyBatteryCurrent: Int? = null,
    val bodyBatteryPeak: Int? = null,
    val bodyBatteryLow: Int? = null,
    val bodyBatteryCharged: Int? = null,
    val bodyBatteryDrained: Int? = null,
    val bodyBatteryCurve: List<Int> = emptyList(),
    val steps: Int? = null,
    val stepGoal: Int = 10_000,
    val distanceMeters: Double? = null,
    val activeCalories: Int? = null,
    val intensityMinutes: Int? = null,
    val sleepScore: Int? = null,
    val sleepDurationSeconds: Int? = null,
    val deepSleepSeconds: Int = 0,
    val lightSleepSeconds: Int = 0,
    val remSleepSeconds: Int = 0,
    val awakeSleepSeconds: Int = 0,
    val hrvLastNightMs: Int? = null,
    val hrvWeeklyAvgMs: Int? = null,
    val hrvStatus: String? = null,
    val hrvBaselineLow: Int? = null,
    val hrvBaselineHigh: Int? = null,
    val restingHeartRate: Int? = null,
    val stressAvg: Int? = null,
    val latestActivityName: String? = null,
    val latestActivityType: String? = null,
    val latestActivityDistanceMeters: Double? = null,
    val latestActivityDurationSeconds: Double? = null,
    val lastUpdatedEpochMs: Long = 0L,
    val isDemoData: Boolean = false,
    val errorMessage: String? = null,
) {
    val stressLabel: String
        get() = when (val level = stressAvg) {
            null -> "--"
            in 0..25 -> "Rest"
            in 26..50 -> "Low"
            in 51..75 -> "Med"
            else -> "High"
        }

    companion object {
        fun demo(stepGoal: Int = 10_000): DashboardSnapshot = DashboardSnapshot(
            calendarDate = java.time.LocalDate.now().toString(),
            bodyBatteryCurrent = 78,
            bodyBatteryPeak = 95,
            bodyBatteryLow = 33,
            bodyBatteryCharged = 62,
            bodyBatteryDrained = 34,
            bodyBatteryCurve = listOf(33, 45, 62, 79, 91, 95, 89, 84, 80, 76, 78),
            steps = 8_420,
            stepGoal = stepGoal,
            distanceMeters = 6_340.0,
            activeCalories = 450,
            intensityMinutes = 45,
            sleepScore = 84,
            sleepDurationSeconds = 27_720,
            deepSleepSeconds = 6_600,
            lightSleepSeconds = 13_320,
            remSleepSeconds = 6_120,
            awakeSleepSeconds = 1_680,
            hrvLastNightMs = 62,
            hrvWeeklyAvgMs = 60,
            hrvStatus = "Balanced",
            hrvBaselineLow = 54,
            hrvBaselineHigh = 72,
            restingHeartRate = 52,
            stressAvg = 28,
            latestActivityName = "Morning Run",
            latestActivityType = "Run",
            latestActivityDistanceMeters = 6_420.0,
            latestActivityDurationSeconds = 1_874.0,
            lastUpdatedEpochMs = System.currentTimeMillis(),
            isDemoData = true,
            errorMessage = null,
        )
    }
}

@Serializable
enum class GarminRegion(val label: String, val baseUrl: String) {
    GLOBAL("Global (garmin.com)", "https://personal.connectapi.garmin.com"),
    CHINA("China (garmin.cn)", "https://personal.connectapi.garmin.cn"),
}
