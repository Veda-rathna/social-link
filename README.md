<div align="center">

<img src="docs/screenshots/hero.webp" alt="Social Link on Android: the People, Today and person screens" width="100%">

<h1>Social Link</h1>

**Remember who to call, get in touch, and keep what you talked about.**<br>
A personal contact app for Android, Windows, Linux, Mac and iPhone, built with Kotlin and Compose.

[![Version](https://img.shields.io/badge/version-0.14.1-DCE9DE?style=flat-square&labelColor=12271d)](https://github.com/Veda-rathna/social-link/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=12271d)](#requirements)
[![Windows, Linux and Mac](https://img.shields.io/badge/Windows%20%C2%B7%20Linux%20%C2%B7%20Mac-new-4285F4?style=flat-square&labelColor=12271d)](#on-a-computer)
[![iPhone](https://img.shields.io/badge/iPhone-iOS%2017%2B-8E8E93?style=flat-square&logo=apple&logoColor=white&labelColor=12271d)](#on-an-iphone)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=12271d)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=12271d)](https://developer.android.com/compose)
[![Tests](https://img.shields.io/badge/tests-377-2ea043?style=flat-square&logo=junit5&logoColor=white&labelColor=12271d)](#testing)

[**Download**](#download) &nbsp;·&nbsp; [Features](#features) &nbsp;·&nbsp; [Design](#design) &nbsp;·&nbsp; [Build](#build-from-source) &nbsp;·&nbsp; [Architecture](#architecture) &nbsp;·&nbsp; [Testing](#testing)

</div>

---

## Overview

Social Link opens on one question: who should I contact today? It shows whose birthday it is, who you have not talked to
for a while, and what is coming up.

- **Your data is yours.** It stays on your phone or computer. There is no account and no server. Connect Google to keep a copy in your own Drive.
- **Works offline.** Everything opens from your own device.
- **Knows your family.** A family tree shows who is who, from grandparents to cousins.
- **Quick to use.** Call or message from the list. When you come back, the app asks if you talked and logs it.
- **Private by design.** It never reads your call log, and names stay hidden on the lock screen unless you allow them.
  Your calendar and contacts are read only when you turn that on.

## Features

### See who needs you today

<img src="docs/screenshots/today.webp" alt="Today, the rest of Today, its filter menu and a reminder" width="100%">

- **Today** has birthdays, events, reminders and missed calls, each with one button
- **Time to call** shows people you have not talked to within the goal you set, each as a block with the days in large numbers
- **Reminders** have a day and an optional time, with their own notification
- **Morning summary** is one notification a day, at the time you choose
- **Home screen widget** shows today's list

### Know your people

<img src="docs/screenshots/people.webp" alt="People, a person's page, logging a talk and a ready-made search" width="100%">

- **Each group has its own colour,** everywhere in the app, and its people in one block
- **Bars** fill as days pass since you last talked, so one look tells you who is next
- **Swipe a bar** right to call or left to log a talk, or hold it for a quick menu
- **Starred people** stay at the top
- **A page for each person** has what is coming up, gift ideas, notes, a timeline and memories
- **Call logs** keep the day, the time and a note
- **Import from contacts** brings in several people at once, with photos and birthdays
- **Search** covers names, cities, work, tags, notes and more, with ready-made searches

### See your family tree

<img src="docs/screenshots/family.webp" alt="The family tree, adding a relative, the family as a list, and the tree in the dark Ocean theme" width="100%">

- **Add from the tree:** tap anyone to add their parent, partner, sibling or child
- **The right word for everyone,** such as grandparent, cousin or aunt, worked out for you
- **The ring around a portrait** closes as days pass, so you also see which relative to call
- **Move and zoom** with your fingers, or read the family as a list

### Keep dates and history

<img src="docs/screenshots/dates.webp" alt="Calendar, History, Circles and choosing a circle's badge" width="100%">

- **Calendar** shows birthdays, anniversaries and events by month
- **Birthday picker** needs no keyboard and accepts an unknown year
- **History** lists every call, meeting, message and event
- **Circles** group people, each with its own colour, shape, emoji or icon

### Keep your data to yourself

<img src="docs/screenshots/drive.webp" alt="The start page with Continue with Google and Use without Google, the Google Drive and backup page without and with Google, and the dark theme" width="100%">

- **Start at once:** no account and no password
- **Continue with Google** keeps a copy in a hidden folder of your own Google Drive. The app cannot see your other files there
- **Several phones** with the same Google account show the same people, and edits made on both are put together
- **Backup file:** save everything as one file, with a password if you like, and bring it back when you need it

### Use it with Lifora

Lifora is a separate app for tasks and money. If you have both, connect them under **More > Use with Lifora**. Without it, nothing changes.

- **In Social Link,** a person's page also shows your tasks with them and what you owe each other
- **In Lifora,** you can choose your people for tasks, and see their birthdays if you allow it
- **You decide:** yes in both apps, who is who, and what is shared. They meet in one folder in your own Google Drive

### Connect your calendar and contacts

<img src="docs/screenshots/sync.webp" alt="Google Calendar events in the app's calendar, a meeting to log on Today, the Google Calendar settings and Contact sync" width="100%">

- **See Google Calendar in the app:** your events appear beside birthdays, from the calendars you choose
- **Log meetings with one tap:** when a meeting with someone you know is over, Today offers to log it
- **Add to Google Calendar:** birthdays and events you save here appear in your calendar, on all your devices
- **Contact sync:** a new number, email, name, birthday or photo in your phone's contacts is updated here too, and what you typed yourself is kept

Both use what is already on the phone, so they need no sign-in.

### Make it yours

<img src="docs/screenshots/themes.webp" alt="The Themes page, and the Ocean, Violet and dark Lagoon themes" width="100%">

- **Seven themes:** Indigo, Forest, Lagoon, Ocean, Violet, Graphite and, on Android 12 or newer, Wallpaper
- **Light and dark** for every theme, following the phone or your choice
- **Categories** such as Family, Close and Office, and your own, in your order, each with its own goal
- **App lock** with a PIN, or your fingerprint or face

### On a bigger screen

<img src="docs/screenshots/tablet.webp" alt="People with a person's page beside it, and the family tree, on a tablet" width="100%">

On tablets the tab bar becomes a side rail, and a person opens beside the list.

### On a computer

<img src="docs/screenshots/computer.webp" alt="People and the calendar in the program for Windows, Linux and Mac" width="100%">

- **Made for a large window:** a side bar, as many columns as fit, settings beside the menu, and a month you can read at a glance
- **Contacts from a file:** import a .vcf or .csv file, with photos
- **Calls:** on a Mac the button hands the number to its calling app. On Windows and Linux it copies the number

### On an iPhone

<img src="docs/screenshots/iphone.webp" alt="Today, People and Calendar on an iPhone, and People in the dark" width="100%">

The same screens, with a home screen widget and a share button. How it differs from Android is in [docs/IPHONE.md](docs/IPHONE.md).

> [!TIP]
> New here? Open **More**, then **Add sample data**, to try everything with made-up people. **Remove sample data** takes only them out again.
>
> Also built in: shortcuts on the app icon, notes, photos and contacts shared from other apps, visiting card scan that is read on the phone, ready-to-edit messages, a short reminder of what to know before you talk, promises to keep, merging people who are there twice, a break for holidays, a look back on your year, logging a talk from one sentence, people from a LinkedIn file, the family tree as a picture or PDF, backup, and Undo after most actions.

## Design

Each group of people has a colour: family, close friends, school, office and so on. What is about a person has the colour of their group, and everything else sits on plain cards. On a list each person is a bar with their name on it.

| The bar | What it means |
| :-- | :-- |
| Partly filled | Days are passing since you last talked |
| Dark, or the brightest bar in dark mode | You have passed your goal, and a call button appears |

Main buttons are at the bottom, where a thumb reaches. Photos are optional, and no page needs one. The rules behind it
are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#look).

## Download

Get the latest files from the [**Releases**](https://github.com/Veda-rathna/social-link/releases/latest) page.

| File | Use it to |
| :-- | :-- |
| `SocialLink-0.14.1.apk` | Android phone. Allow "Install unknown apps" for your browser or file manager |
| `SocialLink-0.14.1-windows.msi` | Windows 10 or 11, 64-bit. If Windows warns, choose **More info**, then **Run anyway** |
| `SocialLink-0.14.1-linux.deb` | Ubuntu, Debian and Mint: `sudo apt install ./SocialLink-0.14.1-linux.deb` |
| `SocialLink-0.14.1-linux.rpm` | Fedora: `sudo dnf install ./SocialLink-0.14.1-linux.rpm` |
| `SocialLink-0.14.1-mac.dmg` | Mac with an Apple chip (M1 or newer), macOS 12 or newer. The first time, allow it under **System Settings, Privacy & Security** |
| `SocialLink-0.14.1-iphone-unsigned.ipa` | iPhone with iOS 17 or newer, through a signing tool and your own Apple account |

Every Android version is signed with the same key, so a new one installs as an update and keeps your data. The other
files are not signed by a company yet, which is why Windows and Mac ask before they open them.

<details>
<summary><b>What changed in each version</b></summary>
<br>

| Version | Highlights |
| :-- | :-- |
| [**0.14.1**](https://github.com/Veda-rathna/social-link/releases/tag/v0.14.1) | Sample data that shows what Lifora adds |
| [0.14.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.14.0) | The "Colour blocks" look, and working together with Lifora |
| [0.13.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.13.0) | A computer app that fills its window, app lock, promises, repeating events that go on, and merging duplicates |
| [0.12.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.12.0) | Windows, Linux, Mac and iPhone |
| 0.11.0 (released as part of 0.12.0) | No account and no server: your data on your phone, and a copy in your own Google Drive |
| [0.10.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.10.0) | Google Calendar, and people kept up to date from your contacts |
| [0.9.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.9.0) | Circle badges, starred people, swipes, shortcuts, sharing into the app, and a steady family tree |
| [0.8.1](https://github.com/Veda-rathna/social-link/releases/tag/v0.8.1) | A family tree with branches and portraits, and sample data |
| [0.8.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.8.0) | Family tree |
| [0.7.1](https://github.com/Veda-rathna/social-link/releases/tag/v0.7.1) | Equal buttons on Today, theme colours everywhere, + and Save within thumb reach |
| [0.7.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.7.0) | Import from contacts, photos, themes, call times and a new birthday picker |
| [0.6.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.6.0) | Name bars, in light and dark |
| [0.5.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.5.0) | A calm new look |
| [0.4.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.4.0) | Smoother pages with room for long names |
| [0.3.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.3.0) | Livelier design |
| [0.2.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.2.0) | Reminders, notes, visiting card scan and a filter on Today |
| [0.1.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.1.0) | The first version |

</details>

## Requirements

| | |
| :-- | :-- |
| Android | 8.0 (API 26) or newer, built for API 37 |
| Windows | 10 or 11, 64-bit |
| Linux | 64-bit (x86), tested on Ubuntu and Fedora |
| Mac | Apple chip, macOS 12 or newer |
| iPhone | iOS 17 or newer |
| Screens | 320 dp phones to tablets, sideways phones, and large text (up to 200%) |
| Account | None. A Google account is optional, for the copy in Google Drive |
| Internet | Only for Google Drive |

## Build from source

> [!IMPORTANT]
> You need **JDK 21** and the **Android SDK** with platform 37.2.

```bash
git clone https://github.com/Veda-rathna/social-link.git
cd social-link
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:testDebugUnitTest :app:assembleDebug      # test, then build a debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

| Command | Result |
| :-- | :-- |
| `./gradlew :app:assembleDebug` | Debug APK in `app/build/outputs/apk/debug/` |
| `./gradlew :app:testDebugUnitTest` | All tests, and pictures of the screens in `app/build/shots/` |
| `./gradlew :desktopApp:run` | The program for this computer |
| `./gradlew :desktopApp:packageDistributionForCurrentOS` | Its installer, see [docs/BUILD.md](docs/BUILD.md#windows-linux-and-mac) |
| `./gradlew :app:assembleRelease` | Release APK, signed when you pass a key |

<details>
<summary><b>Signing a release</b></summary>
<br>

Pass the key when you build. Its alias must be `sociallink`. Never commit the key or its password.

```bash
./gradlew :app:assembleRelease -PsmallFile -PkeyFile=/path/to/key.jks -PkeyPassword=...
```

Every update must be signed with the same key, so keep the key file and password safe.

</details>

Full details are in [docs/BUILD.md](docs/BUILD.md).

## Architecture

```mermaid
flowchart LR
    UI["ui/<br>Compose screens"] -->|"a change"| Repo["data/<br>one copy of the data"]
    Repo -->|"Flow"| UI
    UI --> Rules["rules/<br>who and what is due"]
    Repo <-->|"saved first"| Db[("phone database")]
    Repo <-->|"optional copy"| Drive[("your own Google Drive")]
    Rules --> Work["work/<br>notifications"]
    Rules --> Widget["widget/<br>home screen"]
```

The screens, data and sync are written once in `shared/`. `app/` (Android), `desktopApp/` (Windows, Linux, Mac) and `iosApp/` (iPhone) add what each system does its own way.

| Package | What lives there |
| :-- | :-- |
| `data/` | The records, the local database, saving, and the copy in Google Drive |
| `rules/` | Who and what is due, and the family tree. No Android code |
| `ui/` | The screens, navigation, shared parts (`ui/kit`) and the theme |
| `work/` | Background sync, the morning summary and reminder alarms |
| `widget/` | The home screen widget |

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the rules a change should follow, and
[docs/GOOGLE_DRIVE.md](docs/GOOGLE_DRIVE.md) for how syncing works and the one-time Google setup.

<details>
<summary><b>Tech stack</b></summary>
<br>

| Area | Library |
| :-- | :-- |
| Language | Kotlin 2.5.0, coroutines, kotlinx.serialization |
| UI | Compose Multiplatform 1.13, Material 3, Navigation 3 |
| Storage | Room 3, DataStore |
| Google Drive | OkHttp 5, Google Play services sign-in |
| Background work | WorkManager, AlarmManager |
| Widget | Glance 1.2 |
| Card scan | ML Kit text recognition, on the phone |
| Tests | JUnit 4, Robolectric 4.18, Roborazzi 1.82 |
| Build | Android Gradle Plugin 9.5, Gradle 9.9 |

</details>

## Testing

```bash
./gradlew :app:testDebugUnitTest
```

The 377 Android tests cover the rules, the calendar and contact sync, saving to Google Drive from up to three phones, and the contrast of every theme.

### Screenshots from the tests

Many tests draw the real screens with [Roborazzi](https://github.com/takahirom/roborazzi), including long names, a
narrow phone, large text, a sideways phone and a tablet. This catches cut-off text and broken layouts without an
emulator.

The pictures on this page come from the same tests, with the sample data of the app. [docs/BUILD.md](docs/BUILD.md#readme-pictures)
shows how to draw them again.

## Status

- [x] Today, People, Calendar, Circles and History
- [x] Offline use, with an optional copy in Google Drive
- [x] Reminders, morning summary and widget
- [x] Import from contacts, photos and themes
- [x] Family tree
- [x] Google Calendar and contact sync
- [x] Windows, Linux, Mac and iPhone
- [ ] Signed files for Windows, Mac and iPhone
- [ ] Google Cloud setup, so that "Continue with Google" works
- [ ] Google Play listing

The app uses the Gabarito font under the [SIL Open Font License](licenses/Gabarito-OFL.txt), and icons from [Phosphor](https://phosphoricons.com) under the [MIT License](licenses/Phosphor-MIT.txt).

---

<div align="center">
<sub><b>Social Link</b> · Android, Windows, Linux, Mac and iPhone · Kotlin and Compose</sub>
</div>
