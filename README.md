# Smart App Scheduler — Android native starter

A native Android, offline-first app scheduling project using Kotlin, Jetpack Compose, Room and AlarmManager.

## Current implementation

- Native Jetpack Compose dashboard.
- Launcher-app discovery using a launcher intent query (not unrestricted inventory access).
- Local Room database for schedules.
- Daily local-time scheduling with AlarmManager.
- Exact-alarm permission-aware fallback to inexact idle-compatible alarms.
- Notification with a tap action to open the selected app.
- Schedule enable/disable and delete.
- Re-register schedules after reboot, clock changes, timezone changes and app replacement.

## Auto-close

Each schedule has **Close app after**: Off, 1, 2, 5 or a custom 1–180 minutes. The timer starts when the app is opened by auto-launch, the notification's **Open App** button, or the card's **Open** button.

- Needs the **Smart App Scheduler auto-close** accessibility service. Without it you only get a "Time is up" notification.
- Closing means returning to the Home screen. Android does not let an ordinary app force-stop another one. Below Android 14 the background process is also asked to end.
- Google Play reviews accessibility use: declare it and keep the in-app disclosure.

### Device test checklist

1. Turn on notifications, Display over other apps, Alarms & reminders and auto-close access.
2. Schedule an app 2 minutes ahead with a 1 min close. Expect: it opens, then Home after 1 minute.
3. Repeat using **+1 min**, then **Keep open**.
4. Switch to a different app before the timer ends. Expect: you stay there.
5. Turn auto-close access off. Expect: a "Time is up" notification.

## Important platform behavior

Android restricts launching activities from the background. This project intentionally does **not** force-open third-party apps from a background BroadcastReceiver. At the scheduled time it posts a notification; tapping it opens the selected app when the app still has a launch activity. A notification is not reported as a successful app launch.

Exact alarms are not guaranteed until the user grants the relevant special access on supported Android versions. The project currently falls back to `setAndAllowWhileIdle` if exact-alarm access is unavailable. Delivery can still be delayed by Doze, OEM battery management, force-stop, or notification settings.

## Open and build

1. Install Android Studio with JDK 17 and Android SDK Platform 35.
2. Open this folder as an existing Gradle project.
3. Allow Gradle sync to download dependencies.
4. Connect a physical Android device or start an emulator.
5. Run the `app` configuration.

The generated project does not include a Gradle wrapper JAR. Android Studio can import it and generate/use a local wrapper. For command-line builds, run `gradle wrapper` with Gradle installed, then `./gradlew assembleDebug`.

## Package visibility

The manifest declares a launcher-intent query to discover launchable apps. It does not request `QUERY_ALL_PACKAGES`. The list is limited to apps visible through this query and may vary by Android version and OEM.

## Before public production release

- Add a dedicated app icon and branded theme.
- Add an in-app exact-alarm permission explanation and settings deep link.
- Add notification permission onboarding and settings diagnostics.
- Add schedule edit flow, weekday selection, one-time schedules, and execution-history screen.
- Add database migrations and Room schema export configuration.
- Add automated unit/instrumentation tests and test on multiple OEM devices.
- Validate Google Play policy for package visibility and exact-alarm use.
- Add privacy policy, data safety declarations, accessibility checks and signed release configuration.
- Add robust duplicate schedule prevention and missed-alarm reconciliation.
- Verify exact alarm and notification behavior on Android 12–15+.

## iOS roadmap

The iOS version should be a separate SwiftUI application using a shared conceptual schedule schema. iOS does not allow arbitrary third-party apps to launch freely at arbitrary times in the background; use user-configured Shortcuts automations and local notifications where appropriate.
