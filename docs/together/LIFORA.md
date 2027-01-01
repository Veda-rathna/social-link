# Brief for the Lifora side

Paste this into the Lifora project. It needs nothing else.

---

Build the Lifora side of using Lifora and Social Link together, as a **test version only**.

**Goal.** Lifora and Social Link (a personal contact app, https://github.com/Veda-rathna/social-link) stay two independent apps. When someone has both and says yes in both, they share people, birthdays, tasks and money owed through two small files in that person's own Google Drive. There is no server. Until someone connects, Lifora looks and works exactly as today, apart from one option to connect.

**Read first.** The exact file format, with all rules, a schema, examples and a simulation:
https://github.com/Veda-rathna/social-link/tree/claude/project-thread-amsyra/docs/together
`FORMAT.md` there is the contract. Social Link is being built against the same file. Do not change it alone: if something in it does not fit Lifora, stop and report it.

**Decided by the owner**
- Money is changed only in Lifora. Social Link shows it, with a button that opens that person's money in Lifora.
- Only Social Link rings for birthdays and its reminders. Lifora shows them silently.
- The shared folder is visible in Google Drive.
- A test version, not a normal build.

**What to build**
1. **Connect page** in Settings, and an offer in the first questions. It says what is shared, has a switch each for people, tasks and money, and Allow. It handles both orders: Lifora makes the folder and files when the person starts here, or opens Google's file page for the two files when Social Link made them.
2. **People field in the task form**, with Social Link's people to choose from. It is there only while connected.
3. **Money owed**: choosing one of Social Link's people for a new entry, and a match kept at the person.
4. **Birthdays, reminders and events** from Social Link in Home and the calendar, marked as coming from Social Link. A reminder can be ticked. Tapping a birthday offers a task and "Open in Social Link".
5. **Writing `from-lifora.json`** and carrying out the requests from Social Link, by the rules in `FORMAT.md`.
6. **Links**: `action=connect`, `person` for a new task, and `tab=money&focus=`. The test version uses `lifora-test://`.
7. **Disconnect**, which asks whether to remove what came from Social Link, and never takes back the permission at Google.

**Test version**
- Use the existing lab build, "Lifora Test", `com.lifora.app.lab`, with its own icon, beside the normal app. Android first.
- **Use the Google project `Lifora Test`, never Lifora's real one.** A project has one hidden Drive folder for all its apps, so a test version in the real project would change the person's real data.
- The shared folder is `Social Link and Lifora (test)`, and both files have `"test": true`.
- Never publish it as a normal release, and never offer it as an update.

**Order.** The format may still change a little after a test with real Google accounts, which the owner runs first. Until then build against a pretend Drive. Open a draft pull request and agree it with theiyappan, who also works in this repository. Merging and publishing each need the owner's clear yes. Hidden tasks must never reach the file: cover that with a test, and the "only once" rule for requests too.
