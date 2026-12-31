# Media Downloader — Architecture, Dependency & Verification Report

## 1. Overview & Technical Decisions
- **App Name:** Media Downloader (`دانلودر رسانه` in Persian)
- **Application ID:** `com.aistudio.mediadownloader.vmxkrp` (namespace `com.example` preserved for template compatibility)
- **Primary Language & Layout:** Persian (`fa`, RTL) by default; instant English (`en`, LTR) switching persisted via DataStore.
- **UI Stack:** Jetpack Compose + Material 3 with bundled local Google Fonts (`Vazirmatn` + `JetBrains Mono`), adaptive `NavigationBar` / `NavigationRail`, and edge-to-edge safe area insets.
- **Local Media Processing (FFmpeg Feasibility):** `ffmpeg-kit` was retired/archived from Maven Central, and bundling `youtubedl-android` (Python + OpenSSL + SQLite + native FFmpeg) adds ~60–120 MB per ABI while runtime self-updating violates Google Play's Dynamic Code Loading (DCL) policy. Instead, this build implements:
  - A **real native Android `MediaExtractor` + `MediaMuxer` processor** (`NativeMediaProcessor.kt`) for lossless audio extraction (`.m4a`) and video+audio track muxing (`.mp4`) across all ABIs with zero native binary bloat.
  - A **real `MediaExtractorEngine`** (`MediaExtractorEngine.kt`) supporting direct HTTP/HTTPS probes, HTML Open Graph/JSON-LD/`<video>`/`<audio>` extraction, and non-encrypted HLS (`.m3u8`) master/media playlist parsing with explicit DRM (`#EXT-X-KEY`, Widevine/FairPlay/PlayReady) refusal.

## 2. Dependency Matrix (Validated with `restricted_check`)

| Library | Version | Purpose | Native Components | ABI Support | Policy Check |
|---|---|---|---|---|---|
| Kotlin / Compose Plugin | `2.4.21` | Language & Compose compiler | None | All | Pre-configured |
| Android Gradle Plugin | `9.1.1` | Build toolchain | None | All | Pre-configured |
| Compose BOM / Material 3 | `2026.06.01` | UI & M3 components | None | All | Pre-configured |
| Navigation Compose | `2.8.9` | Type-safe tab/screen routing | None | All | `allowed: true` |
| DataStore Preferences | `1.1.7` | Persistent app settings | None | All | `allowed: true` |
| Room Runtime / KTX / KSP | `2.7.0` | Download history & queue DB | SQLite (OS) | All | `allowed: true` |
| OkHttp / Logging | `4.10.0` | Segmented HTTP/HTTPS engine | None | All | `allowed: true` |
| Coil Compose | `2.7.0` | Async image/thumbnail loading | None | All | `allowed: true` |
| Kotlinx Coroutines | `1.10.2` | Async flows & cancellation | None | All | `allowed: true` |
| JUnit / Robolectric | `4.13.2` / `4.16.1` | JVM & Compose UI CUJ tests | None | Host JVM | Pre-configured |

Unused template dependencies (Firebase AI/BOM/AppCheck, Retrofit, Moshi) are commented out in `app/build.gradle.kts` to minimize APK size and build time.

## 3. ABI Compatibility Report
Because the app uses pure JVM/Kotlin libraries and Android platform media APIs (`MediaExtractor` / `MediaMuxer`), it ships **zero third-party `.so` native libraries** that restrict ABI support and runs cleanly on:
- `arm64-v8a`
- `armeabi-v7a`
- `x86_64`
- `x86`

## 4. Architecture & Package Layout
- `core/common` — `UrlValidator`, `DownloadErrorClassifier`, `Formatters` (Persian digits, sizes, speeds, ETAs), `AppStrings` (complete FA/EN strings)
- `core/database` — Room `DownloadEntity`, `DownloadDao`, `AppDatabase`
- `core/network` — `HttpClientProvider` (OkHttp), `NetworkMonitor` (`ConnectivityManager`)
- `core/storage` — `StorageManager` (SAF `OpenDocumentTree`, `StatFs` free space checks, collision-safe filenames, `FileProvider`, temp cleanup)
- `core/designsystem` — `MediaDownloaderTheme` (Dark/Light/System + Vazirmatn/JetBrains Mono), `DownloadItemCard`, `EmptyQueueCard`, `StatusBadge`
- `domain` — Models (`DownloadItem`, `DownloadStatus`, `MediaMetadata`, `AppSettings`, etc.) and repository interfaces
- `data/repository` — `RoomDownloadRepository`, `DataStoreSettingsRepository`
- `downloadengine` — `RangeSupport`, `DownloadEngine`, `DownloadNotificationManager`, `DownloadForegroundService` (`dataSync`)
- `mediaprocessing` — `MediaExtractorEngine`, `NativeMediaProcessor`
- `di` — Lazy `AppContainer`
- `ui/{home,downloads,history,settings,navigation}` — All screens, ViewModels, `AboutScreen`, and adaptive `MediaDownloaderRoot`

## 5. Security & Google Play Compliance
- Only minimal permissions declared: `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, and runtime `POST_NOTIFICATIONS`.
- No broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_*`, `MANAGE_EXTERNAL_STORAGE`), no `REQUEST_INSTALL_PACKAGES`, no `QUERY_ALL_PACKAGES`, no ad SDKs.
- Explicit `usesCleartextTraffic="false"` in `AndroidManifest.xml`, strict URL scheme validation (`http`/`https` only), no shell execution, safe filename sanitization, and `FileProvider` `content://` URI sharing.
- Does not bypass DRM, logins, or access controls.

## 6. Verification Summary
- **Compilation (`compile_applet`):** Passed (Debug build assembled successfully).
- **Automated Tests (`./gradlew :app:testDebugUnitTest`):** Passed (`MediaDownloaderUnitTest`, `MediaDownloaderRobolectricTest` covering Room persistence, URL validation, HTTP 206 `Content-Range` checks, segment planning, HLS master/encrypted playlist parsing, error classification, Persian/English formatters, and Compose 4-tab navigation).
- **Environment Limitation:** This cloud build environment has no physical Android device or ADB access. On-device tests for long-running background download throttling, battery optimization exemptions, SAF external SD card persistence, and real MP4/M4A hardware muxing should be verified on a physical device or emulator in Android Studio (`./gradlew :app:assembleDebug`).
