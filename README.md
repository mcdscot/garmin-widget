# Garmin Daily Dashboard — Android Widget (Galaxy Z Fold Responsive)

A native Android home-screen widget built with **Kotlin**, **Jetpack Glance (`SizeMode.Responsive`)**, and **WorkManager** powered by the official **Garmin Connect Personal API**.

## Responsive Layouts for Samsung Galaxy Z Fold 8

- **Cover Screen Compact (`4×2`, `< 520dp` width, `< 260dp` height):** 2×2 equal-height grid showing Body Battery, Steps, Sleep (with stages bar), and a compact HRV / RHR / Stress vitals card.
- **Cover Screen Standard & Tall (`4×3` default & `4×4`, `< 520dp` width, `≥ 260dp` height):** 2-column row-aligned dashboard with Body Battery sparkline, Steps progress, Sleep stages, HRV status, Resting HR & Stress, and a full-width Latest Activity footer (automatically revealing full subtitles and expanded vitals at `4×4` height).
- **Full Inner Screen (Unfolded, `≥ 520dp` width):** Row-aligned 3-column × 2-row dashboard featuring an intraday Body Battery sparkline curve, Steps progress, Sleep score & 4-stage bar, HRV status, compact RHR & Stress tiles, and Latest Activity details — adapting cleanly between `8×2` compact and `8×3`/`8×4` detailed heights.

## Garmin Connect Personal API Endpoints Used

| Purpose | Endpoint |
| --- | --- |
| Auth (raw plain-text JWT) | `POST /personalapitoken-service/personal-api/personal-api-key/token` (`Authorization: ApiKey <key>`) |
| Daily Summary | `GET /usersummary-service/v2/dailysummaries?startDate={date}&endDate={date}` |
| Body Battery Curve | `GET /wellness-service/wellness/bodyBattery/reports/daily?startDate={date}&endDate={date}` |
| Daily Sleep | `GET /sleep-service/sleep/dailySleep?date={date}` |
| Overnight HRV | `GET /hrv-service/hrv/{date}` |
| Latest Activity | `GET /activitylist-service/activities/search/activities?start=0&limit=1` |

Your Personal API Key and cached 24-hour JWT are encrypted at rest with **Android Keystore (AES-256-GCM)** inside Jetpack DataStore.

## Install on Your Galaxy Z Fold 8 (GitHub Releases)

The easiest way to install and keep the widget updated on your phone (no cables or ADB required):

1. Open [GitHub Releases](https://github.com/mcdscot/garmin-widget/releases) on your Galaxy Z Fold 8.
2. Download the latest signed `garmin-widget-vX.Y.Z.apk` and tap it to install (allow your browser or GitHub app to install unknown apps when prompted).
3. Open **Garmin Dashboard Widget**:
   - Tap **Open Garmin Connect Token Page** (or visit `https://connect.garmin.com/app/settings/personal-api-token`) to generate a Personal API Token.
   - Paste the token using the in-app **Paste** button, choose your region & refresh interval, and tap **Save & Open Dashboard**.
   - Tap **Pin Widget** (or long-press your home screen → Widgets → **Garmin Daily Dashboard**) to place it on your cover screen and/or resize it full-width on your unfolded inner screen.

Future releases signed with the same GitHub Actions keystore upgrade cleanly in place without losing your saved API key. To publish a new release, push a version tag (`git tag v1.0.1 && git push origin v1.0.1`) or run the **Build & Release Android APK** workflow manually from GitHub Actions.

## Local Build (Optional)

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
