<h1 align="center">Clarity</h1>

<p align="center">
  <b>Private, on-device digital wellbeing for Android.</b><br>
  Screen time, unlocks, per-app usage and an estimate of your sleep, with no internet permission.
</p>

<p align="center">
  <a href="https://github.com/KritarthSingh19/clarity/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/KritarthSingh19/clarity/actions/workflows/ci.yml/badge.svg"></a>
  <a href="https://github.com/KritarthSingh19/clarity/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/KritarthSingh19/clarity"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/License-MIT-blue.svg"></a>
</p>

---

## Overview

Clarity shows how you actually use your phone: how often you unlock it, how long the screen is on, which apps take the time, and when you probably slept. All of it is computed and stored on the device. The app declares no network permission, so Android does not let it send anything anywhere.

It is written in Kotlin with Jetpack Compose and has a glass-style interface, home-screen widgets and a Quick Settings tile.

## Features

| | |
|---|---|
| **Today** | Unlocks, screen time, sessions and the longest session, refreshed as you use the phone |
| **Trends** | 7-day and 30-day charts with averages |
| **Per-app breakdown** | Time per app, the app each unlock started in, top apps, and a 7-day trend for any app |
| **Sleep** | An estimated sleep window for each night, from screen inactivity, that you can correct |
| **Sleep insights** | Consistency score, sleep debt against your target, regularity chart |
| **Daily goals** | Optional limits for screen time and unlocks, with one calm notification when you cross one |
| **Bedtime wind-down** | A bedtime reminder and a nightly count of minutes and unlocks after bedtime |
| **Weekly report** | A Sunday-evening summary of the week, compared with the week before |
| **Insights** | Plain-language patterns, such as your peak unlock hour, shown once there are 7 days of data |
| **Widgets and tile** | Two home-screen widget sizes and a Quick Settings tile |
| **App lock** | Biometrics or the device PIN; screens are hidden from screenshots and recent apps |
| **Your data** | Retention period (30 to 365 days), CSV export, encrypted backup and restore, delete all data |

## Privacy and security

- **No network access.** There is no `INTERNET` or `ACCESS_NETWORK_STATE` permission, and no analytics, crash-reporting or advertising SDK. CI and an on-device test both check this.
- **Encrypted at rest.** The database is encrypted with SQLCipher (AES-256). Its passphrase is wrapped by a non-exportable AES-256-GCM key in the Android Keystore (StrongBox when available).
- **No cloud backup.** Android cloud backup and device-to-device transfer are disabled for all app data.
- **Encrypted backups.** Backup files are protected by your password: PBKDF2-HMAC-SHA256 (600,000 iterations) and AES-256-GCM.
- **Hardened release builds.** R8 shrinking and obfuscation, and no debuggable flag.

Full details are in [docs/PRIVACY.md](docs/PRIVACY.md). To report a vulnerability, see [SECURITY.md](SECURITY.md).

## Download

Get the signed APK from the [latest release](https://github.com/KritarthSingh19/clarity/releases/latest) and install it. Android asks you to allow installs from your browser or file manager. On first launch, Clarity asks for **Usage access**: that permission is what lets it read unlock and usage events.

Requirements: Android 12 (API 31) or newer. Developed and tested on a OnePlus Nord CE3 5G running Android 15.

## Build from source

You need JDK 17 and the Android SDK (platform 36, build-tools 36.0.0). Set `ANDROID_HOME`, or create a `local.properties` file with `sdk.dir=/path/to/sdk`.

```bash
git clone https://github.com/KritarthSingh19/clarity.git
cd clarity
./gradlew assembleDebug               # APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest           # JVM unit tests
./gradlew lintDebug                   # Android lint
./gradlew connectedDebugAndroidTest   # UI tests on a connected phone
```

The debug build installs as `com.kritarth.clarity.debug`, next to the release app, and never touches its data. Release builds need your own signing key; none is included here.

## Architecture

| Layer | Contents |
|---|---|
| `ui` | Compose screens, the glass design system, navigation, the app-lock gate |
| `domain` | Models, repository interfaces and pure calculators: sessions, daily stats, sleep estimation, insights, goals, weekly report |
| `data` | SQLCipher database with hand-written DAOs, `UsageStatsManager` ingestion, DataStore settings, backup |
| `work`, `widget`, `tile` | WorkManager sync and notifications, Glance widgets, the Quick Settings tile |
| `security` | Keystore key management, backup encryption, biometric authentication |

The app uses no dependency-injection framework, no Room, no chart library and no network library. The reasons are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md); the visual system is described in [docs/design/DESIGN.md](docs/design/DESIGN.md).

## Testing

- **319 JVM unit tests** (`app/src/test`): session building, daily stats, trends, per-app usage, sleep estimation and sleep insights, goals and nudges, bedtime, the weekly report, insights, widgets, CSV, and the backup format and its encryption.
- **15 on-device UI tests** (`app/src/androidTest`): navigation, settings, the delete-data flow, and the no-network-permission check.
- Each release also passed detekt, Semgrep and an OSV dependency scan, plus on-device checks of database encryption and frame timing.

## How it was built

Clarity was developed with a local multi-agent workflow on top of Claude Code. Specialised agents for architecture, database, core logic, UI, testing, security, documentation and debugging worked in separate git worktrees. Automated quality gates had to pass before a change was merged, and every release was approved by hand. That is why most commits are authored by "FAE Agents".

## Contributing

Issues and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md). Clarity will stay free of network access, so ideas that need a server or an account are out of scope.

## License

[MIT](LICENSE) © 2026 Kritarth Singh
