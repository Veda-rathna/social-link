# The iPhone app

The screens, rules and data are the shared Kotlin code. This page covers what belongs to the iPhone only.

- `shared/src/iosMain/kotlin/io/github/vedarathna/sociallink/ios/`: the phone's features in Kotlin.
- `iosApp/`: the Xcode project (scheme `iosApp`) with the app, the widget and the share button. It needs iOS 17.

## Building

Only a Mac with Xcode can build the app. Open `iosApp/iosApp.xcodeproj` and run the scheme `iosApp`; its first build phase compiles the Kotlin code (JDK 17 or newer).
On Linux or Windows, `./gradlew :shared:compileKotlinIosArm64` checks the Kotlin part.

To run it on a real iPhone, make `iosApp/Configuration/Local.xcconfig` (it is not committed) with `DEVELOPMENT_TEAM = ` and your Apple team id. The app group
`group.io.github.vedarathna.sociallink` (with `.test` at the end in the [test version](BUILD.md#test-version-with-lifora)) belongs to all three parts, because the widget and the share button hand things over through it.

## Google Drive

Sign-in opens Google's page in the system's sign-in sheet. It needs a client of its own:

1. In the **same** Google Cloud project as the Android app ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)), create a client of type **iOS** with the bundle id `io.github.vedarathna.sociallink`.
   Another project would have another hidden folder, so the phones would not share their data.
2. Put both values it shows in `Local.xcconfig`:
   ```
   GOOGLE_CLIENT_ID = 1234-abc.apps.googleusercontent.com
   GOOGLE_REVERSED_CLIENT_ID = com.googleusercontent.apps.1234-abc
   ```

For builds on GitHub, save the client ID as the repository secret `GOOGLE_IOS_CLIENT_ID`. `ci/iphone.sh` works out the second value from it.

The lasting key from Google stays in the phone's Keychain and never goes to another phone or into a backup.

## Where the iPhone differs from Android

- **Notifications** are planned ahead, because iOS does not run the app when one is due. iOS keeps at most 64 waiting, so the soonest are planned, and again each time the app opens or refreshes in the background.
- **Background sync** happens when iOS allows it, at most about every six hours.
- **The widget** opens the app when it is tapped. It has no Call or Wish buttons.
- **The share button** may not open the app. It keeps what was shared until the app is opened.
- **Calendar**: EventKit cannot list every event, so the app looks ten years back and ahead, and looks up the events it added by their id. "Open in calendar" goes to the day.
- **Visiting cards** are read with Apple's Vision, on the phone itself.

## A file for sideloading

A push whose last commit message has `[iphone file]` builds `SocialLink-unsigned.ipa`. A signing tool puts your own Apple account's signature on it.

- The file is signed for no account, but it carries the app group each part needs. Signing tools read that list and ask Apple for those rights.
- The tools rename the group for each account. The app, the widget and the share button look up the new name in the profile the tool adds (`iosApp/Shared/AppGroup.swift` and `SharedIn.kt`).
- Without a group the app still works, but the widget and the share button do not, and both say so.
