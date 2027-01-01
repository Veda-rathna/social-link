# Architecture

How the app is put together, and the rules a change should follow. For building and testing, see [BUILD.md](BUILD.md).

## Folder guide

The app is Kotlin and Compose Multiplatform. Nearly everything is written once and used on Android, Windows, Linux, Mac and iPhone.

- `shared/`: the data, the rules, the sync and all screens. No program of its own.
- `app/`: the Android app.
- `desktopApp/`: the program for Windows, Linux and Mac.
- `iosApp/`: the iPhone app around the shared code. See [IPHONE.md](IPHONE.md).

Inside `shared/src/`, under `io/github/vedarathna/sociallink/`:

- `commonMain`: what every system uses.
  - `data/`: the records, the local database, saving, and the copy in Google Drive ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)).
  - `rules/`: the decisions about who and what is due (birthdays, keep-in-touch goals, missed items). It draws nothing, so it is quick to test.
  - `ui/`: the screens, navigation, shared components (`ui/kit`) and the theme.
  - `work/`: calendar sync, contact sync, and what a reminder or the widget says.
  - `platform/`: what a system must offer (`Platform`): pickers, permissions, reminders, opening links.
- `jvmCommonMain` (Android and desktop), `skikoMain` (desktop and iPhone), `androidMain`, `desktopMain`, `iosMain`: the few parts that differ.

Texts, the font and the sample pictures are in `shared/src/commonMain/composeResources/`. In `app/`, `device/` is Android's side of `Platform`, `work/` its background work and notifications, and `widget/` the Home Screen widget.

## Large windows

From 900 dp wide (`roomy` in `ui/kit/Wide.kt`) the screens use a side bar, two columns, and windows in the middle instead of sheets from the bottom. The spacing is in that file: 20 dp around a page, 12 dp between blocks, next to each other and below each other, and a title starts where its cards start. A phone never gets this layout.

- **Filling the window:** `pageRoom` is the space a page really has, without the side bar and the list beside it. Pages ask it (or `pageColumns`) for one, two or three columns, so nothing stays empty on a wide screen and nothing is squeezed on a small one. Text and forms keep a width that is easy to read.
- **Two panes** from 1080 dp: a person opens beside the people, and a setting beside the More menu (`listUnder` in `AppRoot.kt`). The page on the right closes with an X, because the list never left.
- **Forms** are windows over the page (`FormWindow` in `Kit.kt`). Escape closes them, and asks first when something was typed.
- **Motion** is in `ui/kit/Motion.kt`: cards rise in once, in order, when a page opens (`rise`), windows pop in (`popIn`), and bars fill up. It only moves what is drawn, so it costs no new layout. It is off on phones, and when the system asks for less motion (`calmMotion`).
- **Title bar:** on Windows and Mac the app's own colours go to the top edge (`TitleBar.kt` in `desktopApp/`). On Windows `system/WindowsFrame.kt` takes the system's bar away and answers its questions about dragging, snapping and the three buttons. If that fails, the system's bar stays. Linux keeps the bar of the desktop.

`ScreenTest` in `desktopApp/` opens every screen in a small and a large window, and draws any screen you name:

```
./gradlew :desktopApp:test --tests '*ScreenTest.shots' -Pshots="People,Person:arun@1240x820;Calendar@1920x1080@dark" -Ppictures=/tmp/pictures
```

The desktop program says "computer" where the phone says "phone": `strings_wording.xml`, joined up in `DesktopWords.kt`. `WordsTest` finds texts that still need one.

Contacts on a computer come from a .vcf or .csv file, and calendars from a private address or an .ics file, because there is no contacts or calendar app to ask.

## Adding to the shared code

- Use kotlinx-datetime and okio, not `java.*`, in `commonMain`. Helpers for dates are in `time/`.
- Something only some systems can do gets a switch in `Features`, and the screen leaves it out where it is off.
- `AppContext` gives shared Android code the app's context. Android starts it by itself. Robolectric does not, so tests call `startContext()`.

## Look

