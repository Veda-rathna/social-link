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

Add `-PsmallFile` to leave out the parts that only emulators need.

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

## Look

- "Name bars": every person is a bar with their name on it. The bar fills as days pass, and is full and orange when it is time to call. `PersonBar` and `GoalBar` are in `ui/kit/Bars.kt`, and the fill comes from `Rules.fill`.
- Everything sits on cards (`Panel`, `TitledPanel`, and `cardItems` for long lists). Colours, type and shapes are in `ui/theme/Theme.kt`.
- Light and dark versions follow the phone, or the choice under More. Both use the same roles, so a screen never names a colour itself.
- No screen needs a photo of a person. One is shown only when it was added, always at the end of a row, so names stay in line.
- Photos are kept small (a person's is at most 10,000 characters, see `ui/kit/Photos.kt`) because the server sends every record in one reply of at most 4.5 MB.
- The colour themes are the green one with its hue moved (`Look` in `ui/theme/Theme.kt`). Each has its own colour for "time to call". A test checks the contrast of each.
- The main button is at the bottom, where a thumb reaches: + in the tab bar, Save under a form (`BottomButton`). Spacing keeps to a 4 dp grid.
- Dates near today use Android's calendar. Birthdays use wheels (`ui/kit/Dates.kt`). Neither opens the keyboard.
- `READ_CONTACTS` is optional and only asked for when the user brings in people or photos from their contacts.
- The font is Onest (SIL Open Font License, `licenses/Onest-OFL.txt`). Scripts it does not have, such as Tamil, use the phone's own font.
- Names wrap or shrink instead of being cut off. `WorstCaseTest` draws the screens with long names, large text and a narrow phone.
- Earlier looks: plain and calm in 0.5.0 (`02315b9`), livelier in 0.4.0 (`8fef429`).

## Reminders, notes and visiting cards

- A reminder is saved as an `event` with `"reminder": true`, because the server has no kind of its own for it. The website shows it as an event.
- A reminder with a time gets its own alarm (`work/ReminderAlarm.kt`). It is on time to the minute when the person allows exact alarms, and may be up to about ten minutes late otherwise, or later while the phone sleeps deeply.
- A note is added to the person's `notes` field as a dated line.
- A visiting card is read on the phone with Google ML Kit. `rules/VisitingCard.kt` sorts the text into fields. The part of ML Kit that reports usage statistics is removed in the manifest.

## How saving and syncing work

Every change is saved on the phone first, then sent to the server when there is a connection. Screens read from the phone's copy and never wait for the network.

When the server's records come in, fields changed on the phone that have not been sent yet are kept. Other fields take the server's value. If something was deleted on either side, the deletion stands. Changes the server refuses are kept on the phone, and the user can try them again or throw them away and take the server's version.

## Not there yet

- Password reset by email
- Deleting the account from inside the app
- A Google Play release
