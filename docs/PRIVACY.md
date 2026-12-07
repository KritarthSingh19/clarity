# Privacy Policy – Clarity v1.1

Clarity is a **private, offline-first** digital wellbeing tool. This document explains exactly what data we collect, where it lives, how it’s protected, and our strict no-network policy for version 1.1.

---

## What Data Is Collected?

Clarity collects **only** usage events provided by your Android operating system via the Usage Access API:

- App launch times
- Screen on/off transitions
- Package names of foreground apps
- Timestamps for each event

No personal identifiers (name, email, location, contacts) are ever collected. No device IDs or advertising IDs are stored beyond what’s required for local functionality.

---

## Where Is Data Stored?

All data resides **exclusively on your device**:

- **Encrypted SQLite database** (`clarity.db`) located at:  
  `/data/data/com.kritarth.clarity/databases/clarity.db`
- Encrypted using a master key derived from Android Keystore.
- No cloud sync, no external storage uploads, no backup to Google Drive or other services unless explicitly enabled by user (and even then, only local CSV exports).

### Backup Rules

By default:
- Automatic backups are **disabled**.
- The app does not participate in Android’s automatic backup system.
- Manual backups via `adb pull` require root access and are the user’s responsibility.

---

## Encryption & Security

### Database Encryption

- The entire database is encrypted using AES-256-GCM.
- The encryption key is generated once per install and stored in Android Keystore (hardware-backed if available).
- If you factory reset or uninstall the app, the key is lost—data cannot be recovered without reinstalling and re-authenticating with biometrics/PIN.

### App Lock

- Optional biometric or PIN-based lock protects access to sensitive screens (Settings, Sleep analysis).
- Authentication uses Android’s secure credential storage; no passwords are logged or transmitted.

### Backup Encryption (v1.1)

- Exported backup files use Argon2id or PBKDF2-HMAC-SHA256 with a high iteration count + AES-256-GCM.
- Random salt and nonce are generated per file; authenticated header includes format version.
- Restore validates the password and file integrity before replacing local data.

### No Secrets Hardcoded

- API keys, secrets, or tokens are never included in the codebase.
- All cryptographic operations occur on-device using trusted hardware when possible.

---

## Network Access Policy

**Clarity has NO network permissions.**

- The `AndroidManifest.xml` does not declare any `<uses-permission android:name="android.permission.INTERNET"/>`.
- No HTTP/HTTPS calls are made under any circumstances.
- Widgets update via local WorkManager jobs, not remote fetches.
- CSV exports happen locally; files remain on device until manually shared or deleted.

---

## Data Retention & Deletion

### Default Retention Period

- **90 days** of usage history is retained by default.
- You can adjust this in `Settings → Data Retention`.
- Older data beyond the retention window is automatically purged during sync cycles (handled via WorkManager).

### Manual Deletion

At any time, you may:
1. Export all data as CSV (`Settings → CSV Export`).
2. Delete everything locally (`Settings → Delete All Data`), which removes the encrypted database and resets app state.

Note: System-level usage logs retained by Android are unaffected—Clarity only deletes its own stored copy.

---

## Third-Party Dependencies

Clarity uses **only** libraries listed in `gradle/libs.versions.toml`. No external analytics, telemetry, or tracking SDKs are included. All dependencies are open-source and auditable.

---

## Compliance & Transparency

This app complies with:
- GDPR (data minimization, right to erasure)
- CCPA (no sale of data)
- Android’s Usage Access guidelines

We do not share data with advertisers, researchers, or any third parties—including the developers behind this project.

---

## Changes to This Policy

This policy may be updated if Clarity evolves. Any changes will be noted in `docs/PRIVACY.md` and reflected in the next release notes.

For questions or concerns, inspect the source code directly—all logic is open-source and verifiable.
