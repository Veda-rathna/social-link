# Deploying Social Link

## A. Your own server with Docker (recommended)

**You need:** a Linux server or VPS (1 CPU, 1 GB RAM is plenty), a domain name, and ports 80 and 443 open.

1. **Point your domain at the server.** In your domain's DNS, add an `A` record such as `social.yourdomain.com` → your server's public IP. Wait until `ping social.yourdomain.com` shows that IP.

2. **Install Docker** (Ubuntu/Debian):
   ```bash
   curl -fsSL https://get.docker.com | sudo sh
   sudo usermod -aG docker $USER   # then log out and back in
   ```

3. **Copy this folder to the server**, for example with `scp -r social-link user@server:~/` or `git clone`.

4. **Create the settings file:**
   ```bash
   cd ~/social-link
   cp .env.example .env
   sed -i "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$(openssl rand -hex 24)/" .env
   sed -i "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env
   nano .env        # set DOMAIN=social.yourdomain.com
   chmod 600 .env
   ```

5. **Start it:**
   ```bash
   docker compose up -d --build
   docker compose logs -f app      # wait for "Social Link listening on :3000", then Ctrl+C
   ```

6. **Open `https://social.yourdomain.com`** and create the admin account straight away (the first account becomes admin). Then add other people under **Config › Users**.

### Day-to-day

| Task | Command |
|---|---|
| See status | `docker compose ps` |
| View logs | `docker compose logs -f app` |
| Update after copying new code | `docker compose up -d --build` |
| Stop / start | `docker compose stop` / `docker compose start` |
| Back up right now | `docker compose exec backup sh /backup.sh once` |
| Restore a backup | `sh deploy/restore.sh backups/social-YYYYMMDD-HHMMSS.sql.gz` |

### Backups

* The `backup` service saves a compressed copy of the database into `./backups/` at start-up and every night at 02:30 (server time), and deletes copies older than `BACKUP_KEEP_DAYS` (default 14).
* **Copy `./backups/` off the server** regularly (another disk, another machine or cloud storage). A backup on the same disk does not survive a disk failure. Example nightly cron on another machine: `rsync -a user@server:~/social-link/backups/ ~/social-link-backups/`.
* Test a restore once on a spare machine so you know it works.
* Users can also download their own data under **Config › Data › Export a backup**.

### Home network only (no domain)

To try it on a home network without a domain, run just the app and database:
```bash
docker compose up -d db
docker compose run -d --service-ports -e COOKIE_SECURE=false -e ALLOWED_ORIGINS= -p 3000:3000 app
```
Then open `http://<server-ip>:3000`. Do **not** expose this plain-http setup to the internet: passwords would travel unencrypted.

### Without Docker

Install Node.js 20+ and PostgreSQL 14+, create a database and user, then:
```bash
npm ci --omit=dev
export NODE_ENV=production DATABASE_URL=postgres://social:PASS@localhost:5432/social JWT_SECRET=$(openssl rand -hex 32)
npm start
```
Put Caddy or nginx in front for HTTPS and keep `TRUST_PROXY=1`. Use a systemd service or pm2 to keep it running.

## B. Vercel (for trying it out)

The same code runs on Vercel: `public/` is served as static files and `api/index.js` runs the API.

1. In the Vercel project, open **Storage → Create Database → Neon (Postgres)** and connect it to the project. This adds `DATABASE_URL`.
2. Add an environment variable `JWT_SECRET` with 64 random characters (`openssl rand -hex 32`).
3. Optional: `SIGNUP_MODE` (`first`, `open` or `closed`).
4. Optional, for phone notifications: run `npx web-push generate-vapid-keys` and add `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` and `VAPID_SUBJECT` (your site address, e.g. `https://social-link.example.vercel.app`). Add `CRON_SECRET` (`openssl rand -hex 32`); Vercel Cron then calls `/api/cron/daily` once a day (03:30 UTC, about 9 AM in India) as set in `vercel.json`.
5. Deploy: `npx vercel deploy --prod`.

Tables are created automatically on the first request.

## Settings reference

| Variable | Default | Meaning |
|---|---|---|
| `DATABASE_URL` | — | PostgreSQL connection string (required) |
| `JWT_SECRET` | — | 32+ random characters; signs sign-in cookies (required in production) |
| `SIGNUP_MODE` | `first` | `first`, `open` or `closed` |
| `SESSION_DAYS` | `14` | How long a sign-in lasts |
| `COOKIE_SECURE` | `true` in production | Send cookies over HTTPS only |
| `ALLOWED_ORIGINS` | — | Extra allowed site addresses, comma separated |
| `TRUST_PROXY` | `1` | Number of reverse proxies in front of the app |
| `MAX_ITEMS_PER_USER` | `50000` | Storage cap per account |
| `PORT` | `3000` | Port the app listens on |
| `VAPID_PUBLIC_KEY` / `VAPID_PRIVATE_KEY` | — | Turn on phone/browser notifications (`npx web-push generate-vapid-keys`) |
| `VAPID_SUBJECT` | — | Your site address or `mailto:` contact, sent to push services |
| `PUSH_HOUR` | `8` | Self-hosted: local hour after which each device gets its morning summary |
| `CRON_SECRET` | — | Vercel only: protects the daily notification job |

## Phone app and notifications

Open the site on a phone and choose **Install app** (Android/Chrome) or **Share › Add to Home Screen** (iPhone). Then go to **Config › General › Phone app & notifications** and turn notifications on. Each device gets one short summary a day: birthdays and anniversaries, today's and tomorrow's events, gift ideas two weeks and two days before a birthday, events that need confirming, and on Mondays the three people to catch up with. On iPhone, notifications work only from the installed app (iOS 16.4 or newer).

## Shared circles

The owner of a circle can share it with another account on the same server (Circles › SHARE). The other person sees the circle's name, its members' names, photos and birthdays, and all events in that circle, and can add or edit events (a shared family calendar). They never see phone numbers, notes, history or anyone outside the circle. Either side can stop sharing at any time.
