# Shared format 1: Social Link and Lifora

Status: draft of 1 January 2027, for the prototype. Social Link Test uses it. Both apps must follow this file, and a change here is made for both at once.

Confirmed by the owner on 1 January 2027: money is changed only in Lifora, only Social Link rings for birthdays, and the shared folder is visible in Google Drive.

## The idea

- One visible folder in the person's own Google Drive, `Social Link and Lifora`, with two files: `from-social-link.json` and `from-lifora.json`.
- **Social Link writes only the first file. Lifora writes only the second.** Each reads the other's. So two apps never write the same file.
- **Each item has one home**, and only the home changes it. The other app shows it and may send a request.
- The files are a view made from each app's own data. Losing them loses nothing. They can be written again at any time.

| Item | Home |
| :-- | :-- |
| People (name, nickname, birthday), reminders, events | Social Link |
| Tasks with people, money owed | Lifora |

## Access

- Permission: `https://www.googleapis.com/auth/drive.file`, asked for when the person connects, not at the first sign-in. The hidden copy keeps its own permission, `drive.appdata`.
- The app where the person starts makes the folder and both files. The other file begins as an envelope with `"state": "new"`, and only then may an app write the other's file.
- The second app gets access on Google's file page: `trigger_onepick=true`, `prompt=consent`, `allow_multiple=true`, `file_ids=<both ids>`. Google allows no other scope in that request. Picking the folder is not enough.
- When fewer than both ids come back, the app says which file is missing and asks again.
- Both file ids are kept in the app's own synced data, so the person's other devices know them. Always replace a file's content, never make a new file: a new file has a new id, and the other app could not open it.
- **Disconnecting must not take back the permission at Google.** That counts for the whole Google project and would sign the person out of the app on every device.

## The file

UTF-8 JSON, at most 2 MB, media type `application/json`. `schema.json` checks it, and `examples/` has one of each.

| Field | Meaning |
| :-- | :-- |
| `format` | always `social-link-lifora` |
| `version` | `1`. Goes up only when an older app would misread the file |
| `app` | `social-link` or `lifora`: whose file it is |
| `pair` | random id of this connection, the same in both files |
| `state` | `new` (made, not yet written by its app), `on`, `off` (disconnected) |
| `basis` | running number of the app's own hidden copy this was made from |
| `written` | time in UTC, `2027-01-01T12:00:00Z`. Only for "last heard from" |
| `test` | `true` in files of the test versions, left out otherwise |
| `requests` | what this app asks the other to do |
| `answers` | what this app did with the other's requests |

Lists: Social Link has `people`, `reminders`, `events`, `joined`. Lifora has `tasks`, `owed`, `names`.

**A list that is missing means "not shared"** (its switch is off). **An empty list means "shared, and there is nothing".** An item that is no longer in a list is gone, and the other app stops showing it.

### Social Link's lists

- `people`: `id`, `name`, `nick`?, `birthday`?. A birthday is `1991-02-10`, or `--02-10` without a year. Social Link keeps unknown years as 1900 or 1896. Those never go into the file. Both apps show a birthday on 29 February on 1 March in other years.
- `joined`: `{ "from", "to" }` for two entries that were made one. Lifora moves its links from `from` to `to`. Kept for a year.
- `reminders`: `id`, `title`, `people`, `date`, `time`?, `done`. Done ones stay until 30 days after their date.
- `events`: `id`, `title`, `people`, `date`, `time`?, `place`?. From 30 days ago to 180 days ahead.
- Without a person, a reminder or event is left out. The user's own id `me` is never sent.

### Lifora's lists

