import express from 'express';
import helmet from 'helmet';
import cookieParser from 'cookie-parser';
import rateLimit from 'express-rate-limit';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { q, migrate, audit, getPool } from './db.js';
import { pushReady, publicKey, validSubscription, validTz, sendToSub, runDaily } from './notify.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PUBLIC_DIR = path.join(__dirname, '..', 'public');

const COOKIE = 'sl_session';
const SESSION_DAYS = Number(process.env.SESSION_DAYS || 14);
const MAX_ITEM_BYTES = 256 * 1024;
const MAX_ITEMS_PER_USER = Number(process.env.MAX_ITEMS_PER_USER || 50000);
const KINDS = new Set(['contact', 'group', 'rel', 'event', 'inter', 'rstate', 'kt', 'settings', 'gift', 'memory']);
const ID_RE = /^[A-Za-z0-9_|:.\-]{1,160}$/;
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,}$/;
// signup: "first" = only the very first account may self-register (it becomes admin); "open" = anyone; "closed" = nobody
const SIGNUP_MODE = (process.env.SIGNUP_MODE || 'first').toLowerCase();
const DUMMY_HASH = bcrypt.hashSync('timing-equaliser-not-a-password', 10);

function secret() {
  const s = process.env.JWT_SECRET || '';
  if (s.length < 32) {
    if (process.env.NODE_ENV === 'production') throw new Error('JWT_SECRET must be set to at least 32 random characters');
    return 'dev-only-secret-change-me-dev-only-secret';
  }
  return s;
}
const cookieSecure = () => (process.env.COOKIE_SECURE ? process.env.COOKIE_SECURE !== 'false' : process.env.NODE_ENV === 'production');
const ipOf = (req) => req.ip || req.headers['x-forwarded-for'] || '';
const publicUser = (u) => ({ id: u.id, email: u.email, name: u.name, role: u.role, disabled: u.disabled, createdAt: u.created_at, lastLoginAt: u.last_login_at });

function setSession(res, user) {
  const token = jwt.sign({ sub: user.id, v: user.token_version }, secret(), { expiresIn: `${SESSION_DAYS}d`, algorithm: 'HS256' });
  res.cookie(COOKIE, token, { httpOnly: true, sameSite: 'lax', secure: cookieSecure(), maxAge: SESSION_DAYS * 864e5, path: '/' });
}
const clearSession = (res) => res.clearCookie(COOKIE, { httpOnly: true, sameSite: 'lax', secure: cookieSecure(), path: '/' });

const wrap = (fn) => (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);

async function auth(req, res, next) {
  const token = req.cookies?.[COOKIE];
  if (!token) return res.status(401).json({ error: 'Not signed in' });
  let claims;
  try { claims = jwt.verify(token, secret(), { algorithms: ['HS256'] }); } catch { clearSession(res); return res.status(401).json({ error: 'Session expired' }); }
  const { rows } = await q('SELECT * FROM app_users WHERE id=$1', [claims.sub]);
  const u = rows[0];
  if (!u || u.disabled || u.token_version !== claims.v) { clearSession(res); return res.status(401).json({ error: 'Session ended' }); }
  req.user = u;
  next();
}
const adminOnly = (req, res, next) => {
  if (req.user?.role !== 'admin') return res.status(403).json({ error: 'Admins only' });
  if (req.params.id !== undefined && !UUID_RE.test(req.params.id)) return res.status(404).json({ error: 'No such user' });
  next();
};

function checkPassword(p) {
  if (typeof p !== 'string' || p.length < 8) return 'Password must be at least 8 characters';
  if (p.length > 200) return 'Password is too long';
  return null;
}
function cleanItem(raw) {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return 'Item must be an object';
  if (typeof raw.id !== 'string' || !ID_RE.test(raw.id)) return 'Bad item id';
  if (!KINDS.has(raw.kind)) return 'Unknown item kind';
  if (Buffer.byteLength(JSON.stringify(raw)) > MAX_ITEM_BYTES) return 'Item is too large';
  return null;
}

