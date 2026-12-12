# Pallet Shifts

A faster way to check your work schedule on Android. Sign in once, and your shifts open straight
away next time, even offline, with optional export to your phone's calendar.

> **Unofficial.** Pallet Shifts is an independent, personal project. It is not made, endorsed or
> supported by Costco Wholesale Corporation, UKG Inc., Ping Identity or any employer. All trademarks
> belong to their owners. Use it at your own risk and follow your employer's policies.

## Features

- **One sign-in.** You sign in on the normal company sign-in page inside the app. The app keeps
  that session, so you don't repeat the sign-in and MFA every time you open it.
- **Instant start.** Your last downloaded schedule shows immediately and refreshes in the background.
- **Calendar export.** Adds your shifts to any calendar on your phone, with a reminder (default: the
  day before at 7 PM). Re-syncing updates changed shifts and removes cancelled ones. On a phone with
  no calendar account, it creates a "Pallet Shifts" calendar stored only on the phone (shown by
  calendar apps that display on-device calendars).
- **Home screen widget** with your next saved shift (Settings → Add to home screen, or your
  launcher's widget list). Resize it to anything from a single cell to a tall panel: it picks
  wording and text size to fit, and shows the shifts after the next one when there's room. It
  reads only the saved schedule, so it works offline. On Android 12+, long-press it → Settings to
  match your wallpaper (Material You) colors.
- **Update notice.** When a new version is released here, the app offers to open the download page.
- **Next shift at a glance**, shifts grouped by week, holidays marked.

## Privacy

- Your password and MFA go only to the real sign-in page. The app never sees or stores them.
- The app talks only to the employer's own UKG server, using the session from your sign-in, and
  (at most twice a day) to GitHub's public API to see whether a newer release exists. That check
  sends no cookies, account or device details, and can be turned off in Settings. There are no other
  servers, accounts, analytics, ads or trackers.
- Everything stays on your phone: the sign-in cookies (in Android's WebView storage), a cached copy
  of your schedule, and your settings. Uninstalling the app deletes all of it.
- **Sign out of UKG** (in Settings) ends the UKG session but keeps the sign-in page's device
  recognition, so signing back in usually skips MFA.

## Install

Download the APK from [Releases](../../releases), open it on your phone and allow installing from
that source. Requires Android 8.0 or newer.

## Build

Requires Android Studio (or JDK 17+ and the Android SDK).

```sh
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. It's signed with your debug key unless a
git-ignored `keystore.properties` in the project root points to a release key:

```properties
storeFile=/path/outside/the/repo/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Android only installs updates signed with the same key as the installed app, so an APK you build
yourself can't update one from Releases (uninstall first).

## Known limits

- Shows regular shifts and holidays; transfer shifts and time-off requests aren't shown yet.
- Times are shown in the phone's time zone.
- UKG ends idle sessions after about 30 minutes. When that happens the app shows your saved
  schedule and a **Sign in** button.

## License

[MIT](LICENSE). Includes third-party parts under their own licenses (see Credits).

## Credits

Logo lettering uses [Barlow Condensed](https://github.com/jpt/barlow) by Jeremy Tribby,
licensed under the [SIL Open Font License 1.1](licenses/BarlowCondensed-OFL.txt).
