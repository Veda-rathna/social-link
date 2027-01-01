# Build and test

## What you need

- JDK 21
- Android SDK with platform 37.2 (the app runs on Android 8.0 / API 26 and newer)

The Gradle wrapper (`./gradlew`) downloads the right Gradle version by itself. Tell it where the SDK is with `sdk.dir` in `local.properties`, or set `ANDROID_HOME`.

## Debug app

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

"Continue with Google" needs a one-time setup in Google Cloud, see [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md). Everything else works without it.

## Signed release

Keep the key outside this repository. Its alias must be `sociallink`.

```bash
./gradlew :app:assembleRelease -PsmallFile -PkeyFile=/path/to/key.jks -PkeyPassword=...
```

`-PsmallFile` leaves out the parts that only emulators need. Phones only accept an update that is signed with the same key, so keep the key and its password safe.

## Test version with Lifora

"Social Link Test" works together with Lifora, see [together/FORMAT.md](together/FORMAT.md). It stands beside the normal app on every system, with its own name, icon, data and links. It is never offered as an update.
When the owner asks to publish it, it goes out as a pre-release, never as the latest release.

| System | How to build it |
| --- | --- |
| Android | `./gradlew :app:assembleLab -PsmallFile -PkeyFile=/path/to/key.jks -PkeyPassword=...` |
| Windows, Linux, Mac | `./gradlew :desktopApp:packageDistributionForCurrentOS -Plab=true`, or `[test version]` with the words for GitHub [below](#try-every-system-on-github) |
| iPhone | `LAB=true ci/iphone.sh file <folder>` on a Mac, or `[test version] [iphone file]` on GitHub |

To connect Google it needs its own Google Cloud project, "Social Link Test". In the real project it would open the person's real copy. Switch on the Google Drive API and the Google Picker API, add the scopes
`drive.appdata` and `drive.file`, and make these clients, as in [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md):

- **Android:** package name `io.github.vedarathna.sociallink.test` and the SHA-1 of the key. The app needs no new build.
- **Desktop app:** save the client as the secrets `GOOGLE_TEST_DESKTOP_CLIENT_ID` and `GOOGLE_TEST_DESKTOP_CLIENT_SECRET` on GitHub, then build again.
- **iOS:** bundle id `io.github.vedarathna.sociallink.test`, saved as `GOOGLE_TEST_IOS_CLIENT_ID`, then build again.

Before each new test version, count up `labNumber` in `desktopApp/build.gradle.kts`, so that the installers replace the older ones.

Without its client, the version for a computer or iPhone works with everything except Google, and so cannot connect to Lifora.

The icons of the test version are made from the normal ones: `python3 tools/test-icons.py`.

## Tests

```bash
./gradlew :app:testDebugUnitTest :shared:desktopTest :desktopApp:test
```

The tests run on the computer, without a phone or an emulator. Many of them also draw the real screens and save them in `app/build/shots/`. Open those pictures to check the layout. While you work, run only the tests you need, such as `./gradlew :app:testDebugUnitTest --tests '*TodayTest'`, and all of them once at the end. `python3 ci/slowest-tests.py` then lists the slowest ones. GitHub runs the same tests on every push to `main` and keeps the pictures with the run.

## Windows, Linux and Mac

```bash
./gradlew :desktopApp:run
./gradlew :desktopApp:packageDistributionForCurrentOS
```

The second command makes the installer for the system you run it on: `.msi` on Windows, `.deb` and `.rpm` on Linux (needs `rpm` and `fakeroot`), `.dmg` on a Mac. They are written to `desktopApp/build/compose/binaries/main/`. The installers are not signed, so Windows and Mac show a warning the first time.

A Mac package may not have a version that starts with 0, so 0.13.0 is written inside it as 1.13.0.

The icons in `packaging/icons/` come from the Android icon. To draw them again: `node tools/app-icons.mjs`.

## Try every system on GitHub

The workflow "All platforms" builds the app, installs it, starts it and keeps pictures of its screens with the run. Mac time costs about ten times as much of the free allowance as Linux time, so choose what to run.

Every pull request gets the Android and Linux tests, and a quick check that compiles the shared code for the iPhone without a Mac. The full iPhone test runs by itself only when a push to a pull request changes iPhone code: `iosApp/`, the `ios` and `skiko` folders in `shared/src/`, or the build files they need (the list is in `ci/iphone-code.sh`). Do not start it for other changes. Before a release, run `[test all]`, because shared code can still look or act wrong on the iPhone only.

To start a run yourself:

- Write `[test linux]`, `[test windows]`, `[test mac]`, `[test iphone]` or `[test all]` in the message of the last commit of a push. Add `[keep files]` to keep the installers with the run. `[iphone file]` builds the unsigned file for real iPhones, on a Mac of its own.
- Or open Actions > All platforms > Run workflow. This works once the workflow is on `main`.

The workflow "Saved parts" keeps the downloaded and prepared parts on `main`, where every branch can use them. It runs when a version in `gradle/` changes, and every few days so that GitHub does not drop them. A run that finds no saved parts takes much longer, most of all for the iPhone.

The scripts are in `ci/`. They start the app with these settings:

| Setting | What it does |
| --- | --- |
| `SOCIALLINK_DATA_DIR` | Keeps all data in this folder (computers only) |
| `SOCIALLINK_SAMPLE=1` | Skips the welcome screens and loads the sample data |
| `SOCIALLINK_TAB` | Opens `today`, `people`, `calendar` or `more` first |

## README pictures

The pictures in `docs/screenshots/` are made from the test screens, with sample data. To draw them again, run the tests first. The script needs Node.js 20.11 or newer and Playwright with Chromium.

```bash
node tools/readme-pictures.mjs
```
