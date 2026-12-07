# Contributing

Thanks for your interest in Clarity. Bug reports, ideas and pull requests are welcome.

## Ground rules

- **Privacy first.** Clarity must never gain a network permission or a library that can send data off the device. Pull requests that add one will not be merged.
- **Keep it on-device.** New features work only with data the phone already has.
- **Accessibility.** UI changes keep TalkBack labels and sufficient contrast.

## Development

1. Install JDK 17 and the Android SDK (platform 36, build-tools 36.0.0).
2. Build and test:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest lintDebug
   ```
3. With a phone connected, run the UI tests:
   ```bash
   ./gradlew connectedDebugAndroidTest
   ```
   The debug build installs as `com.kritarth.clarity.debug`, next to a release install, so your data is safe.

## Pull requests

- Open an issue first for larger changes, so we can agree on the approach.
- Add or update unit tests for any logic change (`app/src/test`).
- Make sure CI passes: build, unit tests and lint.
- Add a line to the `Unreleased` section of `CHANGELOG.md`.
