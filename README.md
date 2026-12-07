# Clarity v1.1

A private digital wellbeing app for Android that tracks screen time, usage sessions, sleep patterns, and provides insights—all on-device with no internet access.

## What it does (v1.1)

- **Per-app breakdown**: Time spent per app, unlocks as first app opened today/per day, top apps list with icons/names from PackageManager, 7-day trend for any app.
- **Daily goals**: User-set limits for total screen time and unlocks (off by default), progress on Today/widgets, one calm notification when a goal is crossed (max once per goal/day).
- **Bedtime wind-down**: Pick bedtime + reminder; gentle notification at reminder; nightly count of minutes/unlocks after bedtime shown on Sleep.
- **Sleep insights**: Consistency score (bed/wake variation over 7/30 days), sleep debt vs target (default 8h), regularity chart from existing estimates including corrections.
- **Weekly report card**: Every Sunday evening summary for past week (total/avg screen time, unlocks, best/worst day, sleep average, goal streaks, change vs previous week) + notification to open it.
- **Insights**: Plain-language observations on Today/Trends (e.g., peak unlock hour, weekday vs weekend difference, app most often following an unlock); shown only after 7 days of data with explanations.
- **Quick Settings tile**: Shows today's screen time and unlocks; tap opens Clarity.
- **Encrypted backup/restore**: Export to system file picker, encrypted (Argon2id/PBKDF2-HMAC-SHA256 + AES-256-GCM), restore validates password/file before replacing data with confirmation. No cloud.

## Requirements

- Android 15 (API level 35) or higher.
- Device supporting Usage Access permission.
- Recommended: OnePlus Nord CE3 5G or similar for optimal performance at 120 Hz.

## How to build

```bash
./gradlew assembleDebug
```

APKs are in `app/build/outputs/apk/debug/`.

## How to install

Use the FAE CLI tool:

```bash
bin/fae android-install <path-to-debug-apk>
```

Example:

```bash
bin/fae android-install app/build/outputs/apk/debug/app-debug.apk
```

Alternatively, transfer the APK and install manually via USB debugging or a file manager.

## How to test

1. **Grant Usage Access**: Open Clarity → Onboarding → Grant Usage Access in system settings.
2. **Backfill history**: App automatically backfills usage data upon first launch after granting access.
3. **Verify metrics**: Navigate to Today screen; confirm unlocks, screen time, sessions are displayed correctly.
4. **Check sleep estimation**: Go to Sleep tab; ensure estimated window appears within 21:00–11:00 with at least 3 hours of inactivity.
5. **Test app lock**: Enable biometric or PIN lock in Settings → App Lock and verify authentication prompts on launch.
6. **Export data**: In Settings, tap CSV Export to download usage history as a `.csv` file.
7. **Delete all data**: Use "Delete All Data" in Settings to wipe local database and reset app state.

## Screenshots (described)

- **Today**: Hero ring with daily stats; glass cards for session breakdown.
- **Trends**: Interactive charts showing 7-day/30-day usage patterns.
- **Sleep**: Night timeline highlighting detected sleep windows.
- **Settings**: App lock toggle, data retention controls (default: 90 days), CSV export, delete all data.

## Privacy & Security

See [docs/PRIVACY.md](./docs/PRIVACY.md) for details on what is stored, where it lives, encryption, and our strict no-network policy.

## License

MIT License.
