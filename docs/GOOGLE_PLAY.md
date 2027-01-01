# Google Play: what is needed before the first upload

Google's rules as read on 1 January 2027. They change often, so open the links again before you submit.

## Decide first

1. **How to sign.** This cannot be changed once the app is in open testing or production ([Google's page](https://support.google.com/googleplay/android-developer/answer/9842756)).
   - **Give Google the current key (recommended).** Files from GitHub and from Play then have the same signature, so people who already have the app can get updates from either place and keep their data. The only drawback is that its certificate says "Social Link test build". Check first that it is an RSA key of at least 2048 bits:
     `keytool -list -v -keystore /path/to/key.jks`
   - **Let Google make a new key.** Then everyone who installed the file from GitHub has to save a backup, remove the app, install it from Play and bring the backup back. Google sign-in also needs a second Android client, see [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md).

   In both cases, make a separate upload key. Google can replace that one if it is lost.
2. **The public name.** "Social Link" is a general name. Search Play for it before you decide.
3. **A contact email.** Play shows one on the app's page. Use one made for the app. Add it to [PRIVACY.md](../PRIVACY.md) too, because GitHub issues are public.

## Contacts: a deadline that matters

The app targets Android 17 (API 37) and asks for `READ_CONTACTS`. From **27 January 2027** Google [allows this](https://support.google.com/googleplay/android-developer/answer/16935362?hl=en) for such apps only when Android's own contact picker is not enough for a core feature, and only after a declaration in Play Console.

| Where the app reads contacts | On Android 17 and newer |
| :-- | :-- |
| Contact sync (`work/ContactSync.kt`) | Asks for the permission. It looks for changes later and in the background, and the picker only hands over people once |
| Import from contacts (`ui/people/ImportContactsScreen.kt`) | Uses Android's picker, up to 100 people at a time. It gives names, numbers and emails. Google's pages do not say that it can give photos or birthdays, so those are left out |
| A photo from a contact (`ui/people/PhotoSheet.kt`) | Offered only when Contact sync already has the permission |

When Contact sync has the permission, import shows the app's own list with photos and birthdays, as on older phones. If Google objects to that, use the picker there too. If Google refuses the permission altogether, Contact sync has to be left out of the Play version.

The picker has only been tested with a made-up answer. **Try it on a real Android 17 phone before the upload.**

**Text for the declaration.** Use case: contact management.

> Social Link is a personal contact manager. With Contact sync, which is off until the user turns it on, a changed number, email, name, birthday or photo in the phone's contacts is updated for the people the user keeps in the app. This compares them with the contacts again each time, also in the background. The Contact Picker gives access only to contacts the user picks at that moment, so it cannot find later changes. Contacts are processed on the device and never sent to the developer.

## Other permissions

| Permission | What Google asks |
| :-- | :-- |
| `READ_CALENDAR`, `WRITE_CALENDAR` | No form was found for these. [The general rule](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en) is to ask while the app runs, with a clear reason. The app asks only when Google Calendar is turned on |
| `USE_BIOMETRIC` | No form was found for this. It lets App lock open with the fingerprint or screen lock |
| `SCHEDULE_EXACT_ALARM` | Google names it as the alternative to `USE_EXACT_ALARM`, which is limited to alarm, timer and calendar apps. Keep the one the app has |

## Privacy policy

[PRIVACY.md](../PRIVACY.md) is the draft. The owner should read it before it is used. After it is on `main`, its address is `https://github.com/Veda-rathna/social-link/blob/main/PRIVACY.md`. Play also expects a link or the text inside the app: the About page opens this address, so the link works once the file is on `main`.

Change the policy whenever the app starts to read or send something new.

## Answers for the Data safety form

Every app [has to fill it in](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en), also one that collects nothing.

| Question | Answer | Why |
| :-- | :-- | :-- |
| Does the app collect or share user data? | No | Google counts data as collected when the app sends it off the device. It makes an exception for uploads straight to the user's own Google Drive that the developer cannot reach |
| Is any data sent to the developer? | No | There is no server |
| Card scan | On the device | ML Kit's usage reports are cut off in `AndroidManifest.xml` |

One thing to settle first: `data/OldAccount.kt` contacts the old server once after an update from 0.10, with the old sign-in. Nobody who installs from Play for the first time is affected. The simplest answer is to remove that code from the first Play version.

## Steps in Play Console

1. Make a developer account. A personal account made after 13 November 2023 [must first run a closed test](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en) with at least 12 people for 14 days in a row, so plan for that.
2. Create the app and choose the signing key, before any open test.
3. Build the bundle, signed with the upload key under the alias `sociallink`. Leave out `-PsmallFile`, because Play makes small files by itself:
   ```bash
   ./gradlew :app:bundleRelease -PkeyFile=/path/to/upload-key.jks -PkeyPassword=...
   ```
   The file is in `app/build/outputs/bundle/release/`.
4. Fill in the privacy policy address, Data safety, the contacts declaration, content rating and target audience.
5. Start the closed test, and try the app from Play on a real phone.