- "Colour blocks": each group of people has its own colour (`Cat.argb` in `data/Models.kt`, and `Cat.ownColor` for the user's own categories). A block, tile or icon about a person has the colour of their first group. These colours are the same in light and dark and in every theme, and are light enough for dark text.
- Blocks are in `ui/kit/Blocks.kt`. `OnBlock` gives what is inside other theme colours, so buttons, rows and text are used as anywhere else. `SolidBlock` is the dark one, for a large number or a day with nothing to do. Use one large block on a page for what matters most, and keep the rest plain.
- On a list a person is a bar with their name on it. It fills as days pass, and is dark, with a call button, when it is time to call. In dark mode, on a plain card, that bar is the brightest instead. `PersonBar` and `GoalBar` are in `ui/kit/Bars.kt`, and the fill comes from `Rules.fill`. On Today the people to call are tiles with the days in large numbers (`ui/today/TodayBlocks.kt`). With large text or on a very narrow phone they are bars again.
- Everything sits on cards (`Panel`, `TitledPanel`, and `cardItems` for long lists). Colours, type and shapes are in `ui/theme/Theme.kt`.
- Light and dark versions follow the phone, or the choice under More. Both use the same roles, so a screen never names a colour itself, other than that of a group.
- No screen needs a photo of a person. One is shown only when it was added, always at the end of a row, so names stay in line.
- Photos are kept small (a person's is at most 10,000 characters, see `ui/kit/Photos.kt`) because every save to Google Drive holds all records.
- The colour themes are the indigo one with its hue moved (`Look` in `ui/theme/Theme.kt`). They change what is around the blocks. Indigo has the key `forest`, because the first look was green and that key is saved for everyone who never chose one. A test checks the contrast of each.
- The main button is at the bottom, where a thumb reaches: + in the tab bar, Save under a form (`BottomButton`). Spacing keeps to a 4 dp grid.
- Dates near today use Android's calendar. Birthdays use wheels (`ui/kit/Dates.kt`). Neither opens the keyboard.
- `READ_CONTACTS` is optional and only asked for when the user brings in people or photos from their contacts, or turns on contact sync. From Android 17, import uses the system's picker instead (`Features.contactsPicker`), and only contact sync asks, because of [Google Play's rules](GOOGLE_PLAY.md).
- The icons are in `ui/kit/Icons.kt`, drawn by [Phosphor](https://phosphoricons.com) (MIT, `licenses/Phosphor-MIT.txt`). `tools/icons.mjs` makes that file, so add an icon to its list there.
- The font is Gabarito (SIL Open Font License, `licenses/Gabarito-OFL.txt`). Scripts it does not have, such as Tamil, use the phone's own font.
- Names wrap or shrink instead of being cut off. `WorstCaseTest` draws the screens with long names, large text and a narrow phone.
- Earlier looks: name bars on plain cards from 0.6.0 to 0.13.0 (`7b48caa`), plain and calm in 0.5.0 (`02315b9`), livelier in 0.4.0 (`8fef429`).

## Repeating events

- Each time of a repeating event is an `event` of its own. The rule behind them is a record of kind `series`, and `topUp` in `rules/Repeat.kt` adds the next times when the app starts and on a new day.
- The id of a time is made from the rule and the day, so two phones that add the same time make one event. `through` is the last day that was worked out, so a time the user deletes stays deleted.
- "This and all later" ends the old rule (`ended`) and starts a new one.

## Time to call

- People who are imported together get a `wait` (`rules/Spread.kt`), so that they do not all become due on one day. It counts only until their first talk.
- Days of a break (`pauseFrom`, `pauseTo` in the settings) do not count, and nobody is due during it.
- `rules/Rhythm.kt` offers a goal from the real talks. `goalKept` on a person remembers a "no".

## Lock, backup password and problem reports

- The PIN belongs to the device (`work/AppLock.kt`, kept in `Prefs` as a salted PBKDF2 value). It does not encrypt the database.
- A backup file with a password is AES-256-CBC with an HMAC-SHA256 seal (`data/BackupLock.kt`). `platform/Crypto` is done by the system of each device, and `LockTest` checks it against published answers.
- `platform/Crash.kt` writes down the last crash without the words of the error, and `CrashNotice` asks before anything is sent.

## Family tree

- The tree is worked out from the `rel` records of type `parent` (`a` is the parent of `b`), `spouse` and `sibling`. Other types do not place anyone.
- The person who uses the app has no contact record, so family links use the id `me` for them. Anything that shows links must handle that id.
- `rules/FamilyTree.kt` works out what each person is to the user, and where each card goes. It draws nothing itself, and `FamilyTreeTest` draws hundreds of made-up families to check that cards never touch.
- Portraits, branches and leaves are drawn in `ui/people/FamilyScreen.kt` with the colours of the theme.
- The tree is made again only when the links, the people or their birthdays change. Every sync publishes new data, so anything keyed to the whole snapshot would restart its animation.
- Branches are drawn on the whole view, not on the tree's own layer, which has no size and may be skipped by the phone when its corner is off the screen.
- Siblings share all parents any of them has, so a parent is added once.

## Sample data

- `data/SampleData.kt` holds the made-up people. Every id starts with `demo_`, which is how they are found and removed again. Add to it when a feature is added; `SampleDataTest` checks that it covers them.
- Phone numbers come from the range kept for films, and the pictures in `composeResources/files/sample` were drawn for this app.
- `sampleLifora` is the example of tasks and money on the pages of sample people. Lifora's sample data tells the same story: change [together/SAMPLE.md](together/SAMPLE.md) and both apps together.

## Circles, stars and removing data

- A circle keeps its badge in `shape` and `mark` ("" = first letter, `none`, `emoji:...`, `icon:...`).
- A starred person has `"star": true`.
- "Remove everything" deletes all records, also in Google Drive with its older copies, and on the other phones. The settings stay.

## Messages

- A message goes away when anything else is touched. Anything fixed to the bottom of a screen needs `Modifier.staysBelowMessages()`, so that messages appear above it.

## Google Calendar

- It goes through Android's own calendar (`CalendarContract`), which the phone keeps the same as Google Calendar. It needs no Google sign-in, and has nothing to do with Google Drive. `device/AndroidCalendar.kt` in `app/` reads and writes it; tests give the app a pretend one (`TestPhone`).
- Reading: events are shown and never saved or sent, unless the user logs a meeting. `EventPeople` finds who an event is with by a guest's email, a full name in the title, or a first name or nickname that only one person has.
- Writing is one way, from the app to the calendar. `planCalendar` compares what should be there with what is. This phone keeps a list of what it added and removes only those. Each entry also has `sociallink:<id>` in its description, so another phone or a new installation finds it and does not add it twice.
- An entry the user deletes in the calendar stays deleted until it changes in the app. Sample people are never written.
- "Clear this phone" removes the entries first, because the list of them goes too.

## Contact sync

- `work/ContactSync.kt` updates people who are already in the app. It never adds anyone and never writes to the contacts.
- `matchContacts` links by phone number, then by a full name that only one contact has. When it is not clear, nobody is linked, and the user can choose.
- For each link the phone keeps what the contact said last time. A field is updated only when the contact changed since then and the app still has the old value, so what the user typed stays. Nothing is ever emptied.
- It runs when the app comes to the front (at most every ten minutes) and with the background sync.

## Shortcuts and sharing into the app

- `res/xml/shortcuts.xml` opens `MainActivity` with the target `add/...`.
- `ui/SharedIn.kt` takes text, a picture or a contact card from another app; `device/SharedIntent.kt` in `app/` reads them. Only `content://` addresses of other apps are opened.

## Reminders, notes and visiting cards

- A reminder is saved as an `event` with `"reminder": true`.
- A reminder with a time gets its own alarm (`work/ReminderAlarm.kt`). It is on time to the minute when the person allows exact alarms, and may be up to about ten minutes late otherwise, or later while the phone sleeps deeply.
- A note is added to the person's `notes` field as a dated line.
- A visiting card is read on the phone with Google ML Kit. `rules/VisitingCard.kt` sorts the text into fields. The part of ML Kit that reports usage statistics is removed in the manifest.

## One sentence, lists and the tree as a file

- `rules/Sentence.kt` reads one sentence by fixed rules, without AI and without the network. It is only a guess, so it fills in the usual log sheet and saves nothing itself. A name that several people have is asked about. It understands English; in other languages it mostly finds only the person. On 30 sentences written after the rules it found the right person in all, and everything right in 17.
- `rules/PeopleFile.kt` reads lists such as LinkedIn's `Connections.csv`. Connections often have no number or email, so the contact import, which needs one, cannot take them.
- `ui/people/FamilyPicture.kt` draws the whole tree again, away from the screen, in the light colours. `pdfOf` puts that picture on one PDF page. Anything new in the tree has to be drawn in both places.

## Working together with Lifora

Social Link and Lifora can share people, birthdays, tasks and money through two files in the person's own Google Drive. [together/FORMAT.md](together/FORMAT.md) is the agreement
between the two apps. Until the person connects them, only the entry under More and an offer on an empty People page mention Lifora, and the sample people, who show an example of it. `Platform.tie` names the shared folder and Lifora's links: the build type `lab` ("Social Link Test") has its own (`Tie.TEST`), so it never meets real data.

- `rules/LiforaFile.kt` reads Lifora's file like one from a stranger. `rules/TogetherRules.kt` makes our own file, carries out requests, and joins what Lifora says with what the person just did (`LiforaView`).
- `work/Together.kt` connects and disconnects, and runs after every sync that worked (`Repo.afterSync`). Trouble with Lifora never stops the app's own copy.
- The connection, requests, carried-out requests and merged people are records of the kinds `together`, `treq`, `tdone` and `tjoin`. They go to the person's other devices, but not into a backup file.
- What Lifora shared is a note on the device (`Prefs.note`), apart from the records.
- Tests: `TogetherTest` and `TogetherScreenTest`, with a pretend Google Drive and a pretend Lifora.

## How saving and syncing work

Every change is saved on the phone first (`Repo.change`). Screens read from the phone and never wait for the network. There is no account and no server: with Google connected, a copy goes to the person's own Google Drive, and
changes from their other phones come in the same way. How that works, and the setup it needs, is in [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md).

A `RecordRow` keeps `data` (what the user sees) and `base` (what is in Drive), so a merge knows which side changed a field. A record with fields this version does not know keeps them.
