# User Guide – Clarity

Welcome to **Clarity**, your private digital wellbeing companion. This guide explains first-time setup, how to interpret metrics, and important limitations—especially around sleep estimation.

---

## First Run: Permissions & Setup

### 1. Grant Usage Access

When you launch the app for the first time, it will request **Usage Access** permission from your device settings. This is a special Android permission that allows Clarity to read usage events (app launches, screen on/off times).

- Tap **Grant** when prompted in system dialogs.
- If denied, go to:  
  `Settings → Apps → Clarity → Usage access` and enable it manually.
- Without this permission, the app cannot track any data.

### 2. Backfill Historical Data

After granting usage access:

- The app automatically scans available history from your OS (typically up to ~30–90 days depending on device).
- You’ll see a progress indicator while backfilling occurs.
- Once complete, navigate to **Today** to view restored metrics.

> Note: Some devices may retain only recent usage data due to privacy policies or storage limits. Clarity respects this and displays whatever is available.

### 3. Enable App Lock (Optional but Recommended)

In **Settings → App Lock**, you can enable biometric authentication or a PIN/password to protect your data from unauthorized access.

- Biometrics use Android’s secure enclave; no passwords are stored in plain text.
- You may still export or delete data without unlocking, but sensitive views require auth.

---

## Understanding the Metrics

### Today Screen (Hero Ring + Glass Cards)

| Metric | Meaning |
|--------|---------|
| **Unlocks** | Number of times your device was unlocked today. High values suggest frequent interaction; low may indicate focus or idle time. |
| **Screen Time** | Total minutes spent with the screen on since last boot (or since app started if rebooted). Includes all apps and system UI. |
| **Sessions** | Distinct periods of active usage separated by ≥5 minutes of inactivity. Helps identify binge vs. sporadic use. |
| **Longest Session** | Duration of your most continuous usage block today. Useful for spotting deep-focus or distraction-heavy stretches. |

### Trends Screen (7-Day & 30-Day Charts)

- Shows daily averages and totals over selected periods.
- Tap any bar to see exact values and breakdown by session count.
- Supports pinch-to-zoom on supported devices.

### Sleep Screen (Night Timeline)

Clarity estimates your sleep window based on screen-off activity between **21:00 and 11:00**.

#### How Estimation Works

1. The app records all screen-off events during the night.
2. It identifies contiguous periods of ≥3 hours with no detected screen usage.
3. Among these, it selects the longest one as your estimated sleep window.
4. You can manually adjust the start/end times if needed (e.g., for naps or irregular schedules).

#### Limitations & Accuracy Notes

- **Minimum duration**: Only windows ≥3 hours are considered valid. Shorter breaks won’t count toward sleep estimation.
- **Time range**: Must fall entirely within 21:00–11:00. Events outside this window are ignored for sleep calculation.
- **Device dependency**: Accuracy depends on how faithfully your device reports screen-off events. Some manufacturers throttle or delay reporting, which may reduce precision.
- **Manual correction**: If Clarity’s estimate seems off (e.g., you woke up early but the app shows late), tap “Edit” to correct manually. Corrections are saved locally and affect future estimations.
- **No real-time monitoring**: Sleep estimation is retrospective—it uses historical data, not live biometric or location signals.

> ⚠️ Clarity does **not** claim medical accuracy for sleep tracking. Use it as a behavioral aid, not a diagnostic tool.

---

## Data Retention & Export

- Default retention period: **90 days**.
- You can change this in **Settings → Data Retention**.
- To export all data:  
  `Settings → CSV Export` → Tap “Export All”. The file downloads to your Downloads folder.
- To delete everything:  
  `Settings → Delete All Data`. This removes local database and resets app state (does not affect system usage logs).

---

## Widgets

### Small Widget

Shows today’s screen time and unlock count. Updates hourly via WorkManager.

### Medium Widget

Displays today’s stats plus last night’s estimated sleep window. Includes a subtle frosted glass overlay matching the app theme.

To add widgets:
- Long press home screen → “Widgets” → Find **Clarity**.
- Drag to desired size (small or medium).
- Tap widget to open full app view.

---

## Troubleshooting

| Issue | Solution |
|-------|----------|
| No data shown after granting usage access | Wait 1–2 minutes for backfill; check if device supports long-term usage logs. |
| Sleep estimate seems wrong | Manually adjust in Sleep screen → “Edit Window”. Ensure at least 3 hours of screen-off within 21:00–11:00. |
| Widget not updating | Pull down on home screen to refresh; ensure device has internet for widget sync (Clarity itself uses no network). |
| App crashes on launch | Reboot device, clear app cache (`Settings → Apps → Clarity → Storage → Clear Cache`), then relaunch. |

---

## Support & Feedback

Since Clarity is privacy-focused and offline-first, there are no servers or analytics teams to contact. For issues:

- Check `docs/ARCHITECTURE.md` for internal design decisions.
- Review logs via Android Studio (`adb logcat`) if debugging locally.
- Export your data before uninstalling; all personal info remains on-device only.

Enjoy mindful usage with Clarity!
