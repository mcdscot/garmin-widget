package com.garminwidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.garminwidget.data.GarminRepository
import com.garminwidget.data.model.DashboardSnapshot
import com.garminwidget.ui.MainActivity
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

class GarminDashboardWidget : GlanceAppWidget() {

    companion object {
        // Samsung Galaxy Z Fold 8: Passport cover screen vs unfolded full inner screen
        private val COVER_PASSPORT = DpSize(240.dp, 260.dp)
        private val INNER_FULL = DpSize(440.dp, 260.dp)

        private val BgOuter = Color(0xFF0E131B)
        private val BgTile = Color(0xFF171F2C)
        private val TextPrimary = Color(0xFFF1F5F9)
        private val TextMuted = Color(0xFF94A3B8)
        private val AccentBlue = Color(0xFF38BDF8)
        private val AccentGreen = Color(0xFF22C55E)
        private val AccentPurple = Color(0xFFA78BFA)
        private val AccentRed = Color(0xFFF87171)
        private val AccentAmber = Color(0xFFFBBF24)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COVER_PASSPORT, INNER_FULL),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = GarminRepository(context)
        val settings = repo.getSettings()
        val cachedSnapshot = repo.getCachedSnapshot()
        val needsSetup = settings.apiKey.isBlank() && cachedSnapshot == null