export function createApp() {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', Number(process.env.TRUST_PROXY ?? 1));

  app.use(helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'self'"],
        scriptSrc: ["'self'"],
        styleSrc: ["'self'", "'unsafe-inline'", 'https://fonts.googleapis.com'],
        fontSrc: ["'self'", 'https://fonts.gstatic.com'],
        imgSrc: ["'self'", 'data:', 'blob:'],
        mediaSrc: ["'self'", 'blob:'],
        connectSrc: ["'self'"],
        frameAncestors: ["'none'"],
        objectSrc: ["'none'"],
        baseUri: ["'self'"],
        formAction: ["'self'"],
        // only ask browsers to upgrade to https when the site is served over https
        upgradeInsecureRequests: cookieSecure() ? [] : null,
      },
    },
    strictTransportSecurity: cookieSecure() ? { maxAge: 31536000, includeSubDomains: false } : false,
    crossOriginEmbedderPolicy: false,
  }));
  app.use(cookieParser());
  app.use('/api', express.json({ limit: '4mb' }));

  // run migrations once per process (also on a cold serverless start)
  app.use('/api', wrap(async (req, res, next) => { await migrate(); next(); }));

  // CSRF defence: state-changing API calls must be JSON and come from this site
  app.use('/api', (req, res, next) => {
    if (['GET', 'HEAD', 'OPTIONS'].includes(req.method)) return next();
    const origin = req.headers.origin;
    if (origin) {
      let host;
      try { host = new URL(origin).host; } catch { return res.status(403).json({ error: 'Bad origin' }); }
      const allowed = [req.headers.host, ...(process.env.ALLOWED_ORIGINS || '').split(',').map((s) => s.trim()).filter(Boolean).map((o) => { try { return new URL(o).host; } catch { return o; } })];
      if (!allowed.includes(host)) return res.status(403).json({ error: 'Cross-site request refused' });
    }
    if (req.method !== 'DELETE' && !req.is('application/json')) return res.status(415).json({ error: 'JSON required' });
    next();
  });

  const authLimiter = rateLimit({ windowMs: 15 * 60 * 1000, limit: 20, standardHeaders: 'draft-7', legacyHeaders: false, message: { error: 'Too many attempts. Try again in 15 minutes.' } });
  const apiLimiter = rateLimit({ windowMs: 60 * 1000, limit: 600, standardHeaders: 'draft-7', legacyHeaders: false });
  app.use('/api', apiLimiter);

  app.get('/api/health', wrap(async (req, res) => { await q('SELECT 1'); res.json({ ok: true }); }));

  app.get('/api/auth/config', wrap(async (req, res) => {
    const { rows } = await q('SELECT count(*)::int AS n FROM app_users');
    const n = rows[0].n;
    res.json({ signup: SIGNUP_MODE === 'open' || (SIGNUP_MODE === 'first' && n === 0), firstUser: n === 0 });
  }));

  app.post('/api/auth/register', authLimiter, wrap(async (req, res) => {
    const { email, name, password } = req.body || {};
    const e = String(email || '').trim().toLowerCase();
    const nm = String(name || '').trim().slice(0, 80);
    if (!EMAIL_RE.test(e)) return res.status(400).json({ error: 'Enter a valid email' });
    if (!nm) return res.status(400).json({ error: 'Enter your name' });
    const pe = checkPassword(password); if (pe) return res.status(400).json({ error: pe });
    const client = await getPool().connect();
    try {
      await client.query('BEGIN');
      await client.query('LOCK TABLE app_users IN SHARE ROW EXCLUSIVE MODE');
      const { rows: c } = await client.query('SELECT count(*)::int AS n FROM app_users');
      const first = c[0].n === 0;
      if (!(SIGNUP_MODE === 'open' || (SIGNUP_MODE === 'first' && first))) { await client.query('ROLLBACK'); return res.status(403).json({ error: 'Sign-up is closed. Ask the admin for an account.' }); }
      const hash = await bcrypt.hash(password, 12);
      const { rows } = await client.query('INSERT INTO app_users (email,name,password_hash,role,last_login_at) VALUES ($1,$2,$3,$4,now()) ON CONFLICT DO NOTHING RETURNING *', [e, nm, hash, first ? 'admin' : 'user']);
      await client.query('COMMIT');
      if (!rows[0]) return res.status(409).json({ error: 'That email already has an account' });
      await audit(rows[0].id, 'register', { first }, ipOf(req));
      setSession(res, rows[0]);
      res.status(201).json({ user: publicUser(rows[0]) });
    } catch (err) { await client.query('ROLLBACK').catch(() => {}); throw err; } finally { client.release(); }
  }));

  app.post('/api/auth/login', authLimiter, wrap(async (req, res) => {
    const { email, password } = req.body || {};
    const { rows } = await q('SELECT * FROM app_users WHERE lower(email)=lower($1)', [String(email || '').trim()]);
    const u = rows[0];
    const ok = await bcrypt.compare(String(password || ''), u ? u.password_hash : DUMMY_HASH);
    if (!u || !ok || u.disabled) { await audit(u?.id, 'login_failed', { email: String(email || '').slice(0, 120) }, ipOf(req)); return res.status(401).json({ error: u?.disabled && ok ? 'This account is disabled' : 'Wrong email or password' }); }
    await q('UPDATE app_users SET last_login_at=now() WHERE id=$1', [u.id]);
    await audit(u.id, 'login', null, ipOf(req));
    setSession(res, u);
    res.json({ user: publicUser(u) });
  }));

  app.post('/api/auth/logout', (req, res) => { clearSession(res); res.json({ ok: true }); });

  app.get('/api/auth/me', wrap(auth), (req, res) => res.json({ user: publicUser(req.user) }));

  app.post('/api/auth/password', authLimiter, wrap(auth), wrap(async (req, res) => {
    const { current, next: nw } = req.body || {};
    if (!(await bcrypt.compare(String(current || ''), req.user.password_hash))) return res.status(400).json({ error: 'Current password is wrong' });
    const pe = checkPassword(nw); if (pe) return res.status(400).json({ error: pe });
    const { rows } = await q('UPDATE app_users SET password_hash=$1, token_version=token_version+1 WHERE id=$2 RETURNING *', [await bcrypt.hash(nw, 12), req.user.id]);
    await audit(req.user.id, 'password_changed', null, ipOf(req));
    setSession(res, rows[0]); // other devices are signed out
    res.json({ ok: true });
  }));

  app.post('/api/auth/logout-all', wrap(auth), wrap(async (req, res) => {
    await q('UPDATE app_users SET token_version=token_version+1 WHERE id=$1', [req.user.id]);
    clearSession(res); res.json({ ok: true });
  }));

  // ---- personal data: every query is scoped to the signed-in user ----
  app.get('/api/items', wrap(auth), wrap(async (req, res) => {
    const { rows } = await q('SELECT data FROM items WHERE user_id=$1', [req.user.id]);
    res.set('Cache-Control', 'no-store');
    res.json({ items: rows.map((r) => r.data) });
  }));

  app.put('/api/items/:id', wrap(auth), wrap(async (req, res) => {
    const it = req.body;
    if (it?.id !== req.params.id) return res.status(400).json({ error: 'Id mismatch' });
    const bad = cleanItem(it); if (bad) return res.status(400).json({ error: bad });
    const { rows } = await q('SELECT count(*)::int AS n FROM items WHERE user_id=$1', [req.user.id]);
    if (rows[0].n >= MAX_ITEMS_PER_USER) {
      const ex = await q('SELECT 1 FROM items WHERE user_id=$1 AND id=$2', [req.user.id, it.id]);
      if (!ex.rowCount) return res.status(413).json({ error: 'Storage limit reached' });
    }
    await q(`INSERT INTO items (user_id,id,kind,data,updated_at) VALUES ($1,$2,$3,$4,now())
             ON CONFLICT (user_id,id) DO UPDATE SET kind=EXCLUDED.kind, data=EXCLUDED.data, updated_at=now()`, [req.user.id, it.id, it.kind, JSON.stringify(it)]);
    res.json({ ok: true });
  }));

  app.delete('/api/items/:id', wrap(auth), wrap(async (req, res) => {
    if (!ID_RE.test(req.params.id)) return res.status(400).json({ error: 'Bad item id' });
    await q('DELETE FROM items WHERE user_id=$1 AND id=$2', [req.user.id, req.params.id]);
    await q('DELETE FROM shares WHERE owner_id=$1 AND group_id=$2', [req.user.id, req.params.id]);
    res.json({ ok: true });
  }));

  app.post('/api/items/bulk', wrap(auth), wrap(async (req, res) => {
    const items = req.body?.items;
    const replace = req.body?.replace === true;
    if (!Array.isArray(items) || items.length > 10000) return res.status(400).json({ error: 'Send up to 10,000 items' });
    for (const it of items) { const bad = cleanItem(it); if (bad) return res.status(400).json({ error: `${bad} (${String(it?.id).slice(0, 40)})` }); }
    const client = await getPool().connect();
    try {
      await client.query('BEGIN');
      if (replace) await client.query('DELETE FROM items WHERE user_id=$1', [req.user.id]);
      for (let i = 0; i < items.length; i += 500) {
        const chunk = items.slice(i, i + 500);
        const vals = []; const params = [];
        chunk.forEach((it, j) => { params.push(req.user.id, it.id, it.kind, JSON.stringify(it)); vals.push(`($${j * 4 + 1},$${j * 4 + 2},$${j * 4 + 3},$${j * 4 + 4},now())`); });
        await client.query(`INSERT INTO items (user_id,id,kind,data,updated_at) VALUES ${vals.join(',')}
          ON CONFLICT (user_id,id) DO UPDATE SET kind=EXCLUDED.kind, data=EXCLUDED.data, updated_at=now()`, params);
      }
      const { rows } = await client.query('SELECT count(*)::int AS n FROM items WHERE user_id=$1', [req.user.id]);
      if (rows[0].n > MAX_ITEMS_PER_USER) { await client.query('ROLLBACK'); return res.status(413).json({ error: 'Storage limit reached' }); }
      await client.query('COMMIT');
    } catch (err) { await client.query('ROLLBACK').catch(() => {}); throw err; } finally { client.release(); }
    await audit(req.user.id, replace ? 'data_replaced' : 'data_imported', { count: items.length }, ipOf(req));
    res.json({ ok: true, count: items.length });
  }));

  app.delete('/api/items', wrap(auth), wrap(async (req, res) => {
    const r = await q('DELETE FROM items WHERE user_id=$1', [req.user.id]);
    await q('DELETE FROM shares WHERE owner_id=$1', [req.user.id]);
    await audit(req.user.id, 'data_erased', { count: r.rowCount }, ipOf(req));
    res.json({ ok: true, count: r.rowCount });
  }));

  // ---- admin: manage accounts (never reads anyone's contacts) ----
  app.get('/api/admin/users', wrap(auth), adminOnly, wrap(async (req, res) => {
    const { rows } = await q(`SELECT u.*, (SELECT count(*)::int FROM items i WHERE i.user_id=u.id AND i.kind='contact') AS contacts FROM app_users u ORDER BY created_at`);
    res.json({ users: rows.map((u) => ({ ...publicUser(u), contacts: u.contacts })) });
  }));

  app.post('/api/admin/users', wrap(auth), adminOnly, wrap(async (req, res) => {
    const { email, name, password, role } = req.body || {};
    const e = String(email || '').trim().toLowerCase();
    if (!EMAIL_RE.test(e)) return res.status(400).json({ error: 'Enter a valid email' });
    const pe = checkPassword(password); if (pe) return res.status(400).json({ error: pe });
    const { rows } = await q('INSERT INTO app_users (email,name,password_hash,role) VALUES ($1,$2,$3,$4) ON CONFLICT DO NOTHING RETURNING *',
      [e, String(name || e.split('@')[0]).trim().slice(0, 80), await bcrypt.hash(password, 12), role === 'admin' ? 'admin' : 'user']);
    if (!rows[0]) return res.status(409).json({ error: 'That email already has an account' });
    await audit(req.user.id, 'admin_user_created', { target: rows[0].id, email: e }, ipOf(req));
    res.status(201).json({ user: publicUser(rows[0]) });
  }));

  app.patch('/api/admin/users/:id', wrap(auth), adminOnly, wrap(async (req, res) => {
    const { rows: t } = await q('SELECT * FROM app_users WHERE id=$1', [req.params.id]);
    if (!t[0]) return res.status(404).json({ error: 'No such user' });
    const { disabled, role, password } = req.body || {};
    if (t[0].id === req.user.id && (disabled === true || role === 'user')) return res.status(400).json({ error: 'You cannot disable or demote yourself' });
    const sets = []; const params = [];
    if (typeof disabled === 'boolean') { params.push(disabled); sets.push(`disabled=$${params.length}`); }
    if (role === 'admin' || role === 'user') { params.push(role); sets.push(`role=$${params.length}`); }
    if (password !== undefined) { const pe = checkPassword(password); if (pe) return res.status(400).json({ error: pe }); params.push(await bcrypt.hash(password, 12)); sets.push(`password_hash=$${params.length}`); }
    if (!sets.length) return res.status(400).json({ error: 'Nothing to change' });
    sets.push('token_version=token_version+1');
    params.push(t[0].id);
    const { rows } = await q(`UPDATE app_users SET ${sets.join(',')} WHERE id=$${params.length} RETURNING *`, params);
    await audit(req.user.id, 'admin_user_updated', { target: t[0].id, disabled, role, passwordReset: password !== undefined }, ipOf(req));
    res.json({ user: publicUser(rows[0]) });
  }));

  app.delete('/api/admin/users/:id', wrap(auth), adminOnly, wrap(async (req, res) => {
    if (req.params.id === req.user.id) return res.status(400).json({ error: 'You cannot delete yourself' });
    const r = await q('DELETE FROM app_users WHERE id=$1', [req.params.id]);
    if (!r.rowCount) return res.status(404).json({ error: 'No such user' });
    await audit(req.user.id, 'admin_user_deleted', { target: req.params.id }, ipOf(req));
    res.json({ ok: true });
  }));

  app.get('/api/admin/audit', wrap(auth), adminOnly, wrap(async (req, res) => {
    const { rows } = await q(`SELECT a.at, a.action, a.ip, a.detail, u.email FROM audit_log a LEFT JOIN app_users u ON u.id=a.user_id ORDER BY a.at DESC LIMIT 200`);
    res.json({ entries: rows });
  }));

  // ---- shared circles: an owner shares one circle with another account ----
  const shareLimiter = rateLimit({ windowMs: 15 * 60 * 1000, limit: 30, standardHeaders: 'draft-7', legacyHeaders: false, message: { error: 'Too many share requests. Try again later.' } });
  const SHARED_CONTACT_FIELDS = ['id', 'kind', 'name', 'cat', 'cats', 'photo', 'birthday', 'anniv'];
  const pick = (o, keys) => Object.fromEntries(keys.filter((k) => o[k] !== undefined).map((k) => [k, o[k]]));
  async function shareRow(ownerId, groupId, memberId) {
    const { rows } = await q('SELECT 1 FROM shares WHERE owner_id=$1 AND group_id=$2 AND member_id=$3', [ownerId, groupId, memberId]);
    return rows.length > 0;
  }
  async function ownerGroup(ownerId, groupId) {
    const { rows } = await q("SELECT data FROM items WHERE user_id=$1 AND id=$2 AND kind='group'", [ownerId, groupId]);
    return rows[0]?.data || null;
  }

  app.get('/api/shares', wrap(auth), wrap(async (req, res) => {
    const { rows: out } = await q('SELECT s.group_id, u.id, u.name, u.email FROM shares s JOIN app_users u ON u.id=s.member_id WHERE s.owner_id=$1 ORDER BY s.created_at', [req.user.id]);
    const { rows: inc } = await q('SELECT s.owner_id, s.group_id, u.name FROM shares s JOIN app_users u ON u.id=s.owner_id WHERE s.member_id=$1 AND NOT u.disabled ORDER BY s.created_at', [req.user.id]);
    const incoming = [];
    for (const s of inc) {
      const g = await ownerGroup(s.owner_id, s.group_id); if (!g) continue;
      const members = Array.isArray(g.members) ? g.members.filter((m) => typeof m === 'string').slice(0, 500) : [];
      const { rows: cs } = await q("SELECT data FROM items WHERE user_id=$1 AND kind='contact' AND id = ANY($2)", [s.owner_id, members]);
      const { rows: evs } = await q("SELECT data FROM items WHERE user_id=$1 AND kind='event' AND data->>'group'=$2", [s.owner_id, s.group_id]);
      incoming.push({ ownerId: s.owner_id, ownerName: s.name, group: pick(g, ['id', 'name', 'color', 'desc', 'members']), contacts: cs.map((r) => pick(r.data, SHARED_CONTACT_FIELDS)), events: evs.map((r) => r.data) });
    }
    res.set('Cache-Control', 'no-store');
    res.json({ out: out.map((r) => ({ groupId: r.group_id, userId: r.id, name: r.name, email: r.email })), in: incoming });
  }));

  app.post('/api/shares', shareLimiter, wrap(auth), wrap(async (req, res) => {
    const groupId = String(req.body?.groupId || ''); const email = String(req.body?.email || '').trim().toLowerCase();
    if (!ID_RE.test(groupId) || !(await ownerGroup(req.user.id, groupId))) return res.status(404).json({ error: 'No such circle' });
    if (!EMAIL_RE.test(email)) return res.status(400).json({ error: 'Enter a valid email' });
    const { rows } = await q('SELECT id, name, email, disabled FROM app_users WHERE lower(email)=$1', [email]);
    const u = rows[0];
    if (!u || u.disabled) return res.status(404).json({ error: 'No account with that email on this server. Ask them to sign up first.' });
    if (u.id === req.user.id) return res.status(400).json({ error: 'That is your own account' });
    await q('INSERT INTO shares (owner_id, group_id, member_id) VALUES ($1,$2,$3) ON CONFLICT DO NOTHING', [req.user.id, groupId, u.id]);
    await audit(req.user.id, 'circle_shared', { groupId, with: u.id }, ipOf(req));
    res.status(201).json({ share: { groupId, userId: u.id, name: u.name, email: u.email } });
  }));

  // owner stops sharing with someone
  app.delete('/api/shares/:groupId/:memberId', wrap(auth), wrap(async (req, res) => {
    if (!UUID_RE.test(req.params.memberId)) return res.status(404).json({ error: 'Not found' });
    await q('DELETE FROM shares WHERE owner_id=$1 AND group_id=$2 AND member_id=$3', [req.user.id, req.params.groupId, req.params.memberId]);
    res.json({ ok: true });
  }));
  // member leaves a circle shared with them
  app.delete('/api/shared/:ownerId/:groupId', wrap(auth), wrap(async (req, res) => {
    if (!UUID_RE.test(req.params.ownerId)) return res.status(404).json({ error: 'Not found' });
    await q('DELETE FROM shares WHERE owner_id=$1 AND group_id=$2 AND member_id=$3', [req.params.ownerId, req.params.groupId, req.user.id]);
    res.json({ ok: true });
  }));

  // members add, edit and delete events in a shared circle (a shared calendar). Events are stored with the owner.
  async function sharedEventGuard(req, res) {
    const { ownerId, groupId, id } = req.params;
    if (!UUID_RE.test(ownerId) || !ID_RE.test(groupId) || !ID_RE.test(id)) { res.status(404).json({ error: 'Not found' }); return null; }
    if (!(await shareRow(ownerId, groupId, req.user.id))) { res.status(403).json({ error: 'This circle is not shared with you' }); return null; }
    const g = await ownerGroup(ownerId, groupId); if (!g) { res.status(404).json({ error: 'Circle no longer exists' }); return null; }
    const { rows } = await q('SELECT data FROM items WHERE user_id=$1 AND id=$2', [ownerId, id]);
    const ex = rows[0]?.data;
    if (ex && (ex.kind !== 'event' || ex.group !== groupId)) { res.status(403).json({ error: 'Not an event in this circle' }); return null; }
    return { ownerId, groupId, g, ex };
  }
  app.put('/api/shared/:ownerId/:groupId/events/:id', wrap(auth), wrap(async (req, res) => {
    const ctx = await sharedEventGuard(req, res); if (!ctx) return;
    const b = req.body || {};
    const str = (v, n) => (typeof v === 'string' ? v.slice(0, n) : '');
    const members = new Set(Array.isArray(ctx.g.members) ? ctx.g.members : []);
    const it = { ...(ctx.ex || {}), id: req.params.id, kind: 'event', group: ctx.groupId, title: str(b.title, 160) || 'Event', date: /^\d{4}-\d{2}-\d{2}$/.test(b.date) ? b.date : '', time: /^\d{2}:\d{2}$/.test(b.time || '') ? b.time : '', place: str(b.place, 200), notes: str(b.notes, 2000),
      people: Array.isArray(b.people) ? b.people.filter((p) => members.has(p)) : [...members], updated: Date.now() };
    if (!ctx.ex) { it.by = req.user.name; it.byId = req.user.id; }
    if (b.status === 'met' || b.status === 'missed' || b.status === 'skipped') it.status = b.status; else if (b.status === '' || b.status === null) delete it.status;
    if (!it.date) return res.status(400).json({ error: 'Pick a date' });
    const bad = cleanItem(it); if (bad) return res.status(400).json({ error: bad });
    await q(`INSERT INTO items (user_id,id,kind,data,updated_at) VALUES ($1,$2,'event',$3,now())
             ON CONFLICT (user_id,id) DO UPDATE SET data=EXCLUDED.data, updated_at=now()`, [ctx.ownerId, it.id, JSON.stringify(it)]);
    res.json({ ok: true, item: it });
  }));
  app.delete('/api/shared/:ownerId/:groupId/events/:id', wrap(auth), wrap(async (req, res) => {
    const ctx = await sharedEventGuard(req, res); if (!ctx) return;
    await q('DELETE FROM items WHERE user_id=$1 AND id=$2', [ctx.ownerId, req.params.id]);
    res.json({ ok: true });
  }));

  // ---- push notifications ----
  app.get('/api/push/config', wrap(auth), (req, res) => res.json({ publicKey: publicKey() }));
  app.post('/api/push/subscribe', wrap(auth), wrap(async (req, res) => {
    if (!pushReady()) return res.status(503).json({ error: 'Push notifications are not set up on this server yet' });
    const sub = req.body?.subscription; const tz = validTz(req.body?.tz) ? req.body.tz : 'UTC';
    if (!validSubscription(sub)) return res.status(400).json({ error: 'This browser sent an unusable subscription' });
    const { rows } = await q('SELECT count(*)::int AS n FROM push_subs WHERE user_id=$1', [req.user.id]);
    if (rows[0].n >= 10) await q('DELETE FROM push_subs WHERE endpoint IN (SELECT endpoint FROM push_subs WHERE user_id=$1 ORDER BY created_at LIMIT 1)', [req.user.id]);
    await q(`INSERT INTO push_subs (endpoint,user_id,keys,tz) VALUES ($1,$2,$3,$4)
             ON CONFLICT (endpoint) DO UPDATE SET user_id=EXCLUDED.user_id, keys=EXCLUDED.keys, tz=EXCLUDED.tz`, [sub.endpoint, req.user.id, JSON.stringify({ p256dh: sub.keys.p256dh, auth: sub.keys.auth }), tz]);
    res.json({ ok: true });
  }));
  app.post('/api/push/unsubscribe', wrap(auth), wrap(async (req, res) => {
    await q('DELETE FROM push_subs WHERE user_id=$1 AND endpoint=$2', [req.user.id, String(req.body?.endpoint || '')]);
    res.json({ ok: true });
  }));
  app.post('/api/push/test', authLimiter, wrap(auth), wrap(async (req, res) => {
    if (!pushReady()) return res.status(503).json({ error: 'Push notifications are not set up on this server yet' });
    const { rows } = await q('SELECT endpoint, keys FROM push_subs WHERE user_id=$1', [req.user.id]);
    let n = 0; for (const r of rows) if (await sendToSub(r, { title: 'Social Link', body: 'Notifications are working. Daily reminders arrive in the morning.', url: '/#reminders', tag: 'test' })) n++;
    res.json({ ok: true, devices: n });
  }));
  // daily job: Vercel Cron calls this with "Authorization: Bearer <CRON_SECRET>"; self-hosted servers run it on a timer
  app.get('/api/cron/daily', wrap(async (req, res) => {
    const s = process.env.CRON_SECRET;
    if (!s || req.headers.authorization !== `Bearer ${s}`) return res.status(404).json({ error: 'Not found' });
    res.json(await runDaily());
  }));

  app.use('/api', (req, res) => res.status(404).json({ error: 'Not found' }));

  // ---- the web app (self-hosted; on Vercel the CDN serves /public) ----
  app.use(express.static(PUBLIC_DIR, { index: 'index.html', maxAge: '1h', setHeaders: (res, p) => { if (/\.(html|js|webmanifest)$/.test(p)) res.setHeader('Cache-Control', 'no-cache'); } }));
  app.get('*', (req, res) => res.sendFile(path.join(PUBLIC_DIR, 'index.html')));

  // eslint-disable-next-line no-unused-vars
  app.use((err, req, res, next) => {
    if (err.type === 'entity.too.large') return res.status(413).json({ error: 'Request too large' });
    if (err.type === 'entity.parse.failed') return res.status(400).json({ error: 'Bad JSON' });
    console.error('[error]', err);
    res.status(500).json({ error: 'Server error' });
  });
  return app;
}
