package com.garminwidget.data.api

import android.util.Base64
import com.garminwidget.data.model.DashboardSnapshot
import com.garminwidget.data.model.GarminRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class GarminAuthException(message: String) : IOException(message)

data class JwtToken(
    val token: String,
    val expiresAtEpochMs: Long,
)

class GarminPersonalApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Exchanges a Garmin Connect Personal API Key for a short-lived Bearer JWT.
     * Note: Garmin returns the JWT as raw plain text rather than a JSON object.
     */
    suspend fun exchangeApiKeyForJwt(apiKey: String, region: GarminRegion): JwtToken =
        withContext(Dispatchers.IO) {
            val url = "${region.baseUrl}/personalapitoken-service/personal-api/personal-api-key/token"
            val request = Request.Builder()
                .url(url)
                .post("".toRequestBody(null))
                .header("Authorization", "ApiKey ${apiKey.trim()}")
                .header("Accept", "*/*")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty().trim()
                if (response.code == 401 || response.code == 403) {
                    throw GarminAuthException("Invalid Garmin Personal API key (HTTP ${response.code}).")
                }
                if (!response.isSuccessful) {
                    throw IOException("Token exchange failed (HTTP ${response.code}).")
                }
                if (rawBody.isBlank()) {
                    throw IOException("Empty token response from Garmin.")
                }

                val token = extractJwtString(rawBody)
                val expiryMs = decodeJwtExpiryMs(token)
                    ?: (System.currentTimeMillis() + TimeUnit.HOURS.toMillis(23))
                JwtToken(token = token, expiresAtEpochMs = expiryMs)
            }
        }

    suspend fun fetchTodayDashboard(
        jwt: String,
        region: GarminRegion,
        stepGoal: Int,
        date: LocalDate = LocalDate.now(),
    ): DashboardSnapshot = coroutineScope {
        val today = date.toString()
        val base = region.baseUrl

        val summaryDeferred = async {
            getJsonOptional("$base/usersummary-service/v2/dailysummaries?startDate=$today&endDate=$today", jwt)
        }
        val bodyBatteryDeferred = async {
            getJsonOptional("$base/wellness-service/wellness/bodyBattery/reports/daily?startDate=$today&endDate=$today", jwt)
        }
        val sleepDeferred = async {
            getJsonOptional("$base/sleep-service/sleep/dailySleep?date=$today", jwt)
        }
        val hrvDeferred = async {
            getJsonOptional("$base/hrv-service/hrv/$today", jwt)
        }
        val activityDeferred = async {
            getJsonOptional("$base/activitylist-service/activities/search/activities?start=0&limit=1", jwt)
        }

        val summaryEl = summaryDeferred.await()
        val bbEl = bodyBatteryDeferred.await()
        val sleepEl = sleepDeferred.await()
        val hrvEl = hrvDeferred.await()
        val activityEl = activityDeferred.await()

        parseSnapshot(
            calendarDate = today,
            stepGoal = stepGoal,
            summaryEl = summaryEl,
            bodyBatteryEl = bbEl,
            sleepEl = sleepEl,
            hrvEl = hrvEl,
            activityEl = activityEl,
        )
    }

    private suspend fun getJsonOptional(url: String, jwt: String): JsonElement? =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Authorization", "Bearer $jwt")
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 401) {
                    throw GarminAuthException("Garmin JWT expired or unauthorized (HTTP 401).")
                }
                if (response.code == 204 || response.code == 404) {
                    return@withContext null
                }
                if (!response.isSuccessful) {
                    return@withContext null
                }
                val body = response.body?.string()?.trim().orEmpty()
                if (body.isBlank()) return@withContext null
                runCatching { json.parseToJsonElement(body) }.getOrNull()
            }
        }

    private fun extractJwtString(rawBody: String): String {
        if (rawBody.startsWith("{")) {
            val parsed = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
            val candidate = parsed?.stringOf("token", "access_token", "jwt")
            if (!candidate.isNullOrBlank()) return candidate.trim()
        }
        return rawBody.trim().trim('"')
    }

    private fun decodeJwtExpiryMs(jwt: String): Long? = runCatching {
        val parts = jwt.split(".")
        if (parts.size < 2) return null
        val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val payloadObj = json.parseToJsonElement(String(payloadBytes, Charsets.UTF_8)).jsonObject
        val expSec = payloadObj["exp"]?.jsonPrimitive?.longOrNull ?: return null
        expSec * 1000L
    }.getOrNull()

    private fun parseSnapshot(
        calendarDate: String,
        stepGoal: Int,
        summaryEl: JsonElement?,
        bodyBatteryEl: JsonElement?,
        sleepEl: JsonElement?,
        hrvEl: JsonElement?,
        activityEl: JsonElement?,
    ): DashboardSnapshot {
        // 1. Daily Summary (/usersummary-service/v2/dailysummaries)
        val summaryObj = firstObject(summaryEl, "summaries", "data")
        val movementObj = summaryObj?.obj("movement")
        val caloriesObj = summaryObj?.obj("calories")
        val hrObj = summaryObj?.obj("heartRate")
        val stressObj = summaryObj?.obj("stress")
        val bbSummaryObj = summaryObj?.obj("bodyBattery")
        val intensityObj = summaryObj?.obj("intensityMinutes")

        val steps = movementObj?.intOf("steps")
            ?: movementObj?.obj("steps")?.intOf("value")
            ?: summaryObj?.intOf("totalSteps", "steps")
        val distanceMeters = movementObj?.doubleOf("distanceInMeters", "totalDistanceMeters")
            ?: summaryObj?.doubleOf("totalDistanceMeters", "distanceInMeters")
        val activeCalories = caloriesObj?.intOf("active", "activeKilocalories")
            ?: summaryObj?.intOf("activeKilocalories")
        val moderateMin = intensityObj?.intOf("moderate", "moderateIntensityMinutes") ?: 0
        val vigorousMin = intensityObj?.intOf("vigorous", "vigorousIntensityMinutes") ?: 0
        val intensityMinutes = (moderateMin + vigorousMin * 2).takeIf { it > 0 }
            ?: summaryObj?.intOf("intensityMinutesGoal")?.let { null }

        val restingHr = hrObj?.intOf("restingValue", "restingHeartRateInBeatsPerMinute", "restingHeartRate")
            ?: summaryObj?.intOf("restingHeartRate", "restingHeartRateInBeatsPerMinute")
        val stressAvg = stressObj?.intOf("avgLevel", "averageStressLevel")
            ?: summaryObj?.intOf("averageStressLevel")

        // 2. Body Battery (/wellness-service/wellness/bodyBattery/reports/daily)
        val bbReportObj = firstObject(bodyBatteryEl, "reports", "data")
        val bbCurve = extractBodyBatteryCurve(bbReportObj)
        val bbCharged = bbReportObj?.intOf("charged", "chargedValue")
            ?: bbSummaryObj?.intOf("chargedValue", "charged")
        val bbDrained = bbReportObj?.intOf("drained", "drainedValue")
            ?: bbSummaryObj?.intOf("drainedValue", "drained")
        val bbPeak = bbSummaryObj?.intOf("highestValue") ?: bbCurve.maxOrNull()
        val bbLow = bbSummaryObj?.intOf("lowestValue") ?: bbCurve.minOrNull()
        val bbCurrent = bbCurve.lastOrNull()
            ?: bbSummaryObj?.intOf("mostRecentValue", "currentValue", "highestValue")

        // 3. Sleep (/sleep-service/sleep/dailySleep)
        val sleepRoot = (sleepEl as? JsonObject)
        val sleepDto = sleepRoot?.obj("dailySleepDTO") ?: sleepRoot
        val sleepDurationSec = sleepDto?.intOf("sleepTimeSeconds", "durationInSeconds")
        val deepSec = sleepDto?.intOf("deepSleepSeconds") ?: 0
        val lightSec = sleepDto?.intOf("lightSleepSeconds") ?: 0
        val remSec = sleepDto?.intOf("remSleepSeconds") ?: 0
        val awakeSec = sleepDto?.intOf("awakeSleepSeconds") ?: 0
        val sleepScore = sleepDto?.obj("sleepScores")?.obj("overall")?.intOf("value")
            ?: sleepDto?.intOf("sleepScore")

        // 4. HRV (/hrv-service/hrv/{date})
        val hrvRoot = hrvEl as? JsonObject
        val hrvSummary = hrvRoot?.obj("hrvSummary") ?: firstObject(hrvEl, "hrvSummaries") ?: hrvRoot
        val hrvLastNight = hrvSummary?.intOf("lastNightAvg")
        val hrvWeekly = hrvSummary?.intOf("weeklyAvg")
        val hrvStatus = hrvSummary?.stringOf("status")
            ?.lowercase()
            ?.replaceFirstChar { it.uppercase() }
        val baselineObj = hrvSummary?.obj("baseline")
        val hrvBaseLow = baselineObj?.intOf("balancedLow")
        val hrvBaseHigh = baselineObj?.intOf("balancedUpper")

        // 5. Latest Activity (/activitylist-service/activities/search/activities)
        val latestAct = firstObject(activityEl, "activities", "data")
        val actName = latestAct?.stringOf("activityName")
        val actType = latestAct?.obj("activityType")?.stringOf("typeKey")
            ?.replace('_', ' ')
            ?.split(' ')
            ?.joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
        val actDist = latestAct?.doubleOf("distance")
        val actDur = latestAct?.doubleOf("duration")

        return DashboardSnapshot(
            calendarDate = calendarDate,
            bodyBatteryCurrent = bbCurrent,
            bodyBatteryPeak = bbPeak,
            bodyBatteryLow = bbLow,
            bodyBatteryCharged = bbCharged,
            bodyBatteryDrained = bbDrained,
            bodyBatteryCurve = downsampleCurve(bbCurve, maxPoints = 24),
            steps = steps,
            stepGoal = stepGoal,
            distanceMeters = distanceMeters,
            activeCalories = activeCalories,
            intensityMinutes = intensityMinutes,
            sleepScore = sleepScore,
            sleepDurationSeconds = sleepDurationSec,
            deepSleepSeconds = deepSec,
            lightSleepSeconds = lightSec,
            remSleepSeconds = remSec,
            awakeSleepSeconds = awakeSec,
            hrvLastNightMs = hrvLastNight,
            hrvWeeklyAvgMs = hrvWeekly,
            hrvStatus = hrvStatus,
            hrvBaselineLow = hrvBaseLow,
            hrvBaselineHigh = hrvBaseHigh,
            restingHeartRate = restingHr,
            stressAvg = stressAvg,
            latestActivityName = actName,
            latestActivityType = actType,
            latestActivityDistanceMeters = actDist,
            latestActivityDurationSeconds = actDur,
            lastUpdatedEpochMs = System.currentTimeMillis(),
            isDemoData = false,
            errorMessage = null,
        )
    }

    private fun extractBodyBatteryCurve(bbObj: JsonObject?): List<Int> {
        if (bbObj == null) return emptyList()

        // Variant A: bodyBatteryValuesArray: [[timestamp, level], ...]
        val arr = bbObj["bodyBatteryValuesArray"] as? JsonArray
        if (arr != null) {
            val values = arr.mapNotNull { entry ->
                val tuple = entry as? JsonArray ?: return@mapNotNull null
                tuple.lastOrNull()?.jsonPrimitive?.intOrNull?.takeIf { it in 0..100 }
            }
            if (values.isNotEmpty()) return values
        }

        // Variant B: timeOffsetBodyBatteryValues: {"0": 85, "180": 84, ...}
        val map = bbObj["timeOffsetBodyBatteryValues"] as? JsonObject
        if (map != null) {
            val values = map.entries
                .sortedBy { it.key.toLongOrNull() ?: 0L }
                .mapNotNull { it.value.jsonPrimitive.intOrNull?.takeIf { v -> v in 0..100 } }
            if (values.isNotEmpty()) return values
        }

        return emptyList()
    }

    private fun downsampleCurve(points: List<Int>, maxPoints: Int): List<Int> {
        if (points.size <= maxPoints) return points
        val step = (points.size - 1).toDouble() / (maxPoints - 1)
        return List(maxPoints) { idx ->
            val targetIdx = (idx * step).roundToInt().coerceIn(0, points.lastIndex)
            points[targetIdx]
        }
    }

    private fun firstObject(element: JsonElement?, vararg arrayKeys: String): JsonObject? {
        return when (element) {
            is JsonArray -> element.firstOrNull() as? JsonObject
            is JsonObject -> {
                for (key in arrayKeys) {
                    val nested = element[key]
                    if (nested is JsonArray) {
                        val first = nested.firstOrNull() as? JsonObject
                        if (first != null) return first
                    }
                }
                element
            }
            else -> null
        }
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.intOf(vararg keys: String): Int? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            primitive.intOrNull?.let { return it }
            primitive.doubleOrNull?.let { return it.roundToInt() }
        }
        return null
    }

    private fun JsonObject.doubleOf(vararg keys: String): Double? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            primitive.doubleOrNull?.let { return it }
        }
        return null
    }

    private fun JsonObject.stringOf(vararg keys: String): String? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            if (primitive.isString && primitive.content.isNotBlank()) return primitive.content
        }
        return null
    }
}
