# GSM Notification Gateway (GNG) — Android Notification to Slack Forwarder

[![Android CI](https://github.com/sinhsac/android-notification-slack-gateway/actions/workflows/android.yml/badge.svg)](https://github.com/sinhsac/android-notification-slack-gateway/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)

Turn any dedicated Android phone (e.g., Samsung Galaxy A50s) into a **zero-backend Notification & GSM Gateway**: capture Android notifications in real time via `NotificationListenerService`, scrub sensitive data locally, queue reliably in **Room**, and forward directly to a **Slack Incoming Webhook** via **WorkManager** so you receive instant push alerts on your iPhone, Mac, or desktop.

No VPS, no cloud relay, no third-party database server.

---

## Architecture

```mermaid
flowchart LR
    A[Android Apps / SMS / Phone] --> B[NotificationListenerService]
    B --> C[NotificationParser]
    C --> D[PrivacyFilter\nOTP / Phone / Email Masking]
    D --> E[(Room Local Queue)]
    E --> F[WorkManager + DeliveryProcessor]
    F -->|HTTPS POST + Retry/Backoff| G[Slack Incoming Webhook]
    G --> H[iPhone / Desktop Slack Push]
```

---

## Key Features

- **Real-Time Notification Capture (`NotificationListenerService`)**
  - Extracts `title`, `text`, `bigText`, `subText`, `inboxLines`, `category`, and `appName`.
  - Deduplicates identical notification updates by `(notificationKey, SHA-256 contentHash)` while still forwarding updates whose content changes.
  - Ignores own notifications (loop prevention), group summaries, and optional ongoing notifications.
- **Offline-Resilient Delivery Queue (Room + WorkManager)**
  - Events are persisted locally in SQLite (Room) before upload and survive process death and device reboots.
  - Exponential backoff (`30s · 2^n`, capped at 6 hours, max 8 retries), honors Slack `HTTP 429 Retry-After` headers, and immediately marks permanent `4xx` errors (`400`/`403`/`404`) as `FAILED` for manual retry.
  - Periodic 15-minute WorkManager safety sweep + configurable local retention cleanup (`1`, `3`, `7`, `30` days).
- **Privacy-First Filtering (Before Persistence)**
  - **Hide Content Mode:** Forward only `[App Name]` and timestamp without storing or transmitting notification text.
  - **OTP Masking:** Redacts 4–8 digit codes when OTP/verification keywords (English & Vietnamese) are present.
  - **Contact Masking:** Redacts email addresses and phone numbers (`+84…` / `0…`) before writing to Room.
- **Flexible App Filtering (Blacklist & Whitelist + Installed App Picker)**
  - Switch between **Blacklist** (forward all apps except excluded ones) and **Whitelist** (only forward selected apps like Messages, Phone, Zalo, Banking).
  - Built-in searchable **Installed App Picker** (with system-app toggle) plus manual package entry.
- **Security Hardening**
  - Slack Webhook URL is encrypted at rest using **Android Keystore AES-256-GCM** (`SecretCipher`).
  - `AppSettings.toString()` redacts secrets; webhook URLs are never logged or exposed in error messages.
  - `android:allowBackup="false"` with explicit `backup_rules.xml` and `data_extraction_rules.xml` excluding SharedPreferences and `gng.db`.
  - Cleartext HTTP traffic disabled (`usesCleartextTraffic="false"`).
- **Samsung One UI & OEM Reliability**
  - Optional `dataSync` **Foreground Service** (`KeepAliveService`) with live queue/listener status notification and `BootReceiver` auto-start after reboot.
  - Live **Battery Optimization** check and one-tap settings shortcuts on the Dashboard.
- **Modern Jetpack Compose Material 3 UI**
  - **Dashboard:** Gateway health banner, quick Forwarding switch, Notification Access / Listener rebind / Battery check, Slack connection tester, queue counters, and instant queue flush.
  - **History:** Search by app/package/title/text, status filter chips (`PENDING`, `SENDING`, `SENT`, `FAILED`), inline retry, detail modal, and clipboard copy.
  - **Settings:** Masked webhook editor with visibility toggle, filter mode & app picker, privacy controls, retention policy, and Samsung setup guides.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language & Build | Kotlin `2.0.21`, AGP `8.7.3`, Gradle `8.10.2`, JDK `17` |
| UI | Jetpack Compose (`2024.10.01` BOM), Material 3, Dynamic Color (Android 12+) |
| Persistence | Room `2.6.1` (KSP) |
| Background & Reliability | WorkManager `2.9.1`, `NotificationListenerService`, `ForegroundService (dataSync)` |
| Networking | OkHttp `4.12.0` |
| Security | Android Keystore (`AES/GCM/NoPadding`) |
| Testing | JUnit 4, `kotlinx-coroutines-test`, OkHttp `MockWebServer` |
| CI/CD | GitHub Actions (`testDebugUnitTest`, `assembleDebug`, R8 `assembleRelease`) |

---

## Getting Started

### 1. Download or Build the APK

- **GitHub Actions CI:** Every push to `main` runs unit tests and builds:
  - `GNG-debug-<commit>.apk` (`GNG-debug-apk` artifact)
  - `GNG-v<version>-<commit>-release.apk` (`GNG-release-apk` artifact, R8 minified)
  - `GNG-debug-<commit>-qr.png` & `GNG-v<version>-<commit>-release-qr.png` (`GNG-qr-codes` artifact)
- **Tagged GitHub Releases (`v*`):** Pushing a tag (e.g., `git tag v1.0.0 && git push origin v1.0.0`) automatically publishes a GitHub Release containing both APKs and scannable direct-download QR codes.
- **Local Build** (requires JDK 17 & Android SDK Platform 35):

```bash
gradle testDebugUnitTest
gradle assembleDebug
gradle assembleRelease
```

> Release builds have R8 minification and resource shrinking enabled (`app/proguard-rules.pro`).

### 2. Create a Slack Incoming Webhook

1. Open [Slack API Apps](https://api.slack.com/apps) → **Create New App → From scratch**.
2. Enable **Incoming Webhooks** → **Add New Webhook to Workspace** → select your target channel (e.g. `#gsm-notifications`).
3. Copy the webhook URL (`https://hooks.slack.com/services/T.../B.../...`).
4. On your iPhone/desktop Slack app, set the channel notification preference to **All new messages**.

### 3. Configure Android Device (Samsung One UI Tips)

1. Install the APK on your Android phone (`minSdk 26` / Android 8.0+).
2. Open **GNG → Dashboard → Grant Notification Access** and enable **GSM Notification Gateway**.
   - *Android 13+ sideloaded APK note:* If the toggle is grayed out ("Restricted setting"), go to **Settings → Apps → GSM Notification Gateway → ⋮ → Allow restricted settings** first.
3. Prevent Samsung One UI from sleeping the app:
   - **Settings → Apps → GNG → Battery → Unrestricted**.
   - **Device Care → Battery → Background usage limits**: disable *Put unused apps to sleep* and remove GNG from *Sleeping / Deep sleeping apps*.
   - Enable **Keep-alive (Foreground Service)** in GNG Settings.
4. Paste your Slack Webhook URL, tap **Save**, run **Test Slack**, and toggle **Forwarding** ON.

---

## Project Structure

```text
app/src/main/java/com/gng/gateway/
├── GngApp.kt                          # DI container & app startup
├── MainActivity.kt                    # Material 3 navigation shell & status badges
├── data/
│   ├── local/                         # Room AppDatabase, EventDao, NotificationEventEntity
│   ├── preferences/                   # SettingsStore (Keystore-encrypted webhook)
│   └── repository/                    # EventRepository
├── domain/
│   ├── model/                         # AppSettings, FilterMode, Raw/ParsedNotification, SendResult
│   ├── usecase/                       # EnqueueNotificationUseCase (filter, privacy, dedup)
│   ├── PrivacyFilter.kt               # OTP, phone, email, and content masking
│   ├── RetryPolicy.kt                 # Exponential backoff + Retry-After policy
│   └── Text.kt                        # Surrogate-safe string truncation
├── notification/
│   ├── NotificationListener.kt        # NotificationListenerService + rebind helper
│   └── NotificationParser.kt          # Cleaning & normalization
├── security/
│   └── SecretCipher.kt                # Android Keystore AES-256-GCM encryption
├── slack/
│   ├── SlackClient.kt                 # OkHttp webhook client & HTTP classification
│   └── SlackMessageFormatter.kt       # Slack Block Kit / mrkdwn formatter
├── ui/
│   ├── MainViewModel.kt               # StateFlows, app loader, Slack test, queue actions
│   ├── Components.kt                  # Shared Material 3 UI components
│   ├── dashboard/                     # DashboardScreen
│   ├── history/                       # HistoryScreen (search, filter, retry, detail)
│   ├── settings/                      # SettingsScreen & Installed App Picker
│   └── theme/                         # Material 3 dynamic light/dark theme
└── worker/
    ├── DeliveryProcessor.kt           # Atomic claim & batch delivery loop
    ├── UploadScheduler.kt             # WorkManager scheduling & retention cleanup
    ├── KeepAliveService.kt            # dataSync Foreground Service
    └── BootReceiver.kt                # BOOT_COMPLETED & MY_PACKAGE_REPLACED receiver
```

---

## Security & Limitations

- **Webhook secrecy:** Anyone holding your Slack Incoming Webhook URL can post to that channel. GNG encrypts it with Android Keystore AES-GCM and excludes SharedPreferences/DB from cloud backups, but rooted devices or ADB backups/memory inspection on unlocked devices can still extract runtime secrets. Revoke and rotate the webhook in Slack if compromised.
- **At-least-once delivery:** Slack Incoming Webhooks are not idempotent; if Slack accepts a request and the network drops before the HTTP `200 ok` response arrives, a retry can produce a duplicate message.
- **Regex-based privacy masking:** OTP, phone, and email detection is heuristic-based; use **Whitelist mode** or **Hide Content mode** for maximum privacy.

---

## License

MIT License — see [LICENSE](LICENSE).
