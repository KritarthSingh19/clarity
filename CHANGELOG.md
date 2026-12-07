# Changelog

All notable changes to Clarity are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.1.1] - 2026-12-07

### Changed
- kotlinx-coroutines 1.10.2 -> 1.11.0.
- SQLCipher (net.zetetic:sqlcipher-android) 4.10.0 -> 4.21.0. Databases written by 1.1.0 open unchanged; this was verified on a phone by upgrading a 1.1.0 install that already had data.

## [1.1.0] - 2026-12-07

### Added
- Per-app breakdown: time per app, the app each unlock started in, top apps, and a 7-day trend per app.
- Daily goals for screen time and unlocks, with one notification per goal per day when a goal is crossed.
- Bedtime wind-down: a bedtime reminder and a nightly count of minutes and unlocks after bedtime.
- Sleep insights: a consistency score (7 and 30 days), sleep debt against a target, and a regularity chart.
- Weekly report, generated on Sunday evenings, with a comparison to the previous week.
- Insights: plain-language usage patterns, shown after 7 days of data.
- Quick Settings tile showing today's screen time and unlocks.
- Encrypted backup and restore (PBKDF2-HMAC-SHA256, AES-256-GCM).

### Changed
- Database schema version 2; existing 1.0 data is migrated in place.
- The merged manifest explicitly removes `ACCESS_NETWORK_STATE` (it was added by WorkManager).

### Fixed
- The Quick Settings tile uses the `PendingIntent` overload of `startActivityAndCollapse` on Android 14 and later.

## [1.0.0] - 2026-12-07

### Added
- Today, Trends (7 and 30 days) and Sleep screens.
- Estimated sleep window per night from screen inactivity, with manual corrections.
- Home-screen widgets in two sizes.
- App lock with biometrics or the device PIN.
- Data retention setting, CSV export and delete all data.
- Encrypted local database (SQLCipher, with the key wrapped by the Android Keystore).

[1.1.1]: https://github.com/KritarthSingh19/clarity/releases/tag/v1.1.1
[1.1.0]: https://github.com/KritarthSingh19/clarity/releases/tag/v1.1.0
[1.0.0]: https://github.com/KritarthSingh19/clarity/releases/tag/v1.0.0
