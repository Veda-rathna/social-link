// Daily push notifications: reminders, gift ideas before birthdays, and the Monday "catch up" digest.
import webpush from 'web-push';
import { q } from './db.js';

const KEEP = { family: 2, close: 3, friend: 5, college: 7, school: 10, office: 7, mentor: 14, acquaintance: 30 };

// Only real browser push services may be used as endpoints (stops the server being used to call arbitrary URLs)
const PUSH_HOSTS = [/^fcm\.googleapis\.com$/, /^android\.googleapis\.com$/, /(^|\.)push\.services\.mozilla\.com$/, /(^|\.)notify\.windows\.com$/, /(^|\.)push\.apple\.com$/];
export function validSubscription(sub) {
  if (!sub || typeof sub !== 'object') return false;
  const { endpoint, keys } = sub;
  if (typeof endpoint !== 'string' || endpoint.length > 1000) return false;
  let u; try { u = new URL(endpoint); } catch { return false; }
  if (u.protocol !== 'https:' || !PUSH_HOSTS.some((r) => r.test(u.hostname))) return false;
  return keys && typeof keys.p256dh === 'string' && typeof keys.auth === 'string' && keys.p256dh.length < 200 && keys.auth.length < 100;
}
export function validTz(tz) {
  if (typeof tz !== 'string' || tz.length > 60) return false;
  try { new Intl.DateTimeFormat('en-CA', { timeZone: tz }); return true; } catch { return false; }
}

let configured = null;
export function pushReady() {
  if (configured !== null) return configured;
  const pub = process.env.VAPID_PUBLIC_KEY, priv = process.env.VAPID_PRIVATE_KEY;
  if (!pub || !priv) return (configured = false);
  try { webpush.setVapidDetails(process.env.VAPID_SUBJECT || 'https://example.com', pub, priv); configured = true; }
  catch (e) { console.error('[push] bad VAPID keys:', e.message); configured = false; }
  return configured;
}
export const publicKey = () => (pushReady() ? process.env.VAPID_PUBLIC_KEY : null);

export async function sendToSub(row, payload) {
  try {
    await webpush.sendNotification({ endpoint: row.endpoint, keys: row.keys }, JSON.stringify(payload), { TTL: 6 * 3600 });
    return true;
  } catch (e) {
    if (e.statusCode === 404 || e.statusCode === 410) await q('DELETE FROM push_subs WHERE endpoint=$1', [row.endpoint]);
    else console.error('[push] send failed', e.statusCode || e.message);
    return false;
  }
}

/* ---- date helpers that work on plain YYYY-MM-DD strings ---- */
const parse = (s) => { if (typeof s !== 'string') return null; const [y, m, d] = s.split('-').map(Number); return y && m && d ? Date.UTC(y, m - 1, d) : null; };
const dayDiff = (a, b) => Math.round((b - a) / 864e5);
export const localDate = (tz, now = new Date()) => new Intl.DateTimeFormat('en-CA', { timeZone: tz, year: 'numeric', month: '2-digit', day: '2-digit' }).format(now);
const weekday = (tz, now = new Date()) => new Intl.DateTimeFormat('en-US', { timeZone: tz, weekday: 'short' }).format(now);
function nextOcc(dateStr, todayMs) {
  const d = parse(dateStr); if (d === null) return null;
  const dt = new Date(d), t = new Date(todayMs);
  let n = Date.UTC(t.getUTCFullYear(), dt.getUTCMonth(), dt.getUTCDate());
  if (n < todayMs) n = Date.UTC(t.getUTCFullYear() + 1, dt.getUTCMonth(), dt.getUTCDate());
  return n;
}
function datesOf(c) {
  const a = [];
  if (c.birthday) a.push({ key: 'bday', label: 'birthday', date: c.birthday });
  if (c.anniv) a.push({ key: 'anniv', label: 'anniversary', date: c.anniv });
  (c.dates || []).forEach((d, i) => d && d.date && a.push({ key: 'd' + i, label: (d.label || 'special day').toLowerCase(), date: d.date }));
  return a.filter((x) => parse(x.date) !== null);
}
const first = (n) => String(n || '').split(' ')[0];

