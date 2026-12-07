# User Guide – Clarity v1.1

This guide explains first-run setup, how to interpret metrics, limits of sleep estimation, and new features in version 1.1.

---

## First Run: Permissions & Setup

### Grant Usage Access

1. Launch Clarity for the first time.
2. Tap **Grant Usage Access** on the Onboarding screen.
3. Open system settings → Apps → Clarity → Usage access and enable it.
4. Return to Clarity; a backfill job will run in the background to import existing history.

### Initial Configuration (Settings)

- **Data Retention**: Default is 90 days. Adjust if you want shorter/longer storage.
- **Daily Goals**: Toggle off by default. Set limits for total screen time and unlock count when ready.
- **Bedtime Wind-down**: Choose a bedtime and reminder time; notifications respect your notification permissions.
- **App Lock**: Enable biometric or PIN lock to protect sensitive screens (Settings, Sleep analysis).

---

## Understanding the Metrics

### Today Screen

- **Unlocks**: Number of times you unlocked the phone today.
- **Screen Time**: Total minutes spent with apps since boot.
- **Sessions**: Count of distinct usage sessions.
- **Longest Session**: Duration of your longest continuous app session.

### Trends (7-day / 30-day)

Charts show:
- Hourly breakdown of unlocks and screen time.
- Comparison between weekdays and weekends.
- App icons with names from PackageManager for top apps only (packages that appear in usage events).

Tap any app card to see its **7-day trend**.

### Sleep Screen

- **Estimated Window**: The longest period without screen activity between 21:00–11:00, minimum 3 hours.
- **Manual Correction**: Tap the window to adjust start/end times if needed; corrections are saved locally.
- **After Bedtime Usage**: Minutes and unlocks counted after your chosen bedtime (shown nightly).

### Sleep Insights (v1.1)

Available only after at least 7 days of data:
- **Consistency Score**: Variation in bed/wake times over the last 7 and 30 days (lower = more consistent).
- **Sleep Debt**: Difference between your actual sleep average and your target (default 8 hours).
- **Regularity Chart**: Visualizes bedtime patterns.

---

## Daily Goals & Nudges (v1.1)

### Setting Limits

In Settings → Goals:
- Enable **Screen Time Limit** or **Unlock Count Limit**.
- Enter a daily threshold (e.g., 2 hours screen time, 5 unlocks).

### Progress Display

- Today screen shows progress bars for each active goal.
- Widgets display current day’s totals and remaining allowance.

### Gentle Nudges

- When you cross a limit, Clarity sends **one calm notification** per goal per day (no nagging).
- Notifications respect your system notification permissions; they can be disabled in Settings if desired.

---

## Bedtime Wind-down (v1.1)

1. Go to Settings → Bedtime and set:
   - **Bedtime**: When you plan to sleep.
   - **Reminder**: A few minutes before bedtime for a gentle nudge.
2. The app counts usage after your bedtime and displays the total on the Sleep screen each morning.
3. Notifications at reminder time require notification permission; they are non-intrusive.

---

## Weekly Report Card (v1.1)

Every Sunday evening:
- A summary for the past week appears in the **Report** tab.
- Includes totals and averages, best/worst day, sleep average, goal streaks, and change versus last week.
- One notification opens the report screen; it respects your notification settings.

---

## Insights (v1.1)

Insights appear on Today and Trends screens only after 7 days of data:
- **Peak Unlock Hour**: The hour with most unlocks.
- **Weekday vs Weekend**: Differences in usage patterns.
- **App Following Unlocks**: Which app most often opens immediately after an unlock.
Each insight explains the numbers behind it (e.g., “You unlocked 12 times between 9–10 AM; that’s your peak hour”).

---

## Quick Settings Tile (v1.1)

A tile on your quick settings shows today's screen time and unlocks. Tap it to open Clarity directly from the home screen or notification shade.

---

## Encrypted Backup & Restore (v1.1)

### Exporting Data

1. Open Settings → Backup.
2. Choose **Export All History**.
3. Select a destination file using the system file picker.
4. Enter a password; Clarity encrypts the file with PBKDF2-HMAC-SHA256 (600,000 iterations) + AES-256-GCM (random salt/nonce, authenticated header).

### Restoring Data

1. Open Settings → Backup → **Restore**.
2. Choose an encrypted backup file from storage.
3. Enter the original password; Clarity validates the password and file integrity before proceeding.
4. Confirm replacement of local data when prompted. No cloud sync occurs at any step.

---

## Limits & Caveats

- **Sleep Estimation**: Relies on screen-off detection between 21:00–11:00; requires a minimum 3-hour inactivity window. Manual corrections are supported but may affect consistency scores.
- **Insights Availability**: Some insights (sleep consistency, app-following patterns) require at least 7 days of data.
- **Goal Nudges**: Only one notification per goal per day to avoid annoyance; disable notifications in system settings if needed.
- **Backup Security**: Encryption keys are stored locally on the device; factory reset or uninstall without backup will make data unrecoverable unless you have an exported file and password.

---

## Support & Feedback

All logic is open-source. For questions, inspect `docs/ARCHITECTURE.md` and the source code directly.
