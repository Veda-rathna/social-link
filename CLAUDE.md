# Social Link

A personal contact app for Android, Windows, Linux, Mac and iPhone, in Kotlin and Compose Multiplatform.

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before changing code, and [docs/BUILD.md](docs/BUILD.md) before building
or testing. If `HANDOVER.md` is here, it says what is done, what is next, and what to watch out for.

## The owner's decisions

These win over any skill in `.claude/skills/`. Ask before changing one.

- No server, no online database and no account. Data stays on the device, with an optional copy in the person's own Google Drive.
- No AI features, news or social feeds.
- The look is "Colour blocks": each group of people has its own colour, and large numbers show the days since a talk. Uncluttered, for everyday use, no gimmicks. Photos are optional and sit at the end of a row.
- The app stands alone. Do not link to or mention a website in the app or the README.
- New screens and texts go in `shared/`. Add to the sample data with each new feature.
- The phone layout must not change when the large-window layout does.

## Working here

- Use English only, in simple words.
- This repository is public. Keep the signing key, Google keys, company names and personal details out of it.
- Do not use an Android emulator. Use the unit and screen tests, and say what is untested.
- Test the iPhone in full only before a release or when iPhone code changes, see docs/BUILD.md.
- Merging and publishing each need the owner's clear yes.

Where the skills come from: [.claude/skills/README.md](.claude/skills/README.md).
