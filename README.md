<p align="center">
  <img src="docs/banner.png" alt="Hackathon Radar" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Darkhash47/HackathonRadar/releases/latest"><img src="https://img.shields.io/badge/download-APK-0F3B3D?style=for-the-badge&logo=android&logoColor=white" alt="Download APK"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-7D1116?style=for-the-badge" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.0-141414?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/github/v/release/Darkhash47/HackathonRadar?style=for-the-badge&color=0F3B3D&label=release" alt="Latest release">
</p>

<p align="center">
  <b>Hackathons worldwide and in Ukraine, in one place.</b><br>
  Deadlines, countdowns, reminders and home screen widgets.
</p>

---

## // About

**Hackathon Radar** collects upcoming hackathons from [Devpost](https://devpost.com/hackathons), the largest hackathon platform, and Ukrainian hackathons and CTFs from the [DOU](https://dou.ua/calendar/) events calendar. You see what is open right now, what starts soon, the deadline, the prize pool, the themes and how many people have joined.

The app has no backend, no ads and no trackers. It reads the sources directly from your phone, and the last list is stored on the device, so it also works offline.

## // Download

1. Open the [latest release](https://github.com/Darkhash47/HackathonRadar/releases/latest).
2. Download `HackathonRadar.apk` from the **Assets** section.
3. Open the file and allow installation from this source.

## // Features

**Discover**
- Featured panel with the nearest deadline (or your next saved hackathon) and a live countdown
- This week in numbers: open now, starting within 7 days, total prize pool
- Sections: Open now, Starting this week, then by month
- Cards with the event picture, source, format, dates, participants, prize and time left

**Search and filters**
- Search by name, theme, organizer and city
- Tabs: All, Open, Upcoming, Online, In person, Ukraine, Saved
- Filters: format, source, minimum prize pool, theme
- Sorting by deadline, prize pool or participants

**Every day**
- Reminders for saved hackathons: 3 days before the deadline, 1 day before, on the start day
- Three home screen widgets that show your saved hackathons as a queue
- Add the hackathon dates to your calendar in one tap
- Share a ready-made message with dates, prize and link
- Long-press a hackathon for quick actions: save, share, calendar, copy link, hide

**Interface**
- Light and dark themes, six presets and a custom theme editor with live preview
- Ukrainian, Russian and English, switchable in Settings
- Adapts to small phones, tablets and landscape mode
- Pull the list down to refresh

## // Design preview

<p align="center">
  <img src="docs/mockup.png" alt="Hackathon Radar main screen" width="380">
</p>

## // Widgets

| Widget | Size | What it shows |
|---|---|---|
| Hackathons · mini | 2×1 | Countdown to the next saved hackathon |
| Hackathon Radar | 4×2 | The next saved hackathon with a large countdown, then the next ones as far as the height allows |
| Hackathons · list | 4×3 | The next saved hackathon and up to four more |

The queue is ordered by the next important moment: the start date for upcoming hackathons and the deadline for open ones. If nothing is saved, the widgets show the nearest deadlines.

## // Sources

| Source | What it gives | How |
|---|---|---|
| Devpost | Worldwide online and in-person hackathons, prizes, themes, participants | Public JSON used by devpost.com |
| DOU | Ukrainian hackathons and CTFs | Events calendar pages, picked by title |

The sources list dates only, so deadlines are shown as the end of that day. Check the exact time on the hackathon page. MLH, ETHGlobal, DoraHacks, TAIKAI and CASSINI are linked in Settings.

## // Project structure

```
app/src/main/java/ua/buildradar/
├── MainActivity.kt   main screen, hackathon page, filters, settings, theme editor
├── Data.kt           Devpost and DOU loaders, data model
├── Store.kt          saved and hidden hackathons, cache, theme, time helpers
├── Theme.kt          palette, presets, custom theme colors
├── Images.kt         picture loading with memory and disk cache
├── Reminders.kt      notifications and reboot handling
├── Widget.kt         three home screen widgets
└── I18n.kt           Ukrainian, Russian and English strings
```

## // Build from source

Every push to `main` builds a signed APK with GitHub Actions and publishes it to [Releases](https://github.com/Darkhash47/HackathonRadar/releases). To build locally, open the project in Android Studio or run `./gradlew assembleRelease`.

## // Built with

- Kotlin and the Android SDK, no third-party libraries
- Minimum Android version 8.0 (API 26)
- Fonts: [Unbounded](https://github.com/googlefonts/unbounded), [Oswald](https://github.com/googlefonts/OswaldFont) and [Inter](https://rsms.me/inter/), SIL Open Font License 1.1

## // Author

<table>
  <tr>
    <td><b>Sen_txl</b></td>
    <td><a href="https://github.com/Darkhash47">github.com/Darkhash47</a></td>
  </tr>
</table>

Ideas and bug reports: open an [Issue](https://github.com/Darkhash47/HackathonRadar/issues).

## // Credits

© 2026 Sen_txl (Darkhash47)

Hackathon data comes from [Devpost](https://devpost.com) and [DOU](https://dou.ua). Hackathon Radar is not affiliated with either. The fonts are distributed under the SIL Open Font License 1.1 ([docs/FONTS-LICENSE.txt](docs/FONTS-LICENSE.txt)).
