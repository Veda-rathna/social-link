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

The default server is set in `app/build.gradle.kts`. To use another one, pass its address:

```bash
./gradlew :app:assembleDebug -PserverUrl=https://your-server.example
```

## Signed release

Keep the key outside this repository. Its alias must be `sociallink`.

```bash
./gradlew :app:assembleRelease -PsmallFile -PkeyFile=/path/to/key.jks -PkeyPassword=...
```

`-PsmallFile` leaves out the parts that only emulators need. Phones only accept an update that is signed with the same key, so keep the key and its password safe.

## Tests

```bash
./gradlew :app:testDebugUnitTest
```

The tests run on the computer, without a phone or an emulator. Many of them also draw the real screens and save them in `app/build/shots/`. Open those pictures to check the layout. GitHub runs the same tests on every push to `main` and keeps the pictures with the run.

## README pictures

The pictures in `docs/screenshots/` are made from the test screens, with sample data. To draw them again, run the tests first. The script needs Node.js 20.11 or newer and Playwright with Chromium.

```bash
node tools/readme-pictures.mjs
```
