package com.garminwidget.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import com.garminwidget.data.GarminRepository
import com.garminwidget.data.model.DashboardSnapshot
import com.garminwidget.data.model.GarminRegion
import com.garminwidget.data.storage.WidgetSettings
import com.garminwidget.widget.GarminDashboardWidget
import com.garminwidget.widget.GarminWidgetReceiver
import com.garminwidget.worker.GarminSyncWorker
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private val BgOuter = Color(0xFF0B1017)
private val BgTile = Color(0xFF141B26)
private val BgTrack = Color(0xFF1E293B)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextMuted = Color(0xFF94A3B8)
private val AccentBlue = Color(0xFF38BDF8)
private val AccentGreen = Color(0xFF22C55E)
private val AccentPurple = Color(0xFFA78BFA)
private val AccentIndigo = Color(0xFF818CF8)
private val AccentRed = Color(0xFFF87171)
private val AccentAmber = Color(0xFFFBBF24)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val isWidgetConfigureLaunch = appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        if (isWidgetConfigureLaunch) {
            setResult(
                Activity.RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
            )
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentBlue,
                    background = BgOuter,
                    surface = BgTile,
                ),
            ) {
                GarminWidgetAppScreen(
                    isWidgetConfigureLaunch = isWidgetConfigureLaunch,
                    onFinishConfigure = {
                        if (isWidgetConfigureLaunch) {
                            setResult(
                                Activity.RESULT_OK,
                                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                            )
                            finish()
                        }
                    },
                )
            }
        }
    }
}

private enum class AppRoute {
    LOADING,
    DASHBOARD,
    SETTINGS,
}

