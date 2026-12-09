# Security review

Reviewed on 9 December 2026 before the first multi-user release.

## What protects the data

| Area | How it is handled |
|---|---|
| Passwords | bcrypt, cost 12. Minimum 8 characters. Never logged or returned by the API. |
| Sign-in | Signed token (HS256) in an `HttpOnly`, `SameSite=Lax`, `Secure` cookie, so page scripts cannot read it. Lasts `SESSION_DAYS`. |
| Sign out everywhere | Each account has a token version. Changing a password, "Sign out everywhere", or an admin disabling or resetting the account ends every old sign-in at once. |
| Guessing passwords | 20 sign-in attempts per 15 minutes per IP. Wrong email and wrong password take the same time and give the same message. Failed sign-ins go to the audit log. |
| Cross-site requests (CSRF) | `SameSite=Lax` cookie, plus every write must send JSON, plus the `Origin` header must match the site. |
| Data separation | Every database query is filtered by the signed-in user's id on the server. Tested: one user cannot read another's records. |
| Script injection (XSS) | All user text is escaped before display. Content-Security-Policy allows scripts only from the site itself (no inline scripts). Photos must be image data URLs. |
| Input limits | Item ids are checked against a safe pattern, item kinds against a fixed list, 256 KB per record, 4 MB per request, 50,000 records per user, 600 API requests per minute per IP. |
| Admin actions | Only admins reach `/api/admin`. Admins cannot disable, demote or delete themselves. Every admin action is audited. |
| Database | Parameterised queries only. In Docker, Postgres sits on an internal network with no ports published. |
| Container | Runs as a non-root user, read-only file system, all Linux capabilities dropped, `no-new-privileges`. |
| Transport | Caddy gets and renews HTTPS certificates automatically; HSTS is on. |
| Headers | `helmet`: CSP, `frame-ancestors 'none'`, `nosniff`, `no-referrer`, etc. |

## Fixed during this review

* Server now refuses to start in production without a strong `JWT_SECRET`.
* Admin routes reject malformed user ids instead of erroring.
* HTTPS upgrade and HSTS headers are only sent when the site runs on HTTPS, so a plain-http home test does not break.
* Colours and photos stored in records are validated before they are placed in the page.

## Things to know (accepted risks)

* **Signing out on one device** deletes that device's cookie. If someone copied the cookie before that, use **Sign out everywhere** or change the password.
* **Data is not encrypted inside the database.** Anyone with access to the server's disk or the backups can read it. Protect the server login, keep `.env` at `chmod 600`, and store off-site backups encrypted.
* **No email-based password reset** (no mail server needed). The admin resets passwords in Config › Users.
* **No two-factor sign-in yet.** Use strong, unique passwords. Planned.
* Fonts load from Google Fonts. To avoid that, download Barlow and Barlow Condensed into `public/` and change the `<link>` in `index.html`.

## Your checklist after installing

1. Create the admin account immediately after the first start.
2. Keep `SIGNUP_MODE=first` (or `closed`) unless you really want public sign-up.
3. `chmod 600 .env`; never share `JWT_SECRET` or `POSTGRES_PASSWORD`.
4. Keep the server updated (`sudo apt update && sudo apt upgrade`) and allow only ports 22, 80 and 443 in the firewall (`sudo ufw allow OpenSSH && sudo ufw allow 80,443/tcp && sudo ufw enable`).
5. Copy backups off the server and test a restore.
6. Look at Config › Users › Audit log now and then for unexpected sign-in failures.
