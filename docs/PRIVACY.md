# Privacy

Clarity is built so that your usage data never leaves your phone. This page describes what the app stores, how it protects it, and what it cannot do.

## What Clarity reads

With the **Usage access** permission you grant during onboarding, Clarity reads Android's usage events through `UsageStatsManager`:

- screen on/off and unlock events,
- which app was in the foreground, and when.

From these it computes unlocks, screen time, sessions, per-app time and an estimate of when you slept. It does not read contacts, location, messages, files, the camera or the microphone, and it has no account or sign-in.

## Where data is stored

Everything is stored in the app's private storage on the device:

- **Database:** `clarity.db`, encrypted with SQLCipher (AES-256). A random database passphrase is generated on first launch. It is stored only in wrapped form, encrypted with a non-exportable AES-256-GCM key in the Android Keystore (StrongBox when the device has it, otherwise the hardware-backed Keystore).
- **Settings:** stored with Jetpack DataStore. These are preferences only, not usage history.

Android cloud backup and device-to-device transfer are disabled for all app data (`allowBackup="false"` and data-extraction rules that exclude every domain).

## No network access

The app declares **no** network permission: no `INTERNET` and no `ACCESS_NETWORK_STATE`. It contains no network library and no analytics, crash-reporting, advertising or tracking SDK. Without the `INTERNET` permission, Android does not let the app open network connections at all.

The build pipeline enforces this. A release is rejected if its merged manifest requests a network permission, and an on-device UI test checks the installed app's permissions.

## App lock

When app lock is on, Clarity asks for biometrics or the device PIN before showing any data. Its screens are also excluded from screenshots and from the recent-apps preview (`FLAG_SECURE`).

## Exports and backups

Data leaves the app only when you export it yourself, to a location you pick in the system file picker:

- **CSV export:** your history as a plain, unencrypted CSV file. Treat it like any other personal file.
- **Encrypted backup:** your history and settings, encrypted with a password you choose. The key is derived with PBKDF2-HMAC-SHA256 (600,000 iterations by default, random 16-byte salt); the data is encrypted with AES-256-GCM (random 12-byte nonce). The file header is authenticated, so a modified file is rejected. A wrong password and a damaged file give the same error. The password is not stored anywhere: if you forget it, the backup cannot be opened.

## Retention and deletion

- History older than the retention period is deleted automatically. The default is 90 days; you can choose 30, 90, 180 or 365 days in Settings.
- **Delete all data** in Settings removes all history, app usage, goal and bedtime records and sleep corrections. Your settings are kept.
- Uninstalling the app removes its database and the Keystore key that protects it.

Clarity only deletes its own copy. The usage history that Android itself keeps is not affected.

## Verifying these claims

The source code is public. The permissions are in [`app/src/main/AndroidManifest.xml`](../app/src/main/AndroidManifest.xml), the database setup in [`ClarityDatabase.kt`](../app/src/main/java/com/kritarth/clarity/data/db/ClarityDatabase.kt), and the backup format in [`BackupCrypto.kt`](../app/src/main/java/com/kritarth/clarity/security/BackupCrypto.kt).
