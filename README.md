# Clarity

A private digital wellbeing app for Android that tracks your screen time, usage sessions, and sleep patterns using only on-device data. No internet access, no analytics, no trackers—just you and your habits.

## What it does

- **Tracks daily metrics**: Unlocks count, total screen time, number of sessions, longest session duration.
- **Visualizes activity**: Hourly timeline, 7-day and 30-day trends with smooth charts.
- **Estimates sleep windows**: Identifies the longest screen-off period between 21:00–11:00 (minimum 3 hours), with manual correction support.
- **Privacy-first design**: All data stays on your device, encrypted with a key from Android Keystore. No backups to cloud or external services.

## Requirements

- Android 15 (API level 35) or higher.
- Device supporting Usage Access permission (most modern Android devices).
- Recommended: OnePlus Nord CE3 5G or similar for optimal performance at 120 Hz.

## How to build

From the project root directory, run:

```bash
./gradlew assembleDebug
```

This uses the configured FAE toolchain and produces debug APKs in `app/build/outputs/apk/debug/`.

## How to install

Use the provided FAE CLI tool (ensure it is installed on your system):

```bash
bin/fae android-install <path-to-debug-apk>
```

Example:

```bash
bin/fae android-install app/build/outputs/apk/debug/app-debug.apk
```

Alternatively, transfer the APK to your device and install manually via USB debugging or a file manager.

## How to test

1. **Grant Usage Access**: Open Clarity → Onboarding → Grant Usage Access permission in system settings.
2. **Backfill history**: The app will automatically backfill available usage data from the OS upon first launch after granting access.
3. **Verify metrics**: Navigate to Today screen and confirm that unlocks, screen time, and sessions are displayed correctly.
4. **Check sleep estimation**: Go to Sleep tab; ensure the estimated window appears within 21:00–11:00 with at least 3 hours of inactivity.
5. **Test app lock**: Enable biometric or PIN lock in Settings → App Lock and verify authentication prompts appear on launch.
6. **Export data**: In Settings, tap CSV Export to download your usage history as a `.csv` file.
7. **Delete all data**: Use the "Delete All Data" option in Settings to wipe local database and reset app state.

## Screenshots

- **Today**: Hero ring with daily stats and glass cards for session breakdown.
- **Trends**: Interactive charts showing 7-day and 30-day usage patterns.
- **Sleep**: Night timeline highlighting detected sleep windows.
- **Settings**: App lock toggle, data retention controls (default: 90 days), CSV export, delete all data.

## Privacy & Security

See [docs/PRIVACY.md](./docs/PRIVACY.md) for a detailed breakdown of what is stored, where it lives, how encryption works, and our strict no-network policy.

## License

This project is open source under the MIT License.
