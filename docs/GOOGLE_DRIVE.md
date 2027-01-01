# Google Drive: how the data is kept, and the one-time setup

There is no Social Link account and no server. The data is on the phone. When the person connects their Google account, a copy also goes to their own
Google Drive, into the hidden app data folder that only this app opens (scope `drive.appdata`). The app cannot see their other files.

## One-time setup in Google Cloud (needed before "Continue with Google" works)

Google only answers an app it knows. Until this is done the app says "Google sign-in is not set up for this version of Social Link yet" and works without Google.

1. [Make a new project](https://console.cloud.google.com/projectcreate), for example "Social Link Android".
2. [Enable the Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com) for it.
3. [Google Auth Platform](https://console.cloud.google.com/auth/overview): app name Social Link, your email, audience **External**. Under Data access add the scope
   `https://www.googleapis.com/auth/drive.appdata`.
4. [Clients](https://console.cloud.google.com/auth/clients), Create client, type **Android**:
   - Package name: `io.github.vedarathna.sociallink`
   - SHA-1: `16:BF:E3:E1:E3:92:3F:7E:FD:F0:C3:04:79:BD:15:09:DA:49:2C:12` (the key the releases are signed with)
5. [Audience](https://console.cloud.google.com/auth/audience): add the Google accounts that may use it as test users.

No key or client ID goes into the app. Google recognises it by package name and signature.

- **Testing or published:** while the project is in "Testing", only the test users can connect, and Google asks them to sign in again every 7 days. "Publish app" on the
  Audience page ends that. The one scope the app uses is
  [not a sensitive one](https://developers.google.com/workspace/drive/api/guides/api-specific-auth), so it needs no scope review. To show the app's name and logo on its page, Google also
  [checks the brand](https://developers.google.com/identity/protocols/oauth2/production-readiness/brand-verification): that needs a home page and a privacy policy on a domain the owner has proved to own. The text for the policy is in [PRIVACY.md](../PRIVACY.md).
- **Google Play** signs the app with its own key. Add a second Android client with the SHA-1 from Play Console, App integrity.
- **Debug builds** have another signature and package name, so they need a client of their own to connect: package name
  `io.github.vedarathna.sociallink.debug`, and the SHA-1 of the computer that built the file (`apksigner verify --print-certs <file>.apk`). Another computer has another debug key, and needs another client.

## One-time setup for Windows, Mac and Linux

The desktop program needs one more client **in the same Google Cloud project** as the Android client, not in a new project. The other steps above are done once for both.

1. [Clients](https://console.cloud.google.com/auth/clients), check at the top that the project is the one with the Android client. Create client, type **Desktop app**, any name.
2. Copy the client ID and the client secret right away. Google may show the secret only once.
3. Give both to the build as Gradle properties: `googleDesktopClientId` and `googleDesktopClientSecret`. For your own computer put them into `~/.gradle/gradle.properties`
   (the one in your home folder, never the one in this repository). On GitHub save them as the repository secrets
   `GOOGLE_DESKTOP_CLIENT_ID` and `GOOGLE_DESKTOP_CLIENT_SECRET` (Settings > Secrets and variables > Actions). The workflow "All platforms" then builds them in.

The build writes them into the program. Without them it says "Google sign-in is not set up for this version of Social Link yet" and works without Google.

- **The secret is not a real secret.** Google says that [desktop programs cannot keep one](https://developers.google.com/identity/protocols/oauth2/native-app), and anyone can take it out of
  the finished program. What protects the sign-in is a one-time code check (PKCE) and that the answer only goes to the person's own computer. It still must not be committed here.
  Google's page calls it optional, but people report that Google refuses a desktop client without it ("client_secret is missing"), so pass both.
- **Why the same project:** phone and computer have to find the same hidden folder. Google's [Drive guide](https://developers.google.com/workspace/drive/api/guides/appdata) says that only the
  application that made the folder can open it, and does not say whether "application" means the project or the single client. Google's page on
  [several clients in one project](https://developers.google.com/identity/protocols/oauth2/cross-client-identity) treats all clients of a project as one application for what the person allowed.
  So the folder is expected to be shared, but Google does not promise it in so many words. **Check it once with a real account before a release:** connect a phone,
  then a computer with the same account, and see that the same people appear. Clients in two projects have two separate folders.
- **Taking the permission back** counts for the whole project ([Google's words](https://developers.google.com/identity/protocols/oauth2/web-server)). `DesktopGoogle.signOut()` does that, so the
  person's phones have to sign in again too. `signOut(revoke = false)` only forgets the key on this computer.
- **Test users** and the 7 days of "Testing" count for the desktop program as well.

The program opens Google's page in the person's own browser and listens on `127.0.0.1` until the answer is there, for five minutes at most. The lasting key is kept by Windows (sealed for the
signed-in user, in the data folder), by the Keychain on a Mac, and on Linux by the keyring through `secret-tool` (package `libsecret-tools` on Debian and Ubuntu). Without a working
keyring it is a file in the data folder that only this user can read. The code is in `desktopApp/`, folder `google`.

## How saving works (`data/`)

| File | What it does |
| :-- | :-- |
| `Repo` | The records on the phone, and `syncNow()`, `connect()`, `disconnect()`, `clearPhone()` |
| `DriveCopy` | The copies in Google Drive and how they follow each other |
| `Drive` | The few Drive calls, and Google's errors in plain words |
| `GoogleAccess` | Permission from Google Play services. Tokens last an hour and are never stored |
| `OldAccount` | The one-time move from 0.10, see below |

Drive documents no safe "replace only if unchanged", so **a save never replaces a file**. Each save adds a new `social-link.json.gz` with all records and these labels
(appProperties): `k` its key, `p` the key(s) it was made from, `n` a running number, `d` the phone.

- The newest copy is the one nobody built upon. A phone may only build upon the copy it knows. Otherwise it reads, merges (`mergeRemote`) and tries again.
- Two phones that save in the same moment leave two newest copies. Whoever sees them first merges them (`mergeRecords`). Both phones give that merge the same key, so doing it twice is harmless.
- Fields changed here and not yet saved are kept, other fields take the value from Drive. A deletion on either side stands.
- A new record that is deleted before its save was answered is remembered as deleted, because it may already be in Drive.
- A list from Google that lags behind is recognised by `n` and ignored.
- At least 10 copies stay, and older ones are deleted oldest first. "Remove everything" deletes the older ones too.
- When someone deletes the app's data in Drive's own settings, the phone puts its copy back.
- `version` in the file: a phone with an older app never overwrites what a newer one wrote.

Connecting a phone that already has data keeps everything from both sides. Where both have the same record, the one changed last wins, and Drive's settings are taken.
Disconnecting keeps the data on the phone and the copy in Drive.

It syncs when the app opens, every two minutes while it is open, three seconds after an edit, and in the background when a connection returns and about every six hours.

## The move from 0.10

An updated phone opens with the data it has, without asking anything. Once, with the old sign-in, the old account is read for changes that had not reached the phone. It is only read,
never written. After that (or after two weeks without an answer) the old sign-in is deleted and the app never contacts it again. What is in the old account stays there until it is deleted there.
Circles that were shared between accounts needed the server and are gone.

## What does not go to Google Drive

Everything the person writes down goes along, with photos, own categories, breaks and repeating events. `SyncTest.everythingTheAppKeepsReachesTheOtherPhone` checks it for every kind of record: add
new kinds there. These stay on each device: the PIN, the colours, the time of the daily summary and other reminder settings, recent searches, and which calendar and contacts of the device are used.

## Tests

`FakeDrive` answers like Google. `SyncTest` covers one to three phones, lost answers, lists that lag, hundreds of random edits, and the update from 0.10. Real Google sign-in needs a real phone.
