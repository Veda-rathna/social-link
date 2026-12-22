# Social Link for Android

Social Link is a personal contact app. It helps you remember who to keep in touch with, get in touch, and write down what happened. This repository holds the native Android app. It is written in Kotlin with Jetpack Compose and Material 3, in English only.

## Requirements

- JDK 21
- Android SDK 37.2 (compile SDK 37, minimum Android 8.0 / API 26)

The Gradle wrapper (`./gradlew`) downloads the right Gradle version by itself.

## Build

From the main folder:

```sh
./gradlew :app:assembleDebug
```

The debug app is written to `app/build/outputs/apk/debug/`.

To point the app at another server, pass the address when you build:

```sh
./gradlew :app:assembleDebug -PserverUrl=https://your-server.example
```

The default server is set in `app/build.gradle.kts`.

To build a signed app that people can install, keep the key outside this repository:

```sh
./gradlew :app:assembleRelease -PkeyFile=/path/to/key.jks -PkeyPassword=...
```

The key's alias must be `sociallink`. Phones only accept an update that is signed with the same key.

## Tests

```sh
./gradlew :app:testDebugUnitTest
```

Tests run on the JVM. Some of them also draw the real screens and save pictures to `app/build/shots/`. Open those pictures to check the layout. CI runs the same tests and uploads that folder as an artifact.

## Folder guide

All code is under `app/src/main/java/io/github/vedarathna/sociallink/`.

- `data/`: the records, the local database, saving and syncing with the server.
- `rules/`: the decisions about who and what is due (birthdays, keep-in-touch goals, missed items). No Android code, so it is quick to test.
- `ui/`: the screens, navigation, shared components (`ui/kit`) and the theme.
- `work/`: background work.
- `widget/`: the Home Screen widget.

## How saving and syncing work

Every change is saved on the phone first, then sent to the server when there is a connection. Screens read from the phone's copy and never wait for the network.

When the server's records come in, fields changed on the phone that have not been sent yet are kept. Other fields take the server's value. If something was deleted on either side, the deletion stands. Changes the server refuses are kept on the phone, and the user can try them again or throw them away and take the server's version.

## Not there yet

- Password reset by email
- Deleting the account from inside the app
- A Google Play release
