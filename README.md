# Social Link

**A private, self-hosted relationship manager for families and small teams.**
Remember birthdays, keep in touch with the people who matter, log calls and meetings, plan events, and see how everyone you know is connected. Many people can use the same server, and each person's data stays separate.

![Today screen](docs/screenshots/today.png)

| Network graph | History |
|---|---|
| ![Network](docs/screenshots/network.png) | ![History](docs/screenshots/history.png) |

| Requests (reminders) | Calendar |
|---|---|
| ![Requests](docs/screenshots/requests.png) | ![Calendar](docs/screenshots/calendar.png) |

| Phone menu | Phone profile |
|---|---|
| <img src="docs/screenshots/phone-menu.png" width="260"> | <img src="docs/screenshots/phone-profile.png" width="260"> |

---

## Contents

1. [Features](#features)
2. [Quick start (try it on your computer)](#quick-start-try-it-on-your-computer)
3. [Deploy on your own server with Docker](#deploy-on-your-own-server-with-docker-recommended)
4. [Deploy on Vercel](#deploy-on-vercel)
5. [Phone app and notifications](#phone-app-and-notifications)
6. [Using Social Link](#using-social-link)
7. [Settings reference](#settings-reference)
8. [Backups and restore](#backups-and-restore)
9. [Updating](#updating)
10. [Security](#security)
11. [Project structure](#project-structure)
12. [API](#api)
13. [Development and tests](#development-and-tests)
14. [Troubleshooting](#troubleshooting)

---

## Features

**People**
- Contacts with photo, phone, email, city, work, birthday, anniversary, other special days, likes and dislikes, tags and notes.
- Quick forms: only the name is required. Every other detail is under **More details**, and you can add it any time.
- One-tap **Call**, **WhatsApp**, **Email** and **Logged a call** buttons on each profile.
- **Import contacts** from Google Contacts, iPhone or Android (vCard `.vcf` or CSV). People you already have are skipped.

**Keeping in touch**
- Set a "keep in touch every N days" goal for each person, or use the default for their category.
- **This week, catch up with**: the Today screen shows the 3 people you most need to call, with Call, Logged and Later buttons.
- **Requests**: due reminders, missed items, people to reconnect with, and upcoming dates, all in one list.

**History and events**
- Log calls, meetings, messages, visits and video calls, either as done or as **missed**.
- Plan events with people or with a whole circle. Repeating events (weekly, monthly or yearly) are supported.
- When an event's day has passed, the app asks **Did it happen?** Missed events and missed calls go to a **Missed** tab until you reschedule or dismiss them.

**Gifts and memories**
- **Gift ideas** for each person. You get a reminder two weeks before their birthday or anniversary.
- **Photo memories** on each person's timeline, with the date and a caption.

**Circles and network**
- **Circles** (groups) such as family, college friends or office team. Pick two circles to see who is in both.
- **Shared circles**: share a circle with another account, for example a family calendar. They see the members' names, photos and birthdays, and every event in that circle, and they can add and edit those events. They never see phone numbers, notes, history or anyone outside the circle.
- **Network graph**: people are grouped inside their circles, with photo or initial badges and curved links coloured by relationship type. Tap a person to highlight their connections. Zoom, pan and pinch are supported.

**Phone app**
- Install it on a phone like a normal app (PWA). It works full screen and keeps working briefly offline.
- **Push notifications**: one short summary each morning with birthdays, today's and tomorrow's events, gift ideas and events to confirm. On Mondays it also lists the 3 people to catch up with.

**Accounts and admin**
- Many users. The first account becomes the **admin**.
- The admin can create, disable, re-enable, reset passwords for, promote or delete accounts, and read an **audit log**.
- Sign-up can be `first` (only the first person signs up), `open` (anyone) or `closed` (admin adds people).
- Change password, or **sign out everywhere**.
- Export everything as JSON, restore from a backup, load sample data, or erase your data.

**Design**
- An original "night water" game-menu style: big page words, slanted rows, bold condensed type and animated water.
- Works on desktop, tablet and phone. On phones the menu opens from a ☰ button, and you swipe left or right to switch tabs or months.
- Keyboard shortcuts on desktop: `1`–`8` menu, `Q`/`E` tabs, `N` new contact, `L` log, `/` search, `↑`/`↓` move, `[`/`]` month, `Esc` close.

---

## Quick start (try it on your computer)

You need **Node.js 20 or newer** and **PostgreSQL 13 or newer**. Docker is the easiest way to get PostgreSQL.

```bash
git clone https://github.com/<your-account>/social-link.git
cd social-link
npm install

# start a throwaway PostgreSQL (skip if you already have one)
docker run -d --name sl-db -e POSTGRES_PASSWORD=dev -e POSTGRES_DB=social -p 5432:5432 postgres:17-alpine

# run the app (tables are created automatically)
DATABASE_URL=postgres://postgres:dev@localhost:5432/social npm start
```

Open http://localhost:3000. The first account you create becomes the admin. To try every screen, go to **Config › Data › Sample data**, which adds 60 example people.

On Windows PowerShell, set the variable like this:

```powershell
$env:DATABASE_URL="postgres://postgres:dev@localhost:5432/social"; npm start
```

---

## Deploy on your own server with Docker (recommended)

This runs four containers: the **app**, **PostgreSQL**, **Caddy** (automatic HTTPS certificates) and a **nightly backup** job.

**You need:** a Linux server or VPS (1 CPU and 1 GB RAM is plenty), a domain name, and ports 80 and 443 open.

1. **Point your domain at the server.** Add a DNS `A` record such as `social.yourdomain.com` that points to your server's public IP.

2. **Install Docker** (Ubuntu or Debian):
   ```bash
   curl -fsSL https://get.docker.com | sudo sh
   sudo usermod -aG docker $USER     # log out and back in afterwards
   ```

3. **Get the code:**
   ```bash
   git clone https://github.com/<your-account>/social-link.git
   cd social-link
   ```

4. **Create the settings file** with strong random secrets:
   ```bash
   cp .env.example .env
   sed -i "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$(openssl rand -hex 24)/" .env
   sed -i "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env
   nano .env                          # set DOMAIN=social.yourdomain.com
   chmod 600 .env
   ```

5. **Optional: turn on phone notifications.**
   ```bash
   npx web-push generate-vapid-keys   # copy the two keys into VAPID_PUBLIC_KEY and VAPID_PRIVATE_KEY in .env
   ```

6. **Start it:**
   ```bash
   docker compose up -d --build
   docker compose logs -f app         # wait for "Social Link listening on :3000", then press Ctrl+C
   ```

7. **Open `https://social.yourdomain.com`** and create the admin account straight away. Then add other people under **Config › Users**, or set `SIGNUP_MODE=open` so people can sign up themselves.

**Home network only (no domain):** see [DEPLOY.md](DEPLOY.md#home-network-only-no-domain). **Without Docker** (systemd plus your own PostgreSQL): see [DEPLOY.md](DEPLOY.md#without-docker).

Day-to-day commands:

```bash
docker compose ps                 # status
docker compose logs -f app        # live logs
docker compose restart app        # restart the app
docker compose down               # stop everything (data is kept)
```

---

## Deploy on Vercel

The same code runs on Vercel. Files in `public/` are served as static files, and `api/index.js` runs the API as a serverless function.

1. Import the repository in Vercel. Set **Framework preset** to *Other*, **Build command** to empty, **Install command** to `npm install` and **Output directory** to `public`. If Vercel detects the `Dockerfile` and tries to build a container, add `"framework": null` and `"installCommand": "npm install"` to `vercel.json`.
2. **Storage › Create Database › Neon (Postgres)**, then connect it to the project. This adds `DATABASE_URL`.
3. Add these environment variables (Production):

   | Name | Value |
   |---|---|
   | `JWT_SECRET` | 64 random characters (`openssl rand -hex 32`) |
   | `SIGNUP_MODE` | `first`, `open` or `closed` |
   | `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` | from `npx web-push generate-vapid-keys` (for notifications) |
   | `VAPID_SUBJECT` | your site address, for example `https://your-app.vercel.app` |
   | `CRON_SECRET` | random string (`openssl rand -hex 32`); protects the daily notification job |

4. Deploy from the dashboard, or with the CLI:
   ```bash
   npx vercel link
   npx vercel deploy --prod
   ```

`vercel.json` already declares a daily **Vercel Cron** job (`/api/cron/daily` at 03:30 UTC, about 9 AM in India) that sends the morning notifications. Tables are created automatically on the first request.

---

## Phone app and notifications

1. Open the site on your phone.
2. **Android (Chrome):** tap **Install app**, or go to **Config › General › Phone app & notifications › Install app**. **iPhone (Safari):** tap **Share › Add to Home Screen**.
3. Open the installed app, go to **Config › General › Phone app & notifications**, and tap **Turn on notifications**. Use **Send a test** to check that it works.

Each device gets **one summary a day**:
- birthdays, anniversaries and special days, using your reminder days (default 7, 3, 1 and 0 days before)
- events today and tomorrow
- gift ideas 7 days and 2 days before a birthday or anniversary
- events from yesterday that still need a "did it happen?" answer
- on Mondays, the 3 people to catch up with

You can switch the daily reminders and the Monday digest on or off in the same screen. On iPhone, notifications need iOS 16.4 or newer and only work from the installed app.

Self-hosted servers send the summary after `PUSH_HOUR` (default 8 AM) in each device's own time zone. On Vercel, the cron job sends it once a day.

---

## Using Social Link

| Screen | What you do there |
|---|---|
| **Today** | Counts, the next birthdays and dates (tap a card to flip it), the 3 people to catch up with this week, the next 14 days, and anything missed |
| **People** | Search, filter by category, and sort by name, by longest since you talked, or by next date. Tap a person to open their profile |
| **History** | Every call, meeting and past event, with tabs: All, Calls, Meetings, Events, Missed. Tap a row to see details and actions under it |
| **Circles** | Your groups. Edit, **Share**, or open a circle in the graph. Pick two cards to see who is in both. Circles shared with you appear at the top |
| **Network** | The relationship graph. Tap a person or a circle chip, search by name, or turn on **Names** |
| **Calendar** | Month view with birthdays, events and shared-circle events. Swipe or tap the side month numbers to change month |
| **Requests** | Due, Missed, Reconnect and Upcoming lists, with Done, Tomorrow, Reschedule, Called back and similar actions |
| **Config** | Phone app and notifications, reminder timing, account and password, data (import contacts, export, restore, sample data, erase), and admin tools |

**Profile buttons:** Call · WhatsApp · Email · Logged a call · Log… · Edit · Link (add a relationship) · + Event · + Memory. Below them you'll find the person's details, dates, gift ideas, memories, circles, connections, notes and timeline.

**Importing contacts**
- *Google Contacts:* contacts.google.com › Export › Google CSV or vCard.
- *iPhone:* Contacts app › Lists › long-press **All Contacts** › Export.
- *Android:* Contacts › Fix & manage › Export to file (`.vcf`).
- Then go to **Config › Data › Import contacts**, choose the file, tap **Check file**, then **Import**.

---

## Settings reference

All settings are environment variables. For Docker, put them in `.env`.

| Variable | Default | Meaning |
|---|---|---|
| `DATABASE_URL` | — | PostgreSQL connection string (required; Docker Compose builds it for you) |
| `JWT_SECRET` | — | 32 or more random characters that sign sign-in cookies (required in production) |
| `DOMAIN` | — | Docker only: your domain, used by Caddy for HTTPS |
| `POSTGRES_PASSWORD` | — | Docker only: password for the bundled database |
| `SIGNUP_MODE` | `first` | `first`, `open` or `closed` |
| `SESSION_DAYS` | `14` | How long a sign-in lasts |
| `VAPID_PUBLIC_KEY` / `VAPID_PRIVATE_KEY` | — | Turn on push notifications |
| `VAPID_SUBJECT` | — | Your site address or a `mailto:` contact |
| `PUSH_HOUR` | `8` | Self-hosted: local hour after which the morning summary is sent |
| `CRON_SECRET` | — | Vercel: protects `/api/cron/daily` |
| `COOKIE_SECURE` | `true` in production | Send cookies over HTTPS only (set `false` only for plain-http testing) |
| `ALLOWED_ORIGINS` | — | Extra allowed site addresses, comma separated |
| `TRUST_PROXY` | `1` | Number of reverse proxies in front of the app |
| `MAX_ITEMS_PER_USER` | `50000` | Storage cap per account |
| `BACKUP_KEEP_DAYS` | `14` | Docker: days of nightly backups to keep |
| `PORT` | `3000` | Port the app listens on |

---

## Backups and restore

- **Automatic (Docker):** the `backup` container writes a compressed database dump to `./backups/` every night at 02:30 and keeps `BACKUP_KEEP_DAYS` days.
- **Manual:** `docker compose exec backup sh /backup.sh once`
- **Restore:** `sh deploy/restore.sh backups/social-YYYYMMDD-HHMMSS.sql.gz`. It asks you to type YES, stops the app, replaces the database with the backup, then starts the app again.
- **Per person:** each user can download their own data as JSON from **Config › Data › Export a backup**, and load it again with **Restore a backup**.

Copy the `backups/` folder somewhere off the server too, for example to another disk or a cloud drive.

---

## Updating

```bash
cd social-link
git pull
docker compose up -d --build      # database changes are applied automatically at start-up
```

On Vercel, push to the connected branch or run `npx vercel deploy --prod`.

---

## Security

- Passwords are hashed with bcrypt (cost 12). Sessions are signed JWTs in an `httpOnly`, `SameSite=Lax` cookie that is `Secure` in production.
- **Sign out everywhere** and admin password resets end all existing sessions straight away.
- Rate limits: 20 sign-in attempts per 15 minutes, and 600 API calls per minute.
- CSRF protection: write requests must be JSON and come from the same site.
- A strict Content Security Policy (no inline scripts), HSTS, `X-Frame-Options: DENY` and `nosniff`.
- Every database query is scoped to the signed-in user. Shared circles expose only the fields listed above.
- Push endpoints are limited to real browser push services, so the server can't be used to call arbitrary URLs.
- The Docker app container runs as a non-root user with a read-only filesystem and no extra privileges.

More details and a checklist are in [SECURITY.md](SECURITY.md).

---

## Project structure

```
social-link/
├── public/                 Web app (plain HTML/CSS/JS, no build step)
│   ├── index.html          Layout and styles
│   ├── app.js              The whole front end
│   ├── sw.js               Service worker (offline shell, push notifications)
│   ├── manifest.webmanifest
│   └── icons/              App icons
├── server/
│   ├── app.js              Express app: auth, items, shares, push, admin routes
│   ├── db.js               PostgreSQL pool and schema (auto-migrates)
│   ├── notify.js           Daily reminder lines, digest and push sending
│   ├── index.js            Starts the server and the self-hosted daily timer
│   └── migrate.js          `npm run migrate`
├── api/index.js            Vercel serverless entry
├── deploy/                 Caddyfile, backup.sh, restore.sh
├── test/api.test.js        Integration tests
├── docker-compose.yml      app + db + caddy + backup
├── Dockerfile
├── vercel.json             Vercel config, security headers, daily cron
├── .env.example            Settings template
├── DEPLOY.md               Longer deployment guide
└── SECURITY.md             Security notes
```

**Data model:** one `items` table stores each user's records as JSON (`contact`, `group`, `rel`, `event`, `inter`, `gift`, `memory`, `rstate`, `kt`, `settings`), keyed by `(user_id, id)`. The other tables are `app_users`, `audit_log`, `shares` (shared circles) and `push_subs` (notification devices).

---

## API

All routes are under `/api`, use JSON, and need the session cookie unless noted.

| Method & path | Purpose |
|---|---|
| `GET /health` | Health check (no auth) |
| `GET /auth/config` | Whether sign-up is open (no auth) |
| `POST /auth/register` · `POST /auth/login` · `POST /auth/logout` | Accounts |
| `GET /auth/me` · `POST /auth/password` · `POST /auth/logout-all` | Current user |
| `GET /items` · `PUT /items/:id` · `DELETE /items/:id` | Your records |
| `POST /items/bulk` · `DELETE /items` | Import many records, or erase all |
| `GET /shares` · `POST /shares` · `DELETE /shares/:groupId/:memberId` | Share a circle, or stop sharing |
| `DELETE /shared/:ownerId/:groupId` | Leave a circle shared with you |
| `PUT` / `DELETE /shared/:ownerId/:groupId/events/:id` | Add, edit or delete an event in a shared circle |
| `GET /push/config` · `POST /push/subscribe` · `POST /push/unsubscribe` · `POST /push/test` | Notifications |
| `GET /cron/daily` | Daily notification job (`Authorization: Bearer $CRON_SECRET`) |
| `GET/POST/PATCH/DELETE /admin/users…` · `GET /admin/audit` | Admin only |

---

## Development and tests

```bash
npm install
DATABASE_URL=postgres://user:pass@localhost:5432/social npm start

# integration tests need an EMPTY throwaway database
TEST_DATABASE_URL=postgres://user:pass@localhost:5432/social_test npm test
```

The tests cover accounts, data isolation between users, admin rights, CSRF, shared-circle permissions, push subscription checks and the daily reminder logic.

---

## Troubleshooting

| Problem | Fix |
|---|---|
| "Could not start: JWT_SECRET must be at least 32 random characters" | Set `JWT_SECRET` in `.env` (`openssl rand -hex 32`) |
| Browser says the site is not secure, or no certificate | Check the DNS `A` record points to the server and ports 80 and 443 are open, then run `docker compose logs caddy` |
| Can't sign in over plain `http://` on a home network | Set `COOKIE_SECURE=false` (home network only) |
| "Cross-site request refused" | Add your site address to `ALLOWED_ORIGINS` |
| Notification button says "not set up" | Add `VAPID_PUBLIC_KEY` and `VAPID_PRIVATE_KEY`, then restart or redeploy |
| No notifications on iPhone | Install from Safari with **Add to Home Screen** (iOS 16.4 or newer), open the installed app, then turn notifications on |
| Vercel builds a Docker image instead | Add `"framework": null` and `"installCommand": "npm install"` to `vercel.json` |

---

## Licence and credits

Built for Suriya Constructions' own use. The artwork, icons, text and code are original. Fonts: Barlow and Barlow Condensed (SIL Open Font License), loaded from Google Fonts.