@Composable
private fun GarminWidgetAppScreen(
    isWidgetConfigureLaunch: Boolean,
    onFinishConfigure: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { GarminRepository(context) }
    val scope = rememberCoroutineScope()

    var route by remember { mutableStateOf(AppRoute.LOADING) }
    var apiKey by remember { mutableStateOf("") }
    var region by remember { mutableStateOf(GarminRegion.GLOBAL) }
    var stepGoalText by remember { mutableStateOf("10000") }
    var refreshInterval by remember { mutableIntStateOf(30) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var latestSnapshot by remember { mutableStateOf<DashboardSnapshot?>(null) }

    LaunchedEffect(Unit) {
        val saved = repo.getSettings()
        val cached = repo.getCachedSnapshot()
        apiKey = saved.apiKey
        region = saved.region
        stepGoalText = saved.stepGoal.toString()
        refreshInterval = saved.refreshIntervalMinutes
        latestSnapshot = cached

        route = if (!isWidgetConfigureLaunch && cached != null && (saved.apiKey.isNotBlank() || cached.isDemoData)) {
            AppRoute.DASHBOARD
        } else {
            AppRoute.SETTINGS
        }
    }

    fun triggerPinWidget() {
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, GarminWidgetReceiver::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
            statusBanner = "Follow the system prompt to place the widget on your home screen."
        } else {
            statusBanner = "Long-press your home screen → Widgets → Garmin Daily Dashboard."
        }
    }

    Scaffold(containerColor = BgOuter) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (route) {
                AppRoute.LOADING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = AccentBlue,
                    )
                }

                AppRoute.DASHBOARD -> {
                    LiveDashboardScreen(
                        snapshot = latestSnapshot ?: DashboardSnapshot(stepGoal = stepGoalText.toIntOrNull() ?: 10_000),
                        isSyncing = isSyncing,
                        statusBanner = statusBanner,
                        onRefresh = {
                            scope.launch {
                                isSyncing = true
                                statusBanner = null
                                val result = repo.refreshDashboard()
                                GarminDashboardWidget().updateAll(context)
                                isSyncing = false
                                result.onSuccess { snap ->
                                    latestSnapshot = snap
                                    statusBanner = "Updated ${snap.calendarDate}"
                                }.onFailure { err ->
                                    statusBanner = err.message ?: "Sync failed"
                                }
                            }
                        },
                        onPinWidget = ::triggerPinWidget,
                        onOpenSettings = {
                            statusBanner = null
                            route = AppRoute.SETTINGS
                        },
                    )
                }

                AppRoute.SETTINGS -> {
                    SettingsSetupScreen(
                        apiKey = apiKey,
                        onApiKeyChange = { apiKey = it },
                        region = region,
                        onRegionChange = { region = it },
                        stepGoalText = stepGoalText,
                        onStepGoalChange = { input -> stepGoalText = input.filter { it.isDigit() } },
                        refreshInterval = refreshInterval,
                        onRefreshIntervalChange = { refreshInterval = it },
                        isSyncing = isSyncing,
                        statusBanner = statusBanner,
                        hasExistingDashboard = latestSnapshot != null,
                        isWidgetConfigureLaunch = isWidgetConfigureLaunch,
                        onBackToDashboard = { route = AppRoute.DASHBOARD },
                        onSaveAndSync = {
                            scope.launch {
                                isSyncing = true
                                statusBanner = "Authenticating & syncing today's Garmin metrics…"
                                val goal = stepGoalText.toIntOrNull()?.coerceIn(1_000, 100_000) ?: 10_000
                                repo.saveSettings(
                                    WidgetSettings(
                                        apiKey = apiKey.trim(),
                                        region = region,
                                        stepGoal = goal,
                                        refreshIntervalMinutes = refreshInterval,
                                    ),
                                )
                                GarminSyncWorker.ensureScheduled(context, refreshInterval)

                                val result = repo.refreshDashboard()
                                GarminDashboardWidget().updateAll(context)
                                isSyncing = false

                                result.onSuccess { snap ->
                                    latestSnapshot = snap
                                    statusBanner = null
                                    if (isWidgetConfigureLaunch) {
                                        onFinishConfigure()
                                    } else {
                                        route = AppRoute.DASHBOARD
                                    }
                                }.onFailure { err ->
                                    statusBanner = "Sync failed: ${err.message}"
                                }
                            }
                        },
                        onLoadDemo = {
                            scope.launch {
                                val demo = repo.loadDemoSnapshot()
                                latestSnapshot = demo
                                GarminDashboardWidget().updateAll(context)
                                statusBanner = null
                                if (isWidgetConfigureLaunch) {
                                    onFinishConfigure()
                                } else {
                                    route = AppRoute.DASHBOARD
                                }
                            }
                        },
                        onPinWidget = ::triggerPinWidget,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveDashboardScreen(
    snapshot: DashboardSnapshot,
    isSyncing: Boolean,
    statusBanner: String?,
    onRefresh: () -> Unit,
    onPinWidget: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        val isWideUnfolded = maxWidth >= 520.dp

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (snapshot.isDemoData) "GARMIN · DEMO PREVIEW" else "GARMIN CONNECT · TODAY",
                        color = AccentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = "Synced ${formatUpdatedAge(snapshot.lastUpdatedEpochMs)}",
                        color = TextMuted,
                        fontSize = 12.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onRefresh,
                        enabled = !isSyncing,
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Sync")
                        }
                    }
                    OutlinedButton(onClick = onPinWidget) {
                        Text("Pin Widget")
                    }
                    TextButton(onClick = onOpenSettings) {
                        Text("Settings")
                    }
                }
            }

            if (!statusBanner.isNullOrBlank()) {
                Text(
                    text = statusBanner,
                    color = AccentBlue,
                    fontSize = 12.sp,
                )
            }

            if (isWideUnfolded) {
                // Unfolded Full Inner Screen: 3-Column Dashboard
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BodyBatteryCard(snapshot, showSparkline = true)
                        StepsCard(snapshot, numberFmt)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SleepCard(snapshot, showStageBar = true)
                        HrvCard(snapshot)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RestingHrCard(snapshot, modifier = Modifier.weight(1f))
                            StressCard(snapshot, modifier = Modifier.weight(1f))
                        }
                        LatestActivityCard(snapshot, compact = false)
                    }
                }
            } else {
                // Folded Passport Cover Screen: 2-Column Compact Dashboard
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BodyBatteryCard(snapshot, showSparkline = false, modifier = Modifier.weight(1f))
                    StepsCard(snapshot, numberFmt, modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SleepCard(snapshot, showStageBar = false, modifier = Modifier.weight(1f))
                    HrvCard(snapshot, modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RestingHrCard(snapshot, modifier = Modifier.weight(1f))
                    StressCard(snapshot, modifier = Modifier.weight(1f))
                }
                LatestActivityCard(snapshot, compact = true)
            }
        }
    }
}

