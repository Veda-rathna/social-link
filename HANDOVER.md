# Handover

Everything a new developer, or a new Claude account, needs to continue Social Link. Written on 1 January 2027, for version 0.13.0.

Start here, then read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before changing code and [docs/BUILD.md](docs/BUILD.md) before building.

## Where things stand

Social Link is a personal contact app for Android, Windows, Linux, Mac and iPhone. It shows who to call today, and keeps birthdays, notes, call logs, circles and a family tree. There is no account and no server. Data stays on the device, with an optional copy in the user's own Google Drive.

- **Released:** [0.13.0](https://github.com/Veda-rathna/social-link/releases/tag/v0.13.0), for all five systems. What is new is in [its notes](docs/releases/v0.13.0.md).
- **Code:** all finished work is in `main`. The older `claude/...` branches hold nothing that is missing there, so start new work from `main`.
- **Checks:** all tests pass, and every system was built and started on GitHub's machines before the release.
- **In progress:** nothing is half built. The iPhone pictures in the README still show the old look until they are taken again on a Mac at GitHub.
- **Not released yet:** logging a talk from one sentence, importing a list such as LinkedIn's, and saving the family tree as a picture or PDF (#7). They were merged while 0.13.0 was being built, so they are in `main` but not in 0.13.0. The "Colour blocks" look is also newer than 0.13.0.

| System | State | Never tried |
| :-- | :-- | :-- |
| Android | 344 tests pass, signed file released | 0.13.0 on a real phone |
| Windows, Linux | Installed, opened and pictured on GitHub's machines | By hand on a real computer |
| Mac (Apple chip) | The same | By hand on a real computer |
| iPhone (iOS 17+) | Opens on all main screens in the simulator, unsigned file released | On a real iPhone |

## What to do next

1. **Set up Google sign-in.** Until the owner does this once, "Continue with Google" says it is not set up. Follow [docs/GOOGLE_DRIVE.md](docs/GOOGLE_DRIVE.md). Use one Google Cloud project for Android, desktop and iPhone. Desktop and iPhone files must be built again with their client values. GitHub builds take them from three repository secrets, named in that guide and in [docs/IPHONE.md](docs/IPHONE.md). Then check that a phone and a computer with the same Google account show the same people: Google does not clearly promise this.
2. **Try the app on real devices**, and fix what turns up:
   - **Android:** updating from an older version, calls and WhatsApp, widget, photo, camera and contact pickers, Google Calendar and contact sync.
   - **Computers:** notifications, tray icon, file dialogs, drag and drop, start at login.
   - **iPhone:** calls, notifications, contacts, calendar, camera, card scan, widget, share button.
3. **Sign the Windows, Mac and iPhone files**, so that they install without warnings. Mac and iPhone need an Apple Developer account.
4. **Google Play.** The rules are checked and a draft [privacy policy](PRIVACY.md) is written, see [docs/GOOGLE_PLAY.md](docs/GOOGLE_PLAY.md). Google limits `READ_CONTACTS` from 27 January 2027, so import uses Android's own contact picker on Android 17. Still to do: try that on a real phone, read and approve the policy, and decide on the public name. The current key was made as a test key (its certificate says "Social Link test build"), so decide how to sign for Play before the first upload.

### Known limits

- App lock hides the app. It does not encrypt the data, and names can still show in notifications and on the widget.
- Fingerprint and Face ID were never tried on a real phone. The PIN is tested.
- Ready-written messages are in English only. Hindi and Tamil texts are in `rules/Wishes.kt`, but were not checked by a native speaker and are not offered. Add them to `TONGUES` there to offer them.
- One-sentence logging (`rules/Sentence.kt`) guesses by fixed rules and is made for English. The person always checks the result before it is saved.
- The list import was tested with a made-up file in LinkedIn's layout, not with a real export.
- `SUPPORT_EMAIL` in `ui/more/Support.kt` is empty, so "Contact us" and problem reports open GitHub issues, which are public.
- An older version of the app on another phone shows repeating events and extra details, but does not add new times or show own categories.
- Card scan on iPhone is unproven. Its test was the one failure in the iPhone run for 0.12.0, because GitHub's simulator found no text. A Mac read the same picture correctly, so the simulator is the likely cause. The test now passes over that case, and that version has not run on a Mac yet.
- With a free Apple account, the iPhone widget and share button may not work after sideloading.
- In one Windows test the window was missing in 2 of 5 starts. It did not happen in 79 more starts, and the cause was not proven.
- There is no version for Intel Macs.
- The Windows title bar is drawn by the app (`desktop/system/WindowsFrame.kt`). GitHub's Windows machine tries dragging and the three buttons. Windows 10, the snap menu and two screens with different scaling were never tried.

## What the owner decided

These are settled. Ask before changing them.

- **No database and no server.** Only the device, and the user's own Google Drive (hidden app folder).
- **The website is a separate product.** An older web version exists in another repository. Do not link to it or mention it in the app or README, and never push its code here. The one tie left is `data/OldAccount.kt`, which reads the old account once after an update from 0.10. It can go in a later version, with `OLD_SERVER` in `app/build.gradle.kts`.
- **The look is "Colour blocks"**, chosen from four pictures on 1 January 2027 in place of "name bars", which felt too plain. Each group of people has its own colour, and large numbers show the days since a talk. It should feel like a finished Play Store app for everyday use: uncluttered, no gimmicks.
- **Themes change the page, not the groups.** The colours of the groups are the same in every theme.
- **Photos are optional**, and sit at the end of a row so that names line up.
- **The family tree looks like a family tree, not a graph**: portraits, name plates, branches and leaves.
- **Good spacing on large windows.** The rules are in `ui/kit/Wide.kt`. The phone layout must not change with them.
- **Sample data shows every feature.** Add to `data/SampleData.kt` with each new one.
- **Left out on purpose:** AI features, news and social media feeds. Call log reading, Notion and Gmail were offered and not picked. People can come from a LinkedIn file, without a connection to LinkedIn.

These were chosen during development, not by the owner, so they are easier to revisit: Calendar sync writes one way and is off by default. Contact sync is off by default and never overwrites typed text. iOS 17 is the oldest iPhone version. "Call" copies the number on Windows and Linux.

## How the owner likes to work

- Use English only, in simple words.
- Do not use an Android emulator. Use the unit and screen tests, then send the APK and say what is untested.
- Use GitHub Actions to test the other systems.
- **Ask before publishing a release.** Merging and publishing need the owner's clear yes each time.
- Keep company names and personal details out of this repository. It is public.
- Redraw the README pictures and keep the README's current layout.

## Where the code is

Nearly everything is in `shared/src/commonMain/`, so a new screen or text goes there once for all systems.

| Folder | What it holds |
| :-- | :-- |
| `shared/` | Data, rules, sync, all screens and texts |
| `app/` | Android: background work, notifications, widget |
| `desktopApp/` | Windows, Linux and Mac: window, tray, files, Google sign-in |
| `iosApp/` | Xcode project, widget and share button. The iPhone's Kotlin code is in `shared/src/iosMain/` |
| `ci/`, `.github/workflows/` | Builds and checks on GitHub |
| `docs/releases/` | The text of each release |

## Build and test

You need JDK 21 and the Android SDK with platform 37.2.

```bash
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew :app:testDebugUnitTest :shared:desktopTest :desktopApp:test   # all tests that run without a Mac
./gradlew :app:assembleDebug                                            # Android debug file
./gradlew :desktopApp:run                                               # the desktop program
./gradlew :shared:compileKotlinIosArm64                                 # checks the iPhone's Kotlin code
```

Open the pictures in `app/build/shots/` after a change to a screen. To test on GitHub's machines, put `[test linux]`, `[test windows]`, `[test mac]` or `[test iphone]` in the last commit message of a push to a branch. [docs/BUILD.md](docs/BUILD.md#try-every-system-on-github) has the details.

## Make a release

1. Raise the version in all three places:
   - `app/build.gradle.kts`: `versionName`, and `versionCode` by one
   - `desktopApp/build.gradle.kts`: `appVersion`
   - `iosApp/iosApp.xcodeproj/project.pbxproj`: `MARKETING_VERSION` and `CURRENT_PROJECT_VERSION`, two places each
2. Write `docs/releases/vX.Y.Z.md`. Update the README's version badge, test count, download names and version table. Redraw its pictures with `node tools/readme-pictures.mjs`.
3. Push a branch with `[test all] [iphone file] [keep files]` in the last commit message. This builds the installers and the iPhone file. They are kept for 3 days.
4. Build the Android file with the signing key:
   ```bash
   ./gradlew :app:assembleRelease -PsmallFile -PkeyFile=/path/to/key.jks -PkeyPassword=...
   ```
5. Try that file on a phone. Faults that only happen in the release build do not show in the tests.
6. Merge, then create the GitHub release from `main` with all files and a `SHA256SUMS.txt`, after the owner says yes. Claude's cloud sessions were refused when creating releases, so 0.12.0 was published with `gh` on the owner's computer.

## Not in this repository

| What | Why it matters |
| :-- | :-- |
| **The Android signing key and its password** | The owner has to hand these over privately. Without them, nobody can update an installed app: people would have to uninstall it and lose data they have not backed up |
| Google client values | Not made yet, see step 1 above. They are build settings and must not be committed |
| Apple account and team id | Go in `iosApp/Configuration/Local.xcconfig`, which Git ignores |

The right key has the alias `sociallink` and this SHA-1, which is public information:
`16:BF:E3:E1:E3:92:3F:7E:FD:F0:C3:04:79:BD:15:09:DA:49:2C:12`

```bash
keytool -list -v -keystore /path/to/key.jks
```

## Traps

- **Never change `upgradeUuid`** in `desktopApp/build.gradle.kts`. Windows uses it to replace the old version.
- **Keep the app id** `io.github.vedarathna.sociallink` and the Android key, or updates stop working.
- **New Android libraries can break only the release build.** The shrinker once removed parts of the card scanner. Check `app/proguard-rules.pro`.
- **An Android screen test that hangs** usually hides an error while drawing. Once it was a missing `startContext()` in the test.
- **The user is `me` in family links**, and has no contact record.
- **An unknown birth year is saved as 1900**, or 1896 for 29 February.
- **Photos are kept very small**, because every save to Google Drive holds all records.
- **Mac packages show 1.13.0** for 0.13.0, because a Mac version may not start with 0.
- **Signing the Mac app** will need the JNA entitlements `allow-unsigned-executable-memory` and `disable-library-validation`.
- **Maven Central answers 429** at times. Google's mirror works: `https://maven-central.storage-download.googleapis.com/maven2/`.