- `tasks`: `id`, `title`, `people`, `date`?, `time`?, `done`, `tick`. Only tasks with at least one person. Done ones stay for 30 days. `tick` is false when Lifora has to ask something first, such as how a bill was paid. The other app then opens Lifora.
- `owed`: `id`, `name`, `person`? (Social Link's id, once matched), `balance`, `currency`, `due`?, `last` (at most 5 entries: `date`, `kind`, `amount`, `note`?).
- `names`: `{ "key", "name", "from" }`, people Lifora knows and that are not matched yet, for the matching page. `from` is `owed` or `trip`.
  The same name in Money owed and on trips is sent once, with the key from Money owed, and a match counts for all of them. Two entries in Money owed with the same name are sent as two.
  A match for someone who is only on a trip is kept at the trip member in Lifora. Social Link shows nothing for it, because trips are not shared.
- **Amounts are text with a point and no currency sign**, such as `"500"` or `"-12.50"`. Plus means they owe the user. They are in Lifora's main currency, a three-letter code.
- `kind` is `lent`, `repaid`, `borrowed` or `paid`, as in Lifora.

### Never in the files

Phone numbers, emails, addresses, notes about a person, photos, call logs, hidden tasks, tasks without a person, accounts, budgets, and sample data (except in test builds).

## Requests

A tick in the other app, or a match, is a request: `{ "id", "at", "do", "of", ... }`.

| `do` | Sent by | `of` | Also |
| :-- | :-- | :-- | :-- |
| `tick`, `untick` | both | a task or reminder | `date`: the date the person saw, or `""` |
| `match`, `unmatch` | Social Link | a `names` key | `person` |

1. The sender saves the request in its **own synced data**, shows the result at once, and puts it into its file.
2. The home reads it, checks it, changes its own data, and adds an answer: `{ "id", "ok", "why"? }`.
3. The sender sees the answer, drops the request, and from then on shows what the home says.
4. The home drops the answer when the request is gone from the other file.

- **Only once:** the home keeps the ids of carried-out requests in its own synced data for 90 days, and answers a known id again without doing it again.
- **Two devices of the home** may do the same request at the same moment. What they add gets an id made from the request's id, so the merge keeps one.
- **Order:** by `at`, then `id`.
- **Repeating tasks:** when the `date` of a `tick` is not the task's present date, the answer is `ok: false, why: "moved"`, so a late tick never finishes the next time.
- **`untick` names the date that was ticked**, also when a repeating task has moved on since. The home takes it back when that was the last time done. Otherwise the answer is `moved`.
- A match for a name that already belongs to someone else in Lifora changes nothing: `taken`.
- Other `why` values: `gone`, `ask` (must be opened in the home, for example to untick a paid bill), `off` (not shared), `unknown` (this version does not know the request). The sender then takes back what it showed, and says so in one short line.
- Undo before an answer takes the request away. Undo after it sends `untick`.
- Ticking something that is already done is `ok: true`.

## Writing

Every device of an app may write that app's file. So that an old phone does not put old data there:

1. Sync the app's own hidden copy first. Write only when that worked and nothing is waiting.
2. Read the file. When its `basis` is higher than that of the newest hidden copy this device knows, sync again. When the hidden copy really is at a lower number, because it was restored, write anyway.
3. Write only when something other than `basis` and `written` changed. Otherwise two devices would write for ever.
4. Write the whole file.
5. Never write more than the limits below allow. When a file would be over 2 MB, Lifora drops notes, then the older entries in `last`. Social Link drops places, then events that are over.

When: about 3 seconds after a change, on opening the app, and before jumping to the other app. Read: on opening, every one or two minutes while open, and with the background sync.

Without Google Drive, or offline, requests and changes wait in the app's own data.

## Reading

Anything in the other file is data from outside. Check it like a file from a stranger.

- Not readable, too large, wrong `format`, `app`, `pair` or `test`: keep what was there before, and say that the connection has a problem. Never take it for an empty list.
- A list with more than its limit makes the whole file unreadable. A cut list would look as if the rest had been deleted. In `last`, only the first 5 are read.
- `version` higher than known: keep what was there, and ask for an update of this app.
- Unknown fields, kinds and lists are ignored. An item that fails the check is left out, the others stay.
- Limits: 5,000 people, 2,000 of each other list, 200 characters for a name or title, 120 for an id.
- Text is shown as text, never as a link or as formatting.
- What came from the other app is kept apart from the app's own records, and never goes into its Google Calendar or its backup file.

## Matching people

- An exact match is the same name without regard to capitals, accents and extra spaces, and it is the only one with that name on both sides. It is offered ticked, and the person confirms.
- Everything else is asked. Nothing is matched or added silently.
- Matches stay in Lifora after a disconnect, unless the person asks there to remove them. Social Link's ids do not change, so they count again after connecting again.
- A match is saved in Lifora, at the person in Money owed (`person`) or in the task (`people`).
- When a person is no longer in `people`, Lifora keeps the last name it saw and takes the link away.

## Links between the apps

| Link | Opens |
| :-- | :-- |
| `sociallink://open/person/<id>` | a person. Exists on iPhone and computers, new on Android |
| `lifora://open?action=connect&files=<id>,<id>` | Lifora's connect page. New |
| `sociallink://open/connect?files=<id>,<id>` | Social Link's connect page. New |
| `lifora://open?action=task&person=<id>` | a new task with that person. `person` is new |
| `lifora://open?tab=money&focus=<owed id>` | that person's money. Works today on Android and iPhone |

Lifora for computers does not answer links yet. The two ids in `files` may come in any order: the field `app` in each file says whose it is.
Any app can send such a link, so a link only opens a page. It never connects, ticks or saves by itself.

The test versions use their own beginnings, see below.

## Reminders

The home rings, the other app only shows. In the first version Lifora never rings for a birthday, reminder or event from Social Link, and Social Link never rings for a task.

## Normal versions

| | Social Link | Lifora |
| :-- | :-- | :-- |
| Links start with, on every system | `sociallink://` | `lifora://` |
| Google project | its own | its own |

The shared folder is called `Social Link and Lifora`. Both files leave `test` out.

## Test versions

The test versions are installed beside the normal apps, so that nobody's real data is touched while trying something out.

| | Social Link Test | Lifora Test |
| :-- | :-- | :-- |
| Android app id | `io.github.vedarathna.sociallink.test` | `com.lifora.app.lab` |
| iPhone bundle id | `io.github.vedarathna.sociallink.test` | chosen by Lifora |
| Name on Windows, Mac and Linux | `Social Link Test` | chosen by Lifora |
| Links start with, on every system | `sociallink-test://` | `lifora-test://` |
| Google project | `Social Link Test` | `Lifora Test` |

- **Each test version has a Google project of its own.** A project has one hidden folder for all its apps. In the real project, the test version would open and change the person's real data.
- The shared folder is called `Social Link and Lifora (test)`, and both files have `"test": true`. A normal version refuses such a file, and a test version refuses one without it.
- Name and icon show that it is the test version. It is never offered as an update, and never published as a normal release. When it is published, it is marked as a pre-release.

## Disconnecting

1. The app sets `state` to `off`, removes all lists and requests, and writes its file.
2. It asks whether to remove what came from the other app. Its own records stay in any case, and so do people the user added.
3. The other app sees `off` and stops too, with one line to the user.
4. Connecting again makes a new folder, new files and a new `pair`. The old files stay, without lists, and the person may delete them. Matches that still fit are offered again.

A missing or deleted file is not a disconnect: the app keeps what it has, shows a problem, and offers to connect again.
