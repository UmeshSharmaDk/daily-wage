# Daily Wage

An Android app (Kotlin + Jetpack Compose) for tracking attendance and daily wages across multiple works.

- **Complete overview:** balance due, earned and paid across all works, for all time or month by month. It also shows Present / Half day / Absent counts, a line per work, and every worker sorted by how much they're owed.
- **Payments:** record money paid to a worker, whether wages or an advance, with a date and a note. Each worker shows Earned, Paid and Balance due. "Paid ahead" means they've been paid more than they've earned so far.
- **Works:** add, rename and delete. Each work shows its balance due and this month's earnings.
- **Daily attendance:** pick a day, then tap Present / Half day / Absent for each worker. "Mark the other N present" fills in only the workers you haven't marked yet.
- **Worker page:**
  - Month switcher and Present / Half day / Absent count tiles.
  - That month's payments.
  - A day-by-day sheet with the same Present / Half day / Absent switch for marking past days.
- **Roles and wages:** 4 default roles, all editable. Earnings are (P + 0.5 × H) × the role's daily wage.

On first launch the app starts with the 4 default roles from `app/src/main/assets/seed.json` and no works. Worker data lives only on the phone.

## Automatic updates

Like the billing and CRM apps, the app checks for a newer build each time it opens. If there is one, the Works screen shows **Update available**. Tapping **Update now** downloads the APK, checks its SHA-256, and opens Android's installer. The first time, Android asks you to allow installs from Daily Wage. Your attendance and payments are kept.

Direct download link (always the newest build, used by the QR code in `docs/`): https://github.com/UmeshSharmaDk/daily-wage/releases/download/android-app/DailyWage.apk

The app reads `latest.json` from the `android-app` release, which CI refreshes on every build of `main`. Phones download it without signing in, so **this repository must be public**.

## Where data is kept

There's no database. Everything is in one `data.json` file in the app's private storage on the phone:
- File managers and other apps can't see or delete it.
- Each save writes a temporary file first and then swaps it in, so a crash mid-save can't corrupt the data. The previous version is kept as `data.json.bak`, and the app loads it if `data.json` is ever unreadable.
- When the app is uninstalled, Android 10+ asks whether to keep its data (`hasFragileUserData`).
- Android's automatic backup to Google Drive includes the file, so a reinstall on a phone signed in to the same Google account restores it.

"Clear storage" in the phone's settings will still wipe it. Android doesn't let an app block that.

## Build

1. Open this folder in Android Studio. Let Gradle sync.
2. Run on a device or emulator.

To build from the command line: `./gradlew assembleDebug`, then `./gradlew test` to run the wage-calculation test.

## Signed APK from GitHub Actions

`.github/workflows/android-apk.yml`:
- Pull requests get unit tests and an unsigned build.
- Pushes to `main`, and manual runs from the Actions tab, build a signed APK, verify it and upload it.
- Builds from `main` are published to the `android-app` release, so the newest APK is always at
  https://github.com/UmeshSharmaDk/daily-wage/releases/tag/android-app

One-time setup: in Settings → Environments, create **android-release** and add the same values the billing repo uses, so new APKs install over the copy already on your phone:
- Secret `ANDROID_KEYSTORE_BASE64`: `base64 -w0 gstpro-internal.jks`
- Secret `ANDROID_KEYSTORE_PASSWORD`
- Secret `ANDROID_KEY_PASSWORD` (optional; defaults to the store password)
- Variable `ANDROID_KEY_ALIAS` (only if it isn't `gstpro`)
