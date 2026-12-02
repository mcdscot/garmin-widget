package com.garminwidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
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
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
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
        // Aspect-ratio-aware buckets for folded cover screens & unfolded inner screens
        private val COVER_COMPACT = DpSize(240.dp, 150.dp)   // ~4x2 folded
        private val COVER_MEDIUM = DpSize(240.dp, 260.dp)    // ~4x3 folded (default)
        private val COVER_TALL = DpSize(240.dp, 350.dp)      // ~4x4 folded
        private val UNFOLDED_WIDE = DpSize(520.dp, 180.dp)   // ~8x2 / 6x2 unfolded
        private val UNFOLDED_LARGE = DpSize(520.dp, 260.dp)  // ~8x3 / 8x4 unfolded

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
        setOf(COVER_COMPACT, COVER_MEDIUM, COVER_TALL, UNFOLDED_WIDE, UNFOLDED_LARGE),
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
                    when {
                        size.width >= 520.dp && size.height >= 260.dp ->
                            UnfoldedDashboard(snapshot, showDetails = true)
                        size.width >= 520.dp ->
                            UnfoldedDashboard(snapshot, showDetails = false)
                        size.height >= 350.dp ->
                            CoverDashboard(snapshot, showDetails = true)
                        size.height >= 260.dp ->
                            CoverDashboard(snapshot, showDetails = false)
                        else ->
                            CoverCompactDashboard(snapshot)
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

    /**
     * Compact 2x2 layout for 4x2 widgets (~150-255dp tall).
     * Shows all 6 core health metrics across two equal-height rows with zero clipping.
     */
    @Composable
    private fun CoverCompactDashboard(s: DashboardSnapshot) {
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val stepProgress = ((s.steps ?: 0).toFloat() / s.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
        val bbProgress = ((s.bodyBatteryCurrent ?: 0) / 100f).coerceIn(0f, 1f)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgOuter)
                .cornerRadius(22.dp)
                .padding(10.dp),
        ) {
            WidgetHeader(
                title = if (s.isDemoData) "GARMIN DEMO" else "GARMIN TODAY",
                updatedLabel = "${formatUpdatedAge(s.lastUpdatedEpochMs)} ↻",
            )

            Spacer(GlanceModifier.height(6.dp))

            // Row 1: Body Battery + Steps
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                MetricTile(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    paddingHorizontal = 10.dp,
                    paddingVertical = 6.dp,
                ) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Body Battery", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = formatDelta(s.bodyBatteryCharged, s.bodyBatteryDrained),
                            style = mutedStyle(10.sp),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = s.bodyBatteryCurrent?.toString() ?: "--",
                        style = TextStyle(
                            color = ColorProvider(AccentBlue),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Image(
                        provider = ImageProvider(
                            WidgetChartRenderer.renderProgressBar(bbProgress, 0xFF38BDF8.toInt()),
                        ),
                        contentDescription = "Body Battery bar",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(5.dp),
                    )
                }

                Spacer(GlanceModifier.width(6.dp))

                MetricTile(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    paddingHorizontal = 10.dp,
                    paddingVertical = 6.dp,
                ) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Steps", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = formatCompactGoal(s.stepGoal),
                            style = mutedStyle(10.sp),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = s.steps?.let { numberFmt.format(it) } ?: "--",
                        style = TextStyle(
                            color = ColorProvider(TextPrimary),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Image(
                        provider = ImageProvider(
                            WidgetChartRenderer.renderProgressBar(stepProgress, 0xFF22C55E.toInt()),
                        ),
                        contentDescription = "Steps bar",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(5.dp),
                    )
                }
            }

            Spacer(GlanceModifier.height(6.dp))

            // Row 2: Sleep + Vitals (HRV, RHR, Stress)
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                SleepTile(
                    s = s,
                    showSubtitle = false,
                    valueFontSize = 18.sp,
                    barHeight = 5.dp,
                    paddingVertical = 6.dp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(6.dp))

                MetricTile(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    paddingHorizontal = 10.dp,
                    paddingVertical = 6.dp,
                ) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("HRV", style = mutedStyle(10.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = s.hrvLastNightMs?.let { "$it ms" } ?: "--",
                            style = TextStyle(
                                color = ColorProvider(hrvColor(s.hrvStatus)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.height(2.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("RHR", style = mutedStyle(10.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = s.restingHeartRate?.let { "$it bpm" } ?: "--",
                            style = TextStyle(
                                color = ColorProvider(AccentRed),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.height(2.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Stress", style = mutedStyle(10.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = s.stressAvg?.let { "$it · ${s.stressLabel}" } ?: "--",
                            style = TextStyle(
                                color = ColorProvider(AccentAmber),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    /**
     * Folded cover screen / portrait dashboard (2 columns wide, 4x3 or 4x4).
     * Row-first layout fills 100% of allocated height with progressive disclosure:
     * - showDetails = false (4x3, 260-349dp): clean hero tiles + compact RHR/Stress strip + 2-line activity footer
     * - showDetails = true  (4x4, >=350dp): full subtitles, dedicated RHR/Stress tiles, and expanded activity card
     */
    @Composable
    private fun CoverDashboard(s: DashboardSnapshot, showDetails: Boolean) {
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val stepProgress = ((s.steps ?: 0).toFloat() / s.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
        val outerPad = if (showDetails) 12.dp else 10.dp
        val gap = if (showDetails) 8.dp else 6.dp

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgOuter)
                .cornerRadius(22.dp)
                .padding(outerPad),
        ) {
            WidgetHeader(
                title = if (s.isDemoData) "GARMIN DEMO" else "GARMIN CONNECT · TODAY",
                updatedLabel = "${formatUpdatedAge(s.lastUpdatedEpochMs)} ↻",
            )

            if (!s.errorMessage.isNullOrBlank()) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = s.errorMessage,
                    style = TextStyle(color = ColorProvider(AccentRed), fontSize = 11.sp),
                    maxLines = 1,
                )
            }

            Spacer(GlanceModifier.height(gap))

            // Row 1: Body Battery + Steps
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                BodyBatteryTile(
                    s = s,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 24.sp else 20.sp,
                    sparklineHeight = if (showDetails) 30.dp else 24.dp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(gap))

                StepsTile(
                    s = s,
                    numberFmt = numberFmt,
                    stepProgress = stepProgress,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 22.sp else 20.sp,
                    compactGoal = !showDetails,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )
            }

            Spacer(GlanceModifier.height(gap))

            // Row 2: Sleep + HRV Status
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                SleepTile(
                    s = s,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 22.sp else 20.sp,
                    barHeight = if (showDetails) 7.dp else 6.dp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(gap))

                HrvTile(
                    s = s,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 22.sp else 20.sp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )
            }

            Spacer(GlanceModifier.height(gap))

            // Row 3: Resting HR + Stress
            if (showDetails) {
                Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    VitalsDetailTile(
                        label = "Resting HR",
                        value = s.restingHeartRate?.toString() ?: "--",
                        unit = "bpm",
                        accent = AccentRed,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    )
                    Spacer(GlanceModifier.width(gap))
                    VitalsDetailTile(
                        label = "Stress",
                        value = s.stressAvg?.toString() ?: "--",
                        unit = s.stressLabel,
                        accent = AccentAmber,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    )
                }
            } else {
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    MetricTile(
                        modifier = GlanceModifier.defaultWeight(),
                        paddingHorizontal = 10.dp,
                        paddingVertical = 7.dp,
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("RHR", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = s.restingHeartRate?.let { "$it bpm" } ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(AccentRed),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(GlanceModifier.width(gap))

                    MetricTile(
                        modifier = GlanceModifier.defaultWeight(),
                        paddingHorizontal = 10.dp,
                        paddingVertical = 7.dp,
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Stress", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = s.stressAvg?.let { "$it · ${s.stressLabel}" } ?: "--",
                                style = TextStyle(
                                    color = ColorProvider(AccentAmber),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(GlanceModifier.height(gap))

            // Row 4: Full-width Latest Activity footer
            MetricTile(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity<MainActivity>()),
                paddingHorizontal = 10.dp,
                paddingVertical = if (showDetails) 9.dp else 7.dp,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.latestActivityName ?: "No recent activity",
                        style = TextStyle(
                            color = ColorProvider(TextPrimary),
                            fontSize = if (showDetails) 14.sp else 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    if (!s.latestActivityType.isNullOrBlank()) {
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            text = s.latestActivityType,
                            style = TextStyle(
                                color = ColorProvider(AccentGreen),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(GlanceModifier.height(2.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatActivityFull(
                            s.latestActivityDistanceMeters,
                            s.latestActivityDurationSeconds,
                        ),
                        style = mutedStyle(),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    if (showDetails && s.intensityMinutes != null) {
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            text = "${s.intensityMinutes} min int.",
                            style = mutedStyle(),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    /**
     * Unfolded wide dashboard (>=520dp wide): row-first 3-column x 2-row grid.
     * Both rows share equal height and every tile fills its cell cleanly so column dividers
     * and bottom edges align perfectly across all 3 columns.
     */
    @Composable
    private fun UnfoldedDashboard(s: DashboardSnapshot, showDetails: Boolean) {
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val stepProgress = ((s.steps ?: 0).toFloat() / s.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
        val outerPad = if (showDetails) 12.dp else 10.dp
        val gap = 8.dp

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgOuter)
                .cornerRadius(24.dp)
                .padding(outerPad),
        ) {
            WidgetHeader(
                title = if (s.isDemoData) {
                    "GARMIN CONNECT · DEMO PREVIEW (TAP TO CONFIGURE)"
                } else {
                    "GARMIN CONNECT · DAILY DASHBOARD"
                },
                updatedLabel = "Synced ${formatUpdatedAge(s.lastUpdatedEpochMs)} · Refresh ↻",
            )

            if (!s.errorMessage.isNullOrBlank()) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = s.errorMessage,
                    style = TextStyle(color = ColorProvider(AccentRed), fontSize = 11.sp),
                    maxLines = 1,
                )
            }

            Spacer(GlanceModifier.height(gap))

            // Row 1 (aligned across all 3 columns): Body Battery | Sleep | RHR + Stress
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                BodyBatteryTile(
                    s = s,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 25.sp else 21.sp,
                    sparklineHeight = if (showDetails) 32.dp else 24.dp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(gap))

                SleepTile(
                    s = s,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 22.sp else 19.sp,
                    barHeight = if (showDetails) 7.dp else 6.dp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(gap))

                Row(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                    VitalsDetailTile(
                        label = "RHR",
                        value = s.restingHeartRate?.toString() ?: "--",
                        unit = "bpm",
                        accent = AccentRed,
                        valueFontSize = if (showDetails) 22.sp else 19.sp,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    )
                    Spacer(GlanceModifier.width(gap))
                    VitalsDetailTile(
                        label = "Stress",
                        value = s.stressAvg?.toString() ?: "--",
                        unit = s.stressLabel,
                        accent = AccentAmber,
                        valueFontSize = if (showDetails) 22.sp else 19.sp,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    )
                }
            }

            Spacer(GlanceModifier.height(gap))

            // Row 2 (aligned across all 3 columns): Steps | HRV | Latest Activity
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                StepsTile(
                    s = s,
                    numberFmt = numberFmt,
                    stepProgress = stepProgress,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 22.sp else 19.sp,
                    compactGoal = !showDetails,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(gap))

                HrvTile(
                    s = s,
                    showSubtitle = showDetails,
                    valueFontSize = if (showDetails) 22.sp else 19.sp,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )

                Spacer(GlanceModifier.width(gap))

                LatestActivityTile(
                    s = s,
                    showIntensity = showDetails,
                    titleMaxLines = if (showDetails) 2 else 1,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )
            }
        }
    }

    @Composable
    private fun WidgetHeader(
        title: String,
        updatedLabel: String,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = ColorProvider(AccentBlue),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity<MainActivity>()),
            )
            Text(
                text = updatedLabel,
                style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp),
                maxLines = 1,
                modifier = GlanceModifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>()),
            )
        }
    }

    @Composable
    private fun BodyBatteryTile(
        s: DashboardSnapshot,
        showSubtitle: Boolean,
        valueFontSize: androidx.compose.ui.unit.TextUnit = 24.sp,
        sparklineHeight: Dp = 30.dp,
        modifier: GlanceModifier = GlanceModifier,
    ) {
        val bbProgress = ((s.bodyBatteryCurrent ?: 0) / 100f).coerceIn(0f, 1f)
        MetricTile(modifier = modifier) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Body Battery", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(
                    text = formatDelta(s.bodyBatteryCharged, s.bodyBatteryDrained),
                    style = mutedStyle(),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(2.dp))
            if (s.bodyBatteryCurve.size >= 2) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.bodyBatteryCurrent?.toString() ?: "--",
                        style = TextStyle(
                            color = ColorProvider(AccentBlue),
                            fontSize = valueFontSize,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Image(
                        provider = ImageProvider(
                            WidgetChartRenderer.renderBodyBatterySparkline(s.bodyBatteryCurve),
                        ),
                        contentDescription = "Body Battery curve",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.defaultWeight().height(sparklineHeight),
                    )
                }
            } else {
                Text(
                    text = s.bodyBatteryCurrent?.toString() ?: "--",
                    style = TextStyle(
                        color = ColorProvider(AccentBlue),
                        fontSize = valueFontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(4.dp))
                Image(
                    provider = ImageProvider(
                        WidgetChartRenderer.renderProgressBar(bbProgress, 0xFF38BDF8.toInt()),
                    ),
                    contentDescription = "Body Battery bar",
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                )
            }
            if (showSubtitle) {
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    text = "Peak ${s.bodyBatteryPeak ?: "--"} · Low ${s.bodyBatteryLow ?: "--"}",
                    style = mutedStyle(),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun StepsTile(
        s: DashboardSnapshot,
        numberFmt: NumberFormat,
        stepProgress: Float,
        showSubtitle: Boolean,
        valueFontSize: androidx.compose.ui.unit.TextUnit = 22.sp,
        compactGoal: Boolean = false,
        modifier: GlanceModifier = GlanceModifier,
    ) {
        MetricTile(modifier = modifier) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Steps", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(
                    text = if (compactGoal) formatCompactGoal(s.stepGoal) else "Goal ${numberFmt.format(s.stepGoal)}",
                    style = mutedStyle(),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = s.steps?.let { numberFmt.format(it) } ?: "--",
                style = TextStyle(
                    color = ColorProvider(TextPrimary),
                    fontSize = valueFontSize,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            Image(
                provider = ImageProvider(
                    WidgetChartRenderer.renderProgressBar(stepProgress, 0xFF22C55E.toInt()),
                ),
                contentDescription = "Steps progress",
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
            )
            if (showSubtitle) {
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    text = formatStepsSubtitle(s.distanceMeters, s.activeCalories, stepProgress),
                    style = mutedStyle(),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun SleepTile(
        s: DashboardSnapshot,
        showSubtitle: Boolean,
        valueFontSize: androidx.compose.ui.unit.TextUnit = 22.sp,
        barHeight: Dp = 7.dp,
        paddingVertical: Dp = 8.dp,
        modifier: GlanceModifier = GlanceModifier,
    ) {
        MetricTile(modifier = modifier, paddingVertical = paddingVertical) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sleep", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(
                    text = s.sleepScore?.let { "Score $it" } ?: "--",
                    style = TextStyle(
                        color = ColorProvider(AccentPurple),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = formatHoursMinutes(s.sleepDurationSeconds),
                style = TextStyle(
                    color = ColorProvider(TextPrimary),
                    fontSize = valueFontSize,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            val totalStages = s.deepSleepSeconds + s.lightSleepSeconds + s.remSleepSeconds + s.awakeSleepSeconds
            if (totalStages > 0) {
                Spacer(GlanceModifier.height(4.dp))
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
                    modifier = GlanceModifier.fillMaxWidth().height(barHeight),
                )
                if (showSubtitle) {
                    Spacer(GlanceModifier.height(3.dp))
                    Text(
                        text = "Deep ${formatHoursMinutes(s.deepSleepSeconds)} · REM ${formatHoursMinutes(s.remSleepSeconds)}",
                        style = mutedStyle(),
                        maxLines = 1,
                    )
                }
            } else if (showSubtitle) {
                Spacer(GlanceModifier.height(3.dp))
                Text("No sleep stages yet", style = mutedStyle(), maxLines = 1)
            }
        }
    }

    @Composable
    private fun HrvTile(
        s: DashboardSnapshot,
        showSubtitle: Boolean,
        valueFontSize: androidx.compose.ui.unit.TextUnit = 22.sp,
        modifier: GlanceModifier = GlanceModifier,
    ) {
        MetricTile(modifier = modifier) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("HRV", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(
                    text = s.hrvStatus ?: "--",
                    style = TextStyle(
                        color = ColorProvider(hrvColor(s.hrvStatus)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = s.hrvLastNightMs?.let { "$it ms" } ?: "--",
                    style = TextStyle(
                        color = ColorProvider(TextPrimary),
                        fontSize = valueFontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                if (s.hrvWeeklyAvgMs != null) {
                    Spacer(GlanceModifier.width(5.dp))
                    Text(
                        text = "7d ${s.hrvWeeklyAvgMs}ms",
                        style = mutedStyle(),
                        maxLines = 1,
                    )
                }
            }
            if (showSubtitle) {
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    text = if (s.hrvBaselineLow != null && s.hrvBaselineHigh != null) {
                        "Baseline ${s.hrvBaselineLow}–${s.hrvBaselineHigh} ms"
                    } else {
                        "Overnight RMSSD"
                    },
                    style = mutedStyle(),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun VitalsDetailTile(
        label: String,
        value: String,
        unit: String,
        accent: Color,
        valueFontSize: androidx.compose.ui.unit.TextUnit = 22.sp,
        modifier: GlanceModifier = GlanceModifier,
    ) {
        MetricTile(modifier = modifier) {
            Text(label, style = mutedStyle(), maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = value,
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = valueFontSize,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Text(unit, style = mutedStyle(), maxLines = 1)
        }
    }

    @Composable
    private fun LatestActivityTile(
        s: DashboardSnapshot,
        showIntensity: Boolean,
        titleMaxLines: Int = 1,
        modifier: GlanceModifier = GlanceModifier,
    ) {
        MetricTile(
            modifier = modifier.clickable(actionStartActivity<MainActivity>()),
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Activity", style = mutedStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(
                    text = s.latestActivityType ?: "",
                    style = TextStyle(
                        color = ColorProvider(AccentGreen),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = s.latestActivityName ?: "No recent activity",
                style = TextStyle(
                    color = ColorProvider(TextPrimary),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = titleMaxLines,
            )
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = formatActivityFull(
                    s.latestActivityDistanceMeters,
                    s.latestActivityDurationSeconds,
                ),
                style = mutedStyle(),
                maxLines = 1,
            )
            if (showIntensity && s.intensityMinutes != null) {
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    text = "Intensity: ${s.intensityMinutes} min",
                    style = mutedStyle(),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun MetricTile(
        modifier: GlanceModifier = GlanceModifier,
        paddingHorizontal: Dp = 10.dp,
        paddingVertical: Dp = 8.dp,
        content: @Composable ColumnScope.() -> Unit,
    ) {
        Column(
            modifier = modifier
                .background(BgTile)
                .cornerRadius(12.dp)
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }

    private fun mutedStyle(fontSize: androidx.compose.ui.unit.TextUnit = 11.sp) = TextStyle(
        color = ColorProvider(TextMuted),
        fontSize = fontSize,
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

    private fun formatCompactGoal(goal: Int): String =
        if (goal >= 1_000 && goal % 1_000 == 0) "Goal ${goal / 1_000}k" else "Goal $goal"

    private fun formatHoursMinutes(seconds: Int?): String {
        if (seconds == null || seconds <= 0) return "--"
        val totalMin = seconds / 60
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    private fun formatStepsSubtitle(
        distanceMeters: Double?,
        activeCalories: Int?,
        stepProgress: Float,
    ): String {
        val parts = mutableListOf<String>()
        if (distanceMeters != null && distanceMeters > 0) {
            parts += String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
        }
        if (activeCalories != null && activeCalories > 0) {
            parts += "$activeCalories kcal"
        }
        return parts.joinToString(" · ").ifEmpty { "${(stepProgress * 100f).roundToInt()}% of goal" }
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
