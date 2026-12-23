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
  Audience page ends that. Google may ask for a home page and a privacy policy first.
- **Google Play** signs the app with its own key. Add a second Android client with the SHA-1 from Play Console, App integrity.
- **Debug builds** have another signature and package name, so they need a client of their own to connect.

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

## Tests

`FakeDrive` answers like Google. `SyncTest` covers one to three phones, lost answers, lists that lag, hundreds of random edits, and the update from 0.10. Real Google sign-in needs a real phone.