        provideContent {
            GlanceTheme {
                if (needsSetup) {
                    SetupRequiredWidget()
                } else {
                    val snapshot = cachedSnapshot ?: DashboardSnapshot(stepGoal = settings.stepGoal)
                    val size = LocalSize.current
                    val isUnfoldedWide = size.width >= 400.dp
                    if (isUnfoldedWide) {
                        UnfoldedInnerDashboard(snapshot)
                    } else {
                        PassportCoverDashboard(snapshot)
                    }
                }
            }
        }
    }

    @Composable
    private fun SetupRequiredWidget() {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgOuter)
                .cornerRadius(22.dp)
                .padding(16.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "GARMIN DAILY DASHBOARD",
                style = TextStyle(
                    color = ColorProvider(AccentBlue),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(
                text = "Add your Garmin Personal API Key",
                style = TextStyle(
                    color = ColorProvider(TextPrimary),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = "Generate one at connect.garmin.com/app/settings/personal-api-token, then tap here to paste it in.",
                style = TextStyle(
                    color = ColorProvider(TextMuted),
                    fontSize = 12.sp,
                ),
            )
            Spacer(GlanceModifier.height(12.dp))
            Box(
                modifier = GlanceModifier
                    .background(AccentBlue)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Tap to Connect Garmin",
                    style = TextStyle(
                        color = ColorProvider(BgOuter),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }

    @Composable
    private fun PassportCoverDashboard(s: DashboardSnapshot) {
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val stepProgress = ((s.steps ?: 0).toFloat() / s.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
        val bbProgress = ((s.bodyBatteryCurrent ?: 0) / 100f).coerceIn(0f, 1f)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgOuter)
                .cornerRadius(22.dp)
                .padding(12.dp),
        ) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (s.isDemoData) "GARMIN DEMO" else "GARMIN TODAY",
                    style = TextStyle(
                        color = ColorProvider(AccentBlue),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity<MainActivity>()),
                )
                Text(
                    text = "${formatUpdatedAge(s.lastUpdatedEpochMs)} ↻",
                    style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp),
                    modifier = GlanceModifier
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                )
            }

            Spacer(GlanceModifier.height(8.dp))

            // Primary Row: Body Battery + Steps
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                MetricTile(modifier = GlanceModifier.defaultWeight()) {
                    Text("Body Battery", style = mutedStyle())
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = s.bodyBatteryCurrent?.toString() ?: "--",
                            style = TextStyle(
                                color = ColorProvider(AccentBlue),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(GlanceModifier.width(4.dp))
                        Text(
                            text = formatDelta(s.bodyBatteryCharged, s.bodyBatteryDrained),
                            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 10.sp),
                        )
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(
                            WidgetChartRenderer.renderProgressBar(bbProgress, 0xFF38BDF8.toInt()),
                        ),
                        contentDescription = "Body Battery bar",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    )
                }

                Spacer(GlanceModifier.width(8.dp))

                MetricTile(modifier = GlanceModifier.defaultWeight()) {
                    Text("Steps", style = mutedStyle())
                    Text(
                        text = s.steps?.let { numberFmt.format(it) } ?: "--",
                        style = TextStyle(
                            color = ColorProvider(TextPrimary),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(
                            WidgetChartRenderer.renderProgressBar(stepProgress, 0xFF22C55E.toInt()),
                        ),
                        contentDescription = "Steps bar",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    )
                }
            }

            Spacer(GlanceModifier.height(8.dp))

            // Secondary Row 1: Sleep + HRV
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                MetricTile(modifier = GlanceModifier.defaultWeight()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text("Sleep", style = mutedStyle())
                            Text(
                                text = formatHoursMinutes(s.sleepDurationSeconds),
                                style = TextStyle(
                                    color = ColorProvider(TextPrimary),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                        Text(
                            text = s.sleepScore?.toString() ?: "--",
                            style = TextStyle(
                                color = ColorProvider(AccentPurple),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                Spacer(GlanceModifier.width(8.dp))

                MetricTile(modifier = GlanceModifier.defaultWeight()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text("HRV", style = mutedStyle())
                            Text(
                                text = s.hrvStatus ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(hrvColor(s.hrvStatus)),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = s.hrvLastNightMs?.toString() ?: "--",
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }

            Spacer(GlanceModifier.height(8.dp))

            // Secondary Row 2: Resting HR + Stress
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                MetricTile(modifier = GlanceModifier.defaultWeight()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("RHR", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = s.restingHeartRate?.let { "$it bpm" } ?: "--",
                            style = TextStyle(
                                color = ColorProvider(AccentRed),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                Spacer(GlanceModifier.width(8.dp))

                MetricTile(modifier = GlanceModifier.defaultWeight()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Stress", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = s.stressAvg?.let { "$it · ${s.stressLabel}" } ?: "--",
                            style = TextStyle(
                                color = ColorProvider(AccentAmber),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }

            Spacer(GlanceModifier.height(8.dp))

            // Footer: Latest Activity or Error
            MetricTile(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity<MainActivity>()),
            ) {
                if (!s.errorMessage.isNullOrBlank()) {
                    Text(
                        text = s.errorMessage,
                        style = TextStyle(color = ColorProvider(AccentRed), fontSize = 11.sp),
                        maxLines = 1,
                    )
                } else {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = s.latestActivityName ?: "No recent activity",
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                        )
                        Text(
                            text = formatActivityBrief(s.latestActivityDistanceMeters, s.latestActivityDurationSeconds),
                            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun UnfoldedInnerDashboard(s: DashboardSnapshot) {
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val stepProgress = ((s.steps ?: 0).toFloat() / s.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgOuter)
                .cornerRadius(24.dp)
                .padding(14.dp),
        ) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (s.isDemoData) {
                        "GARMIN CONNECT · DEMO PREVIEW (TAP TO CONFIGURE)"
                    } else {
                        "GARMIN CONNECT · DAILY DASHBOARD"
                    },
                    style = TextStyle(
                        color = ColorProvider(AccentBlue),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity<MainActivity>()),
                )
                Text(
                    text = "Synced ${formatUpdatedAge(s.lastUpdatedEpochMs)} · Refresh ↻",
                    style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp),
                    modifier = GlanceModifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                )
            }

            if (!s.errorMessage.isNullOrBlank()) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = s.errorMessage,
                    style = TextStyle(color = ColorProvider(AccentRed), fontSize = 11.sp),
                    maxLines = 1,
                )
            }

            Spacer(GlanceModifier.height(10.dp))

            // 3-Column Unfolded Dashboard
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                // Column 1: Body Battery + Steps
                Column(modifier = GlanceModifier.defaultWeight()) {
                    MetricTile(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text("Body Battery", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = formatDelta(s.bodyBatteryCharged, s.bodyBatteryDrained),
                                style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp),
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.bodyBatteryCurrent?.toString() ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(AccentBlue),
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Spacer(GlanceModifier.width(8.dp))
                            if (s.bodyBatteryCurve.size >= 2) {
                                Image(
                                    provider = ImageProvider(
                                        WidgetChartRenderer.renderBodyBatterySparkline(s.bodyBatteryCurve),
                                    ),
                                    contentDescription = "Body Battery curve",
                                    contentScale = ContentScale.Fit,
                                    modifier = GlanceModifier.defaultWeight().height(34.dp),
                                )
                            }
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = "Peak ${s.bodyBatteryPeak ?: "--"} · Low ${s.bodyBatteryLow ?: "--"}",
                            style = mutedStyle(),
                        )
                    }

                    Spacer(GlanceModifier.height(8.dp))

                    MetricTile(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text("Steps", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = "Goal ${numberFmt.format(s.stepGoal)}",
                                style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp),
                            )
                        }
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = s.steps?.let { numberFmt.format(it) } ?: "--",
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(GlanceModifier.height(6.dp))
                        Image(
                            provider = ImageProvider(
                                WidgetChartRenderer.renderProgressBar(stepProgress, 0xFF22C55E.toInt()),
                            ),
                            contentDescription = "Steps progress",
                            contentScale = ContentScale.FillBounds,
                            modifier = GlanceModifier.fillMaxWidth().height(7.dp),
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = formatDistanceCalories(s.distanceMeters, s.activeCalories),
                            style = mutedStyle(),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(GlanceModifier.width(8.dp))

                // Column 2: Sleep + HRV
                Column(modifier = GlanceModifier.defaultWeight()) {
                    MetricTile(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text("Sleep", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = s.sleepScore?.let { "Score $it" } ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(AccentPurple),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = formatHoursMinutes(s.sleepDurationSeconds),
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(GlanceModifier.height(6.dp))
                        val totalStages = s.deepSleepSeconds + s.lightSleepSeconds + s.remSleepSeconds + s.awakeSleepSeconds
                        if (totalStages > 0) {
                            Image(
                                provider = ImageProvider(
                                    WidgetChartRenderer.renderSleepStagesBar(
                                        deepSeconds = s.deepSleepSeconds,
                                        lightSeconds = s.lightSleepSeconds,
                                        remSeconds = s.remSleepSeconds,
                                        awakeSeconds = s.awakeSleepSeconds,
                                    ),
                                ),
                                contentDescription = "Sleep stages bar",
                                contentScale = ContentScale.FillBounds,
                                modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                            )
                            Spacer(GlanceModifier.height(4.dp))
                            Text(
                                text = "Deep ${formatHoursMinutes(s.deepSleepSeconds)} · REM ${formatHoursMinutes(s.remSleepSeconds)}",
                                style = mutedStyle(),
                                maxLines = 1,
                            )
                        } else {
                            Text("No sleep stages yet", style = mutedStyle())
                        }
                    }

                    Spacer(GlanceModifier.height(8.dp))

                    MetricTile(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text("HRV Status", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = s.hrvStatus ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(hrvColor(s.hrvStatus)),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Spacer(GlanceModifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = s.hrvLastNightMs?.let { "$it ms" } ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(TextPrimary),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Spacer(GlanceModifier.width(6.dp))
                            Text(
                                text = s.hrvWeeklyAvgMs?.let { "7d ${it}ms" } ?: "",
                                style = mutedStyle(),
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = if (s.hrvBaselineLow != null && s.hrvBaselineHigh != null) {
                                "Baseline ${s.hrvBaselineLow}–${s.hrvBaselineHigh} ms"
                            } else {
                                "Overnight RMSSD"
                            },
                            style = mutedStyle(),
                        )
                    }
                }

                Spacer(GlanceModifier.width(8.dp))

                // Column 3: Resting HR + Stress + Latest Activity
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        MetricTile(modifier = GlanceModifier.defaultWeight()) {
                            Text("Resting HR", style = mutedStyle(), maxLines = 1)
                            Spacer(GlanceModifier.height(4.dp))
                            Text(
                                text = s.restingHeartRate?.toString() ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(AccentRed),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text("bpm", style = mutedStyle())
                        }

                        Spacer(GlanceModifier.width(8.dp))

                        MetricTile(modifier = GlanceModifier.defaultWeight()) {
                            Text("Stress", style = mutedStyle(), maxLines = 1)
                            Spacer(GlanceModifier.height(4.dp))
                            Text(
                                text = s.stressAvg?.toString() ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(AccentAmber),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(s.stressLabel, style = mutedStyle())
                        }
                    }

                    Spacer(GlanceModifier.height(8.dp))

                    MetricTile(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .clickable(actionStartActivity<MainActivity>()),
                    ) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text("Latest Activity", style = mutedStyle(), modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = s.latestActivityType ?: "",
                                style = TextStyle(
                                    color = ColorProvider(AccentGreen),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = s.latestActivityName ?: "No recent activity",
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = formatActivityFull(
                                s.latestActivityDistanceMeters,
                                s.latestActivityDurationSeconds,
                            ),
                            style = mutedStyle(),
                            maxLines = 1,
                        )
                        if (s.intensityMinutes != null) {
                            Spacer(GlanceModifier.height(2.dp))
                            Text(
                                text = "Intensity: ${s.intensityMinutes} min today",
                                style = mutedStyle(),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun MetricTile(
        modifier: GlanceModifier = GlanceModifier,
        content: @Composable () -> Unit,
    ) {
        Box(
            modifier = modifier
                .background(BgTile)
                .cornerRadius(14.dp)
                .padding(10.dp),
        ) {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                content()
            }
        }
    }

    private fun mutedStyle() = TextStyle(
        color = ColorProvider(TextMuted),
        fontSize = 11.sp,
    )

    private fun hrvColor(status: String?): Color = when (status?.lowercase()) {
        "balanced" -> AccentGreen
        "unbalanced" -> AccentAmber
        "low", "poor" -> AccentRed
        else -> TextMuted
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

    private fun formatActivityBrief(distanceMeters: Double?, durationSeconds: Double?): String {
        val parts = mutableListOf<String>()
        if (distanceMeters != null && distanceMeters > 10) {
            parts += String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
        }
        if (durationSeconds != null && durationSeconds > 0) {
            parts += formatDurationClock(durationSeconds.roundToInt())
        }
        return parts.joinToString(" · ")
    }

    private fun formatActivityFull(distanceMeters: Double?, durationSeconds: Double?): String {
        val parts = mutableListOf<String>()
        if (distanceMeters != null && distanceMeters > 10) {
            parts += String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
        }
        if (durationSeconds != null && durationSeconds > 0) {
            parts += formatDurationClock(durationSeconds.roundToInt())
        }
        if (distanceMeters != null && distanceMeters >= 100 && durationSeconds != null && durationSeconds > 0) {
            val secPerKm = (durationSeconds / (distanceMeters / 1000.0)).roundToInt()
            parts += "${secPerKm / 60}:${String.format(Locale.US, "%02d", secPerKm % 60)}/km"
        }
        return parts.joinToString(" · ").ifEmpty { "Tap to configure" }
    }

    private fun formatDurationClock(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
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
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val repo = GarminRepository(context)
        if (repo.getSettings().apiKey.isNotBlank()) {
            repo.refreshDashboard()
        }
        GarminDashboardWidget().updateAll(context)
    }
}
