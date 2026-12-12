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
- **Calendar export.** Adds your shifts to one or more calendars on your phone, with a reminder
  (default: the day before at 7 PM). Every refresh keeps each chosen calendar in step: changed shifts
  are updated and cancelled ones removed, without duplicates. Unchecking a calendar removes only the
  shifts the app added there. On a phone with no calendar account, it creates a "Pallet Shifts"
  calendar stored only on the phone.
- **Names.** Choose how calendar events are titled ("Work: Stocking", "Stocking" or just "Work"),
  and give job codes friendlier names, used in the app, the widget and your calendar.
- **Hours and pay.** Each week shows its paid hours (unpaid breaks subtracted), with a total for all
  posted weeks. An optional take-home pay estimate uses your hourly rate and one tax percentage, or
  detailed federal brackets, Social Security, Medicare and your state rate. It's an estimate, not a
  pay stub.
- **Past weeks.** Look back at earlier schedules, one week at a time (up to a year). Weeks you open are
  saved on the phone, so they show again offline.
- **Share your schedule** as plain text (dates and times only) from the top bar or any week.
- **New schedule reminder.** An optional weekly notification on the day and time you choose, to
  check for newly posted shifts. It only reminds you: nothing is downloaded in the background.
- **Home screen widget** with your next saved shift (Settings → Add widget to home screen, or your
  launcher's widget list). Resize it to anything from a single cell to a tall panel: it picks
  wording and text size to fit, and shows the shifts after the next one when there's room. It
  reads only the saved schedule, so it works offline. On Android 12+, long-press it → Settings to
  match your wallpaper (Material You) colors.
- **Update notice.** When a new version is released here, the app offers to open the download page.
- **Next shift at a glance**, shifts grouped by week, holidays marked.

## Privacy

- Your password and MFA go only to the real sign-in page. The app never sees or stores them.
- The app talks only to the employer's own UKG server, using the session from your sign-in, and to
  GitHub: at most twice a day to see whether a newer release exists, and (only with detailed taxes
  turned on) about once a week to fetch this year's federal tax table from this repository. Those
  requests send no cookies, account, pay or device details, and both can be turned off with
  **Check for updates** in Settings. There are no other servers, accounts, analytics, ads or trackers.
- Everything stays on your phone: the sign-in cookies (in Android's WebView storage), a cached copy
  of your schedule (and of past weeks you open), your settings and any pay details you enter.
  None of it is included in phone backups. Uninstalling the app deletes all of it.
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

- Pay estimates are rough: they don't know your W-4, benefits, premiums or pay-period dates.
  Federal tax figures come from `app/src/main/assets/tax/` (one file per year; see the README there).
- Shows regular shifts and holidays; transfer shifts and time-off requests aren't shown yet.
- Times are shown in the phone's time zone.
- UKG ends idle sessions after about 30 minutes. When that happens the app shows your saved
  schedule and a **Sign in** button.

## License

[MIT](LICENSE). Includes third-party parts under their own licenses (see Credits).

## Credits

Logo lettering uses [Barlow Condensed](https://github.com/jpt/barlow) by Jeremy Tribby,
licensed under the [SIL Open Font License 1.1](licenses/BarlowCondensed-OFL.txt).