@Composable
private fun DashboardCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BgTile),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
private fun BodyBatteryCard(
    s: DashboardSnapshot,
    showSparkline: Boolean,
    modifier: Modifier = Modifier,
) {
    val progress = ((s.bodyBatteryCurrent ?: 0) / 100f).coerceIn(0f, 1f)
    DashboardCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Body Battery", color = TextMuted, fontSize = 12.sp)
            Text(formatDelta(s.bodyBatteryCharged, s.bodyBatteryDrained), color = TextMuted, fontSize = 12.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = s.bodyBatteryCurrent?.toString() ?: "--",
                color = AccentBlue,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
            if (showSparkline && s.bodyBatteryCurve.size >= 2) {
                SparklineCanvas(
                    points = s.bodyBatteryCurve,
                    color = AccentBlue,
                    modifier = Modifier
                        .width(120.dp)
                        .height(40.dp),
                )
            }
        }
        if (!showSparkline) {
            ProgressBarTrack(progress = progress, color = AccentBlue)
        }
        Text(
            text = "Peak ${s.bodyBatteryPeak ?: "--"} · Low ${s.bodyBatteryLow ?: "--"}",
            color = TextMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun StepsCard(
    s: DashboardSnapshot,
    numberFmt: NumberFormat,
    modifier: Modifier = Modifier,
) {
    val progress = ((s.steps ?: 0).toFloat() / s.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    DashboardCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Steps", color = TextMuted, fontSize = 12.sp)
            Text("Goal ${numberFmt.format(s.stepGoal)}", color = TextMuted, fontSize = 12.sp)
        }
        Text(
            text = s.steps?.let { numberFmt.format(it) } ?: "--",
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        ProgressBarTrack(progress = progress, color = AccentGreen)
        Text(
            text = formatDistanceCalories(s.distanceMeters, s.activeCalories),
            color = TextMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SleepCard(
    s: DashboardSnapshot,
    showStageBar: Boolean,
    modifier: Modifier = Modifier,
) {
    DashboardCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Sleep", color = TextMuted, fontSize = 12.sp)
            Text(
                text = s.sleepScore?.let { "Score $it" } ?: "--",
                color = AccentPurple,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = formatHoursMinutes(s.sleepDurationSeconds),
            color = TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        val totalStages = s.deepSleepSeconds + s.lightSleepSeconds + s.remSleepSeconds + s.awakeSleepSeconds
        if (showStageBar && totalStages > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (s.deepSleepSeconds > 0) {
                    Box(Modifier.weight(s.deepSleepSeconds.toFloat()).fillMaxSize().background(AccentBlue))
                }
                if (s.lightSleepSeconds > 0) {
                    Box(Modifier.weight(s.lightSleepSeconds.toFloat()).fillMaxSize().background(AccentIndigo))
                }
                if (s.remSleepSeconds > 0) {
                    Box(Modifier.weight(s.remSleepSeconds.toFloat()).fillMaxSize().background(AccentPurple))
                }
                if (s.awakeSleepSeconds > 0) {
                    Box(Modifier.weight(s.awakeSleepSeconds.toFloat()).fillMaxSize().background(AccentAmber))
                }
            }
            Text(
                text = "Deep ${formatHoursMinutes(s.deepSleepSeconds)} · REM ${formatHoursMinutes(s.remSleepSeconds)}",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        } else {
            Text(
                text = if (s.sleepScore != null) "Last night" else "No sleep data yet",
                color = TextMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun HrvCard(
    s: DashboardSnapshot,
    modifier: Modifier = Modifier,
) {
    val statusColor = when (s.hrvStatus?.lowercase()) {
        "balanced" -> AccentGreen
        "unbalanced" -> AccentAmber
        "low", "poor" -> AccentRed
        else -> TextMuted
    }
    DashboardCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("HRV Status", color = TextMuted, fontSize = 12.sp)
            Text(
                text = s.hrvStatus ?: "--",
                color = statusColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = s.hrvLastNightMs?.let { "$it ms" } ?: "--",
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            if (s.hrvWeeklyAvgMs != null) {
                Text("7d ${s.hrvWeeklyAvgMs} ms", color = TextMuted, fontSize = 12.sp)
            }
        }
        Text(
            text = if (s.hrvBaselineLow != null && s.hrvBaselineHigh != null) {
                "Baseline ${s.hrvBaselineLow}–${s.hrvBaselineHigh} ms"
            } else {
                "Overnight RMSSD"
            },
            color = TextMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun RestingHrCard(
    s: DashboardSnapshot,
    modifier: Modifier = Modifier,
) {
    DashboardCard(modifier = modifier) {
        Text("Resting HR", color = TextMuted, fontSize = 12.sp, maxLines = 1)
        Text(
            text = s.restingHeartRate?.toString() ?: "--",
            color = AccentRed,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Text("bpm", color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun StressCard(
    s: DashboardSnapshot,
    modifier: Modifier = Modifier,
) {
    DashboardCard(modifier = modifier) {
        Text("Stress", color = TextMuted, fontSize = 12.sp, maxLines = 1)
        Text(
            text = s.stressAvg?.toString() ?: "--",
            color = AccentAmber,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(s.stressLabel, color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun LatestActivityCard(
    s: DashboardSnapshot,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    DashboardCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Latest Activity", color = TextMuted, fontSize = 12.sp)
            Text(
                text = s.latestActivityType ?: "",
                color = AccentGreen,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = s.latestActivityName ?: "No recent activity",
            color = TextPrimary,
            fontSize = if (compact) 15.sp else 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatActivityFull(s.latestActivityDistanceMeters, s.latestActivityDurationSeconds),
            color = TextMuted,
            fontSize = 12.sp,
        )
        if (!compact && s.intensityMinutes != null) {
            Text(
                text = "Intensity: ${s.intensityMinutes} min today",
                color = TextMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun ProgressBarTrack(progress: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(BgTrack),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
    }
}

@Composable
private fun SparklineCanvas(
    points: List<Int>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val pad = 6.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val stepX = w / (points.size - 1)
        val path = Path()
        var last = Offset.Zero
        points.forEachIndexed { idx, value ->
            val x = pad + idx * stepX
            val y = pad + h * (1f - value.coerceIn(0, 100) / 100f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            last = Offset(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(color = color, radius = 3.5.dp.toPx(), center = last)
    }
}

@Composable
private fun SettingsSetupScreen(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    region: GarminRegion,
    onRegionChange: (GarminRegion) -> Unit,
    stepGoalText: String,
    onStepGoalChange: (String) -> Unit,
    refreshInterval: Int,
    onRefreshIntervalChange: (Int) -> Unit,
    isSyncing: Boolean,
    statusBanner: String?,
    hasExistingDashboard: Boolean,
    isWidgetConfigureLaunch: Boolean,
    onBackToDashboard: () -> Unit,
    onSaveAndSync: () -> Unit,
    onLoadDemo: () -> Unit,
    onPinWidget: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showKey by remember { mutableStateOf(false) }

    val tokenPageUrl = remember(region) {
        when (region) {
            GarminRegion.GLOBAL -> "https://connect.garmin.com/app/settings/personal-api-token"
            GarminRegion.CHINA -> "https://connect.garmin.cn/app/settings/personal-api-token"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Garmin Daily Dashboard",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            if (hasExistingDashboard && !isWidgetConfigureLaunch) {
                TextButton(onClick = onBackToDashboard) {
                    Text("View Dashboard")
                }
            }
        }

        // Guided Setup Instructions Card
        Card(
            colors = CardDefaults.cardColors(containerColor = BgTile),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "How to get your Garmin Personal API Key",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentBlue,
                )
                Text("1. Open the Garmin Connect Personal API Token page:", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = tokenPageUrl,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = AccentBlue,
                )
                Text(
                    "2. Sign in to your Garmin account and generate a new Personal API Token.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "3. Copy the token, paste it below, and tap Save & Sync Now. Your key is encrypted locally with Android Keystore.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = {
                        val browseIntent = Intent(Intent.ACTION_VIEW, Uri.parse(tokenPageUrl))
                        runCatching { context.startActivity(browseIntent) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open Garmin Connect Token Page")
                }
            }
        }

        OutlinedTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            label = { Text("Garmin Personal API Key") },
            placeholder = { Text("Paste token from connect.garmin.com") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    TextButton(
                        onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let(onApiKeyChange)
                        },
                    ) {
                        Text("Paste")
                    }
                    TextButton(onClick = { showKey = !showKey }) {
                        Text(if (showKey) "Hide" else "Show")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Garmin Region", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GarminRegion.entries.forEach { option ->
                    FilterChip(
                        selected = region == option,
                        onClick = { onRegionChange(option) },
                        label = { Text(option.label) },
                    )
                }
            }
        }

        OutlinedTextField(
            value = stepGoalText,
            onValueChange = onStepGoalChange,
            label = { Text("Daily Step Goal") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Auto-Refresh Interval", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { minutes ->
                    FilterChip(
                        selected = refreshInterval == minutes,
                        onClick = { onRefreshIntervalChange(minutes) },
                        label = { Text("${minutes}m") },
                    )
                }
            }
        }

        if (!statusBanner.isNullOrBlank()) {
            Text(
                text = statusBanner,
                style = MaterialTheme.typography.bodySmall,
                color = if (statusBanner.startsWith("Sync failed")) AccentRed else AccentBlue,
            )
        }

        Button(
            onClick = onSaveAndSync,
            enabled = !isSyncing && apiKey.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(if (isWidgetConfigureLaunch) "Save, Sync & Add Widget" else "Save & Open Dashboard")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onLoadDemo,
                modifier = Modifier.weight(1f),
            ) {
                Text("Load Demo Data")
            }

            if (!isWidgetConfigureLaunch) {
                OutlinedButton(
                    onClick = onPinWidget,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Pin Widget")
                }
            }
        }
    }
}

private fun formatDelta(charged: Int?, drained: Int?): String {
    val c = charged?.let { "+$it" } ?: ""
    val d = drained?.let { "-$it" } ?: ""
    return listOf(c, d).filter { it.isNotEmpty() }.joinToString(" ")
}

private fun formatHoursMinutes(seconds: Int?): String {
    if (seconds == null || seconds <= 0) return "--"
    val totalMin = seconds / 60
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun formatDistanceCalories(distanceMeters: Double?, activeCalories: Int?): String {
    val parts = mutableListOf<String>()
    if (distanceMeters != null && distanceMeters > 0) {
        parts += String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
    }
    if (activeCalories != null && activeCalories > 0) {
        parts += "$activeCalories kcal"
    }
    return parts.joinToString(" · ").ifEmpty { "Today" }
}

private fun formatActivityFull(distanceMeters: Double?, durationSeconds: Double?): String {
    val parts = mutableListOf<String>()
    if (distanceMeters != null && distanceMeters > 10) {
        parts += String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
    }
    if (durationSeconds != null && durationSeconds > 0) {
        val total = durationSeconds.roundToInt()
        val h = total / 3600
        val m = (total % 3600) / 60
        val sec = total % 60
        parts += if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
    }
    if (distanceMeters != null && distanceMeters >= 100 && durationSeconds != null && durationSeconds > 0) {
        val secPerKm = (durationSeconds / (distanceMeters / 1000.0)).roundToInt()
        parts += "${secPerKm / 60}:${String.format(Locale.US, "%02d", secPerKm % 60)}/km"
    }
    return parts.joinToString(" · ").ifEmpty { "No activity data yet" }
}

private fun formatUpdatedAge(epochMs: Long): String {
    if (epochMs <= 0L) return "never"
    val diffMin = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 1L -> "just now"
        diffMin < 60L -> "${diffMin}m ago"
        else -> "${diffMin / 60L}h ago"
    }
}
