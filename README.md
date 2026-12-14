<div align="center">

<img src="docs/screenshots/banner.png" alt="Social Link" width="100%">

<br>

**A private, self-hosted relationship manager for families and small teams.**<br>
Remember birthdays, keep in touch, log calls and meetings, plan events, and see how everyone you know is connected.

<br>

![Node.js](https://img.shields.io/badge/Node.js-20%2B-339933?logo=nodedotjs&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-13%2B-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Vercel](https://img.shields.io/badge/Vercel-ready-000000?logo=vercel&logoColor=white)
![PWA](https://img.shields.io/badge/PWA-installable-5A0FC8?logo=pwa&logoColor=white)
![No build step](https://img.shields.io/badge/front%20end-no%20build%20step-3FD8FF)

[**Features**](#-features) · [**Screenshots**](#-screenshots) · [**Quick start**](#-quick-start-try-it-on-your-computer) · [**Deploy with Docker**](#-deploy-on-your-own-server-with-docker-recommended) · [**Deploy on Vercel**](#-deploy-on-vercel) · [**Phone app**](#-phone-app-and-notifications) · [**FAQ**](#-troubleshooting)

</div>

<br>

<img src="docs/screenshots/today.jpg" alt="Today screen" width="100%">

---

## ✨ Features

<table>
<tr>
<td width="50%" valign="top">

### 👥 People
- Photo, phone, email, city, work, birthday, anniversary, special days, likes, tags and notes
- **Quick add:** only the name is required, and everything else can wait under *More details*
- One-tap **Call**, **WhatsApp**, **Email** and **Logged a call**
- **Several categories per person**, such as *Close* and *College* at once
- **Import contacts** from Google, iPhone or Android (`.vcf` or CSV), or your own spreadsheet, with duplicates skipped

</td>
<td width="50%" valign="top">

### 🔔 Keeping in touch
- A "keep in touch every *N* days" goal for each person
- **This week, catch up with**: the 3 people you most need to call
- **Requests**: Due, Missed, Reconnect and Upcoming in one place
- Morning **push notifications** on your phone

</td>
</tr>
<tr>
<td valign="top">

### 📅 History and events
- Log calls, meetings, messages, visits and video calls, as done or **missed**
- Events with people or a whole circle, which can repeat weekly, monthly or yearly
- **"Did it happen?"** after the day passes, and a **Missed** tab to reschedule or dismiss

</td>
<td valign="top">

### 🎁 Gifts and memories
- **Gift ideas** for each person, with a reminder 2 weeks before their birthday.
- **Photo memories** on each person's timeline.

</td>
</tr>
<tr>
<td valign="top">

### 🕸️ Circles and network
- Circles such as family, college or office; pick two to see who is in both
- **Shared circles**: a shared family calendar between accounts
- **Network graph** grouped by circle. Tap anyone to light up their connections

</td>
<td valign="top">

### 🔐 Accounts and admin
- Many users, each with fully separate data
- The admin can create, disable, reset, promote or delete accounts, and read an **audit log**
- Export to JSON, restore, sample data, erase
- Works on desktop, tablet and phone. On a phone you get a ☰ menu and swipe between tabs

</td>
</tr>
</table>

---

## 📸 Screenshots

<table>
<tr>
<td width="50%"><b>Network: people grouped by circle</b><br><img src="docs/screenshots/network.jpg" alt="Network graph"></td>
<td width="50%"><b>People and profile</b><br><img src="docs/screenshots/profile.jpg" alt="Profile"></td>
</tr>
<tr>
<td><b>Requests: reminders in one list</b><br><img src="docs/screenshots/requests.jpg" alt="Requests"></td>
<td><b>Calendar</b><br><img src="docs/screenshots/calendar.jpg" alt="Calendar"></td>
</tr>
<tr>
<td><b>History with inline details</b><br><img src="docs/screenshots/history.jpg" alt="History"></td>
<td><b>Circles</b><br><img src="docs/screenshots/circles.jpg" alt="Circles"></td>
</tr>
</table>

<div align="center">
<b>On the phone</b><br>
<img src="docs/screenshots/phone.jpg" alt="Phone screens" width="100%">
</div>

---

## 🚀 Quick start (try it on your computer)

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

## 🐳 Deploy on your own server with Docker (recommended)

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

## ▲ Deploy on Vercel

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

## 📱 Phone app and notifications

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

## 🧭 Using Social Link

| Screen | What you do there |
|---|---|
| **Today** | Counts, the next birthdays and dates (tap a card to flip it), the 3 people to catch up with this week, the next 14 days, and anything missed |
| **People** | Search, filter by category (a person in two categories shows up under both), and sort by name, by longest since you talked, or by next date. Tap a person to open their profile |
| **History** | Every call, meeting and past event, with tabs: All, Calls, Meetings, Events, Missed. Tap a row to see details and actions under it |
| **Circles** | Your groups. Edit, **Share**, or open a circle in the graph. Pick two cards to see who is in both. Circles shared with you appear at the top |
| **Network** | The relationship graph. Tap a person or a circle chip, search by name, or turn on **Names** |
| **Calendar** | Month view with birthdays, events and shared-circle events. Swipe or tap the side month numbers to change month |
| **Requests** | Due, Missed, Reconnect and Upcoming lists, with Done, Tomorrow, Reschedule, Called back and similar actions |
| **Config** | Phone app and notifications, reminder timing, account and password, data (import contacts, export, restore, sample data, erase), and admin tools |

**Profile buttons:** Call · WhatsApp · Email · Logged a call · Log… · Edit · Link (add a relationship) · + Event · + Memory. Below them you'll find the person's details, dates, gift ideas, memories, circles, connections, notes and timeline.

**Background music:** a vinyl disc at the top right spins while music plays. On a computer, click the disc to play or pause. Next to it are the song name (click it to pick your own song file), mute (or press **M**) and a volume slider that changes loudness evenly. On phones and tablets, tap the disc to open the controls, and tap anywhere else to close them. A site owner can set a default song by putting an audio file and a `default.json` (`{"file":"song.mp3","title":"Song name"}`) in `public/music/`. That folder is ignored by git, so songs never end up in the repository. A song you pick yourself is saved only in that browser. Browsers start sound only after your first click or key press.

**Importing contacts**
- *Google Contacts:* contacts.google.com › Export › Google CSV or vCard.
- *iPhone:* Contacts app › Lists › long-press **All Contacts** › Export.
- *Android:* Contacts › Fix & manage › Export to file (`.vcf`).
- Then go to **Config › Data › Import contacts**, choose the file, tap **Check file**, then **Import**.

**Importing from your own spreadsheet (CSV)**

Make a sheet in Excel or Google Sheets and save it as **CSV UTF-8**. The first row holds the column names. Only `name` is needed; leave out any column you don't use, in any order. Download [`sample-contacts.csv`](public/sample-contacts.csv) to start from (it is also under **Config › Data › Import contacts › CSV format and a sample file**).

| Column | Example | Notes |
|---|---|---|
| `name` | Arun Kumar | Required. Or use `first name` and `last name` columns |
| `nickname` | Arun | |
| `categories` | `close;college` | One or more of `family`, `close`, `friend`, `college`, `school`, `office`, `mentor`, `known`. Put a **semicolon** between several. The first one sets the person's colour |
| `phone` | +91 90000 00001 | |
| `email` | arun@example.com | |
| `birthday` | 1986-03-14 | `YYYY-MM-DD` is safest. `25/12/1986` is read as day/month/year. `--06-25` means the year is unknown |
| `anniversary` | 2010-05-21 | Same formats as birthday |
| `city` | Chennai | Current city |
| `hometown` | Madurai | |
| `work` | Software lead | |
| `education` | Anna University 2008 | |
| `tags` | `"cricket, hostel"` | Comma separated, inside quotes |
| `likes` · `dislikes` | Filter coffee | |
| `keep_in_touch_days` | 15 | `0` turns reminders off; empty uses the category default |
| `notes` | Room-mate in first year | |

```csv
name,nickname,categories,phone,birthday,city
Arun Kumar,Arun,close;college,+91 90000 00001,1986-03-14,Chennai
Selvi Murugan,Selvi akka,family,+91 90000 00002,1975-08-02,Madurai
Vijay Anand,,,+91 90000 00006,,Chennai
```

Rows with no category get the one you pick on the import screen. People whose name or phone number is already in your list are skipped. Google Contacts exports work too, and a Google label with the same name as a category (for example *Family*) is picked up.

---

## ⚙️ Settings reference

<details>
<summary><b>Show all environment variables</b></summary>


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

</details>

---

## 💾 Backups and restore

- **Automatic (Docker):** the `backup` container writes a compressed database dump to `./backups/` every night at 02:30 and keeps `BACKUP_KEEP_DAYS` days.
- **Manual:** `docker compose exec backup sh /backup.sh once`
- **Restore:** `sh deploy/restore.sh backups/social-YYYYMMDD-HHMMSS.sql.gz`. It asks you to type YES, stops the app, replaces the database with the backup, then starts the app again.
- **Per person:** each user can download their own data as JSON from **Config › Data › Export a backup**, and load it again with **Restore a backup**.

Copy the `backups/` folder somewhere off the server too, for example to another disk or a cloud drive.

---

## 🔄 Updating

```bash
cd social-link
git pull
docker compose up -d --build      # database changes are applied automatically at start-up
```

On Vercel, push to the connected branch or run `npx vercel deploy --prod`.

---

## 🛡️ Security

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

## 🗂️ Project structure

<details>
<summary><b>Show folders and data model</b></summary>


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

</details>

---

## 🔌 API

<details>
<summary><b>Show all API routes</b></summary>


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

</details>

---

## 🧪 Development and tests

```bash
npm install
DATABASE_URL=postgres://user:pass@localhost:5432/social npm start

# integration tests need an EMPTY throwaway database
TEST_DATABASE_URL=postgres://user:pass@localhost:5432/social_test npm test
```

The tests cover accounts, data isolation between users, admin rights, CSRF, shared-circle permissions, push subscription checks and the daily reminder logic.

---

## ❓ Troubleshooting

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

## 📄 Licence and credits

The artwork, icons, text and code are original. Fonts: Barlow and Barlow Condensed (SIL Open Font License), loaded from Google Fonts.