// Which people to catch up with this week: the most overdue for their "keep in touch" goal (same rule the app uses)
export function digestPicks(items, todayStr, n = 3) {
  const t = parse(todayStr);
  const last = {};
  for (const i of items) if (i.kind === 'inter' && i.status !== 'missed' && typeof i.date === 'string') for (const p of i.people || []) if (!last[p] || last[p] < i.date) last[p] = i.date;
  const kt = Object.fromEntries(items.filter((x) => x.kind === 'kt').map((x) => [x.id.slice(3), x]));
  // per-category reconnect days set in Config (0 = never); falls back to the built-in defaults
  const st = items.find((x) => x.id === 'settings') || {};
  const kd = st.keepDays || {};
  // category priority from Config: the person's top category decides their reconnect days
  const order = [...new Set([...(Array.isArray(st.catOrder) ? st.catOrder : []), ...Object.keys(KEEP)])].filter((k) => KEEP[k] !== undefined);
  const rank = (k) => order.indexOf(k);
  const catKeep = (k) => (kd[k] === undefined || kd[k] === null || kd[k] === '' ? KEEP[k] : Number(kd[k]));
  return items.filter((c) => c.kind === 'contact' && !c.archived && c.keep !== '0' && c.keep !== 0).map((c) => {
    const l = parse(last[c.id]) ?? (c.added ? Date.UTC(new Date(c.added).getUTCFullYear(), new Date(c.added).getUTCMonth(), new Date(c.added).getUTCDate()) : null);
    const ds = l === null ? 999 : Math.max(0, dayDiff(l, t)); const cs = (Array.isArray(c.cats) && c.cats.length ? c.cats : [c.cat]).filter((x) => KEEP[x] !== undefined); const top = cs.length ? [...cs].sort((a, b) => rank(a) - rank(b))[0] : 'friend'; const k = Number(c.keep) > 0 ? Number(c.keep) : catKeep(top);
    return { c, ds, k };
  }).filter((x) => x.k > 0 && x.ds > x.k && !(kt[x.c.id]?.snooze && parse(kt[x.c.id].snooze) > t)).sort((a, b) => b.ds / b.k - a.ds / a.k).slice(0, n);
}

// Build the day's notification lines for one person's data
export function dailyLines(items, todayStr, { monday = false } = {}) {
  const t = parse(todayStr);
  const st = items.find((x) => x.kind === 'settings') || {};
  if (st.push === false) return [];
  const offs = Array.isArray(st.offsets) && st.offsets.length ? st.offsets.map(Number) : [7, 3, 1, 0];
  const rs = Object.fromEntries(items.filter((x) => x.kind === 'rstate').map((x) => [x.key, x]));
  const gifts = {}; for (const g of items) if (g.kind === 'gift' && !g.given && g.contact) (gifts[g.contact] = gifts[g.contact] || []).push(g.text);
  const lines = [];
  for (const c of items.filter((x) => x.kind === 'contact' && !x.archived)) {
    const myOffs = Array.isArray(c.offsets) && c.offsets.length ? c.offsets.map(Number) : offs;
    for (const d of datesOf(c)) {
      const n = nextOcc(d.date, t); const left = dayDiff(t, n);
      const key = c.id + '|' + d.key + '|' + new Date(n).getUTCFullYear();
      if (rs[key]?.done) continue;
      if (myOffs.includes(left)) lines.push(left === 0 ? `Today is ${c.name}'s ${d.label}` : `${c.name}'s ${d.label} is in ${left} day${left === 1 ? '' : 's'}`);
      if ((left === 7 || left === 2) && gifts[c.id]?.length && !rs['gift|' + key]?.done) lines.push(`Gift idea for ${first(c.name)}: ${gifts[c.id].slice(0, 2).join(', ')}`);
    }
  }
  for (const e of items.filter((x) => x.kind === 'event' && !x.status)) {
    const d = parse(e.date); if (d === null) continue; const left = dayDiff(t, d);
    if (rs['ev|' + e.id]?.done) continue;
    if (left === 0) lines.push(`Today: ${e.title}${e.time ? ' at ' + e.time : ''}`);
    else if (left === 1) lines.push(`Tomorrow: ${e.title}${e.time ? ' at ' + e.time : ''}`);
    else if (left === -1) lines.push(`Did "${e.title}" happen yesterday? Tap to confirm.`);
  }
  if (monday && st.digest !== false) {
    const picks = digestPicks(items, todayStr);
    if (picks.length) lines.push(`This week, catch up with ${picks.map((p) => p.c.name).join(', ')}`);
  }
  return lines;
}

// Send each subscribed device its daily summary once per local day. Safe to call many times a day.
export async function runDaily(now = new Date(), { minHour = 0 } = {}) {
  if (!pushReady()) return { sent: 0, skipped: 'push not configured' };
  const { rows: subs } = await q('SELECT endpoint, user_id, keys, tz, last_sent::text AS last_sent FROM push_subs ORDER BY user_id');
  const byUser = new Map();
  for (const s of subs) { if (!byUser.has(s.user_id)) byUser.set(s.user_id, []); byUser.get(s.user_id).push(s); }
  let sent = 0;
  for (const [userId, list] of byUser) {
    const { rows } = await q("SELECT data FROM items WHERE user_id=$1 AND kind IN ('contact','event','inter','rstate','kt','settings','gift')", [userId]);
    const items = rows.map((r) => r.data);
    for (const s of list) {
      const tz = s.tz || 'UTC'; const day = localDate(tz, now);
      if (s.last_sent === day) continue;
      if (Number(new Intl.DateTimeFormat('en-GB', { timeZone: tz, hour: '2-digit', hourCycle: 'h23' }).format(now)) < minHour) continue;
      const lines = dailyLines(items, day, { monday: weekday(tz, now) === 'Mon' });
      await q('UPDATE push_subs SET last_sent=$1 WHERE endpoint=$2', [day, s.endpoint]);
      if (!lines.length) continue;
      const payload = { title: lines.length === 1 ? 'Social Link' : `Social Link · ${lines.length} reminders`, body: lines.slice(0, 6).join('\n'), url: '/#reminders', tag: 'daily-' + day };
      if (await sendToSub(s, payload)) sent++;
    }
  }
  return { sent };
}
