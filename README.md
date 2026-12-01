# Daily Wage

An Android app (Kotlin + Jetpack Compose) for tracking attendance and daily wages across multiple works.

- **Works:** add, rename and delete works. Each card shows the current month's wage bill.
- **Roles and wages:** 4 default roles (Mistri ₹800, Labour ₹500, Helper ₹400, Supervisor ₹1000). You can edit them and add more.
- **Attendance:** pick a day, then tap P, H (half day) or A for each worker. "Mark rest present" fills in only the workers you haven't marked yet.
- **Payable:** each worker's full amount payable (every marked day) is shown on their card, with month totals on their page.
- **Wage calculation:** (P + 0.5 × H) × the role's daily wage.

On first launch, Work 1 is loaded from `app/src/main/assets/seed.json`, which was converted from the attendance sheet.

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
