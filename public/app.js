(() => {
'use strict';
{ const de = document.documentElement; if (document.fonts && document.fonts.status !== 'loaded') { de.classList.add('fl'); Promise.race([document.fonts.ready, new Promise(r => setTimeout(r, 1200))]).then(() => de.classList.remove('fl')); } }
/* ---------- helpers ---------- */
const $ = s => document.querySelector(s);
const $$ = s => [...document.querySelectorAll(s)];
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const uid = p => p + '_' + Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
const pad = n => String(n).padStart(2, '0');
const ymd = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
const parse = s => { if (!s || typeof s !== 'string') return null; const [y, m, d] = s.split('-').map(Number); if (!y || !m || !d) return null; return new Date(y, m - 1, d); };
const today = () => { const d = new Date(); d.setHours(0, 0, 0, 0); return d; };
const addDays = (d, n) => { const x = new Date(d); x.setDate(x.getDate() + n); return x; };
const diff = (a, b) => Math.round((b - a) / 864e5);
const MON = ['January','February','March','April','May','June','July','August','September','October','November','December'];
const WD = ['SUN','MON','TUE','WED','THU','FRI','SAT'];
const fmt = d => d ? d.getDate() + ' ' + MON[d.getMonth()].slice(0, 3) + (d.getFullYear() !== today().getFullYear() ? ' ' + d.getFullYear() : '') : '';
const md = d => (d.getMonth() + 1) + '/' + d.getDate();
const fmtLong = d => ['Sunday','Monday','Tuesday','Wednesday','Thursday','Friday','Saturday'][d.getDay()] + ', ' + d.getDate() + ' ' + MON[d.getMonth()] + ' ' + d.getFullYear();
const CATS = {family:['FAMILY','#E5173F'],close:['CLOSE','#3FD8FF'],friend:['FRIEND','#5B8CFF'],college:['COLLEGE','#8C5CFF'],school:['SCHOOL','#FF8A2A'],office:['OFFICE','#F5C842'],mentor:['MENTOR','#33D69F'],acquaintance:['KNOWN','#9AA3B8']};
// default "reconnect after" days per category; Config › Categories & reconnect can change each one
const KEEP = {family:2,close:3,friend:5,college:7,school:10,office:7,mentor:14,acquaintance:30};
// A contact can be in several categories. New records keep them in `cats` (an array); `cat` always holds the
// first one, so older records with only `cat` keep working and nothing has to be migrated in the database.
function catsOf(c) { const a = (Array.isArray(c?.cats) ? c.cats : [c?.cat]).filter(k => CATS[k]); return [...new Set(a)]; }
// Category priority (Config › Categories & reconnect): a person in several categories shows only the highest one
const DEF_ORDER = Object.keys(CATS);
let orderMemo = null;
function catOrder() { const st = get('settings'); const raw = Array.isArray(st?.catOrder) ? st.catOrder : []; const key = raw.join(','); if (orderMemo?.key === key) return orderMemo.list; const list = [...new Set([...raw.filter(k => CATS[k]), ...DEF_ORDER])]; orderMemo = { key, list, rank: Object.fromEntries(list.map((k, i) => [k, i])) }; return list; }
const catRank = k => { catOrder(); return orderMemo.rank[k] ?? 99; };
const catsRanked = c => catsOf(c).sort((a, b) => catRank(a) - catRank(b));
const topCat = c => catsRanked(c)[0] || '';
const catCol = c => CATS[topCat(c)]?.[1] || '#3FD8FF';
const catNames = (c, sep = ' · ') => catsRanked(c).map(k => CATS[k][0]).join(sep);
// days before someone shows in Reconnect, per category (0 = never); a contact's own number wins
const catKeep = k => { const v = get('settings')?.keepDays?.[k]; return v === undefined || v === null || v === '' ? KEEP[k] : Number(v); };
// match a category written by a person ("Family", "known", "acquaintance") to its key
function catKey(v) { v = String(v || '').trim().toLowerCase(); if (!v) return ''; if (CATS[v]) return v; for (const [k, x] of Object.entries(CATS)) if (x[0].toLowerCase() === v) return k; return { colleague: 'office', work: 'office', friends: 'friend', 'close friend': 'close', relative: 'family', teacher: 'mentor', classmate: 'school' }[v] || ''; }
const RELS = {friend:'#5B8CFF',close:'#3FD8FF',family:'#E5173F',spouse:'#FF2E8A',sibling:'#E5173F',colleague:'#F5C842',classmate:'#8C5CFF',mentor:'#33D69F',introduced:'#C9F4FF'};
const KINDS = ['call','meeting','message','visit','video call'];
const initials = n => (n || '?').split(/\s+/).filter(Boolean).slice(0, 2).map(w => w[0]).join('').toUpperCase();
const ICO = {
  play: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M7 4.5v15l12.5-7.5z" fill="currentColor"/></svg>',
  pause: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 4.5h4.2v15H6zM13.8 4.5H18v15h-4.2z" fill="currentColor"/></svg>',
  up: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 15.5 12 8l7 7.5" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  down: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 8.5 12 16l7-7.5" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  phone: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M6.6 3.5h3l1.5 4.2-2.1 1.4a11 11 0 0 0 5.9 5.9l1.4-2.1 4.2 1.5v3a2 2 0 0 1-2.1 2A16.5 16.5 0 0 1 4.6 5.6a2 2 0 0 1 2-2.1z" fill="currentColor"/></svg>',
  plus: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="3" stroke-linecap="round"/></svg>',
  minus: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14" stroke="currentColor" stroke-width="3" stroke-linecap="round"/></svg>',
  left: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 5 8 12l7.5 7" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  right: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M8.5 5 16 12l-7.5 7" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  cal: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6.5h16V20H4zM4 10.5h16M8.5 3.5v5M15.5 3.5v5" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linejoin="round"/></svg>',
  clock: '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="8.5" fill="none" stroke="currentColor" stroke-width="2.2"/><path d="M12 7v5.5l3.5 2" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>',
};
const safeColor = c => /^#[0-9a-fA-F]{3,8}$/.test(c || '') ? c : '#3FD8FF';
const hex6 = c => { c = safeColor(c); return c.length === 4 ? '#' + c.slice(1).replace(/./g, x => x + x) : c.slice(0, 7); }; // for canvas colours that get an alpha suffix
const safePhoto = p => typeof p === 'string' && /^data:image\/(png|jpe?g|webp|gif);base64,[A-Za-z0-9+/=]+$/.test(p) ? p : '';
function toast(t, bad, action) {
  const el = document.createElement('div'); el.className = 'toast' + (bad ? ' bad' : ''); const s = document.createElement('span'); s.textContent = t; el.append(s);
  const life = action ? 6000 : bad ? 4200 : 2600; let gone = false;
  const bye = () => { if (gone) return; gone = true; el.classList.add('out'); setTimeout(() => el.remove(), 260); };
  if (action) { const b = document.createElement('button'); b.textContent = action.label; b.onclick = () => { bye(); action.fn(); }; el.append(b); const bar = document.createElement('i'); bar.className = 'tbar'; bar.style.animationDuration = life + 'ms'; el.append(bar); }
  el.onclick = e => { if (e.target === el || e.target === s) bye(); }; // tap a toast to dismiss it
  const box = $('#toasts'); box.append(el); const live = [...box.children].filter(x => !x.classList.contains('out')); if (live.length > 4) live[0].classList.add('out'), setTimeout(() => live[0].remove(), 260);
  setTimeout(bye, life);
}

/* ---------- API ---------- */
async function api(method, url, body) {
  const opt = { method, credentials: 'same-origin', headers: {} };
  if (body === undefined && method !== 'GET' && method !== 'DELETE') body = {};
  if (body !== undefined) { opt.headers['Content-Type'] = 'application/json'; opt.body = JSON.stringify(body); }
  let r;
  try { r = await fetch(url, opt); } catch { throw Object.assign(new Error('Cannot reach the server. Check your connection.'), { status: 0 }); }
  let j = {};
  try { j = await r.json(); } catch {}
  if (r.status === 401 && !url.startsWith('/api/auth/')) { S.user = null; authScreen('login', 'Your session ended. Please sign in again.'); }
  if (!r.ok) throw Object.assign(new Error(j.error || ('Request failed (' + r.status + ')')), { status: r.status });
  return j;
}

/* ---------- data store (server) ---------- */
const S = { items: new Map(), user: null, cfg: null, ready: false, shared: { in: [], out: [] } };
const all = k => { const out = []; for (const x of S.items.values()) if (x.kind === k) out.push(x); return out; };
const get = id => S.items.get(id);
let rfTimer = 0;
const soon = () => { clearTimeout(rfTimer); rfTimer = setTimeout(() => refresh(), 0); };
async function put(it) {
  it.updated = Date.now(); S.items.set(it.id, it); soon();
  try { await api('PUT', '/api/items/' + encodeURIComponent(it.id), it); }
  catch (e) { toast('Not saved: ' + e.message, true); await reload(); }
}
async function del(id) {
  S.items.delete(id); soon();
  try { await api('DELETE', '/api/items/' + encodeURIComponent(id)); }
  catch (e) { toast('Not deleted: ' + e.message, true); await reload(); }
}
async function bulk(items, replace) {
  for (let i = 0; i < items.length; i += 2000) await api('POST', '/api/items/bulk', { items: items.slice(i, i + 2000), replace: !!replace && i === 0 });
  await reload();
}
async function reload() {
  try { const [j] = await Promise.all([api('GET', '/api/items'), loadShares()]); S.items = new Map(j.items.filter(x => x && x.id).map(x => [x.id, x])); S.ready = true; refresh(); }
  catch (e) { if (e.status !== 401) toast(e.message, true); }
}
const settings = () => get('settings') || { id: 'settings', kind: 'settings', offsets: [7, 3, 1, 0], eventOffsets: [1, 0] };

/* ---------- domain logic ---------- */
let memo = null, ver = 0;
const isMissed = x => x.status === 'missed';
function cache() {
  if (memo && memo.ver === ver && memo.size === S.items.size) return memo;
  const ints = all('inter').filter(x => x.date).sort((a, b) => b.date.localeCompare(a.date));
  const last = {}, relc = {};
  for (const i of ints) if (!isMissed(i)) for (const p of (i.people || [])) if (!last[p]) last[p] = i.date;
  for (const r of all('rel')) { relc[r.a] = (relc[r.a] || 0) + 1; relc[r.b] = (relc[r.b] || 0) + 1; }
  memo = { ver, size: S.items.size, ints, last, relc };
  return memo;
}
const people = () => all('contact').sort((a, b) => (a.name || '').localeCompare(b.name || ''));
const inters = () => cache().ints;
const firstName = id => (get(id)?.name || '').split(' ')[0];
function lastSeen(cid) { const l = cache().last[cid]; if (l) return parse(l); const c = get(cid); return c?.added ? new Date(c.added) : null; }
function daysSince(cid) { const d = lastSeen(cid); return d ? Math.max(0, diff(d, today())) : 999; }
// keep-in-touch goal in days, 0 = not tracked. The closest category sets the default; categories set to 0 (off) are skipped.
// a number set on the person wins; otherwise the days of their TOP category (highest in the category order)
function keepDays(c) { if (c.keep === '0' || c.keep === 0) return 0; if (Number(c.keep) > 0) return Number(c.keep); return catKeep(topCat(c) || 'friend'); }
const isLate = c => { const k = keepDays(c); return k > 0 && daysSince(c.id) > k; };
function nextOcc(dateStr) { const d = parse(dateStr); if (!d) return null; const t = today(); let n = new Date(t.getFullYear(), d.getMonth(), d.getDate()); if (n < t) n = new Date(t.getFullYear() + 1, d.getMonth(), d.getDate()); return n; }
function datesOf(c) { const a = []; if (c.birthday) a.push({ key: 'bday', label: 'Birthday', date: c.birthday }); if (c.anniv) a.push({ key: 'anniv', label: 'Anniversary', date: c.anniv }); (c.dates || []).forEach((d, i) => d && d.date && a.push({ key: 'd' + i, label: d.label || 'Special day', date: d.date })); return a.filter(x => parse(x.date)); }
function nextDate(c) { let best = null; for (const d of datesOf(c)) { const n = nextOcc(d.date); if (!best || n < best.n) best = { n, d }; } return best; }
function rstate(key) { return get('rs_' + key) || { id: 'rs_' + key, kind: 'rstate', key }; }
function upcomingDates(days = 60) { const t = today(), out = []; for (const c of people()) for (const d of datesOf(c)) { const n = nextOcc(d.date); const left = diff(t, n); if (left <= days) { const yrs = parse(d.date).getFullYear(); out.push({ c, d, occ: n, left, turning: d.key === 'bday' && yrs > 1900 ? n.getFullYear() - yrs : null, key: c.id + '|' + d.key + '|' + n.getFullYear() }); } } return out.sort((a, b) => a.left - b.left); }
function stageOf(left, offs) { const o = [...offs].sort((a, b) => a - b).find(o => left <= o); return o === undefined ? null : (o === 0 ? 'Today' : o + '-day reminder'); }
function activeReminders() {
  const st = settings(), t = today(), out = [];
  for (const u of upcomingDates(Math.max(0, ...st.offsets, ...people().flatMap(c => c.offsets || [])))) { const rs = rstate(u.key); if (rs.done) continue; if (rs.snooze && parse(rs.snooze) > t) continue; const offs = u.c.offsets?.length ? u.c.offsets : st.offsets; const s = stageOf(u.left, offs); if (s) out.push({ ...u, type: 'date', stage: s, title: u.c.name + "'s " + u.d.label.toLowerCase() }); }
  for (const e of all('event')) { const d = parse(e.date); if (!d) continue; const left = diff(t, d); const key = 'ev|' + e.id; const rs = rstate(key); if (left < 0 || e.status || rs.done || (rs.snooze && parse(rs.snooze) > t)) continue; const s = stageOf(left, e.remind != null && e.remind !== '' ? [Number(e.remind), 0] : st.eventOffsets); if (s) out.push({ type: 'event', e, left, key, stage: s, title: e.title + (e.time ? ' at ' + e.time : ''), occ: d }); }
  for (const g of giftReminders()) { const same = out.find(r => r.key === g.key.slice(5)); if (same) same.stage += ' · Gift ideas: ' + giftsOf(g.c.id).filter(x => !x.given).slice(0, 3).map(x => x.text).join(', '); else out.push(g); }
  return out.sort((a, b) => a.left - b.left);
}
function overdue() { const t = today(); return people().filter(c => !c.archived && keepDays(c) > 0).map(c => ({ c, ds: daysSince(c.id), k: keepDays(c) })).filter(x => { const rs = get('kt_' + x.c.id); return x.ds > x.k && !(rs && rs.snooze && parse(rs.snooze) > t); }).sort((a, b) => (b.ds / b.k) - (a.ds / a.k)); }
// Missed: events whose day has passed without being marked met or skipped (last 120 days), and calls logged as missed and not yet followed up
function missedList() {
  const t = today(), out = [];
  for (const e of all('event')) { const d = parse(e.date); if (!d || d >= t || diff(d, t) > 120) continue; if (e.status === 'met' || e.status === 'skipped') continue; out.push({ kind: 'event', id: e.id, e, date: d, title: e.title, who: (e.people || []).map(firstName).filter(Boolean).join(', '), confirmed: e.status === 'missed' }); }
  for (const i of all('inter')) { if (!isMissed(i) || i.resolved) continue; const d = parse(i.date); if (!d) continue; out.push({ kind: 'inter', id: i.id, x: i, date: d, title: 'Missed ' + (i.type || 'call') + ' with ' + ((i.people || []).map(p => get(p)?.name).filter(Boolean).join(', ') || '—'), who: '', confirmed: true }); }
  return out.sort((a, b) => b.date - a.date);
}

/* ---------- views ---------- */
// id, menu label, giant background word, guide question, tabs
const VIEWS = [
  ['home', 'TODAY', 'TODAY', 'Who should you call today?', []],
  ['people', 'PEOPLE', 'PEOPLE', 'Whose profile do you want to open?', []],
  ['history', 'HISTORY', 'HISTORY', 'What happened, and when?', ['All', 'Calls', 'Meetings', 'Events', 'Missed']],
  ['groups', 'CIRCLES', 'CIRCLES', 'Which circle do you want to look at?', []],
  ['network', 'NETWORK', 'NETWORK', 'How is everyone connected?', []],
  ['calendar', 'CALENDAR', 'CALENDAR', 'What are you planning?', []],
  ['reminders', 'REQUESTS', 'REQUESTS', 'What needs your attention?', ['Due', 'Missed', 'Reconnect', 'Upcoming']],
  ['settings', 'CONFIG', 'CONFIG', 'What do you want to change?', ['General', 'Account', 'Data', 'Users']],
];
const KEYS = {
  home: [['N', 'New contact'], ['L', 'Log'], ['1–8', 'Menu']],
  people: [['/', 'Search'], ['N', 'New'], ['↑↓', 'Move'], ['Esc', 'Close']],
  history: [['Q', ''], ['E', 'Tab'], ['L', 'Log'], ['↑↓', 'Select']],
  groups: [['G', 'New circle'], ['1–8', 'Menu']],
  network: [['Drag', 'Move'], ['Wheel', 'Zoom'], ['F', 'Fit'], ['K', 'Link']],
  calendar: [['[', ''], [']', 'Month'], ['T', 'Today'], ['V', 'New event']],
  reminders: [['Q', ''], ['E', 'Tab'], ['↑↓', 'Select'], ['D', 'Done']],
  settings: [['Q', ''], ['E', 'Tab'], ['1–8', 'Menu']],
};
let view = (location.hash || '#home').slice(1); if (!VIEWS.find(v => v[0] === view)) view = 'home';
const ui = { q: '', cat: 'all', sort: 'name', late: false, sel: null, month: null, selDay: null, groupSel: [], flip: new Set(), tab: {}, hsel: null, qsel: null, cfg: {} };
const tabsOf = v => { const t = VIEWS.find(x => x[0] === v)[4]; return v === 'settings' && S.user?.role !== 'admin' ? t.filter(x => x !== 'Users') : t; };
const tabOf = v => { const t = tabsOf(v); return t[Math.min(ui.tab[v] || 0, t.length - 1)] || ''; };
const setTab = (v, name) => { const i = tabsOf(v).indexOf(name); if (i >= 0) ui.tab[v] = i; };
function notePill() { const on = $('#main .pills .pill.on'); if (on) ui.pillFrom = { v: view, x: on.offsetLeft, w: on.offsetWidth }; }
function placePill() {
  const ps = $('#main .pills'); if (!ps) return; const on = ps.querySelector('.pill.on'), ind = ps.querySelector('.pind'); if (!on || !ind) return;
  const from = ui.pillFrom; ui.pillFrom = null;
  const set = (x, w) => { ind.style.transform = `translateX(${x}px)`; ind.style.width = w + 'px'; };
  ind.style.transition = 'none'; // a redraw puts the highlight straight in place; only a tab change slides it
  if (from && from.v === view && !still) { set(from.x, from.w); void ind.offsetWidth; ind.style.transition = ''; set(on.offsetLeft, on.offsetWidth); }
  else { set(on.offsetLeft, on.offsetWidth); void ind.offsetWidth; ind.style.transition = ''; }
  if (ps.scrollWidth > ps.clientWidth) { const l = on.offsetLeft - 16, r = on.offsetLeft + on.offsetWidth + 16; if (l < ps.scrollLeft) ps.scrollTo({ left: l, behavior: still ? 'auto' : 'smooth' }); else if (r > ps.scrollLeft + ps.clientWidth) ps.scrollTo({ left: r - ps.clientWidth, behavior: still ? 'auto' : 'smooth' }); }
}
// numbers count up when a view opens
// Coming-up cards: pick a column count that fills whole rows (8 cards on 7 columns becomes 4 + 4), never one card alone on a row
function fitCards() {
  for (const el of $$('#main .cards[data-n]')) {
    const n = +el.dataset.n, cards = [...el.children]; if (!n) continue;
    const phone = innerWidth <= 760, gap = phone ? 8 : 12, min = phone ? 150 : 230;
    const max = Math.max(1, Math.min(phone ? 2 : 6, Math.floor((el.clientWidth + gap) / (min + gap))));
    const rows = Math.ceil(n / max), cols = Math.ceil(n / rows);
    el.style.setProperty('--cols', cols);
    const extra = n > cols && n % cols === 1 ? 1 : 0; // a lone last card is dropped (it is the furthest away)
    cards.forEach((c, i) => c.hidden = i >= n - extra);
  }
}
function countUp() { if (still) return; for (const el of $$('#main [data-count]')) { const to = Number(el.dataset.count) || 0; if (to < 2) continue; const t0 = performance.now(), dur = 650; const step = now => { const p = Math.min(1, (now - t0) / dur); el.textContent = Math.round(to * (1 - Math.pow(1 - p, 3))); if (p < 1 && el.isConnected) requestAnimationFrame(step); }; el.textContent = '0'; requestAnimationFrame(step); } }

function shell() {
  document.body.classList.remove('auth');
  Music.start();
  $('#root').innerHTML = `<div class="app"><header class="mbar"><button class="burger" data-act="menu" aria-label="Open menu" aria-expanded="false" aria-controls="sidenav"><i></i><i></i><i></i></button><div class="brand">SOCIAL <b>LINK</b></div><span class="mview" id="mview"></span></header><div class="scrim" data-act="menuClose"></div><nav class="side" id="sidenav" aria-label="Main menu"><div class="brand">SOCIAL <b>LINK</b></div><div id="navlist"></div><div class="me"><b>${esc(S.user.name)}</b>${esc(S.user.email)}${S.user.role === 'admin' ? ' · admin' : ''}<div style="margin-top:8px"><button class="mini" data-act="logout">SIGN OUT</button></div></div></nav><div class="col"><main id="main"></main><footer class="guide" aria-hidden="true"><div class="q" id="gq"></div><div class="k" id="gk"></div></footer></div></div>`;
}
function navHTML() {
  const n = activeReminders().length + missedList().length, moved = ui.navShown !== view, bump = ui.badgeShown !== undefined && ui.badgeShown !== n; ui.navShown = view; ui.badgeShown = n;
  return VIEWS.map((v, i) => `<button class="nav ${v[0] === view ? 'on' + (moved ? ' just' : '') : ''}" data-go="${v[0]}" style="margin-left:${i * 6}px;--i:${i}"${v[0] === view ? ' aria-current="page"' : ''}>${v[1]}${v[0] === 'reminders' && n ? `<span class="badge${bump ? ' bump' : ''}" aria-label="${n} need attention">${n}</span>` : ''}</button>`).join('');
}
function go(v, keepSel) { if (v === view) return; view = v; if (v === 'reminders' && !keepSel) ui.qsel = null; history.replaceState(null, '', '#' + v); window.scrollTo(0, 0); const w = $('#wipe'); w.classList.remove('go'); void w.offsetWidth; w.classList.add('go'); setTimeout(() => refresh(true), 230); }
function refresh(anim) {
  if (!S.user || !$('#main')) return;
  ver++;
  const keepScroll = !anim && $('#main .scroll') ? $('#main .scroll').scrollTop : 0;
  $('#navlist').innerHTML = navHTML();
  const v = VIEWS.find(x => x[0] === view);
  $('#gq').textContent = v[3]; if ($('#mview')) $('#mview').textContent = v[1]; document.body.classList.remove('navopen'); $('.burger')?.setAttribute('aria-expanded', 'false');
  $('#gk').innerHTML = KEYS[view].map(([k, l]) => `<span><span class="kc">${esc(k)}</span>${esc(l)}</span>`).join('');
  const m = $('#main'); stopNet();
  m.className = anim ? 'anim' : '';
  const outline = ['network', 'calendar', 'groups'].includes(view);
  const body = S.ready ? ({ home: vHome, people: vPeople, history: vHistory, groups: vGroups, network: vNetwork, calendar: vCalendar, reminders: vReminders, settings: vSettings })[view]() : `<div class="skel" role="status"><span class="vh">Loading your data…</span>${'<i></i>'.repeat(6)}</div>`;
  m.innerHTML = `<div class="bigword${outline ? ' outline' : ''}" aria-hidden="true">${v[2]}</div>` + body;
  if (keepScroll && $('#main .scroll')) $('#main .scroll').scrollTop = keepScroll;
  placePill(); fitCards(); if (anim) countUp();
  if (ui.revealDetail) { ui.revealDetail = false; $('.inline-detail')?.scrollIntoView({ block: 'nearest', behavior: 'smooth' }); }
  if (view === 'network' && S.ready) startNet();
  if (view === 'settings' && tabOf('settings') === 'Users') loadAdmin();
  if ($('#pushbox')) fillPush();
  if (ui.sel && $('#drawer').classList.contains('open')) openProfile(ui.sel, true);
}
const head = (t, sub, tools = '') => `<div class="head"><div><h1 class="vh">${t}</h1><div class="sub">${sub}</div></div><div class="tools">${tools}</div></div>`;
const B = (txt, act, cls = '', data = '') => `<button class="btn ${cls}" data-act="${act}" ${data}><span>${txt}</span></button>`;
const body = html => `<div class="scroll">${html}</div>`;
function tabsw(v, counts = {}) { const t = tabsOf(v); if (!t.length) return ''; const cur = Math.min(ui.tab[v] || 0, t.length - 1); return `<div class="tabsw" role="tablist"><span class="kc" aria-hidden="true">Q</span><div class="pills"><span class="pind" aria-hidden="true"></span>${t.map((x, i) => `<button class="pill ${i === cur ? 'on' : ''}" role="tab" aria-selected="${i === cur}" data-tab="${i}">${x}${counts[x] ? `<span class="n">${counts[x]}</span>` : ''}</button>`).join('')}</div><span class="kc" aria-hidden="true">E</span><div class="dots" aria-hidden="true">${t.map((x, i) => `<i class="${i === cur ? 'on' : ''}"></i>`).join('')}</div></div>`; }
function avatar(c, cls = '') { const col = catCol(c); const p = safePhoto(c.photo); return p ? `<div class="av ${cls}"><img alt="" src="${p}"></div>` : `<div class="av ${cls}" style="color:${col}">${esc(initials(c.name))}</div>`; }
function emptyState() { return `<div class="glass empty"><div class="sect">Nothing here yet</div><p class="muted">Add your first contact, or load sample people to try every screen.</p><div class="tools" style="justify-content:center;margin-top:12px">${B('+ NEW CONTACT', 'newContact', 'red')}${B('LOAD SAMPLE DATA', 'sample', 'cy')}</div></div>`; }
const ago = n => n > 500 ? 'never' : n === 0 ? 'today' : n === 1 ? 'yesterday' : n + 'd ago';

/* HOME */
function vHome() {
  const ps = people(); const t = today();
  if (!ps.length) return head('TODAY', fmtLong(t)) + body(emptyState());
  const up = upcomingDates(30), od = overdue(), ms = missedList(), due = activeReminders();
  const ev = [...all('event'), ...sharedEvents()].filter(e => { const d = parse(e.date); return d && diff(t, d) >= 0 && diff(t, d) <= 14; }).sort((a, b) => (a.date + (a.time || '')).localeCompare(b.date + (b.time || '')));
  const months = []; for (let i = 5; i >= 0; i--) { const d = new Date(t.getFullYear(), t.getMonth() - i, 1); const k = d.getFullYear() + '-' + pad(d.getMonth() + 1); months.push([MON[d.getMonth()].slice(0, 3), inters().filter(x => !isMissed(x) && x.date.startsWith(k)).length]); }
  const mx = Math.max(1, ...months.map(m => m[1]));
  const tiles = [[ps.length, 'People', 'people', ''], [due.length, 'Due now', 'reminders', 'Due'], [ms.length, 'Missed', 'reminders', 'Missed'], [od.length, 'To reconnect', 'reminders', 'Reconnect'], [ev.length, 'Events in 14 days', 'calendar', '']];
  return head('TODAY', fmtLong(t), B('+ LOG', 'logInter') + B('+ NEW', 'newContact', 'red')) + body(
  `<div class="tiles">${tiles.map((x, i) => `<button class="tile" style="--i:${i}" data-go2="${x[2]}" data-tabname="${x[3]}"><div><div class="n" data-count="${x[0]}" style="color:${(i === 2 || i === 3) && x[0] ? 'var(--red)' : i === 1 && x[0] ? 'var(--aqua)' : 'var(--paper)'}">${x[0]}</div><div class="l">${x[1]}</div></div></button>`).join('')}</div>
  <div class="sect">COMING UP · TAP A CARD</div>
  <div class="cards" data-n="${Math.min(up.length, 8)}">${up.slice(0, 8).map((u, i) => `<div class="card2 ${ui.flip.has(u.key) ? 'flip' : ''}" style="--i:${i}" data-flip="${esc(u.key)}" tabindex="0" role="button" aria-label="${esc(u.c.name)} ${esc(u.d.label)}"><div class="in"><div class="f"><div class="dd">${u.left === 0 ? 'TODAY' : u.left + '<small style="font-size:16px"> DAYS</small>'}</div><div class="t">${esc(u.c.name)}</div><div class="m">${esc(u.d.label)}${u.turning ? ' · turns ' + u.turning : ''} · ${fmt(u.occ)}</div></div><div class="b light"><div class="bt"><span class="t">${esc((u.c.name || '').split(' ')[0])}</span><span class="bm">${esc(u.d.label)} · ${fmt(u.occ)}</span></div><div class="bacts">${u.c.phone ? `<a class="mini" href="tel:${esc(u.c.phone.replace(/[^\d+]/g, ''))}" title="Call ${esc(u.c.name)}">${ICO.phone}CALL</a>` : ''}<button class="mini" data-act="quickLog" data-id="${u.c.id}" title="Log a call with ${esc(u.c.name)} today"><span class="ck">✓</span>LOGGED</button><button class="mini" data-open="${u.c.id}" title="Open ${esc(u.c.name)}">PROFILE</button></div></div></div></div>`).join('') || '<p class="muted">No important dates in the next 30 days.</p>'}</div>
  <div class="grid3">
   <div><div class="sect">THIS WEEK · CATCH UP WITH</div><div class="list digest">${od.slice(0, 3).map((x, i) => { const tel = (x.c.phone || '').replace(/[^\d+]/g, ''); return `<div class="li click" style="--i:${i}" data-open="${x.c.id}" title="Open ${esc(x.c.name)}">${avatar(x.c)}<div class="grow"><b>${esc(x.c.name)}</b><div class="muted">${x.ds > 500 ? 'Not logged yet' : x.ds + ' days since you talked'} · goal ${x.k}d</div></div><div class="acts">${tel ? `<a class="mini" href="tel:${esc(tel)}">CALL</a>` : ''}<button class="mini" data-act="quickLog" data-id="${x.c.id}">LOGGED</button><button class="mini" data-act="ktSnooze" data-id="${x.c.id}" title="Remind me again in a week">IN A WEEK</button></div></div>`; }).join('') || '<p class="muted">Everyone is in touch. Nice.</p>'}${od.length > 3 ? `<button class="mini" style="margin-top:6px" data-go2="reminders" data-tabname="Reconnect">SEE ALL ${od.length} TO RECONNECT</button>` : ''}</div></div>
   <div><div class="sect">NEXT 14 DAYS</div><div class="list">${ev.slice(0, 5).map((e, i) => `<div class="li click" style="--i:${i}" role="button" tabindex="0" ${e._sh ? `data-act="editShared" data-o="${e._sh.ownerId}" data-g="${esc(e._sh.group.id)}" data-id="${esc(e.id)}"` : `data-act="editEvent" data-id="${e.id}"`} title="Open this event"><div class="big">${parse(e.date).getDate()}</div><div class="grow"><b>${esc(e.title)}</b><div class="muted">${e._sh ? '<span class="shtag">' + esc(e._sh.group.name) + '</span> ' : ''}${fmt(parse(e.date))}${e.time ? ' · ' + esc(e.time) : ''}${e.place ? ' · ' + esc(e.place) : ''}</div></div></div>`).join('') || '<p class="muted">Nothing planned.</p>'}</div></div>
   ${ms.length ? `<div><div class="sect" style="color:#ff8aa0">MISSED · NEEDS A DECISION</div><div class="list">${ms.slice(0, 5).map((m, i) => `<div class="li click" style="--i:${i}" role="button" tabindex="0" data-act="openMissed" data-id="m_${m.id}" title="Decide what to do"><div class="big" style="color:var(--red)">${m.date.getDate()}</div><div class="grow"><b>${esc(m.title)}</b><div class="muted">${fmt(m.date)}${m.who ? ' · ' + esc(m.who) : ''}</div></div></div>`).join('')}<button class="mini" style="margin-top:6px" data-go2="reminders" data-tabname="Missed">REVIEW MISSED</button></div></div>`
   : `<div class="glass panel"><div class="sect">CALLS AND MEETINGS PER MONTH</div><div class="hbars">${months.map((m, i) => `<div style="height:${Math.round(m[1] / mx * 100)}%;--i:${i}"><b>${m[1]}</b><span>${m[0]}</span></div>`).join('')}</div></div>`}
  </div>`);
}

/* PEOPLE */
function vPeople() {
  const ps = people(); if (!ps.length) return head('PEOPLE', 'No contacts yet') + body(emptyState());
  const q = ui.q.toLowerCase();
  const gname = id => all('group').filter(g => (g.members || []).includes(id)).map(g => g.name).join(' ');
  let list = ps.filter(c => (ui.cat === 'all' || catsOf(c).includes(ui.cat)) && (!ui.late || isLate(c)) && (!q || [c.name, c.nick, c.city, c.work, c.edu, c.tags, c.notes, c.phone, gname(c.id)].join(' ').toLowerCase().includes(q)));
  if (ui.sort === 'last') list.sort((a, b) => daysSince(b.id) - daysSince(a.id));
  if (ui.sort === 'next') list.sort((a, b) => (nextDate(a)?.n || 9e15) - (nextDate(b)?.n || 9e15));
  if (ui.sort === 'recent') list.sort((a, b) => daysSince(a.id) - daysSince(b.id));
  return head('PEOPLE', `${list.length === ps.length ? ps.length + ' people' : list.length + ' of ' + ps.length + ' people'} · ${overdue().length} to reconnect`, `<label class="search"><span class="vh">Search people</span><input id="q" value="${esc(ui.q)}" placeholder="Search name, city, work, tag…" autocomplete="off"></label>` + B('+ NEW', 'newContact', 'red')) +
  `<div class="filters"><select class="selbox" id="fcat" aria-label="Category"><option value="all">ALL CATEGORIES</option>${Object.entries(CATS).map(([k, v]) => `<option value="${k}" ${ui.cat === k ? 'selected' : ''}>${v[0]}</option>`).join('')}</select><select class="selbox" id="fsort" aria-label="Sort"><option value="name" ${ui.sort === 'name' ? 'selected' : ''}>SORT: NAME</option><option value="last" ${ui.sort === 'last' ? 'selected' : ''}>SORT: LONGEST SINCE TALKED</option><option value="recent" ${ui.sort === 'recent' ? 'selected' : ''}>SORT: RECENTLY TALKED</option><option value="next" ${ui.sort === 'next' ? 'selected' : ''}>SORT: NEXT BIRTHDAY / DATE</option></select><button class="chip ${ui.late ? 'on' : ''}" data-act="toggleLate">TO RECONNECT ONLY</button></div>` +
  body(`<div class="rows" data-list>${list.map((c, i) => rowHTML(c, i)).join('') || `<div class="glass empty"><div class="sect">Nobody matches</div><p class="muted">Try another name, city, work or tag${ui.cat !== 'all' || ui.late ? ', or clear the filters' : ''}.</p>${B(ui.cat !== 'all' || ui.late ? 'CLEAR SEARCH AND FILTERS' : 'CLEAR SEARCH', 'clearSearch', 'sm')}</div>`}</div>`);
}
function rowHTML(c, i) {
  const col = catCol(c), top = topCat(c), on = ui.sel === c.id, ds = daysSince(c.id), k = keepDays(c), late = k > 0 && ds > k, nd = nextDate(c), left = nd ? diff(today(), nd.n) : null;
  const pct = k > 0 && ds <= 500 ? Math.min(100, Math.round(ds / k * 100)) : 0, meter = pct >= 100 ? 'var(--red)' : pct >= 75 ? 'var(--gold)' : 'var(--cyan)';
  const sub = [c.city, c.work].filter(Boolean).join(' · ');
  return `<button class="row ${on ? 'on' : ''}${late ? ' late' : ''}" style="--i:${Math.min(i, 14)};--c:${col}" data-open="${c.id}" aria-label="${esc(c.name)}${c.nick ? ' (' + esc(c.nick) + ')' : ''}${top ? ', ' + CATS[top][0].toLowerCase() : ''}, last talked ${ago(ds)}">`
   + `<span class="r-av">${avatar(c)}</span>`
   + `<span class="who"><span class="nm">${esc(c.name)}</span><span class="ds">${top ? `<i class="r-cat">${CATS[top][0]}</i>` : ''}${c.nick ? `<i class="r-nick" title="Nickname">${esc(c.nick)}</i>` : ''}<span class="r-sub">${esc(sub)}</span></span></span>`
   + `<span class="stats"><span class="stat"><span class="k">NEXT DATE</span><span class="v nd">${left === null ? '—' : left === 0 ? 'TODAY' : left + 'd'}${nd && left !== null && left <= 7 ? ` <small>${esc(nd.d.label.toLowerCase())}</small>` : ''}</span></span>`
   + `<span class="stat"><span class="k">LAST TALK</span><span class="v lt">${ago(ds)}</span></span></span>`
   + (k > 0 ? `<span class="r-meter" title="${ds > 500 ? 'Not logged yet' : ds + ' of ' + k + ' days'}"><i style="width:${pct}%;background:${meter}"></i></span>` : '')
   + `</button>`;
}

function openProfile(id, quiet) {
  const c = get(id); if (!c) return closeProfile(); ui.sel = id;
  const col = catCol(c);
  const rels = all('rel').filter(r => r.a === id || r.b === id).map(r => ({ r, o: get(r.a === id ? r.b : r.a) })).filter(x => x.o);
  const groups = all('group').filter(g => (g.members || []).includes(id));
  const ints = inters().filter(x => (x.people || []).includes(id));
  const evs = all('event').filter(e => (e.people || []).includes(id) && e.date).sort((a, b) => b.date.localeCompare(a.date));
  const tl = [...ints.map(x => ({ d: x.date, t: `<b${isMissed(x) ? ' style="color:#ff8aa0"' : ''}>${isMissed(x) ? 'MISSED ' : ''}${esc((x.type || '').toUpperCase())}</b> ${esc(x.note || '')}` })), ...evs.map(e => ({ d: e.date, t: `<b>EVENT</b> ${esc(e.title)}${e.status === 'met' ? ' · met' : e.status === 'missed' ? ' · <span style="color:#ff8aa0">missed</span>' : ''}` })), ...memoriesOf(id).map(m => ({ d: m.date, t: `<button class="tlmem" data-act="viewMemory" data-id="${m.id}">${safePhoto(m.photo) ? `<img alt="" src="${safePhoto(m.photo)}">` : ''}<span><b>MEMORY</b> ${esc(m.text || '')}</span></button>` })), ...(c.met ? [{ d: c.met, t: `<b>FIRST MET</b> ${esc(c.metWhere || '')} ${esc(c.metHow || '')}` }] : [])].filter(x => parse(x.d)).sort((a, b) => b.d.localeCompare(a.d));
  const kv = [['Nickname', c.nick], ['Phone', c.phone], ['Email', c.email], ['City', c.city], ['Hometown', c.home], ['Work', c.work], ['Education', c.edu], ['First met', c.met && fmt(parse(c.met)) + (c.metWhere ? ' · ' + c.metWhere : '')], ['How', c.metHow], ['Likes', c.likes], ['Dislikes', c.dislikes], ['Keep in touch', keepDays(c) ? 'every ' + keepDays(c) + ' days' : 'off']].filter(x => x[1]);
  const tel = (c.phone || '').replace(/[^\d+]/g, ''), wa = tel.replace(/^\+/, '');
  const missing = ['phone', 'birthday', 'city', 'work'].filter(k => !c[k]);
  $('#drawer').innerHTML = `<button class="btn sm x" data-act="close"><span>CLOSE ✕</span></button>
  <div class="pf-cat" style="color:${col}">${topCat(c) ? CATS[topCat(c)][0] : ''}${catsRanked(c).length > 1 ? `<small> · also ${catsRanked(c).slice(1).map(k => CATS[k][0].toLowerCase()).join(', ')}</small>` : ''}</div>
  <div class="pf-top">${avatar(c)}<div><div class="pf-name">${esc(c.name)}</div><div class="muted">Last talked ${ago(daysSince(c.id))}</div></div></div>
  ${tel || c.email ? `<div class="tools pf-sec pfgrid">${tel ? `<a class="mini" href="tel:${esc(tel)}">${ICO.phone} CALL</a><a class="mini" href="https://wa.me/${esc(wa)}" target="_blank" rel="noopener">WHATSAPP</a>` : ''}${c.email ? `<a class="mini" href="mailto:${esc(c.email)}">EMAIL</a>` : ''}</div>` : ''}
  <div class="tools pf-sec pfgrid">${B('✓ LOGGED A CALL', 'quickLog', 'cy sm', `data-id="${id}" title="Log a call with ${esc(c.name)} today"`)}${B('LOG…', 'logInter', 'red sm', `data-id="${id}" title="Log a call, meeting or visit with details"`)}${B('EDIT', 'editContact', 'sm', `data-id="${id}"`)}${B('LINK', 'newRel', 'sm', `data-id="${id}"`)}${B('+ EVENT', 'newEventWith', 'sm', `data-id="${id}"`)}${B('+ MEMORY', 'newMemory', 'sm', `data-id="${id}"`)}</div>
  ${missing.length ? `<p class="muted pf-sec">Add ${missing.join(', ')} any time with <button class="mini" data-act="editContact" data-id="${id}">EDIT</button></p>` : ''}
  <dl class="kv">${kv.map(([k, v]) => `<dt>${k}</dt><dd>${esc(v)}</dd>`).join('')}</dl>
  ${c.tags ? `<div class="pf-sec">${String(c.tags).split(',').map(t => t.trim()).filter(Boolean).map(t => `<span class="tag">${esc(t)}</span>`).join('')}</div>` : ''}
  <div class="sect">DATES</div><div class="list pf-sec">${datesOf(c).map(d => { const n = nextOcc(d.date); return `<div class="li"><div class="big">${diff(today(), n)}</div><div class="grow"><b>${esc(d.label)}</b><div class="muted">${fmt(parse(d.date))} · next ${fmt(n)}</div></div></div>`; }).join('') || '<p class="muted">No dates saved.</p>'}</div>
  <div class="sect">GIFT IDEAS</div><div class="pf-sec gifts">${giftsOf(id).map(g => `<div class="gift ${g.given ? 'done' : ''}"><button class="mini" data-act="giftToggle" data-id="${g.id}" aria-label="${g.given ? 'Mark as not given' : 'Mark as given'}">${g.given ? '↺' : '✓'}</button><span class="grow">${esc(g.text)}${g.given ? ` <small class="muted">· given ${fmt(parse(g.given))}</small>` : ''}</span><button class="mini r" data-act="giftDel" data-id="${g.id}" aria-label="Delete idea">✕</button></div>`).join('')}<form class="giftf" data-cid="${id}"><input name="gift" maxlength="200" placeholder="Add a gift idea, e.g. a Kindle" aria-label="New gift idea"><button class="mini">ADD</button></form>${nextDate(c) && giftsOf(id).some(g => !g.given) ? `<p class="muted" style="margin:4px 0 0;font-size:var(--fs-xs)">You'll get a reminder 2 weeks before ${esc(nextDate(c).d.label.toLowerCase())}.</p>` : ''}</div>
  ${memoriesOf(id).length ? `<div class="sect">MEMORIES</div><div class="pf-sec mems">${memoriesOf(id).slice(0, 12).map(m => `<button class="mem" data-act="viewMemory" data-id="${m.id}" title="${esc(m.text)}">${safePhoto(m.photo) ? `<img alt="${esc(m.text)}" src="${safePhoto(m.photo)}">` : `<span>${esc((m.text || '').slice(0, 40))}</span>`}<small>${fmt(parse(m.date))}</small></button>`).join('')}</div>` : ''}
  <div class="sect">CIRCLES</div><div class="pf-sec">${groups.map(g => `<span class="tag" style="border-color:${safeColor(g.color)}">${esc(g.name)}</span>`).join('') || '<span class="muted">Not in any circle</span>'}</div>
  <div class="sect">CONNECTIONS</div><div class="pf-sec">${rels.map(x => `<button class="mini" data-open="${x.o.id}" style="margin:2px">${esc(x.o.name)} · ${esc(x.r.type)}</button>`).join('') || '<span class="muted">No links yet</span>'}</div>
  ${c.notes ? `<div class="sect">NOTES</div><p class="pf-sec" style="white-space:pre-wrap">${esc(c.notes)}</p>` : ''}
  <div class="sect">TIMELINE</div><div class="tl">${tl.slice(0, 40).map(x => `<div><div class="muted">${fmt(parse(x.d))}</div>${x.t}</div>`).join('') || '<p class="muted">Log a call or meeting to start the timeline.</p>'}</div>`;
  const dr = $('#drawer'), fresh = !quiet && (!dr.classList.contains('open') || dr.dataset.id !== id); dr.dataset.id = id;
  if (fresh && !still) { [...dr.children].forEach((x, i) => x.style.setProperty('--i', Math.min(i, 16))); dr.classList.remove('enter'); void dr.offsetWidth; dr.classList.add('enter'); clearTimeout(dr._t); dr._t = setTimeout(() => dr.classList.remove('enter'), 1100); if (!quiet) dr.scrollTop = 0; }
  if (ui.giftFocus) { ui.giftFocus = false; dr.querySelector('.giftf input')?.focus(); }
  dr.classList.add('open');
  if (!quiet) $$('.row[data-open]').forEach(r => r.classList.toggle('on', r.dataset.open === id));
}
function closeProfile() { ui.sel = null; $('#drawer').classList.remove('open'); $$('.row.on').forEach(r => r.classList.remove('on')); }

/* HISTORY */
function vHistory() {
  const t = tabOf('history'), ms = missedList();
  let rows = [];
  const ev2row = e => ({ id: e.id, kind: 'event', date: e.date, type: e.status === 'missed' || (parse(e.date) < today() && !e.status) ? (e.status === 'missed' ? 'MISSED EVENT' : 'NOT CONFIRMED') : 'EVENT', miss: e.status === 'missed' || (parse(e.date) < today() && !e.status), title: e.title, note: [e.place, (e.people || []).map(firstName).filter(Boolean).join(', ')].filter(Boolean).join(' · '), right: e.time || '' });
  const in2row = x => ({ id: x.id, kind: 'inter', date: x.date, type: (isMissed(x) ? 'MISSED ' : '') + (x.type || '').toUpperCase(), miss: isMissed(x), title: (x.people || []).map(p => get(p)?.name).filter(Boolean).join(', ') || '—', note: x.note, right: '' });
  if (t === 'Missed') rows = ms.map(m => m.kind === 'event' ? ev2row(m.e) : in2row(m.x));
  else {
    if (t !== 'Events') for (const x of inters()) { if (t === 'Calls' && !/call/.test(x.type)) continue; if (t === 'Meetings' && !/meeting|visit/.test(x.type)) continue; rows.push(in2row(x)); }
    if (t === 'All' || t === 'Events') for (const e of all('event')) { const d = parse(e.date); if (d && (t === 'Events' || d <= today())) rows.push(ev2row(e)); }
    rows.sort((a, b) => b.date.localeCompare(a.date));
  }
  const sel = rows.find(r => r.id === ui.hsel);
  const hj = ui.hjust; ui.hjust = null;
  const detail = sel ? `<div class="glass panel inline-detail${sel.id === hj ? ' just' : ''}" style="margin:4px 0 10px"><div class="sect">${esc(fmtLong(parse(sel.date)).toUpperCase())}</div><p style="margin:0 0 10px">${esc(sel.title)}${sel.note ? '<br><span class="muted">' + esc(sel.note) + '</span>' : ''}</p><div class="tools">${sel.kind === 'inter' ? B('EDIT', 'editInter', 'sm', `data-id="${sel.id}"`) + (sel.miss ? B('CALLED BACK', 'calledBack', 'sm cy', `data-id="${sel.id}"`) : '') + B('DELETE', 'delInter', 'sm red', `data-id="${sel.id}"`) : B('EDIT', 'editEvent', 'sm', `data-id="${sel.id}"`) + (parse(sel.date) <= today() ? B('IT HAPPENED', 'eventDone', 'sm cy', `data-id="${sel.id}"`) + B('MISSED IT', 'eventMissed', 'sm red', `data-id="${sel.id}"`) : '')}</div></div>` : '';
  return head('HISTORY', `${inters().length} calls and meetings · ${all('event').length} events`, B('+ LOG', 'logInter', 'red') + B('+ EVENT', 'newEvent')) + tabsw('history', { Missed: ms.length }) +
  body(rows.length ? `<div class="hist" data-list>${rows.slice(0, 300).map((r, i) => { const d = parse(r.date), dw = d.getDay(); return `<button class="hrow ${r.id === ui.hsel ? 'on' : ''}" style="--i:${Math.min(i, 14)}" data-n="${i + 1}" data-hsel="${r.id}"><span class="dt">${md(d)}</span><span class="wd" style="${dw === 0 ? 'background:var(--red)' : dw === 6 ? 'background:var(--cyan)' : ''}"><span>${WD[dw]}</span></span><span class="ty ${r.miss ? 'miss' : ''}">${esc(r.type)}</span><span class="tt">${esc(r.title)}${r.note ? ` <small>· ${esc(r.note)}</small>` : ''}</span><span class="tm">${esc(r.right || (d.getFullYear() !== today().getFullYear() ? d.getFullYear() : ''))}</span></button>${r.id === ui.hsel ? detail : ''}`; }).join('')}</div>`
  : `<div class="glass empty"><div class="sect">${t === 'Missed' ? 'Nothing missed' : 'No history yet'}</div><p class="muted">${t === 'Missed' ? 'Past events you did not confirm, and calls you logged as missed, show up here.' : 'Log a call, meeting or visit and it appears here with its date.'}</p>${t === 'Missed' ? '' : B('+ LOG', 'logInter', 'red')}</div>`);
}

/* CIRCLES */
function vGroups() {
  const gs = all('group').sort((a, b) => (a.name || '').localeCompare(b.name || ''));
  ui.groupSel = ui.groupSel.filter(id => get(id));
  const membersOf = g => (g.members || []).map(get).filter(c => c && !c.archived).sort((a, b) => (a.name || '').localeCompare(b.name || ''));
  const chips = list => `<div class="gpeople">${list.map(c => `<button class="gp" data-open="${c.id}">${avatar(c)}<span>${esc(c.name)}</span></button>`).join('')}</div>`;
  const sels = ui.groupSel.map(get);
  let panel = '';
  if (ui.gcommon) {
    // find people who are in ALL the picked circles (any number of circles)
    const common = sels.length ? membersOf(sels[0]).filter(c => sels.every(g => (g.members || []).includes(c.id))) : [];
    // with 3 or more circles, also list people in at least 2 (but not all) of them
    const some = sels.length > 2 ? people().filter(c => !c.archived).map(c => ({ c, n: sels.filter(g => (g.members || []).includes(c.id)).length })).filter(x => x.n > 1 && x.n < sels.length).sort((a, b) => b.n - a.n || (a.c.name || '').localeCompare(b.c.name || '')) : [];
    const chipsN = list => `<div class="gpeople">${list.map(({ c, n }) => `<button class="gp" data-open="${c.id}">${avatar(c)}<span>${esc(c.name)}</span><small class="muted">${n}/${sels.length}</small></button>`).join('')}</div>`;
    const multi = people().filter(c => !c.archived).map(c => ({ c, n: gs.filter(g => (g.members || []).includes(c.id)).length })).filter(x => x.n > 1);
    panel = `<div class="glass panel gpanel sticky"><div class="gphead"><div class="sect">${sels.length < 2 ? 'FIND PEOPLE IN COMMON' : `IN ALL ${sels.length} CIRCLES · ${common.length} ${common.length === 1 ? 'PERSON' : 'PEOPLE'}`}</div><span>${sels.length ? B('CLEAR', 'gClear', 'sm') : ''}${B('DONE', 'gCommon', 'sm red')}</span></div>
    ${sels.length ? `<div class="gtags">${sels.map(g => `<button class="gtag" style="--c:${safeColor(g.color)}" data-gsel="${g.id}" title="Remove">${esc(g.name)} ✕</button>`).join('')}</div>` : ''}
    ${sels.length < 2 ? `<p class="muted" style="margin:6px 0 0">Tap two or more circles below. You will see the people who are in all of them.${multi.length ? ` ${multi.length} ${multi.length === 1 ? 'person is' : 'people are'} in more than one circle.` : ''}</p>` : (common.length ? chips(common) : '<p class="muted" style="margin:6px 0 0">Nobody is in all of these circles.</p>') + (some.length ? `<div class="sect" style="margin:14px 0 0">IN MORE THAN ONE OF THESE · ${some.length}</div>${chipsN(some)}` : '')}</div>`;
  } else if (sels[0]) {
    const g = sels[0], ms = membersOf(g);
    panel = `<div class="glass panel gpanel inline-detail" style="--c:${safeColor(g.color)}"><div class="gphead"><div class="sect">${esc(g.name).toUpperCase()} · ${ms.length} ${ms.length === 1 ? 'PERSON' : 'PEOPLE'}</div><span>${B('EDIT', 'editGroup', 'sm', `data-id="${g.id}"`)}${B('CLOSE', 'gClear', 'sm')}</span></div>${ms.length ? chips(ms) : '<p class="muted" style="margin:6px 0 0">No one in this circle yet. Tap EDIT to add people.</p>'}</div>`;
  }
  const overlap = ui.gcommon ? panel : '';
  return head('CIRCLES', `${gs.length} circles · ${ui.gcommon ? 'pick circles to find people in common' : 'tap a circle to see its people'}`, (gs.length > 1 ? `<button class="chip ${ui.gcommon ? 'on' : ''}" data-act="gCommon" aria-pressed="${!!ui.gcommon}">PEOPLE IN COMMON</button>` : '') + B('+ NEW CIRCLE', 'newGroup', 'red')) +
  body(overlap + (sharedIn().length ? `<div class="sect">SHARED WITH YOU</div><div class="gcards" style="margin-bottom:18px">${sharedIn().map((sh, i) => `<div class="gcard shared" style="--i:${i};--c:${safeColor(sh.group.color)}"><div class="gname">${esc(sh.group.name)}</div><div class="muted">Shared by ${esc(sh.ownerName)} · ${(sh.events || []).length} events</div><div class="faces">${(sh.contacts || []).slice(0, 8).map(c => avatar(c)).join('')}</div><div style="display:flex;justify-content:space-between;align-items:center;margin-top:8px;gap:6px;flex-wrap:wrap"><b style="font:italic 800 17px var(--cond)">${(sh.contacts || []).length} MEMBERS</b><span><button class="mini" data-act="sharedNew" data-o="${sh.ownerId}" data-g="${esc(sh.group.id)}">+ EVENT</button> <button class="mini" data-go="calendar">CALENDAR</button> <button class="mini r" data-act="leaveShare" data-o="${sh.ownerId}" data-g="${esc(sh.group.id)}">LEAVE</button></span></div></div>`).join('')}</div><div class="sect">YOUR CIRCLES</div>` : '') + (gs.length ? `<div class="gcards">${gs.map((g, i) => { const ms = (g.members || []).map(get).filter(Boolean); return `<div class="gcard ${ui.groupSel.includes(g.id) ? 'sel' : ''}" style="--i:${i};--c:${safeColor(g.color)}" data-gsel="${g.id}" tabindex="0" role="button"><div class="gname">${esc(g.name)}</div><div class="muted">${esc(g.desc || '')}</div><div class="faces">${ms.slice(0, 8).map(c => avatar(c)).join('')}</div><div style="display:flex;justify-content:space-between;align-items:center;margin-top:8px;gap:6px;flex-wrap:wrap"><b style="font:italic 800 17px var(--cond)">${ms.length} MEMBERS</b><span class="${ui.groupSel.includes(g.id) ? 'light' : ''}"><button class="mini" data-act="editGroup" data-id="${g.id}">EDIT</button> <button class="mini" data-act="shareGroup" data-id="${g.id}">${sharedOut(g.id).length ? 'SHARED · ' + sharedOut(g.id).length : 'SHARE'}</button> <button class="mini" data-act="groupNet" data-id="${g.id}">GRAPH</button></span></div></div>${!ui.gcommon && ui.groupSel[0] === g.id ? panel : ''}`; }).join('')}</div>` : (people().length ? `<div class="glass empty"><div class="sect">No circles yet</div><p class="muted">Group people by college, office, family or any circle you like.</p>${B('+ NEW CIRCLE', 'newGroup', 'red')}</div>` : emptyState())));
}

/* NETWORK: people grouped into circle clusters, curved links, photo/initial badges, highlight on hover or tap */
let N = null;
const imgCache = new Map();
function photoImg(c) { const p = safePhoto(c.photo); if (!p) return null; let im = imgCache.get(c.id); if (!im || im.src !== p) { im = new Image(); im.onload = () => { if (N) N.dirty = true; }; im.src = p; imgCache.set(c.id, im); } return im.complete && im.naturalWidth ? im : null; }
function netClusters() {
  const gs = all('group').filter(g => (g.members || []).some(m => get(m))).sort((a, b) => (a.members || []).length - (b.members || []).length);
  const home = {}; for (const g of gs) for (const m of g.members || []) if (get(m) && !home[m]) home[m] = g.id; // smallest circle wins
  return { gs, home };
}
function vNetwork() {
  const { gs } = netClusters();
  const types = [...new Set(all('rel').map(r => r.type))];
  return head('NETWORK', `${people().length} people · ${all('rel').length} links · ${gs.length} circles`, `<label class="search"><span class="vh">Find a person</span><input id="nq" placeholder="Find a person…" autocomplete="off"></label>` + B('+ LINK', 'newRel', 'red')) +
  `<div class="filters netchips"><button class="chip ${!ui.netGroup ? 'on' : ''}" data-netg="">ALL</button>${gs.map(g => `<button class="chip ${ui.netGroup === g.id ? 'on' : ''}" data-netg="${g.id}" style="border-color:${safeColor(g.color)}"><i style="background:${safeColor(g.color)}"></i>${esc(g.name)}</button>`).join('')}</div>` +
  `<div class="scroll" style="overflow:hidden"><div class="netcol">` + (people().length ? `<div class="netwrap" style="flex:1"><canvas id="net" aria-label="Relationship network"></canvas><div class="netinfo" id="netinfo"></div><div class="netctl"><button class="mini" data-act="netZoom" data-v="1.25" aria-label="Zoom in">${ICO.plus}</button><button class="mini" data-act="netZoom" data-v="0.8" aria-label="Zoom out">${ICO.minus}</button><button class="mini" data-act="netFit">FIT</button><button class="mini ${ui.netNames ? 'on' : ''}" data-act="netNames">NAMES</button></div></div><div class="legend">${types.map(k => `<span><i style="background:${RELS[k] || '#C9F4FF'}"></i>${esc(k)}</span>`).join('')}<span class="muted">Tap a person to see their connections · tap empty space to clear</span></div>` : emptyState()) + `</div></div>`;
}
function startNet() {
  try { drawNet(); } catch (err) {
    stopNet(); const w = $('.netwrap'); if (w) w.innerHTML = `<div class="glass empty" style="margin-top:20px"><div class="sect">The network could not be drawn on this device</div><p class="muted">${esc(err.message || '')}</p><p class="muted">Try updating the browser, or open Circles to see who is in each group.</p>${B('OPEN CIRCLES', 'goCircles', 'sm')}</div>`;
    console.error(err);
  }
}
function drawNet() {
  const cv = $('#net'); if (!cv) return; const ctx = cv.getContext('2d'); if (!ctx) throw new Error('This browser has no drawing surface for the graph.');
  const ps = people(), { gs, home } = netClusters(), k = cache();
  const W = () => cv.clientWidth, H = () => cv.clientHeight;
  // cluster centres on a ring, "no circle" in the middle
  const cl = {}; const R = 80 + gs.length * 30;
  gs.forEach((g, i) => { const a = i / gs.length * Math.PI * 2 - Math.PI / 2; cl[g.id] = { id: g.id, g, x: Math.cos(a) * R, y: Math.sin(a) * R, col: hex6(g.color) }; });
  cl._none = { id: '_none', g: null, x: 0, y: 0, col: '#9AA3B8' };
  const nodes = [], idx = {};
  ps.forEach((c, i) => { const ck = cl[home[c.id]] || cl._none; const a = i * 2.399, rr = 14 * Math.sqrt(i % 12 + 1); const n = { id: c.id, c, cl: ck, x: ck.x + Math.cos(a) * rr, y: ck.y + Math.sin(a) * rr, vx: 0, vy: 0, r: 16 + Math.min(6, (k.relc[c.id] || 0)), col: hex6(catCol(c)) }; idx[c.id] = n; nodes.push(n); });
  const edges = all('rel').filter(r => idx[r.a] && idx[r.b] && r.a !== r.b).map(r => ({ s: idx[r.a], t: idx[r.b], col: RELS[r.type] || '#C9F4FF', type: r.type }));
  const nb = {}; for (const e of edges) { (nb[e.s.id] = nb[e.s.id] || new Set()).add(e.t.id); (nb[e.t.id] = nb[e.t.id] || new Set()).add(e.s.id); }
  N = { cv, ctx, nodes, edges, idx, nb, cl, cam: { x: 0, y: 0, k: 1 }, target: null, drag: null, hover: null, sel: ui.sel && idx[ui.sel] ? ui.sel : null, group: ui.pendingGroup || ui.netGroup || '', find: '', alpha: 0, raf: 0, dirty: true };
  ui.pendingGroup = null; ui.netGroup = N.group;
  const tick = a => {
    for (let i = 0; i < nodes.length; i++) for (let j = i + 1; j < nodes.length; j++) { const p = nodes[i], q = nodes[j]; let dx = q.x - p.x, dy = q.y - p.y; const d2 = Math.max(100, dx * dx + dy * dy), min = p.r + q.r + 14; if (d2 > 40000) continue; const f = (p.cl === q.cl ? 500 : 1400) / d2 * a + (d2 < min * min ? .4 * a : 0); dx *= f / Math.sqrt(d2) * 10; dy *= f / Math.sqrt(d2) * 10; p.vx -= dx; p.vy -= dy; q.vx += dx; q.vy += dy; }
    for (const e of edges) { if (e.s.cl !== e.t.cl) continue; const dx = e.t.x - e.s.x, dy = e.t.y - e.s.y, d = Math.hypot(dx, dy) || 1; const f = (d - 60) / d * .02 * a; e.s.vx += dx * f; e.s.vy += dy * f; e.t.vx -= dx * f; e.t.vy -= dy * f; }
    for (const n of nodes) { n.vx += (n.cl.x - n.x) * .03 * a; n.vy += (n.cl.y - n.y) * .03 * a; n.vx *= .6; n.vy *= .6; const v = Math.hypot(n.vx, n.vy); if (v > 5) { n.vx *= 5 / v; n.vy *= 5 / v; } if (n !== N.drag) { n.x += n.vx; n.y += n.vy; } }
  };
  for (let i = 0; i < 500; i++) tick(1 - i / 560);
  const hulls = () => Object.values(cl).map(c => { const ms = nodes.filter(n => n.cl === c); if (!ms.length) return null; const x = ms.reduce((s, n) => s + n.x, 0) / ms.length, y = ms.reduce((s, n) => s + n.y, 0) / ms.length; const r = Math.max(46, ...ms.map(n => Math.hypot(n.x - x, n.y - y) + n.r + 16)); return { c, x, y, r, n: ms.length }; }).filter(Boolean);
  let H0 = hulls();
  const bounds = list => { let a = 1e9, b = 1e9, c = -1e9, d = -1e9; for (const h of list) { a = Math.min(a, h.x - h.r); b = Math.min(b, h.y - h.r - 20); c = Math.max(c, h.x + h.r); d = Math.max(d, h.y + h.r); } return { a, b, c, d }; };
  const camFor = bb => { const kk = Math.min(1.8, Math.max(.3, Math.min((W() - 40) / (bb.c - bb.a || 1), (H() - 40) / (bb.d - bb.b || 1)))); return { k: kk, x: -(bb.a + bb.c) / 2 * kk, y: -(bb.b + bb.d) / 2 * kk }; };
  const fitCam = (smooth = true) => { const list = N.group ? H0.filter(h => h.c.id === N.group) : H0; const t = camFor(bounds(list.length ? list : H0)); if (smooth) N.target = t; else N.cam = t; N.dirty = true; };
  N.fit = () => fitCam(true);
  N.focusGroup = gid => { N.group = gid; N.sel = null; $('#netinfo').innerHTML = ''; fitCam(true); };
  const size = () => { const dpr = devicePixelRatio || 1; cv.width = W() * dpr; cv.height = H() * dpr; ctx.setTransform(dpr, 0, 0, dpr, 0, 0); N.dirty = true; };
  size(); fitCam(false);
  if (!still && $('#main').classList.contains('anim')) { const t = { ...N.cam }; N.cam = { ...t, k: t.k * .55 }; N.target = t; } // zoom in on arrival
  if ('ResizeObserver' in window) { N.ro = new ResizeObserver(size); N.ro.observe(cv); } else { addEventListener('resize', size); N.ro = { disconnect: () => removeEventListener('resize', size) }; }
  const toW = (px, py) => ({ x: (px - W() / 2 - N.cam.x) / N.cam.k, y: (py - H() / 2 - N.cam.y) / N.cam.k });
  const hit = (px, py) => { const p = toW(px, py); let best = null, bd = 1e9; for (const n of nodes) { const d = Math.hypot(n.x - p.x, n.y - p.y); if (d < n.r + 8 / N.cam.k && d < bd) { bd = d; best = n; } } return best; };
  const zoomAt = (f, px = W() / 2, py = H() / 2) => { N.target = null; const before = toW(px, py); N.cam.k = Math.min(3.5, Math.max(.25, N.cam.k * f)); N.cam.x = px - W() / 2 - before.x * N.cam.k; N.cam.y = py - H() / 2 - before.y * N.cam.k; N.dirty = true; };
  N.zoom = f => zoomAt(f);
  const info = n => { if (!n) { $('#netinfo').innerHTML = ''; return; } const c = n.c; const list = [...(N.nb[c.id] || [])].map(id => { const e = edges.find(e => (e.s.id === c.id && e.t.id === id) || (e.t.id === c.id && e.s.id === id)); return { o: get(id), type: e?.type }; }).filter(x => x.o); $('#netinfo').innerHTML = `<div class="glass panel" style="padding:12px 14px"><div style="display:flex;gap:10px;align-items:center">${avatar(c)}<div><div style="font:italic 900 22px/1 var(--cond)">${esc(c.name)}</div><div class="muted">${catNames(c)}${n.cl.g ? ' · ' + esc(n.cl.g.name) : ''}</div></div></div><div style="margin:8px 0;max-height:150px;overflow:auto">${list.map(x => `<button class="mini" data-netsel="${x.o.id}" style="margin:2px"><i style="display:inline-block;width:8px;height:8px;border-radius:50%;background:${RELS[x.type] || '#C9F4FF'}"></i>${esc(x.o.name)}</button>`).join('') || '<span class="muted">No links yet</span>'}</div><div class="tools"><button class="mini" data-open="${c.id}">OPEN PROFILE</button><button class="mini" data-act="newRel" data-id="${c.id}">+ LINK</button></div></div>`; };
  N.select = id => { N.sel = id; info(idx[id]); N.dirty = true; };
  let down = null, moved = false, pinch = null; const pts = new Map();
  cv.onpointerdown = e => { cv.setPointerCapture(e.pointerId); pts.set(e.pointerId, { x: e.clientX, y: e.clientY }); if (pts.size === 2) { const [p1, p2] = [...pts.values()]; pinch = { d: Math.hypot(p1.x - p2.x, p1.y - p2.y) }; down = null; return; } const r = cv.getBoundingClientRect(); const px = e.clientX - r.left, py = e.clientY - r.top; down = { px, py, cx: N.cam.x, cy: N.cam.y, n: hit(px, py) }; moved = false; N.target = null; cv.style.cursor = 'grabbing'; };
  cv.onpointermove = e => { const r = cv.getBoundingClientRect(); const px = e.clientX - r.left, py = e.clientY - r.top;
    if (pts.has(e.pointerId)) pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pinch && pts.size === 2) { const [p1, p2] = [...pts.values()]; const d = Math.hypot(p1.x - p2.x, p1.y - p2.y); zoomAt(d / pinch.d, (p1.x + p2.x) / 2 - r.left, (p1.y + p2.y) / 2 - r.top); pinch.d = d; return; }
    if (!down) { if (e.pointerType === 'mouse') { const h = hit(px, py); if (h !== N.hover) { N.hover = h; N.dirty = true; } cv.style.cursor = h ? 'pointer' : 'grab'; } return; }
    if (Math.hypot(px - down.px, py - down.py) > 5) moved = true; if (!moved) return;
    if (down.n) { const p = toW(px, py); down.n.x = p.x; down.n.y = p.y; N.drag = down.n; } else { N.cam.x = down.cx + px - down.px; N.cam.y = down.cy + py - down.py; } N.dirty = true; };
  cv.onpointerup = e => { pts.delete(e.pointerId); if (pts.size < 2) pinch = null; if (down && !moved) { if (down.n) { N.sel = N.sel === down.n.id ? null : down.n.id; info(N.sel ? down.n : null); } else { N.sel = null; info(null); } } if (N.drag) { H0 = hulls(); } down = null; N.drag = null; cv.style.cursor = 'grab'; N.dirty = true; };
  cv.onpointerleave = () => { if (N.hover) { N.hover = null; N.dirty = true; } };
  cv.onwheel = e => { e.preventDefault(); const r = cv.getBoundingClientRect(); zoomAt(e.deltaY < 0 ? 1.12 : .89, e.clientX - r.left, e.clientY - r.top); };
  const loop = () => {
    if (N.target) { const t = N.target; N.cam.x += (t.x - N.cam.x) * .18; N.cam.y += (t.y - N.cam.y) * .18; N.cam.k += (t.k - N.cam.k) * .18; if (Math.abs(t.k - N.cam.k) < .002 && Math.abs(t.x - N.cam.x) < .5) { N.cam = { ...t }; N.target = null; } N.dirty = true; }
    if (N.drag) H0 = hulls();
    if (N.dirty && !document.hidden) { N.dirty = false; try { draw(); } catch (err) { console.error(err); } }
    N.raf = requestAnimationFrame(loop);
  };
  const focusSet = () => { const f = N.sel || N.hover?.id; if (f) return new Set([f, ...(N.nb[f] || [])]); if (N.find) return new Set(nodes.filter(n => (n.c.name || '').toLowerCase().includes(N.find)).map(n => n.id)); if (N.group) return new Set(nodes.filter(n => (get(N.group)?.members || []).includes(n.id)).map(n => n.id)); return null; };
  const draw = () => {
    const w = W(), h = H(), kk = N.cam.k; ctx.clearRect(0, 0, w, h);
    ctx.save(); ctx.translate(w / 2 + N.cam.x, h / 2 + N.cam.y); ctx.scale(kk, kk);
    const F = focusSet(), focusId = N.sel || N.hover?.id;
    // circle clusters
    for (const hh of H0) { const on = !N.group || N.group === hh.c.id; ctx.globalAlpha = on ? 1 : .35; ctx.beginPath(); ctx.arc(hh.x, hh.y, hh.r, 0, 7); const g = ctx.createRadialGradient(hh.x, hh.y, hh.r * .2, hh.x, hh.y, hh.r); g.addColorStop(0, hh.c.col + '22'); g.addColorStop(1, hh.c.col + '08'); ctx.fillStyle = g; ctx.fill(); ctx.setLineDash([6, 6]); ctx.lineWidth = 1.5 / kk; ctx.strokeStyle = hh.c.col + (on ? 'aa' : '55'); ctx.stroke(); ctx.setLineDash([]);
      const label = hh.c.g ? hh.c.g.name.toUpperCase() : 'NOT IN A CIRCLE'; ctx.font = `italic 800 ${Math.max(12, 15 / Math.max(.7, kk))}px "Barlow Condensed"`; const tw = ctx.measureText(label).width; ctx.fillStyle = hh.c.col; ctx.fillRect(hh.x - tw / 2 - 8, hh.y - hh.r - 12, tw + 16, 20 / Math.max(.7, kk) + 2); ctx.fillStyle = '#07070D'; ctx.textAlign = 'center'; ctx.textBaseline = 'top'; ctx.fillText(label, hh.x, hh.y - hh.r - 10); }
    ctx.globalAlpha = 1; ctx.textBaseline = 'alphabetic';
    // links as soft curves
    for (const e of edges) { const on = !F || (focusId ? (e.s.id === focusId || e.t.id === focusId) : (F.has(e.s.id) && F.has(e.t.id))); ctx.globalAlpha = on ? (F ? .95 : (e.s.cl === e.t.cl ? .6 : .16)) : .05; ctx.strokeStyle = e.col; ctx.lineWidth = (on && F ? 2.6 : 1.6) / Math.max(.7, kk);
      const mx = (e.s.x + e.t.x) / 2, my = (e.s.y + e.t.y) / 2, dx = e.t.x - e.s.x, dy = e.t.y - e.s.y; const bend = .18; ctx.beginPath(); ctx.moveTo(e.s.x, e.s.y); ctx.quadraticCurveTo(mx - dy * bend, my + dx * bend, e.t.x, e.t.y); ctx.stroke(); }
    // people badges
    const showNames = ui.netNames || kk > 1.05;
    for (const n of nodes) { const on = !F || F.has(n.id), isSel = n.id === N.sel, isHover = n === N.hover; ctx.globalAlpha = on ? 1 : .18;
      const r = n.r * (isSel || isHover ? 1.2 : 1);
      ctx.beginPath(); ctx.arc(n.x, n.y + 2, r + 2, 0, 7); ctx.fillStyle = 'rgba(0,0,0,.35)'; ctx.fill();
      ctx.beginPath(); ctx.arc(n.x, n.y, r, 0, 7); ctx.fillStyle = '#0b1650'; ctx.fill(); ctx.fillStyle = n.col + '40'; ctx.fill();
      const im = photoImg(n.c); if (im) { ctx.save(); ctx.beginPath(); ctx.arc(n.x, n.y, r - 2, 0, 7); ctx.clip(); ctx.drawImage(im, n.x - r, n.y - r, r * 2, r * 2); ctx.restore(); }
      else { ctx.fillStyle = '#F4F8FF'; ctx.font = `italic 800 ${r * .95}px "Barlow Condensed"`; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(initials(n.c.name), n.x, n.y + 1); ctx.textBaseline = 'alphabetic'; }
      ctx.lineWidth = (isSel ? 4 : 2.5); ctx.strokeStyle = isSel ? '#E5173F' : n.col; ctx.beginPath(); ctx.arc(n.x, n.y, r, 0, 7); ctx.stroke();
      if (on && (showNames || isSel || isHover || (F && F.has(n.id)))) { const nm = (n.c.name || '').split(' ').slice(0, 2).join(' '); const fs = Math.max(11, 13 / Math.max(.8, kk)); ctx.font = `600 ${fs}px Barlow`; const tw = ctx.measureText(nm).width; ctx.fillStyle = isSel ? '#F4F8FF' : 'rgba(4,10,44,.85)'; ctx.fillRect(n.x - tw / 2 - 5, n.y + r + 4, tw + 10, fs + 6); ctx.fillStyle = isSel ? '#07070D' : '#F4F8FF'; ctx.textAlign = 'center'; ctx.textBaseline = 'top'; ctx.fillText(nm, n.x, n.y + r + 7); ctx.textBaseline = 'alphabetic'; }
    }
    ctx.restore(); ctx.globalAlpha = 1; };
  loop();
  $('#nq').oninput = e => { N.find = e.target.value.trim().toLowerCase(); N.sel = null; info(null); N.dirty = true; };
  if (N.sel) info(idx[N.sel]);
}
function stopNet() { if (N) { cancelAnimationFrame(N.raf); N.ro && N.ro.disconnect(); N.raf = 0; } }

/* CALENDAR */
function itemsOn(d) { const k = ymd(d), mmdd = k.slice(5), past = d < today(); const out = []; for (const c of people()) for (const x of datesOf(c)) if (x.date.slice(5) === mmdd) out.push({ cls: 'b', t: (c.name || '').split(' ')[0] + ' · ' + x.label, id: c.id }); for (const e of all('event')) if (e.date === k) out.push({ cls: e.status === 'missed' || (past && !e.status) ? 'm' : 'e', t: (e.time ? e.time + ' ' : '') + e.title + (e.by ? ' (added by ' + e.by + ')' : '') + (e.status === 'met' ? ' ✓' : e.status === 'missed' ? ' · missed' : e.status === 'skipped' ? ' · skipped' : ''), ev: e.id, ask: past && !e.status }); for (const c of sharedContacts()) for (const x of datesOf(c)) if (x.date.slice(5) === mmdd) out.push({ cls: 'b', t: (c.name || '').split(' ')[0] + ' · ' + x.label + ' · ' + c._sh.group.name }); for (const e of sharedEvents()) if (e.date === k) out.push({ cls: 'e', t: (e.time ? e.time + ' ' : '') + e.title + ' · ' + e._sh.group.name + (e.by ? ' (by ' + e.by + ')' : ''), sh: e }); return out; }
function vCalendar() {
  const t = today(); if (!ui.month) ui.month = new Date(t.getFullYear(), t.getMonth(), 1); if (!ui.selDay) ui.selDay = ymd(t);
  const m = ui.month, y = m.getFullYear(), mo = m.getMonth(); const start = addDays(m, -m.getDay());
  const pm = new Date(y, mo - 1, 1), nm = new Date(y, mo + 1, 1);
  const cells = []; for (let i = 0; i < 42; i++) { const d = addDays(start, i); if (i >= 35 && d.getMonth() !== mo) break; cells.push(d); }
  const sd = parse(ui.selDay); const its = sd ? itemsOn(sd) : [];
  const mkey = y * 12 + mo, newMonth = ui.calShown !== mkey, dir = ui.calShown == null ? 0 : Math.sign(mkey - ui.calShown); ui.calShown = mkey; // animate the big number only when the month really changes
  const newDay = ui.dayShown !== ui.selDay; ui.dayShown = ui.selDay;
  return body(`<div class="calwrap"><div>
  <div class="calhead"><div class="yr">${y} · ${MON[mo].toUpperCase()}</div><button class="side" data-act="prevMonth" aria-label="Previous month">${pm.getMonth() + 1}</button><div class="mid${newMonth ? ' in' : ''}" aria-live="polite">${mo + 1}</div><button class="side" data-act="nextMonth" aria-label="Next month">${nm.getMonth() + 1}</button></div>
  <div class="cal${newMonth ? ' mv' : ''}" style="--dx:${dir * 36}px">${WD.map((d, i) => `<div class="wd" style="color:${i === 0 ? '#ff4d6d' : i === 6 ? 'var(--cyan)' : 'var(--paper)'}">${d}</div>`).join('')}
  ${cells.map((d, ci) => { const k = ymd(d), it = itemsOn(d), dw = d.getDay(); const miss = it.some(x => x.cls === 'm'); return `<button class="day ${d.getMonth() !== mo ? 'off' : ''} ${k === ymd(t) ? 'today' : ''} ${ui.selDay === k ? 'sel' : ''} ${d < t ? 'past' : ''}" data-day="${k}" style="--i:${ci}" aria-label="${fmt(d)}, ${it.length} ${it.length === 1 ? 'item' : 'items'}"${ui.selDay === k ? ' aria-pressed="true"' : ''}><span style="${k === ymd(t) ? '' : dw === 0 ? 'color:#ff4d6d' : dw === 6 ? 'color:var(--cyan)' : ''}">${d.getDate()}</span>${it.length ? `<span class="dot ${miss ? 'miss' : ''}"></span>` : '<span style="height:10px"></span>'}</button>`; }).join('')}</div></div>
  <div><div class="tools" style="justify-content:flex-end;margin-bottom:12px">${B('TODAY', 'thisMonth', 'sm')}${B('+ EVENT', 'newEvent', 'red sm', `data-date="${ui.selDay}"`)}</div>
  <div class="daypanel${newDay ? ' just' : ''}"><div class="dlabel">${sd ? fmtLong(sd) : ''}</div>
  ${its.map((x, i) => `<div class="dli ${x.cls}" style="--i:${i}">${esc(x.t)}<div class="acts">${x.id ? `<button class="mini" data-open="${x.id}">OPEN</button>` : ''}${x.ev ? `<button class="mini" data-act="editEvent" data-id="${x.ev}">EDIT</button>` : ''}${x.sh ? `<button class="mini" data-act="editShared" data-o="${x.sh._sh.ownerId}" data-g="${esc(x.sh._sh.group.id)}" data-id="${esc(x.sh.id)}">EDIT</button>` : ''}${x.ask ? `<button class="mini" data-act="eventDone" data-id="${x.ev}">IT HAPPENED</button><button class="mini" data-act="eventMissed" data-id="${x.ev}">MISSED IT</button>` : ''}</div></div>`).join('') || `<div class="dli">Nothing planned.</div><div class="tools" style="margin-top:8px">${B('+ EVENT ON THIS DAY', 'newEvent', 'sm', `data-date="${ui.selDay}"`)}</div>`}
  </div></div></div>`);
}

/* REQUESTS */
function vReminders() {
  const t = tabOf('reminders'), act = activeReminders(), od = overdue(), ms = missedList();
  let rows = [];
  if (t === 'Due') rows = act.map(r => ({ id: r.key, title: r.title, deadline: r.occ, chip: r.left === 0 ? 'Today' : r.left + ' days', sub: r.stage + (r.turning ? ' · turns ' + r.turning : ''), cid: r.c?.id, ev: r.e?.id, kind: 'r' }));
  if (t === 'Missed') rows = ms.map(m => ({ id: 'm_' + m.id, ref: m.id, title: m.title, deadline: m.date, chip: m.kind === 'event' ? (m.confirmed ? 'Missed' : 'Confirm?') : 'Call back', miss: true, sub: m.kind === 'event' ? (m.confirmed ? 'You marked this as missed. Reschedule it, or dismiss.' : 'This day has passed. Did it happen?') + (m.who ? ' · with ' + m.who : '') : 'You tried and could not reach them' + (m.x.note ? ' · ' + m.x.note : ''), kind: m.kind === 'event' ? 'me' : 'mi', confirmed: m.confirmed, cid: m.kind === 'inter' ? m.x.people?.[0] : null }));
  if (t === 'Reconnect') rows = [...od].sort((a, b) => (a.ds > 500) - (b.ds > 500) || b.ds - a.ds || (a.c.name || '').localeCompare(b.c.name || '')).map(x => ({ id: 'kt_' + x.c.id, title: x.c.name, tag: 'CATCH UP', task: 'Catch up with ' + x.c.name, deadline: null, chip: x.ds > 500 ? 'New' : x.ds + 'd', sub: (x.ds > 500 ? 'No call or meeting logged yet' : 'Last talked ' + x.ds + ' days ago') + ' · goal every ' + x.k + ' days', cid: x.c.id, kind: 'k' }));
  if (t === 'Upcoming') rows = upcomingDates(60).map(u => ({ id: u.key, title: u.c.name + ' · ' + u.d.label, deadline: u.occ, chip: u.left === 0 ? 'Today' : 'In ' + u.left + 'd', sub: 'Reminders ' + (u.c.offsets?.length ? u.c.offsets : settings().offsets).join(', ') + ' days before' + (u.turning ? ' · turns ' + u.turning : ''), cid: u.c.id, kind: 'u' }));
  if (!rows.find(r => r.id === ui.qsel)) ui.qsel = null; // every request starts closed; it opens only when picked
  const just = ui.qjust; ui.qjust = null; // animate the row and its task only when they were just opened
  const sel = rows.find(r => r.id === ui.qsel);
  const acts = s => {
    if (s.kind === 'r') return B('DONE', 'rDone', 'red sm', `data-key="${esc(s.id)}"`) + B('TOMORROW', 'rSnooze', 'sm', `data-key="${esc(s.id)}"`);
    if (s.kind === 'k') return B('LOGGED A CALL', 'quickLog', 'red sm', `data-id="${s.cid}"`) + B('IN A WEEK', 'ktSnooze', 'sm', `data-id="${s.cid}"`);
    if (s.kind === 'me') return (s.confirmed ? '' : B('IT HAPPENED', 'eventDone', 'cy sm', `data-id="${s.ref}"`)) + B('RESCHEDULE', 'reschedule', 'red sm', `data-id="${s.ref}"`) + (s.confirmed ? '' : B('MISSED IT', 'eventMissed', 'sm', `data-id="${s.ref}"`)) + B('DISMISS', 'eventSkip', 'sm', `data-id="${s.ref}"`);
    if (s.kind === 'mi') return B('CALLED BACK', 'calledBack', 'red sm', `data-id="${s.ref}"`) + B('REMIND ME TOMORROW', 'callTomorrow', 'sm', `data-id="${s.ref}"`) + B('DISMISS', 'missDismiss', 'sm', `data-id="${s.ref}"`);
    return '';
  };
  const taskBox = sel ? `<div class="task inline-detail${sel.id === just ? ' just' : ''}" id="qtask" style="margin:4px 0 10px"><h3>Task</h3><p><b>${esc(sel.task || sel.title)}</b><br><span class="muted">${esc(sel.sub)}</span></p><div class="tools">${acts(sel)}${sel.cid ? B('OPEN PROFILE', 'openSel', 'sm wh', `data-id="${sel.cid}"`) : ''}${sel.ev ? B('EDIT EVENT', 'editEvent', 'sm wh', `data-id="${sel.ev}"`) : ''}</div></div>` : '';
  return head('REQUESTS', `${act.length} due · ${ms.length} missed · ${od.length} to reconnect`, B('+ LOG MISSED CALL', 'logMissed', 'sm')) + tabsw('reminders', { Due: act.length, Missed: ms.length }) +
  body(`<div class="qh"><span>No.</span><span>Request</span><span style="text-align:center">Date</span><span style="text-align:center">Status</span></div><div class="rows" data-list style="gap:2px;padding-left:0">${rows.map((r, i) => `<button class="qrow ${r.id === ui.qsel ? 'on' : ''}${r.id === just ? ' just' : ''}" style="--i:${Math.min(i, 14)}" aria-expanded="${r.id === ui.qsel}"${r.id === ui.qsel ? ' aria-controls="qtask"' : ''} data-qsel="${esc(r.id)}"><span class="no">${pad(i + 1)}</span><span class="ttl"><span class="nm">${esc(r.title)}</span>${r.tag ? `<i class="qtag" title="${esc(r.task)}">${r.tag}</i>` : ''}</span><span class="dl">${r.deadline ? md(r.deadline) : '—'}</span><span class="qst ${r.miss ? 'miss' : ''}${r.chip === 'Today' ? ' today' : ''}">${esc(r.chip)}</span></button>${r.id === ui.qsel ? taskBox : ''}`).join('') || `<p class="muted" style="padding:10px 16px">${{ Due: 'Nothing due. Calm water.', Missed: 'Nothing missed. Past events you did not confirm, and missed calls, appear here.', Reconnect: 'No one is overdue.', Upcoming: 'No dates in the next 60 days.' }[t]}</p>`}</div>`);
}

const CFG = {
  General: [['cats', 'Categories & reconnect', 'Which category shows when a person has several, and how long before someone shows in Reconnect.'], ['timing', 'Reminder timing', 'When reminders appear before birthdays, anniversaries and events.'], ['app', 'Phone app & notifications', 'Install Social Link on your phone and get a morning summary as a notification.'], ['about', 'About Social Link', 'Version and where your data lives.']],
  Account: [['profile', 'Profile', 'Your name, email and role on this server.'], ['password', 'Change password', 'Changing it signs out your other devices.'], ['sessions', 'Sign out', 'Sign out here, or on every device at once.']],
  Data: [['export', 'Export a backup', 'Download everything you saved as one JSON file.'], ['contacts', 'Import contacts', 'Bring people in from your phone or Google Contacts (vCard .vcf or CSV file).'], ['import', 'Restore a backup', 'Add records from a Social Link export file.'], ['sample', 'Sample data', 'Load example people to try every screen.'], ['erase', 'Erase my data', 'Delete every record in your account. Cannot be undone.']],
  Users: [['users', 'Accounts', 'Create, disable or remove people who use this server.'], ['newuser', 'Create an account', 'Add a person with a starting password.'], ['audit', 'Audit log', 'Sign-ins and admin actions, newest first.']],
};
function vSettings() {
  const t = tabOf('settings'), list = CFG[t]; const cur = list.find(x => x[0] === ui.cfg[t]) || list[0]; const newCfg = ui.cfgShown !== cur[0]; ui.cfgShown = cur[0];
  return head('CONFIG', 'Settings, account, data and users') + tabsw('settings') + body(
  `<div class="cfgwrap"><div><div class="info"><i>Info</i>${esc(cur[2])}</div><div class="cfgs">${list.map((x, i) => `<button class="cfg ${x === cur ? 'on' : ''}" style="--i:${i}" data-cfg="${x[0]}">${esc(x[1])}</button>`).join('')}</div></div><div class="glass panel cfgpanel${newCfg ? ' just' : ''}">${cfgPanel(cur[0])}</div></div>`);
}
/* ---------- Config: proper controls (switches, day chips, steppers, a drag list) ---------- */
// save a settings change without redrawing the screen, so the control being used keeps focus and its animation
let setTimer = 0;
function saveSettingsQuiet(patch, msg = 'Saved') {
  const it = { ...settings(), ...patch, updated: Date.now() }; S.items.set('settings', it); ver++;
  clearTimeout(setTimer); setTimer = setTimeout(async () => { try { await api('PUT', '/api/items/settings', get('settings')); toast(msg); $('#navlist') && ($('#navlist').innerHTML = navHTML()); } catch (e) { toast('Not saved: ' + e.message, true); await reload(); } }, 450);
}
const swRow = (key, title, desc, on) => `<label class="setrow"><span class="st-t"><b>${esc(title)}</b><small>${esc(desc)}</small></span><span class="sw"><input type="checkbox" data-setting="${key}" ${on ? 'checked' : ''}><i aria-hidden="true"></i></span></label>`;
const dayLabel = n => n === 0 ? 'On the day' : n === 1 ? '1 day before' : n === 7 ? '1 week before' : n === 14 ? '2 weeks before' : n === 30 ? '1 month before' : n + ' days before';
const daySummary = list => { const a = [...list].sort((x, y) => y - x); if (!a.length) return 'No reminders.'; const before = a.filter(n => n > 0), on = a.includes(0); return 'You will be reminded ' + (before.length ? before.map(n => n === 7 ? 'a week' : n === 14 ? 'two weeks' : n === 30 ? 'a month' : n === 1 ? 'a day' : n + ' days').join(', ') + ' before' : '') + (on ? (before.length ? ', and on the day.' : 'on the day.') : '.'); };
function dayChips(group, cur, presets) {
  const all = [...new Set([...presets, ...cur])].sort((a, b) => b - a);
  return `<div class="dchips" data-tgroup="${group}">${all.map(n => `<label class="dchip"><input type="checkbox" value="${n}" ${cur.includes(n) ? 'checked' : ''}><span>${dayLabel(n)}</span></label>`).join('')}<span class="dadd"><input type="number" min="0" max="365" inputmode="numeric" placeholder="Other" aria-label="Other number of days before"><button class="mini" type="button" data-act="addDay" data-g="${group}">+ ADD</button></span></div><p class="muted dsum" id="sum_${group}">${daySummary(cur)}</p>`;
}
function timingPanel() {
  const st = settings();
  return `<div class="sect">BIRTHDAYS, ANNIVERSARIES, SPECIAL DAYS</div><p class="muted" style="margin-top:0">Tap to turn each reminder on or off.</p>${dayChips('offsets', st.offsets, [30, 14, 7, 3, 2, 1, 0])}
  <div class="sect" style="margin-top:22px">EVENTS</div>${dayChips('eventOffsets', st.eventOffsets, [7, 3, 2, 1, 0])}
  <p class="muted" style="margin-top:14px">A person or an event can have its own timing in its edit form; that wins over these.</p>`;
}
function catsPanel() {
  const order = catOrder(), counts = {}; for (const c of people()) for (const k of catsOf(c)) counts[k] = (counts[k] || 0) + 1;
  const multi = people().filter(c => catsOf(c).length > 1).length;
  return `<div class="sect">CATEGORY ORDER</div><p class="muted" style="margin-top:0">When a person is in more than one category, only the highest one shows: in lists, colours and the network.${multi ? ` ${multi} ${multi === 1 ? 'person is' : 'people are'} in more than one.` : ''} Drag a row by its handle, or use the arrows.</p>
  <ol class="catord" id="catord">${order.map((k, i) => `<li class="co" data-k="${k}" style="--c:${CATS[k][1]}"><button class="co-h" type="button" aria-label="Drag ${CATS[k][0].toLowerCase()} to a new place" title="Drag"><i></i><i></i><i></i></button><span class="co-n">${i + 1}</span><span class="co-name">${CATS[k][0]}</span><span class="co-cnt">${counts[k] || 0} ${counts[k] === 1 ? 'person' : 'people'}</span><span class="co-mv"><button class="mini" type="button" data-act="catMove" data-k="${k}" data-v="-1" aria-label="Move ${CATS[k][0].toLowerCase()} up" ${i === 0 ? 'disabled' : ''}>${ICO.up}</button><button class="mini" type="button" data-act="catMove" data-k="${k}" data-v="1" aria-label="Move ${CATS[k][0].toLowerCase()} down" ${i === order.length - 1 ? 'disabled' : ''}>${ICO.down}</button></span></li>`).join('')}</ol>
  <div class="sect" style="margin-top:24px">RECONNECT AFTER</div><p class="muted" style="margin-top:0">Days without a call or meeting before someone shows in Requests › Reconnect. Turn a category off to never get these reminders for it. If a person is in several categories, their top category (the highest in the order above) decides; a number set on the person wins.</p>
  <div class="setlist">${order.map(k => { const v = catKeep(k), on = v > 0; return `<div class="setrow kp${on ? '' : ' off'}" style="--c:${CATS[k][1]}" data-k="${k}"><span class="st-t"><b><i class="dot"></i>${CATS[k][0]}</b><small>${on ? 'every ' + v + ' days' : 'off'}${v !== KEEP[k] && on ? ' · default ' + KEEP[k] : ''}</small></span><span class="step"><button type="button" class="stb" data-act="keepStep" data-k="${k}" data-v="-1" aria-label="Fewer days" ${on ? '' : 'disabled'}>−</button><input type="number" min="1" max="999" inputmode="numeric" data-keep="${k}" value="${on ? v : KEEP[k]}" aria-label="Days for ${CATS[k][0].toLowerCase()}" ${on ? '' : 'disabled'}><button type="button" class="stb" data-act="keepStep" data-k="${k}" data-v="1" aria-label="More days" ${on ? '' : 'disabled'}>+</button><em>days</em></span><span class="sw"><input type="checkbox" data-keepon="${k}" ${on ? 'checked' : ''} aria-label="Reconnect reminders for ${CATS[k][0].toLowerCase()}"><i aria-hidden="true"></i></span></div>`; }).join('')}</div>
  <div class="tools" style="margin-top:16px">${B('RESET TO DEFAULTS', 'catReset', 'sm')}</div>`;
}
function setKeep(k, v) { const kd = { ...(settings().keepDays || {}) }; kd[k] = v; saveSettingsQuiet({ keepDays: kd }, v ? CATS[k][0][0] + CATS[k][0].slice(1).toLowerCase() + ': every ' + v + ' days' : CATS[k][0][0] + CATS[k][0].slice(1).toLowerCase() + ': reconnect off'); const row = $(`.kp[data-k="${k}"]`); if (row) { row.classList.toggle('off', !v); row.querySelectorAll('.step button,.step input').forEach(x => x.disabled = !v); if (v) row.querySelector('[data-keep]').value = v; row.querySelector('small').textContent = v ? 'every ' + v + ' days' + (v !== KEEP[k] ? ' · default ' + KEEP[k] : '') : 'off'; } }
function setOrder(list, animateFrom) {
  saveSettingsQuiet({ catOrder: list }, 'Category order saved'); orderMemo = null;
  const ol = $('#catord'); if (!ol) return refresh();
  const before = new Map([...ol.children].map(li => [li.dataset.k, li.getBoundingClientRect().top]));
  list.forEach((k, i) => { const li = ol.querySelector(`[data-k="${k}"]`); ol.append(li); li.querySelector('.co-n').textContent = i + 1; const [up, down] = li.querySelectorAll('[data-act=catMove]'); up.disabled = i === 0; down.disabled = i === list.length - 1; });
  if (still) return;
  for (const li of ol.children) { const dy = (animateFrom?.get(li.dataset.k) ?? before.get(li.dataset.k)) - li.getBoundingClientRect().top; if (!dy) continue; li.style.transition = 'none'; li.style.transform = `translateY(${dy}px)`; void li.offsetWidth; li.style.transition = ''; li.style.transform = ''; }
}
// drag a category row by its handle (mouse, pen or finger)
document.addEventListener('pointerdown', e => {
  const h = e.target.closest('.co-h'); if (!h) return; const li = h.closest('.co'), ol = li.parentElement; e.preventDefault();
  const rows = [...ol.children], from = rows.indexOf(li), step = rows.length > 1 ? rows[1].getBoundingClientRect().top - rows[0].getBoundingClientRect().top : li.offsetHeight, y0 = e.clientY; let to = from;
  li.classList.add('drag'); h.setPointerCapture(e.pointerId);
  const move = ev => { const dy = ev.clientY - y0; to = Math.max(0, Math.min(rows.length - 1, Math.round(from + dy / step))); li.style.transform = `translateY(${dy}px)`; rows.forEach((r, i) => { if (r === li) return; r.style.transform = from < to && i > from && i <= to ? `translateY(${-step}px)` : from > to && i >= to && i < from ? `translateY(${step}px)` : ''; }); };
  const up = () => { h.removeEventListener('pointermove', move); h.removeEventListener('pointerup', up); h.removeEventListener('pointercancel', up); const tops = new Map(rows.map(r => [r.dataset.k, r.getBoundingClientRect().top])); rows.forEach(r => { r.style.transition = 'none'; r.style.transform = ''; }); void ol.offsetWidth; rows.forEach(r => r.style.transition = ''); li.classList.remove('drag');
    if (to === from) return; const list = rows.map(r => r.dataset.k); list.splice(to, 0, list.splice(from, 1)[0]); setOrder(list, tops); };
  h.addEventListener('pointermove', move); h.addEventListener('pointerup', up); h.addEventListener('pointercancel', up);
});
function cfgPanel(k) {
  const st = settings(), u = S.user;
  switch (k) {
    case 'timing': return timingPanel();
    case 'cats': return catsPanel();
    case 'app': return appPanel();
    case 'contacts': return `<div class="sect">IMPORT CONTACTS</div><p class="muted" style="margin-top:0"><b>Google Contacts:</b> contacts.google.com › Export › Google CSV or vCard.<br><b>iPhone:</b> Contacts app › Lists › long-press All Contacts › Export.<br><b>Android:</b> Contacts › Fix &amp; manage › Export to file (.vcf).</p><div class="fg" style="max-width:560px"><label class="full">File (.vcf or .csv)<input type="file" id="ctf" accept=".vcf,.vcard,.csv,text/vcard,text/x-vcard,text/csv"></label><label>Category for people the file gives none<select id="ctcat">${Object.entries(CATS).map(([k, v]) => `<option value="${k}" ${k === 'acquaintance' ? 'selected' : ''}>${v[0]}</option>`).join('')}</select></label><div class="full">${B('CHECK FILE', 'ctPreview', 'cy')}</div></div><div id="ctres"></div>${csvHelp()}`;
    case 'about': return `<div class="sect">ABOUT</div><p>Social Link keeps your contacts, circles, history and reminders on <b>your own server</b>. Every account's data is separate; only you can see your records.</p><p class="muted">${S.items.size} records in your account. Visual style inspired by stylish game menus; all artwork and text here are original.</p>`;
    case 'profile': return `<div class="sect">PROFILE</div><dl class="kv" style="margin-left:0"><dt>Name</dt><dd>${esc(u.name)}</dd><dt>Email</dt><dd>${esc(u.email)}</dd><dt>Role</dt><dd>${u.role === 'admin' ? 'Administrator' : 'User'}</dd><dt>Member since</dt><dd>${u.createdAt ? esc(new Date(u.createdAt).toLocaleDateString()) : ''}</dd></dl>`;
    case 'password': return `<div class="sect">CHANGE PASSWORD</div><form id="pwf" class="fg" style="max-width:420px;grid-template-columns:1fr"><label>Current password<input type="password" name="current" autocomplete="current-password" required></label><label>New password (8+ characters)<input type="password" name="next" autocomplete="new-password" minlength="8" required></label><label>Repeat new password<input type="password" name="next2" autocomplete="new-password" minlength="8" required></label><div>${B('CHANGE PASSWORD', 'changePw', 'red')}</div></form>`;
    case 'sessions': return `<div class="sect">SIGN OUT</div><p class="muted">Sign out everywhere if you lost a phone or used a shared computer.</p><div class="tools">${B('SIGN OUT', 'logout')}${B('SIGN OUT EVERYWHERE', 'logoutAll', 'red')}</div>`;
    case 'export': return `<div class="sect">EXPORT</div><p class="muted">${S.items.size} records. Keep the file somewhere safe; it holds personal details.</p><div class="tools">${B('DOWNLOAD BACKUP', 'export', 'cy')}</div>`;
    case 'import': return `<div class="sect">IMPORT</div><p class="muted">Pick a Social Link export (.json). Records with the same id are updated; nothing is deleted.</p><input type="file" id="impf" accept="application/json,.json" style="margin:6px 0 12px"><div class="tools">${B('IMPORT FILE', 'import', 'cy')}</div>`;
    case 'sample': return `<div class="sect">SAMPLE DATA</div><p class="muted">Adds 60 example people with 10 circles, about 110 links, 18 months of calls and meetings, birthdays, anniversaries, upcoming events and notes, next to your own records.</p>${B('LOAD SAMPLE DATA', 'sample', 'cy')}`;
    case 'erase': return `<div class="sect">ERASE MY DATA</div><p class="muted">Deletes all ${S.items.size} records in your account. Your login stays. Download a backup first.</p>${B('ERASE ALL MY DATA', 'wipeAll', 'red')}`;
    case 'users': return `<div class="sect">ACCOUNTS</div><div id="adminUsers"><p class="muted">Loading…</p></div>`;
    case 'newuser': return `<div class="sect">CREATE AN ACCOUNT</div><form id="nuf" class="fg" style="max-width:520px"><label>Name<input name="name" required maxlength="80"></label><label>Email<input name="email" type="email" required></label><label>Starting password (8+)<input name="password" type="password" minlength="8" autocomplete="new-password" required></label><label>Role<select name="role"><option value="user">User</option><option value="admin">Admin</option></select></label><div class="full">${B('CREATE', 'createUser', 'red')}</div></form><p class="muted">Give the person their password privately. They can change it under Config › Account.</p>`;
    case 'audit': return `<div class="sect">AUDIT LOG</div><div id="adminAudit"><p class="muted">Loading…</p></div>`;
  }
  return '';
}
async function loadAdmin() {
  const k = (CFG.Users.find(x => x[0] === ui.cfg.Users) || CFG.Users[0])[0];
  try {
    if (k === 'users' && $('#adminUsers')) { const j = await api('GET', '/api/admin/users'); const el = $('#adminUsers'); if (!el) return; el.innerHTML = `<div style="overflow-x:auto"><table class="utable"><thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Contacts</th><th>Last sign-in</th><th></th></tr></thead><tbody>${j.users.map(x => `<tr${x.disabled ? ' style="opacity:.5"' : ''}><td>${esc(x.name)}</td><td>${esc(x.email)}</td><td>${x.role}${x.disabled ? ' · disabled' : ''}</td><td>${x.contacts}</td><td>${x.lastLoginAt ? esc(new Date(x.lastLoginAt).toLocaleString()) : '—'}</td><td style="white-space:nowrap">${x.id === S.user.id ? '<span class="muted">you</span>' : `<button class="mini" data-act="uToggle" data-id="${x.id}" data-v="${x.disabled ? '0' : '1'}">${x.disabled ? 'ENABLE' : 'DISABLE'}</button> <button class="mini" data-act="uRole" data-id="${x.id}" data-v="${x.role === 'admin' ? 'user' : 'admin'}">${x.role === 'admin' ? 'MAKE USER' : 'MAKE ADMIN'}</button> <button class="mini" data-act="uPw" data-id="${x.id}" data-name="${esc(x.name)}">RESET PW</button> <button class="mini r" data-act="uDel" data-id="${x.id}" data-name="${esc(x.name)}">DELETE</button>`}</td></tr>`).join('')}</tbody></table></div>`; }
    if (k === 'audit' && $('#adminAudit')) { const j = await api('GET', '/api/admin/audit'); const el = $('#adminAudit'); if (!el) return; el.innerHTML = `<div style="overflow-x:auto;max-height:60vh"><table class="utable"><thead><tr><th>When</th><th>Who</th><th>Action</th><th>IP</th></tr></thead><tbody>${j.entries.map(x => `<tr><td style="white-space:nowrap">${esc(new Date(x.at).toLocaleString())}</td><td>${esc(x.email || x.detail?.email || '—')}</td><td>${esc(String(x.action).replace(/_/g, ' '))}</td><td>${esc(x.ip || '')}</td></tr>`).join('') || '<tr><td colspan="4">No entries yet.</td></tr>'}</tbody></table></div>`; }
  } catch (e) { toast(e.message, true); }
}

/* ---------- themed controls: the site draws its own date, time, number, list, colour and file pickers,
   its own checkboxes, form messages and tooltips, so nothing depends on the browser's built-in pop-ups ---------- */
const Pop = { el: null, anchor: null };
function popOpen(anchor, html, cls, label) {
  popClose();
  const el = document.createElement('div'); el.className = 'pop ' + cls; el.setAttribute('role', 'dialog'); el.setAttribute('aria-label', label);
  el.innerHTML = html; document.body.append(el); Pop.el = el; Pop.anchor = anchor; anchor.setAttribute('aria-expanded', 'true');
  popPlace(); return el;
}
function popPlace() {
  const { el, anchor } = Pop; if (!el) return;
  if (innerWidth <= 760) { el.classList.add('sheet'); el.style.left = el.style.top = ''; return; }
  el.classList.remove('sheet');
  const r = anchor.getBoundingClientRect(), w = el.offsetWidth, h = el.offsetHeight;
  let top = r.bottom + 6; if (top + h > innerHeight - 8 && r.top - h - 6 > 8) top = r.top - h - 6;
  el.style.left = Math.max(8, Math.min(r.left, innerWidth - w - 8)) + 'px'; el.style.top = Math.max(8, Math.min(top, innerHeight - h - 8)) + 'px';
}
function popClose(refocus) {
  const { el, anchor } = Pop; if (!el) return; Pop.el = null; anchor?.setAttribute('aria-expanded', 'false');
  if (still) el.remove(); else { el.classList.add('out'); setTimeout(() => el.remove(), 160); }
  if (refocus && anchor?.isConnected) anchor.focus({ preventScroll: true });
}
document.addEventListener('pointerdown', e => { if (Pop.el && !Pop.el.contains(e.target) && !Pop.anchor?.contains(e.target)) popClose(); }, true);
document.addEventListener('keydown', e => { if (Pop.el && e.key === 'Escape') { e.preventDefault(); e.stopImmediatePropagation(); popClose(true); } }, true);
document.addEventListener('scroll', e => { if (Pop.el && !Pop.el.contains(e.target)) { if (Pop.anchor?.isConnected) popPlace(); else popClose(); } }, true);
addEventListener('resize', () => popPlace());
const fieldName = inp => (inp.closest('label')?.firstChild?.textContent || inp.getAttribute('aria-label') || inp.name || '').replace(/\s*\*\s*$/, '').trim();
const setVal = (inp, v) => { inp.value = v; inp.dispatchEvent(new Event('input', { bubbles: true })); inp.dispatchEvent(new Event('change', { bubbles: true })); inp._sync?.(); fieldOk(inp); };
const pickBtn = (inp, cls) => { const b = document.createElement('button'); b.type = 'button'; b.className = 'fpick ' + cls; b.setAttribute('aria-haspopup', 'dialog'); b.setAttribute('aria-expanded', 'false'); inp.after(b); inp._btn = b; return b; };
const hideNative = (inp, type) => { if (inp.required) { inp.dataset.req = '1'; inp.required = false; } if (type) inp.type = type; inp.dataset.enh = '1'; };

// date: a month grid with year jump, TODAY and CLEAR; the stored value stays YYYY-MM-DD
const dText = v => { const d = parse(v); return d ? d.getDate() + ' ' + MON[d.getMonth()].slice(0, 3) + ' ' + d.getFullYear() : ''; };
function enhDate(inp) {
  hideNative(inp, 'hidden'); const b = pickBtn(inp, 'dpick');
  inp._sync = () => { b.innerHTML = `<span>${inp.value ? dText(inp.value) : 'Pick a date'}</span>${ICO.cal}`; b.classList.toggle('empty', !inp.value); b.setAttribute('aria-label', fieldName(inp) + ': ' + (inp.value ? dText(inp.value) : 'not set') + '. Open date picker'); };
  inp._sync(); b.onclick = () => datePop(inp, b);
}
function datePop(inp, b) {
  const t = today(); let cur = parse(inp.value) || t, mode = 'days', yBase = cur.getFullYear() - 7;
  const el = popOpen(b, '', 'dpop', 'Pick a date');
  const draw = focus => {
    const y = cur.getFullYear(), m = cur.getMonth();
    let body;
    if (mode === 'years') body = `<div class="dp-yrs">${Array.from({ length: 16 }, (_, i) => yBase + i).map(yy => `<button type="button" class="dp-c${yy === y ? ' sel' : ''}${yy === t.getFullYear() ? ' now' : ''}" data-y="${yy}">${yy}</button>`).join('')}</div>`;
    else {
      const first = new Date(y, m, 1), start = addDays(first, -first.getDay()), sel = inp.value;
      body = `<div class="dp-wd">${WD.map(w => `<span>${w.slice(0, 2)}</span>`).join('')}</div><div class="dp-days" role="grid">${Array.from({ length: 42 }, (_, i) => addDays(start, i)).map(d => { const k = ymd(d); return `<button type="button" class="dp-c${d.getMonth() !== m ? ' off' : ''}${k === ymd(t) ? ' now' : ''}${k === sel ? ' sel' : ''}" data-d="${k}" tabindex="${k === ymd(cur) ? 0 : -1}" aria-label="${fmtLong(d)}"${k === sel ? ' aria-pressed="true"' : ''}>${d.getDate()}</button>`; }).join('')}</div>`;
    }
    el.innerHTML = `<div class="dp-h"><button type="button" class="dp-nav" data-nav="-1" aria-label="${mode === 'years' ? 'Earlier years' : 'Previous month'}">${ICO.left}</button><button type="button" class="dp-t" data-mode aria-label="${mode === 'years' ? 'Back to months' : 'Pick a year'}">${mode === 'years' ? yBase + ' – ' + (yBase + 15) : MON[m] + ' <b>' + y + '</b>'}</button><button type="button" class="dp-nav" data-nav="1" aria-label="${mode === 'years' ? 'Later years' : 'Next month'}">${ICO.right}</button></div>${body}<div class="dp-f"><button type="button" class="mini" data-today>TODAY</button>${inp.dataset.req ? '' : '<button type="button" class="mini" data-clear>CLEAR</button>'}</div>`;
    if (focus) (el.querySelector('.dp-days [tabindex="0"]') || el.querySelector('.dp-yrs .sel') || el.querySelector('.dp-t')).focus({ preventScroll: true });
    popPlace();
  };
  el.onclick = e => {
    const q = s => e.target.closest(s);
    if (q('[data-d]')) { popClose(true); return setVal(inp, q('[data-d]').dataset.d); }
    if (q('[data-today]')) { popClose(true); return setVal(inp, ymd(t)); }
    if (q('[data-clear]')) { popClose(true); return setVal(inp, ''); }
    if (q('[data-y]')) { cur = new Date(+q('[data-y]').dataset.y, cur.getMonth(), Math.min(cur.getDate(), 28)); mode = 'days'; return draw(true); }
    if (q('[data-mode]')) { mode = mode === 'years' ? 'days' : 'years'; yBase = cur.getFullYear() - 7; return draw(true); }
    const n = q('[data-nav]'); if (n) { const k = +n.dataset.nav; if (mode === 'years') yBase += 16 * k; else cur = new Date(cur.getFullYear(), cur.getMonth() + k, 1); draw(); el.querySelector(`[data-nav="${k}"]`).focus({ preventScroll: true }); }
  };
  el.onkeydown = e => {
    if (mode !== 'days' || !e.target.dataset.d) return;
    const mv = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 }[e.key];
    if (mv) { e.preventDefault(); cur = addDays(parse(e.target.dataset.d), mv); return draw(true); }
    if (e.key === 'PageUp' || e.key === 'PageDown') { e.preventDefault(); const d = parse(e.target.dataset.d); cur = new Date(d.getFullYear(), d.getMonth() + (e.key === 'PageDown' ? 1 : -1), Math.min(d.getDate(), 28)); draw(true); }
  };
  draw(true);
}

// time: hour grid and 5-minute grid; the value stays HH:MM (24 hour, as shown everywhere else)
function enhTime(inp) {
  hideNative(inp, 'hidden'); const b = pickBtn(inp, 'tpick');
  inp._sync = () => { b.innerHTML = `<span>${inp.value || 'Any time'}</span>${ICO.clock}`; b.classList.toggle('empty', !inp.value); b.setAttribute('aria-label', fieldName(inp) + ': ' + (inp.value || 'not set') + '. Open time picker'); };
  inp._sync(); b.onclick = () => timePop(inp, b);
}
function timePop(inp, b) {
  let [h, m] = (inp.value || '').split(':'); h = h ?? ''; m = m ?? '';
  const el = popOpen(b, '', 'tpop', 'Pick a time');
  const draw = focusSel => {
    el.innerHTML = `<div class="tp-cols"><div><div class="tp-l">HOUR</div><div class="tp-g h">${Array.from({ length: 24 }, (_, i) => pad(i)).map(x => `<button type="button" class="dp-c${x === h ? ' sel' : ''}" data-h="${x}">${x}</button>`).join('')}</div></div><div><div class="tp-l">MINUTE</div><div class="tp-g m">${Array.from({ length: 12 }, (_, i) => pad(i * 5)).map(x => `<button type="button" class="dp-c${x === m ? ' sel' : ''}" data-m="${x}"${h ? '' : ' disabled'}>:${x}</button>`).join('')}</div></div></div><div class="dp-f"><span class="tp-v">${h ? h + ':' + (m || '00') : 'Pick an hour'}</span>${inp.dataset.req ? '' : '<button type="button" class="mini" data-clear>NO TIME</button>'}</div>`;
    (el.querySelector(focusSel) || el.querySelector('.tp-g.h .sel') || el.querySelector('.tp-g.h button:nth-child(10)')).focus({ preventScroll: true });
  };
  el.onclick = e => {
    const q = s => e.target.closest(s);
    if (q('[data-h]')) { h = q('[data-h]').dataset.h; m = m || '00'; setVal(inp, h + ':' + m); return draw('.tp-g.m .sel'); }
    if (q('[data-m]')) { m = q('[data-m]').dataset.m; popClose(true); return setVal(inp, h + ':' + m); }
    if (q('[data-clear]')) { popClose(true); setVal(inp, ''); }
  };
  draw();
}

// lists (select): a themed list; long lists get a filter box
function enhSelect(s) {
  s.dataset.enh = '1'; s.classList.add('vh'); s.tabIndex = -1; s.setAttribute('aria-hidden', 'true');
  const b = pickBtn(s, 'spick' + (s.classList.contains('selbox') ? ' selbox' : '')); b.setAttribute('aria-haspopup', 'listbox');
  s._sync = () => { const o = s.selectedOptions[0]; b.innerHTML = `<span>${esc(o?.textContent || 'Choose…')}</span>${ICO.down}`; b.setAttribute('aria-label', (fieldName(s) || 'Choose') + ': ' + (o?.textContent || 'nothing chosen')); };
  s._sync(); b.onclick = () => selectPop(s, b);
}
function selectPop(s, b) {
  const opts = [...s.options], many = opts.length > 8;
  const row = o => `<button type="button" role="option" class="sp-o${o.selected ? ' sel' : ''}" data-v="${esc(o.value)}" aria-selected="${o.selected}"${o.disabled ? ' disabled' : ''}>${esc(o.textContent)}</button>`;
  const list = [...s.children].map(c => c.tagName === 'OPTGROUP' ? `<div class="sp-g">${esc(c.label)}</div>${[...c.children].map(row).join('')}` : row(c)).join('');
  const el = popOpen(b, `${many ? '<input class="sp-f" placeholder="Type to filter…" aria-label="Filter the list" autocomplete="off">' : ''}<div class="sp-l" role="listbox">${list}</div>`, 'spop', fieldName(s) || 'Choose');
  el.style.minWidth = Math.max(180, b.offsetWidth) + 'px'; popPlace();
  const items = () => [...el.querySelectorAll('.sp-o:not([hidden]):not(:disabled)')];
  (el.querySelector('.sp-f') || el.querySelector('.sp-o.sel') || items()[0])?.focus({ preventScroll: true });
  el.querySelector('.sp-o.sel')?.scrollIntoView({ block: 'nearest' });
  el.onclick = e => { const o = e.target.closest('.sp-o'); if (!o) return; popClose(true); if (s.value !== o.dataset.v) setVal(s, o.dataset.v); };
  el.oninput = e => { const q = e.target.value.toLowerCase(); el.querySelectorAll('.sp-o').forEach(o => o.hidden = !o.textContent.toLowerCase().includes(q)); };
  el.onkeydown = e => {
    const it = items(); if (!it.length) return; const i = it.indexOf(document.activeElement);
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') { e.preventDefault(); it[Math.max(0, Math.min(it.length - 1, i + (e.key === 'ArrowDown' ? 1 : -1)))].focus(); }
    else if (e.key === 'Enter' && e.target.classList.contains('sp-f')) { e.preventDefault(); it[0].click(); }
    else if (e.key === 'Home' || e.key === 'End') { e.preventDefault(); it[e.key === 'Home' ? 0 : it.length - 1].focus(); }
  };
}

// numbers: a text box that only takes digits, with − and + buttons
function enhNumber(inp) {
  const min = inp.min === '' ? -Infinity : +inp.min, max = inp.max === '' ? Infinity : +inp.max;
  hideNative(inp, 'text'); inp.inputMode = 'numeric'; inp.autocomplete = 'off'; inp.dataset.min = min; inp.dataset.max = max;
  if (inp.closest('.step,.dadd')) return; // these already have their own buttons
  const w = document.createElement('span'); w.className = 'nstep'; inp.before(w);
  w.innerHTML = `<button type="button" class="stb" data-n="-1" aria-label="Less">${ICO.minus}</button>`; w.append(inp); w.insertAdjacentHTML('beforeend', `<button type="button" class="stb" data-n="1" aria-label="More">${ICO.plus}</button>`);
  w.onclick = e => { const n = e.target.closest('[data-n]'); if (!n) return; const v = Math.max(min, Math.min(max, (Number(inp.value) || 0) + Number(n.dataset.n))); setVal(inp, String(v)); };
}
document.addEventListener('input', e => { const i = e.target; if (i.dataset?.min !== undefined && i.inputMode === 'numeric') { const v = i.value.replace(/[^\d]/g, ''); if (v !== i.value) i.value = v; } }, true);

// colours: a swatch grid of the theme colours
const SWATCHES = ['#3FD8FF', '#5FF2FF', '#1752E8', '#0B2A9E', '#7C5CFF', '#B37CFF', '#FF2E8A', '#E5173F', '#FF7A45', '#F5C842', '#7CE38B', '#2EC4A6', '#9AA3B8', '#F4F8FF'];
function enhColor(inp) {
  hideNative(inp, 'hidden'); const b = pickBtn(inp, 'cpick');
  inp._sync = () => { b.innerHTML = `<i style="background:${safeColor(inp.value)}"></i><span>${safeColor(inp.value).toUpperCase()}</span>`; b.setAttribute('aria-label', fieldName(inp) + ': ' + inp.value + '. Open colour picker'); };
  inp._sync();
  b.onclick = () => { const cur = safeColor(inp.value).toUpperCase(), list = SWATCHES.includes(cur) ? SWATCHES : [cur, ...SWATCHES];
    const el = popOpen(b, `<div class="cp-g">${list.map(c => `<button type="button" class="cp-s${c === cur ? ' sel' : ''}" data-c="${c}" style="--s:${c}" aria-label="Colour ${c}"></button>`).join('')}</div>`, 'cpop', 'Pick a colour');
    (el.querySelector('.sel') || el.querySelector('button')).focus({ preventScroll: true });
    el.onclick = e => { const s = e.target.closest('[data-c]'); if (!s) return; popClose(true); setVal(inp, s.dataset.c); };
  };
}

// files: the system file window still opens (no website can avoid that), but the button and the file name are ours
function enhFile(inp) {
  inp.dataset.enh = '1'; inp.classList.add('vh'); inp.tabIndex = -1;
  const b = document.createElement('button'); b.type = 'button'; b.className = 'fpick fbtn'; inp.after(b);
  const img = /image/.test(inp.accept);
  const sync = () => { const f = inp.files?.[0]; b.innerHTML = `<b>${img ? 'CHOOSE PHOTO' : 'CHOOSE FILE'}</b><span>${f ? esc(f.name) : 'Nothing chosen yet'}</span>`; b.classList.toggle('empty', !f); };
  sync(); inp.addEventListener('change', sync); b.onclick = () => inp.click();
}

// form messages: our own note under the field instead of the browser's bubble
function fieldOk(el) { const w = el._btn || el; w.classList?.remove('bad'); w.parentElement?.querySelector(':scope > .ferr')?.remove(); }
function formOk(f) {
  f.querySelectorAll('.ferr').forEach(x => x.remove()); f.querySelectorAll('.bad').forEach(x => x.classList.remove('bad'));
  let first = null;
  for (const el of f.querySelectorAll('input,select,textarea')) {
    let msg = '';
    if (el.dataset.req && !el.value) msg = el.type === 'hidden' && el._btn?.classList.contains('tpick') ? 'Pick a time' : el._btn?.classList.contains('dpick') ? 'Pick a date' : 'Choose one';
    else if (el.type !== 'hidden' && el.willValidate && !el.checkValidity()) { const v = el.validity; msg = v.valueMissing ? 'Please fill this in' : v.typeMismatch ? (el.type === 'email' ? 'Enter an email address like name@example.com' : 'Check this value') : v.tooShort ? `Use at least ${el.minLength} characters` : v.tooLong ? `Use at most ${el.maxLength} characters` : 'Check this value'; }
    if (!msg) continue;
    const w = el._btn || el; w.classList.add('bad'); const p = document.createElement('span'); p.className = 'ferr'; p.setAttribute('role', 'alert'); p.textContent = msg; w.after(p);
    if (!first) first = w;
  }
  if (first) { first.closest('details')?.setAttribute('open', ''); first.focus({ preventScroll: true }); first.scrollIntoView({ block: 'center', behavior: still ? 'auto' : 'smooth' }); }
  return !first;
}
document.addEventListener('input', e => e.target.classList?.contains('bad') && fieldOk(e.target));

// tooltips: hover hints drawn by the site (mouse only; touch screens never showed them)
const Tip = { el: null, t: 0, on: null };
function tipHide() { clearTimeout(Tip.t); Tip.on = null; Tip.el?.classList.remove('show'); }
document.addEventListener('pointerover', e => {
  if (e.pointerType !== 'mouse') return;
  const t = e.target.closest?.('[title],[data-tip]'); if (!t) return tipHide(); if (t === Tip.on) return;
  if (t.hasAttribute('title')) { const s = t.getAttribute('title'); t.removeAttribute('title'); if (!s) return; t.dataset.tip = s; if (!t.hasAttribute('aria-label') && !t.textContent.trim()) t.setAttribute('aria-label', s); }
  tipHide(); Tip.on = t;
  Tip.t = setTimeout(() => {
    if (!t.isConnected || Tip.on !== t) return;
    if (!Tip.el) { Tip.el = document.createElement('div'); Tip.el.className = 'tip'; Tip.el.setAttribute('role', 'tooltip'); document.body.append(Tip.el); }
    Tip.el.textContent = t.dataset.tip; Tip.el.classList.add('show');
    const r = t.getBoundingClientRect(), w = Tip.el.offsetWidth, h = Tip.el.offsetHeight; let top = r.bottom + 8; if (top + h > innerHeight - 6) top = r.top - h - 8;
    Tip.el.style.left = Math.max(6, Math.min(r.left + r.width / 2 - w / 2, innerWidth - w - 6)) + 'px'; Tip.el.style.top = Math.max(6, top) + 'px';
  }, 450);
});
for (const ev of ['pointerdown', 'keydown', 'scroll']) document.addEventListener(ev, tipHide, true);

// upgrade every control as soon as it appears, before it is painted
const ENH = { 'input[type=date]': enhDate, 'input[type=time]': enhTime, 'input[type=number]': enhNumber, 'input[type=color]': enhColor, 'input[type=file]:not([hidden])': enhFile, 'select:not([data-enh])': enhSelect };
function enhance(node) {
  if (node.nodeType !== 1) return;
  if (node.tagName === 'FORM') node.noValidate = true; node.querySelectorAll('form').forEach(f => f.noValidate = true);
  for (const [sel, fn] of Object.entries(ENH)) for (const el of [node, ...node.querySelectorAll(sel)]) if (el.matches(sel) && !el.dataset.enh && !el.closest('.pop')) fn(el);
  node.querySelectorAll('#mbox input:not([autocomplete])').forEach(i => i.autocomplete = 'off');
}
new MutationObserver(ms => { for (const m of ms) for (const n of m.addedNodes) enhance(n); }).observe(document.documentElement, { childList: true, subtree: true });
document.addEventListener('reset', e => setTimeout(() => e.target.querySelectorAll('[data-enh]').forEach(x => x._sync?.())));

/* ---------- forms: the essentials first, everything else under "More details" ---------- */
function picker(name, sel = []) { return `<input placeholder="Type to filter people…" data-pf="${name}" style="margin-bottom:4px" aria-label="Filter people"><div class="picker" id="pk_${name}">${people().sort((a, b) => sel.includes(b.id) - sel.includes(a.id)).map(c => `<label><input type="checkbox" name="${name}" value="${c.id}" ${sel.includes(c.id) ? 'checked' : ''}>${esc(c.name)}</label>`).join('') || '<span class="muted">Add contacts first</span>'}</div>`; }
let lastFocus = null;
let modalTimer = 0;
function modal(html, onsubmit) {
  const md = $('#modal'); clearTimeout(modalTimer); if (!md.classList.contains('open')) lastFocus = document.activeElement; md.classList.remove('closing');
  $('#mbox').innerHTML = html + '<button class="mx" type="button" data-act="cancel" aria-label="Close">✕</button>'; $('#mbox').scrollTop = 0; md.classList.add('open');
  const f = $('#mbox form'); f && (f.onsubmit = e => { e.preventDefault(); if (!formOk(f)) return; popClose(); onsubmit(new FormData(f), f); });
  setTimeout(() => { const i = $('#mbox input:not([type=radio]):not([type=checkbox]):not([type=file]):not([type=hidden]):not(.vh),#mbox textarea') || $('#mbox .mrow button,#mbox button'); i && i.focus({ preventScroll: true }); }, 60);
}
function closeModal() {
  const md = $('#modal'); if (!md.classList.contains('open')) return; popClose();
  const done = () => { md.classList.remove('open', 'closing'); };
  if (still) done(); else { md.classList.add('closing'); clearTimeout(modalTimer); modalTimer = setTimeout(done, 180); }
  lastFocus && lastFocus.focus && lastFocus.focus({ preventScroll: true });
}
const val = (fd, k) => (fd.get(k) || '').toString().trim();
const more = (inner, open) => `<details class="more"${open ? ' open' : ''}><summary>More details (optional, add any time)</summary><div class="fg">${inner}</div></details>`;
const actions = (delAct, id, label = 'SAVE') => `<div class="mrow full">${id ? B('DELETE', delAct, 'red', `data-id="${id}" type="button"`) : ''}${B('CANCEL', 'cancel', 'wh', 'type="button"')}<button class="btn red" type="submit"><span>${label}</span></button></div>`;
// the grey hint in the keep-in-touch field: the default days for the person's top category
const keepHint = cats => (n => n ? n + ' (' + CATS[topCat({ cats })]?.[0].toLowerCase() + ' default)' : 'off for ' + (CATS[topCat({ cats })]?.[0].toLowerCase() || 'this category'))(keepDays({ cats: cats.length ? cats : ['friend'] }));
function contactForm(c = {}) {
  const st = settings(); const hasMore = ['nick','email','city','home','work','edu','anniv','met','metWhere','metHow','likes','dislikes','tags','notes','keep','photo'].some(k => c[k]) || c.dates?.length || c.offsets?.length;
  modal(`<h2>${c.id ? 'EDIT CONTACT' : 'NEW CONTACT'}</h2><form class="fg">
  <label class="full">Name *<input name="name" required maxlength="120" value="${esc(c.name)}" autocomplete="off"></label>
  <div class="full"><span class="lbl">Categories (pick one or more)</span><div class="seg catpick">${Object.entries(CATS).map(([k, v]) => `<label style="--c:${v[1]}"><input type="checkbox" name="cats" value="${k}" ${catsOf(c).includes(k) ? 'checked' : ''}>${v[0][0] + v[0].slice(1).toLowerCase()}</label>`).join('')}</div></div>
  <label>Phone<input name="phone" value="${esc(c.phone)}" inputmode="tel" placeholder="+91 …"></label>
  <label>Birthday<input type="date" name="birthday" value="${esc(c.birthday)}"></label>
  ${more(`<label>Nickname<input name="nick" value="${esc(c.nick)}"></label><label>Email<input name="email" type="email" value="${esc(c.email)}"></label>
  <label>Current city<input name="city" value="${esc(c.city)}"></label><label>Hometown<input name="home" value="${esc(c.home)}"></label>
  <label>Work<input name="work" value="${esc(c.work)}"></label><label>Education<input name="edu" value="${esc(c.edu)}"></label>
  <label>Anniversary<input type="date" name="anniv" value="${esc(c.anniv)}"></label><label>Other date: name<input name="dlabel" value="${esc(c.dates?.[0]?.label)}" placeholder="e.g. Work anniversary"></label><label>Other date<input type="date" name="ddate" value="${esc(c.dates?.[0]?.date)}"></label>
  <label>First met on<input type="date" name="met" value="${esc(c.met)}"></label><label>Where we met<input name="metWhere" value="${esc(c.metWhere)}"></label><label>How we met<input name="metHow" value="${esc(c.metHow)}"></label>
  <label>Likes<input name="likes" value="${esc(c.likes)}"></label><label>Dislikes<input name="dislikes" value="${esc(c.dislikes)}"></label><label>Tags (comma separated)<input name="tags" value="${esc(c.tags)}"></label>
  <label>Keep in touch every … days (0 = off)<input name="keep" inputmode="numeric" value="${esc(c.keep ?? '')}" placeholder="${keepHint(catsOf(c))}"></label>
  <label>Remind … days before dates<input name="offsets" value="${esc((c.offsets || []).join(', '))}" placeholder="${st.offsets.join(', ')} (default)"></label>
  <label>Photo<input type="file" name="photo" accept="image/*"></label>
  <label class="full">Notes and memories<textarea name="notes" rows="3">${esc(c.notes)}</textarea></label>`, hasMore)}
  ${actions('delContact', c.id)}</form>`,
  async fd => { const it = { ...c, id: c.id || uid('c'), kind: 'contact', added: c.added || Date.now() }; for (const k of ['name','nick','phone','email','city','home','work','edu','birthday','anniv','met','metWhere','metHow','likes','dislikes','tags','notes']) it[k] = val(fd, k);
    const picked = fd.getAll('cats').filter(k => CATS[k]); it.cats = [...catsOf(c).filter(k => picked.includes(k)), ...picked.filter(k => !catsOf(c).includes(k))]; // keep the existing first category first
    if (!it.cats.length) it.cats = ['friend']; it.cat = topCat(it);
    it.keep = val(fd, 'keep'); const o = val(fd, 'offsets'); it.offsets = o ? o.split(/[ ,]+/).map(Number).filter(n => n >= 0 && n < 366) : null;
    it.dates = val(fd, 'ddate') ? [{ label: val(fd, 'dlabel') || 'Special day', date: val(fd, 'ddate') }] : [];
    const f = fd.get('photo'); if (f && f.size) it.photo = await shrink(f);
    closeModal(); ui.sel = it.id; await put(it); toast(c.id ? 'Saved' : 'Contact added. Add more details any time.'); openProfile(it.id); });
}
function shrink(file) { return new Promise(res => { const r = new FileReader(); r.onload = () => { const im = new Image(); im.onload = () => { const s = 160, cv = document.createElement('canvas'); cv.width = cv.height = s; const k = Math.max(s / im.width, s / im.height); const g = cv.getContext('2d'); g.drawImage(im, (s - im.width * k) / 2, (s - im.height * k) / 2, im.width * k, im.height * k); res(cv.toDataURL('image/jpeg', .85)); }; im.onerror = () => res(''); im.src = r.result; }; r.readAsDataURL(file); }); }
const seg = (name, opts, cur) => `<div class="seg" role="radiogroup">${opts.map(([v, l]) => `<label><input type="radio" name="${name}" value="${esc(v)}" ${v === cur ? 'checked' : ''}>${esc(l)}</label>`).join('')}</div>`;
function interForm(ids = [], kind = 'call', x = null, status = '') {
  const st = x?.status || status || 'done';
  modal(`<h2>${x ? 'EDIT' : st === 'missed' ? 'LOG A MISSED CALL' : 'LOG A CALL OR MEETING'}</h2><form class="fg">
  <div class="full"><span class="lbl">Type</span>${seg('type', KINDS.map(k => [k, k[0].toUpperCase() + k.slice(1)]), x?.type || kind)}</div>
  <div class="full"><span class="lbl">What happened</span>${seg('status', [['done', 'We talked / met'], ['missed', 'Missed (no answer, did not happen)']], st)}</div>
  <div class="full"><span class="lbl">With</span>${picker('people', x?.people || ids)}</div>
  ${more(`<label>Date<input type="date" name="date" value="${esc(x?.date || ymd(today()))}"></label><label class="full">Note<textarea name="note" rows="2" placeholder="What did you talk about?">${esc(x?.note)}</textarea></label>${x ? '' : '<label>Remind me to follow up on<input type="date" name="follow"></label>'}`, !!(x?.note))}
  ${actions('delInter', x?.id)}</form>`,
  async fd => { const ps = fd.getAll('people'); if (!ps.length) return toast('Pick at least one person', true); closeModal();
    const status = val(fd, 'status') === 'missed' ? 'missed' : undefined;
    const it = { ...(x || {}), id: x?.id || uid('i'), kind: 'inter', type: val(fd, 'type') || 'call', date: val(fd, 'date') || ymd(today()), people: ps, note: val(fd, 'note'), status }; if (!status) delete it.status;
    await put(it);
    if (!x && val(fd, 'follow')) await put({ id: uid('e'), kind: 'event', title: 'Follow up: ' + ps.map(firstName).join(', '), date: val(fd, 'follow'), people: ps, remind: 0 });
    burst(innerWidth / 2, innerHeight / 2); toast(x ? 'Saved' : status ? 'Missed call logged. It is in Requests › Missed.' : 'Logged'); });
}
function groupForm(g = {}) {
  modal(`<h2>${g.id ? 'EDIT CIRCLE' : 'NEW CIRCLE'}</h2><form class="fg"><label class="full">Name *<input name="name" required maxlength="80" value="${esc(g.name)}"></label><label>Colour<input type="color" name="color" value="${safeColor(g.color)}" style="height:42px;padding:2px"></label><div class="full"><span class="lbl">Members</span>${picker('members', g.members || [])}</div>${more(`<label class="full">Description<input name="desc" value="${esc(g.desc)}"></label>`, !!g.desc)}${actions('delGroup', g.id)}</form>`,
  async fd => { closeModal(); await put({ ...g, id: g.id || uid('g'), kind: 'group', name: val(fd, 'name'), desc: val(fd, 'desc'), color: safeColor(val(fd, 'color')), members: fd.getAll('members') }); toast('Circle saved'); });
}
function relForm(a = '') {
  if (people().length < 2) return toast('Add at least two people first', true);
  const opts = s => people().map(c => `<option value="${c.id}" ${c.id === s ? 'selected' : ''}>${esc(c.name)}</option>`).join('');
  modal(`<h2>LINK TWO PEOPLE</h2><form class="fg"><label>Person A<select name="a">${opts(a)}</select></label><label>Person B<select name="b">${opts(people().find(c => c.id !== a)?.id)}</select></label><label>Relationship<select name="type">${Object.keys(RELS).map(k => `<option>${k}</option>`).join('')}</select></label>${more(`<label>Since<input type="date" name="since"></label><label class="full">Note<input name="note"></label>`)}${actions('', '', 'LINK')}</form>`,
  async fd => { const A = val(fd, 'a'), Bb = val(fd, 'b'); if (A === Bb) return toast('Pick two different people', true); closeModal(); await put({ id: uid('r'), kind: 'rel', a: A, b: Bb, type: val(fd, 'type'), since: val(fd, 'since'), note: val(fd, 'note') }); toast('Linked'); });
}
function eventForm(e = {}) {
  const hasMore = e.place || e.group || e.remind || (e.repeat && e.repeat !== 'none') || e.notes;
  modal(`<h2>${e.id ? 'EDIT EVENT' : 'NEW EVENT'}</h2><form class="fg"><label class="full">Title *<input name="title" required maxlength="160" value="${esc(e.title)}" placeholder="Dinner with friends"></label><label>Date *<input type="date" name="date" required value="${esc(e.date || (view === 'calendar' && ui.selDay) || ymd(today()))}"></label><label>Time<input type="time" name="time" value="${esc(e.time)}"></label><div class="full"><span class="lbl">Who is coming</span>${picker('people', e.people || [])}</div>
  ${more(`<label>Place<input name="place" value="${esc(e.place)}"></label><label>Whole circle<select name="group"><option value="">None</option>${all('group').map(g => `<option value="${g.id}" ${e.group === g.id ? 'selected' : ''}>${esc(g.name)}${sharedOut(g.id).length ? ' (shared)' : ''}</option>`).join('')}${!e.id && sharedIn().length ? `<optgroup label="Shared with me">${sharedIn().map(sh => `<option value="sh|${sh.ownerId}|${esc(sh.group.id)}">${esc(sh.group.name)} · ${esc(sh.ownerName)}</option>`).join('')}</optgroup>` : ''}</select></label><label>Remind … days before<input name="remind" inputmode="numeric" value="${esc(e.remind ?? '')}" placeholder="${settings().eventOffsets.join(', ')} (default)"></label><label>Repeats<select name="repeat">${['none','weekly','monthly','yearly'].map(r => `<option ${e.repeat === r ? 'selected' : ''}>${r}</option>`).join('')}</select></label><label class="full">Notes<textarea name="notes" rows="2">${esc(e.notes)}</textarea></label>`, hasMore)}
  ${actions('delEvent', e.id)}</form>`,
  async fd => { closeModal(); if (val(fd, 'group').startsWith('sh|')) { const [, o, g] = val(fd, 'group').split('|'); const sh = findShare(o, g); if (!sh) return; try { await api('PUT', `/api/shared/${o}/${encodeURIComponent(g)}/events/${uid('e')}`, { title: val(fd, 'title'), date: val(fd, 'date'), time: val(fd, 'time'), place: val(fd, 'place'), notes: val(fd, 'notes') }); await loadShares(); refresh(); return toast('Saved to the shared calendar'); } catch (err) { return toast(err.message, true); } }
    const it = { ...e, id: e.id || uid('e'), kind: 'event', title: val(fd, 'title'), date: val(fd, 'date'), time: val(fd, 'time'), place: val(fd, 'place'), group: val(fd, 'group'), remind: val(fd, 'remind'), repeat: val(fd, 'repeat'), notes: val(fd, 'notes'), people: fd.getAll('people') };
    if (e.id && e.date !== it.date) delete it.status; // moved to a new day: ask again
    if (it.group) { const g = get(it.group); (g?.members || []).forEach(m => !it.people.includes(m) && it.people.push(m)); }
    const extra = [];
    if (it.repeat && it.repeat !== 'none' && !e.id) { const n = it.repeat === 'yearly' ? 3 : 12; for (let i = 1; i < n; i++) { const d = parse(it.date); if (it.repeat === 'yearly') d.setFullYear(d.getFullYear() + i); else if (it.repeat === 'monthly') d.setMonth(d.getMonth() + i); else d.setDate(d.getDate() + 7 * i); extra.push({ ...it, id: uid('e') + i, date: ymd(d), series: it.id }); } }
    if (extra.length) { S.items.set(it.id, it); await bulk([it, ...extra]); } else await put(it);
    toast('Event saved'); });
}

/* ---------- sample data ---------- */
function sampleItems() {
  // Large, realistic demo set: ~60 people, 10 circles, ~110 links, ~18 months of history, events, memories.
  let seed = 20261209; const rnd = () => { seed = (seed * 1103515245 + 12345) % 2147483648; return seed / 2147483648; };
  const pick = a => a[Math.floor(rnd() * a.length)]; const ri = (a, b) => a + Math.floor(rnd() * (b - a + 1));
  const t = today(), D = n => ymd(addDays(t, n)), bd = (n, y) => { const d = addDays(t, n); d.setFullYear(y); return ymd(d); };
  const tag = uid('s');
  // name, category, city, work, education, birthday offset (days from today), birth year, likes, dislikes, nickname, note
  const P = [
    ['Arun Kumar','close;college','Chennai','Software lead at a product company','Anna University 2008',3,1986,'Cricket, filter coffee, old Ilaiyaraaja songs','Long phone calls','Arun','Hostel roommate for four years. Always the first to call on birthdays.'],
    ['Priya Raman','college','Coimbatore','Data analyst','Anna University 2008',11,1987,'Carnatic music, travel','Spicy food','Priya','Sang at every college culturals. Moved to Coimbatore in 2019.'],
    ['Selvi Murugan','family','Madurai','School teacher','',0,1975,'Gardening, temple visits','Crowds','Selvi akka','Cousin. Grows jasmine and sends a basket every Pongal.'],
    ['Karthik Subramaniam','office;friend','Trichy','Site engineer','NIT Trichy',26,1990,'Royal Enfield trips','Paperwork','Karthi','Handled the Srirangam villa project. Very good with labour teams.'],
    ['Ravi Shankar','mentor','Salem','Retired professor of structures','IIT Madras',44,1958,'Tamil literature, chess','Shortcuts','Sir','Final-year project guide. Still reviews tricky slab designs when asked.'],
    ['Meena Lakshmi','school','Tirunelveli','Paediatrician','St. Xavier\'s school',6,1986,'Travel, photography','Late replies','Meenu','Class topper. Opened her own clinic in 2025.'],
    ['Suresh Babu','close;friend','Chennai','Civil contractor','',19,1984,'Cricket, biryani','Politics talk','Suresh','Neighbour from Velachery days. Plays Sunday cricket every week.'],
    ['Divya Krishnan','college','Bengaluru','UX designer','Anna University 2008',52,1988,'Painting, indie films','Cold coffee','Divs','Designed the logo for the alumni meet.'],
    ['Vijay Anand','friend','Chennai','Bank branch manager','',90,1983,'Movies, first-day shows','Waiting','Vijay','Helps with loan questions. Introduced through Suresh.'],
    ['Lakshmi Devi','family','Madurai','Home maker','',33,1952,'Temples, cooking','Travel','Periamma','Aunt. Call every other Sunday; she worries otherwise.'],
    ['Gokul Raj','office','Chennai','Architect','SAP Chennai',120,1992,'Photography, cycling','Clutter','Gokul','Partner on the Adyar apartment design.'],
    ['Nandhini Prakash','school','Tirunelveli','Lawyer','St. Xavier\'s school',150,1986,'Reading, debates','Noise','Nandhu','Helped with the land documentation in 2023.'],
    ['Bala Murali','college','Hyderabad','Civil engineer, metro rail','Anna University 2008',200,1987,'Trekking','Desk jobs','Bala','Works on the Hyderabad metro extension.'],
    ['Anitha Selvam','acquaintance','Chennai','Bakery owner','',230,1990,'Baking','Shortcuts in recipes','Anitha','Makes all the office cakes. Order two days early.'],
    ['Murali Krishnan','family','Coimbatore','Textile business','',14,1980,'Badminton','Late nights','Murali anna','Elder cousin. Runs the family textile unit.'],
    ['Kavitha Murali','family','Coimbatore','Bank officer','',63,1983,'Kolam, music','Gossip','Kavitha anni','Murali anna\'s wife. Wedding anniversary in late January.'],
    ['Harish Venkat','college','Pune','Project manager','Anna University 2008',8,1987,'F1, gadgets','Meetings','Harry','Organises the batch WhatsApp group.'],
    ['Sangeetha Iyer','college','Chennai','Chartered accountant','Anna University 2008',75,1988,'Bharatanatyam','Tax season','Sangee','Files GST for two of our firms.'],
    ['Prakash Raj','office','Chennai','Purchase manager','',37,1985,'Bargaining, carrom','Delays','Prakash','Knows every cement and steel dealer in the city.'],
    ['Deepa Venkatesh','office','Chennai','Accounts head','',101,1988,'Gardening','Unpaid invoices','Deepa','Keeps the books clean. Remind about quarterly closing.'],
    ['Senthil Kumar','office','Madurai','Site supervisor','ITI Madurai',128,1982,'Kabaddi','Rain delays','Senthil','Handles the Madurai sites. Reliable with safety checks.'],
    ['Ramesh Natarajan','mentor','Chennai','Senior structural consultant','PSG Tech',170,1962,'Classical music','Over-design','Ramesh sir','Peer-reviews large spans and basements.'],
    ['Janani Sekar','friend','Chennai','Interior designer','',23,1991,'Plants, pottery','Fake plants','Janani','Works with us on show flats.'],
    ['Mohan Raj','friend','Chennai','Real estate broker','',57,1979,'Cricket, news','Low offers','Mohan','Sends most new plot leads.'],
    ['Farhan Ali','friend','Chennai','Electrical contractor','',88,1987,'Football','Loose wiring','Farhan','Fast and honest. First call for electrical work.'],
    ['Joseph Antony','friend','Chennai','Plumbing contractor','',143,1981,'Church choir','Leaks','Joseph','Very punctual. Prefers calls to messages.'],
    ['Revathi Mohan','acquaintance','Chennai','Bank relationship manager','',190,1989,'Yoga','Missing documents','Revathi','Handles the company current account.'],
    ['Ganesh Pandian','school','Tirunelveli','Police inspector','St. Xavier\'s school',212,1986,'Running','Traffic','Ganesh','School football captain.'],
    ['Saravanan T','school','Tuticorin','Shipping agent','St. Xavier\'s school',260,1986,'Fishing','Hurry','Saro','Organised the 20-year school reunion.'],
    ['Kalpana Ravi','mentor','Chennai','Retired headmistress','',300,1955,'Tamil poetry','Bad grammar','Kalpana teacher','English teacher. Still writes letters by hand.'],
    ['Aishwarya Murugesan','family','Chennai','Engineering student','',45,2004,'Anime, drawing','Early mornings','Aishu','Niece. Studying civil engineering, asks for site visits.'],
    ['Vignesh Murugesan','family','Chennai','Software engineer','',112,2000,'Gaming, gym','Traffic','Vicky','Nephew. Set up the office computers.'],
    ['Thilaga Rani','family','Madurai','Retired nurse','',158,1958,'Devotional songs','Hospitals (ironically)','Thilaga chithi','Aunt. Knows every family date by heart.'],
    ['Pandiyan K','family','Madurai','Farmer','',240,1950,'Paddy fields, radio','Cities','Periyappa','Uncle. Visit during harvest in January.'],
    ['Rajesh Kannan','college','Dubai','Planning engineer','Anna University 2008',180,1986,'Desert drives','Humidity','Rajesh','In Dubai since 2014. Calls when he visits in December.'],
    ['Swetha Narayanan','college','Singapore','Bridge engineer','Anna University 2008',275,1988,'Running, baking','Delays','Swetha','Works on bridges in Singapore. Good contact for precast ideas.'],
    ['Naveen Prasad','office','Chennai','Junior engineer','SRM University',9,1998,'Cricket','Office politics','Naveen','Joined 2024. Learning fast; give him the next site.'],
    ['Keerthana Bala','office','Chennai','Quantity surveyor','',67,1996,'Excel, music','Vague drawings','Keerthi','Estimates are always within 3 percent.'],
    ['Manikandan S','office','Trichy','Mason maistry','',95,1978,'Temple festivals','Rushed work','Mani','Leads a team of twelve. Pay on time, always.'],
    ['Selvam Pillai','acquaintance','Chennai','Steel supplier','',138,1970,'Business news','Credit','Selvam','Best TMT rates in north Chennai.'],
    ['Usha Rani','acquaintance','Chennai','Tile showroom owner','',205,1975,'Design magazines','Returns','Usha','Gives builder discount if we order before the 10th.'],
    ['Dinesh Kumar','friend','Bengaluru','Startup founder','',31,1989,'Podcasts, trekking','Slow internet','Dinesh','Building a construction-tech app. Wants feedback.'],
    ['Abdul Rahman','friend','Chennai','Auditor','',82,1976,'Urdu poetry','Messy accounts','Rahman bhai','Audits the company every year.'],
    ['Sowmya Ganesh','school','Chennai','Architect','St. Xavier\'s school',118,1987,'Heritage buildings','Glass boxes','Sowmya','Works on heritage restoration.'],
    ['Pradeep Raj','college','Chennai','Government engineer (PWD)','Anna University 2008',164,1986,'Badminton','Files','Pradeep','Good for approval process questions.'],
    ['Kumaravel M','mentor','Coimbatore','Industrialist','',222,1960,'Golf','Debt','Kumaravel sir','Gave the first big factory shed project.'],
    ['Bhuvana Shankar','friend','Chennai','Dentist','',248,1988,'Dance','Sweets','Bhuvana','Family dentist. Check-up every six months.'],
    ['Tamilselvan R','acquaintance','Chennai','Auto driver','',289,1980,'MGR films','Rain','Tamil','Drops the kids every morning. Very trustworthy.'],
    ['Yamuna Devi','acquaintance','Madurai','Temple trustee','',312,1965,'Festival planning','Delays','Yamuna amma','Coordinates the temple hall renovation.'],
    ['Charles Fernando','college','Toronto','Geotechnical engineer','Anna University 2008',336,1987,'Ice hockey (new hobby)','Winter','Charles','Moved to Canada in 2016.'],
    ['Lavanya Hari','friend','Chennai','Journalist','',4,1990,'Books, filter coffee','Fake news','Lavanya','Wrote the feature on affordable housing.'],
    ['Siva Prakasam','friend','Chennai','Gym owner','',140,1984,'Fitness','Excuses','Siva','Free trainer sessions on Saturdays.'],
    ['Gayathri Ramesh','family','Chennai','Home maker','',72,1985,'Cooking, serials','Dust','Gayathri','Sister-in-law. Anniversary in February.'],
    ['Ramesh Murugesan','family','Chennai','Pharmacist','',99,1982,'Cricket commentary','Late dinners','Ramesh anna','Elder brother. Runs the pharmacy near home.'],
    ['Hemalatha K','college','Chennai','Professor of civil engineering','Anna University 2008',187,1987,'Research, students','Plagiarism','Hema','Invites us for guest lectures.'],
    ['Venkatesh Iyer','acquaintance','Chennai','Insurance agent','',266,1972,'Carnatic concerts','Lapsed policies','Venkatesh','Renewals due every March.'],
    ['Rafiq Ahmed','office','Chennai','Site security head','',53,1977,'Football','Night shifts','Rafiq','Runs security across three sites.'],
    ['Shalini Varma','friend','Kochi','Hotel manager','',121,1989,'Beaches','Rude guests','Shalu','Good contact for the Kerala resort enquiry.'],
    ['Arjun Reddy','college','Hyderabad','Real estate developer','Anna University 2008',327,1986,'Cars','Delays','Arjun','Possible joint venture partner.'],
    ['Pooja Sundar','school','Chennai','School principal','St. Xavier\'s school',355,1986,'Teaching, music','Phones in class','Pooja','Asked about the new school building quote.'],
  ];
  const keepOver = { 'Lakshmi Devi': '14', 'Arun Kumar': '10', 'Tamilselvan R': '0', 'Ramesh Murugesan': '7' };
  const ids = P.map((p, i) => tag + 'c' + i);
  const out = [];
  P.forEach((p, i) => {
    const c = { id: ids[i], kind: 'contact', name: p[0], cats: p[1].split(';'), cat: p[1].split(';')[0], city: p[2], work: p[3], edu: p[4], birthday: bd(p[5], p[6]), likes: p[7], dislikes: p[8], nick: p[9], notes: p[10],
      phone: '+91 9' + String(840000000 + i * 104729).slice(0, 9), email: p[0].toLowerCase().replace(/[^a-z]+/g, '.').replace(/\.$/, '') + '@example.com',
      home: pick(['Madurai', 'Tirunelveli', 'Chennai', 'Coimbatore', 'Trichy', 'Salem', 'Thanjavur']), added: Date.now() - 864e5 * (200 + i * 7),
      met: ymd(addDays(t, -365 * ri(2, 22) - ri(0, 300))), metWhere: p[4] || p[2], metHow: pick(['Through work', 'Same hostel wing', 'Family function', 'Introduced by a friend', 'Neighbours', 'Site visit', 'Cricket ground', 'Classmates']),
      tags: [p[4].includes('Anna') ? 'batch-2008' : '', p[1] === 'office' ? 'team' : '', /contractor|supplier|owner|broker/i.test(p[3]) ? 'vendor' : '', /Dubai|Singapore|Toronto/.test(p[2]) ? 'abroad' : ''].filter(Boolean).join(', ') };
    if (keepOver[p[0]] !== undefined) c.keep = keepOver[p[0]];
    out.push(c);
  });
  const byName = n => ids[P.findIndex(p => p[0] === n)];
  const set = (n, k, v) => { out[P.findIndex(p => p[0] === n)][k] = v; };
  set('Selvi Murugan', 'anniv', bd(15, 2000)); set('Kavitha Murali', 'anniv', bd(48, 2008)); set('Murali Krishnan', 'anniv', bd(48, 2008));
  set('Gayathri Ramesh', 'anniv', bd(70, 2010)); set('Ramesh Murugesan', 'anniv', bd(70, 2010)); set('Suresh Babu', 'anniv', bd(27, 2012));
  set('Arun Kumar', 'dates', [{ label: 'Daughter\'s birthday', date: bd(41, 2015) }]); set('Meena Lakshmi', 'dates', [{ label: 'Clinic anniversary', date: bd(5, 2025) }]);
  set('Naveen Prasad', 'dates', [{ label: 'Work anniversary', date: bd(9, 2024) }]); set('Karthik Subramaniam', 'dates', [{ label: 'Work anniversary', date: bd(30, 2019) }]);
  set('Lakshmi Devi', 'offsets', [14, 7, 3, 1, 0]); set('Arun Kumar', 'offsets', [10, 3, 0]);
  // circles
  const G = [
    ['College Friends', 'Anna University, 2004–2008 batch', '#8C5CFF', ['Arun Kumar','Priya Raman','Divya Krishnan','Bala Murali','Harish Venkat','Sangeetha Iyer','Rajesh Kannan','Swetha Narayanan','Pradeep Raj','Charles Fernando','Hemalatha K','Arjun Reddy']],
    ['School Friends', "St. Xavier's, Tirunelveli", '#FF8A2A', ['Meena Lakshmi','Nandhini Prakash','Ganesh Pandian','Saravanan T','Sowmya Ganesh','Pooja Sundar','Arun Kumar']],
    ['Family — Madurai', 'Periyappa\'s side', '#E5173F', ['Selvi Murugan','Lakshmi Devi','Thilaga Rani','Pandiyan K']],
    ['Family — Chennai & Coimbatore', 'Brothers, cousins and the kids', '#FF2E8A', ['Ramesh Murugesan','Gayathri Ramesh','Aishwarya Murugesan','Vignesh Murugesan','Murali Krishnan','Kavitha Murali']],
    ['Office Team', 'Engineers, accounts and site leads', '#F5C842', ['Karthik Subramaniam','Gokul Raj','Prakash Raj','Deepa Venkatesh','Senthil Kumar','Naveen Prasad','Keerthana Bala','Manikandan S','Rafiq Ahmed']],
    ['Vendors & Contractors', 'Trusted suppliers and trades', '#33D69F', ['Farhan Ali','Joseph Antony','Selvam Pillai','Usha Rani','Anitha Selvam','Suresh Babu']],
    ['Cricket Sunday', 'Marina ground, 6 AM', '#3FD8FF', ['Arun Kumar','Suresh Babu','Vijay Anand','Karthik Subramaniam','Mohan Raj','Naveen Prasad','Siva Prakasam']],
    ['Mentors', 'People to ask before big decisions', '#C9F4FF', ['Ravi Shankar','Ramesh Natarajan','Kalpana Ravi','Kumaravel M']],
    ['Clients & Leads', 'Current and possible projects', '#5B8CFF', ['Kumaravel M','Yamuna Devi','Pooja Sundar','Shalini Varma','Arjun Reddy','Dinesh Kumar']],
    ['Abroad', 'Friends living outside India', '#9AA3B8', ['Rajesh Kannan','Swetha Narayanan','Charles Fernando']],
  ];
  const gids = G.map((g, i) => tag + 'g' + i);
  G.forEach((g, i) => out.push({ id: gids[i], kind: 'group', name: g[0], desc: g[1], color: g[2], members: g[3].map(byName).filter(Boolean) }));
  // relationships
  const R = [];
  const link = (a, b, type) => { const A = byName(a), B2 = byName(b); if (A && B2 && A !== B2 && !R.find(r => (r.a === A && r.b === B2) || (r.a === B2 && r.b === A))) R.push({ a: A, b: B2, type }); };
  const groupLinks = (names, type, n) => { for (let k = 0; k < n; k++) link(pick(names), pick(names), type); };
  groupLinks(G[0][3], 'classmate', 22); groupLinks(G[1][3], 'classmate', 10); groupLinks(G[4][3], 'colleague', 16); groupLinks(G[6][3], 'friend', 9);
  [['Selvi Murugan','Lakshmi Devi'],['Lakshmi Devi','Pandiyan K'],['Thilaga Rani','Lakshmi Devi'],['Ramesh Murugesan','Aishwarya Murugesan'],['Ramesh Murugesan','Vignesh Murugesan'],['Aishwarya Murugesan','Vignesh Murugesan'],['Murali Krishnan','Selvi Murugan']].forEach(x => link(x[0], x[1], 'family'));
  [['Ramesh Murugesan','Gayathri Ramesh'],['Murali Krishnan','Kavitha Murali']].forEach(x => link(x[0], x[1], 'spouse'));
  [['Ravi Shankar','Arun Kumar'],['Ravi Shankar','Bala Murali'],['Ramesh Natarajan','Karthik Subramaniam'],['Ramesh Natarajan','Gokul Raj'],['Kalpana Ravi','Meena Lakshmi'],['Kalpana Ravi','Pooja Sundar'],['Hemalatha K','Naveen Prasad']].forEach(x => link(x[0], x[1], 'mentor'));
  [['Suresh Babu','Vijay Anand'],['Vijay Anand','Revathi Mohan'],['Mohan Raj','Arjun Reddy'],['Janani Sekar','Gokul Raj'],['Farhan Ali','Joseph Antony'],['Dinesh Kumar','Divya Krishnan'],['Lavanya Hari','Janani Sekar'],['Abdul Rahman','Deepa Venkatesh'],['Kumaravel M','Murali Krishnan'],['Shalini Varma','Priya Raman'],['Sowmya Ganesh','Gokul Raj'],['Selvam Pillai','Prakash Raj'],['Usha Rani','Janani Sekar']].forEach(x => link(x[0], x[1], 'introduced'));
  [['Arun Kumar','Suresh Babu'],['Priya Raman','Divya Krishnan'],['Meena Lakshmi','Nandhini Prakash'],['Bhuvana Shankar','Lavanya Hari'],['Siva Prakasam','Suresh Babu']].forEach(x => link(x[0], x[1], 'close'));
  R.forEach((r, i) => out.push({ id: tag + 'r' + i, kind: 'rel', ...r, since: ymd(addDays(t, -ri(200, 7000))) }));
  // interactions over ~18 months; closer people more often
  const freq = { close: 22, family: 10, office: 9, college: 5, school: 3, friend: 6, mentor: 3, acquaintance: 2 };
  const notes = {
    call: ['Quick catch-up', 'Checked on health', 'Discussed weekend plans', 'Talked about the kids\' exams', 'Birthday wishes', 'Asked about a site issue', 'Shared news about the new project', 'Planned the reunion', 'Long chat about old college days', ''],
    meeting: ['Site visit and tea', 'Lunch near Anna Nagar', 'Project review', 'Coffee at Besant Nagar', 'Discussed a joint project', 'Reviewed drawings together', 'Dinner with families', ''],
    message: ['Shared old photos', 'Sent a festival greeting', 'Forwarded a property lead', 'Shared a job opening', 'Congratulated on promotion', ''],
    visit: ['Visited home with sweets', 'Pongal at their place', 'Hospital visit', 'Housewarming function', 'Temple trip together', ''],
    'video call': ['Video call from abroad', 'Family video call on Sunday', 'Showed the new house plan', ''],
  };
  let n = 0;
  P.forEach((p, i) => {
    let count = Math.max(1, Math.round((freq[p[1]] || 4) * (0.5 + rnd())));
    if (['Charles Fernando', 'Pooja Sundar', 'Ganesh Pandian', 'Revathi Mohan', 'Venkatesh Iyer', 'Usha Rani'].includes(p[0])) count = 1; // drifting apart, to show "Reconnect"
    const abroad = /Dubai|Singapore|Toronto/.test(p[2]);
    for (let k = 0; k < count; k++) {
      const ago = k === 0 && count === 1 ? ri(120, 400) : ri(1, 540);
      const type = abroad ? pick(['video call', 'message', 'call']) : pick(['call', 'call', 'meeting', 'message', 'visit']);
      out.push({ id: tag + 'i' + (n++), kind: 'inter', type, date: D(-ago), people: [ids[i]], note: pick(notes[type]) });
    }
  });
  // group get-togethers
  [[-12, 'meeting', ['Arun Kumar','Suresh Babu','Vijay Anand','Mohan Raj'], 'Cricket and breakfast after the match'], [-40, 'meeting', ['Arun Kumar','Priya Raman','Divya Krishnan','Harish Venkat','Sangeetha Iyer'], 'Batch mini-reunion at Guindy'], [-75, 'visit', ['Selvi Murugan','Lakshmi Devi','Thilaga Rani','Pandiyan K'], 'Family function in Madurai'], [-20, 'meeting', ['Karthik Subramaniam','Gokul Raj','Naveen Prasad','Keerthana Bala'], 'Monthly project review'], [-3, 'meeting', ['Deepa Venkatesh','Abdul Rahman'], 'Audit preparation'], [-150, 'visit', ['Murali Krishnan','Kavitha Murali'], 'Diwali at Coimbatore'], [-200, 'video call', ['Rajesh Kannan','Swetha Narayanan','Charles Fernando'], 'Abroad friends group call']]
    .forEach(x => out.push({ id: tag + 'i' + (n++), kind: 'inter', type: x[1], date: D(x[0]), people: x[2].map(byName), note: x[3] }));
  // a few missed calls waiting for a call back
  [[-1, 'Lakshmi Devi', 'No answer, try in the evening'], [-3, 'Rajesh Kannan', 'Network issue from Dubai'], [-6, 'Kumaravel M', 'He was in a meeting']].forEach(x => out.push({ id: tag + 'i' + (n++), kind: 'inter', type: 'call', status: 'missed', date: D(x[0]), people: [byName(x[1])], note: x[2] }));
  // events: past and upcoming
  const E = [
    [3, '18:30', 'Dinner with Arun and Suresh', 'Besant Nagar', ['Arun Kumar','Suresh Babu'], '1'],
    [5, '06:00', 'Cricket Sunday', 'Marina ground', G[6][3], ''],
    [8, '10:00', 'Site visit: Adyar apartment', 'Adyar', ['Gokul Raj','Karthik Subramaniam','Naveen Prasad'], '1'],
    [12, '16:00', 'Quote meeting: school building', 'Velachery', ['Pooja Sundar','Keerthana Bala'], '2'],
    [16, '11:00', 'College batch reunion', 'Guindy campus', G[0][3], '7'],
    [21, '19:00', 'Rajesh visiting from Dubai', 'T. Nagar', ['Rajesh Kannan','Arun Kumar','Harish Venkat'], '3'],
    [25, '09:00', 'Temple hall renovation review', 'Madurai', ['Yamuna Devi','Senthil Kumar'], '2'],
    [34, '', 'Pongal at Madurai', 'Madurai', G[2][3], '7'],
    [45, '15:00', 'Guest lecture at Anna University', 'Guindy', ['Hemalatha K'], '3'],
    [60, '11:00', 'Resort enquiry call: Kerala', 'Online', ['Shalini Varma'], '1'],
    [-2, '18:00', 'Lavanya book launch', 'Alliance Française', ['Lavanya Hari','Janani Sekar'], ''],
    [-9, '10:30', 'Clinic anniversary visit', 'Tirunelveli', ['Meena Lakshmi'], ''],
    [-30, '17:00', 'Factory shed handover', 'Coimbatore', ['Kumaravel M','Karthik Subramaniam'], ''],
    [-65, '12:00', 'Joint venture discussion', 'Hyderabad', ['Arjun Reddy','Bala Murali','Mohan Raj'], ''],
  ];
  E.forEach((e, i) => out.push({ id: tag + 'e' + i, kind: 'event', date: D(e[0]), time: e[1], title: e[2], place: e[3], people: e[4].map(byName).filter(Boolean), remind: e[5], notes: '' }));
  // monthly office review, 6 months ahead
  for (let k = 1; k <= 6; k++) { const d = new Date(t.getFullYear(), t.getMonth() + k, 5); out.push({ id: tag + 'm' + k, kind: 'event', date: ymd(d), time: '10:00', title: 'Monthly project review', place: 'Office', people: G[4][3].slice(0, 5).map(byName), remind: '1', repeat: 'monthly', series: tag + 'm1' }); }
  // gift ideas for the people whose birthdays come up first, and a few written memories
  const soonB = out.filter(x => x.kind === 'contact' && x.birthday).map(c => ({ c, n: nextOcc(c.birthday) })).sort((a, b) => a.n - b.n).slice(0, 5);
  const IDEAS = [['Silk veshti', 'Filter coffee set'], ['Kindle Paperwhite'], ['Cricket bat (English willow)', 'Stadium tickets'], ['Tanjore painting'], ['Smart watch', 'Ilaiyaraaja vinyl']];
  soonB.forEach((x, i) => IDEAS[i].forEach((txt, j) => out.push({ id: tag + 'g' + i + j, kind: 'gift', contact: x.c.id, text: txt, given: '', created: Date.now() - j * 1000 })));
  const MEM = [[-40, 'Trip to Kodaikanal with the college gang. Boat ride at 6 am!'], [-120, 'Housewarming function. Biryani was the best.'], [-300, 'Team won the Sunday cricket final.']];
  out.filter(x => x.kind === 'contact').slice(0, 3).forEach((c, i) => out.push({ id: tag + 'mem' + i, kind: 'memory', contact: c.id, date: D(MEM[i][0]), text: MEM[i][1], photo: '' }));
  return out;
}

/* ---------- auth screens ---------- */
async function authScreen(mode, msg) {
  stopNet(); closeProfile(); closeModal(); Music.stop();
  document.body.classList.add('auth'); 
  if (!S.cfg) { try { S.cfg = await api('GET', '/api/auth/config'); } catch (e) { S.cfg = { signup: false, firstUser: false }; msg = msg || e.message; } }
  if (mode === 'register' && !S.cfg.signup) mode = 'login';
  if (S.cfg.firstUser) mode = 'register';
  const reg = mode === 'register';
  $('#root').innerHTML = `<div class="authword" aria-hidden="true">${reg ? 'JOIN' : 'LOGIN'}</div><div class="authwrap"><form class="authbox" id="authf" novalidate>
   <div class="brand">SOCIAL <b>LINK</b></div>
   <h2>${S.cfg.firstUser ? 'CREATE THE ADMIN ACCOUNT' : reg ? 'CREATE YOUR ACCOUNT' : 'SIGN IN'}</h2>
   ${S.cfg.firstUser ? '<p style="margin:-6px 0 12px;color:#30406f">This server has no accounts yet. The first account becomes the administrator, who can then add other people.</p>' : ''}
   <div class="fg">${reg ? '<label>Your name<input name="name" autocomplete="name" required maxlength="80"></label>' : ''}<label>Email<input name="email" type="email" autocomplete="email" required></label><label>Password${reg ? ' (8+ characters)' : ''}<input name="password" type="password" autocomplete="${reg ? 'new-password' : 'current-password'}" required minlength="${reg ? 8 : 1}"></label></div>
   <p class="err" id="aerr" role="alert">${esc(msg || '')}</p>
   <div class="mrow" style="justify-content:flex-start;margin-top:8px"><button class="btn red" type="submit"><span>${reg ? 'CREATE ACCOUNT' : 'SIGN IN'}</span></button></div>
   ${!S.cfg.firstUser && S.cfg.signup ? `<div class="switch">${reg ? 'Have an account?' : 'New here?'} <button type="button" data-auth="${reg ? 'login' : 'register'}">${reg ? 'Sign in' : 'Create an account'}</button></div>` : ''}
   ${!reg && !S.cfg.signup ? '<div class="switch" style="color:#30406f">Need an account? Ask the person who runs this server.</div>' : ''}
  </form></div>`;
  const f = $('#authf'); setTimeout(() => f.querySelector('input')?.focus(), 50);
  f.onsubmit = async e => { e.preventDefault(); const fd = new FormData(f); const btn = f.querySelector('button[type=submit]'); btn.disabled = true; $('#aerr').textContent = '';
    try { const j = await api('POST', reg ? '/api/auth/register' : '/api/auth/login', reg ? { name: val(fd, 'name'), email: val(fd, 'email'), password: fd.get('password') } : { email: val(fd, 'email'), password: fd.get('password') });
      S.user = j.user; S.cfg = null; await enter(); }
    catch (err) { $('#aerr').textContent = err.message; btn.disabled = false; } };
}
async function enter() { S.ready = false; S.items = new Map(); shell(); refresh(true); await reload(); refresh(true); }
async function boot() {
  try { const j = await api('GET', '/api/auth/me'); S.user = j.user; await enter(); }
  catch (e) { authScreen('login', e.status === 401 ? '' : e.message); }
}

/* ---------- shared circles ---------- */
const sharedIn = () => S.shared?.in || [];
const sharedOut = gid => (S.shared?.out || []).filter(s => s.groupId === gid);
const sharedEvents = () => sharedIn().flatMap(s => (s.events || []).map(e => ({ ...e, _sh: s })));
const sharedContacts = () => sharedIn().flatMap(s => (s.contacts || []).map(c => ({ ...c, _sh: s })));
const findShare = (o, g) => sharedIn().find(s => s.ownerId === o && s.group.id === g);
async function loadShares() { try { S.shared = await api('GET', '/api/shares'); } catch { S.shared = S.shared || { in: [], out: [] }; } }
function shareForm(g) {
  const list = sharedOut(g.id);
  modal(`<h2>SHARE ${esc(g.name).toUpperCase()}</h2><p style="margin-top:-6px">Share this circle with someone who has an account on this server, for example to keep a family calendar together.</p>
  <p class="muted" style="font-size:var(--fs-s)">They will see the circle's name, its members' names, photos and birthdays, and every event in the circle. They can add and edit events in it. They will not see phone numbers, notes, history or anyone outside this circle.</p>
  <div class="list" style="margin:10px 0">${list.map(s => `<div class="li"><div class="grow"><b>${esc(s.name)}</b><div class="muted">${esc(s.email)}</div></div><div class="acts"><button class="mini r" type="button" data-act="unshare" data-g="${g.id}" data-u="${s.userId}">STOP SHARING</button></div></div>`).join('') || '<p class="muted">Not shared with anyone yet.</p>'}</div>
  <form class="fg"><label class="full">Their email<input name="email" type="email" required placeholder="name@example.com" autocomplete="off"></label><div class="mrow full">${B('CLOSE', 'cancel', 'wh', 'type="button"')}<button class="btn red" type="submit"><span>SHARE</span></button></div></form>`,
  async fd => { try { await api('POST', '/api/shares', { groupId: g.id, email: val(fd, 'email') }); await loadShares(); toast('Shared'); shareForm(g); refresh(); } catch (e) { toast(e.message, true); } });
}
function sharedEventForm(sh, e = {}) {
  modal(`<h2>${e.id ? 'EDIT' : 'NEW'} EVENT · ${esc(sh.group.name).toUpperCase()}</h2><p class="muted" style="margin-top:-6px">Shared circle from ${esc(sh.ownerName)}. Everyone in it sees this event.</p><form class="fg"><label class="full">Title *<input name="title" required maxlength="160" value="${esc(e.title)}"></label><label>Date *<input type="date" name="date" required value="${esc(e.date || (view === 'calendar' && ui.selDay) || ymd(today()))}"></label><label>Time<input type="time" name="time" value="${esc(e.time)}"></label><label class="full">Place<input name="place" value="${esc(e.place)}"></label><label class="full">Notes<textarea name="notes" rows="2">${esc(e.notes)}</textarea></label>
  <div class="mrow full">${e.id ? B('DELETE', 'delShared', 'red', `type="button" data-o="${sh.ownerId}" data-g="${sh.group.id}" data-id="${e.id}"`) : ''}${B('CANCEL', 'cancel', 'wh', 'type="button"')}<button class="btn red" type="submit"><span>SAVE</span></button></div></form>`,
  async fd => { closeModal(); try { await api('PUT', `/api/shared/${sh.ownerId}/${encodeURIComponent(sh.group.id)}/events/${encodeURIComponent(e.id || uid('e'))}`, { title: val(fd, 'title'), date: val(fd, 'date'), time: val(fd, 'time'), place: val(fd, 'place'), notes: val(fd, 'notes'), status: e.status || '' }); await loadShares(); refresh(); toast('Saved to the shared calendar'); } catch (err) { toast(err.message, true); } });
}

/* ---------- gift ideas and photo memories ---------- */
const giftsOf = cid => all('gift').filter(g => g.contact === cid).sort((a, b) => (!!a.given - !!b.given) || (b.created || 0) - (a.created || 0));
const memoriesOf = cid => all('memory').filter(m => m.contact === cid && parse(m.date)).sort((a, b) => b.date.localeCompare(a.date));
function giftReminders() {
  const t = today(), out = [];
  for (const u of upcomingDates(14)) {
    if (!['bday', 'anniv'].includes(u.d.key)) continue;
    const ideas = giftsOf(u.c.id).filter(g => !g.given); if (!ideas.length) continue;
    const key = 'gift|' + u.key, rs = rstate(key); if (rs.done || (rs.snooze && parse(rs.snooze) > t)) continue;
    out.push({ ...u, type: 'gift', key, stage: 'Gift idea · ' + (u.left === 0 ? 'today' : 'in ' + u.left + ' days'), title: `Gift for ${(u.c.name || '').split(' ')[0]}'s ${u.d.label.toLowerCase()}: ${ideas.slice(0, 2).map(g => g.text).join(', ')}` });
  }
  return out;
}
function loadImage(src) { return new Promise(res => { const im = new Image(); im.onload = () => res(im); im.onerror = () => res(null); im.src = src; }); }
async function fileToDataUrl(file) { return new Promise(res => { const r = new FileReader(); r.onload = () => res(r.result); r.onerror = () => res(''); r.readAsDataURL(file); }); }
// big photo for memories: longest side 1280px or less, JPEG, under ~220 KB so it fits in one record
async function memoryPhoto(file) {
  const im = await loadImage(await fileToDataUrl(file)); if (!im) return '';
  for (const side of [1280, 1024, 800, 640]) for (const qq of [.8, .65, .5]) {
    const k = Math.min(1, side / Math.max(im.width, im.height)); const cv = document.createElement('canvas'); cv.width = Math.round(im.width * k); cv.height = Math.round(im.height * k);
    cv.getContext('2d').drawImage(im, 0, 0, cv.width, cv.height); const d = cv.toDataURL('image/jpeg', qq); if (d.length < 225000) return d;
  }
  return '';
}
function memoryForm(cid, m = {}) {
  modal(`<h2>${m.id ? 'EDIT MEMORY' : 'NEW MEMORY'}</h2><form class="fg"><label class="full">Photo${m.photo ? ' (leave empty to keep the current one)' : ''}<input type="file" name="photo" accept="image/*"></label>${m.photo ? `<img class="memprev full" alt="" src="${safePhoto(m.photo)}">` : ''}<label>Date *<input type="date" name="date" required value="${esc(m.date || ymd(today()))}"></label><label class="full">What happened<textarea name="text" rows="3" maxlength="2000" placeholder="Trip to Ooty with the whole gang">${esc(m.text)}</textarea></label>${actions('delMemory', m.id)}</form>`,
  async (fd, f) => { const file = f.photo.files[0]; let photo = m.photo || '';
    if (file) { toast('Preparing photo…'); photo = await memoryPhoto(file); if (!photo) return toast('Could not read that photo', true); }
    if (!photo && !val(fd, 'text')) return toast('Add a photo or a few words', true);
    closeModal(); await put({ ...m, id: m.id || uid('m'), kind: 'memory', contact: cid, date: val(fd, 'date'), text: val(fd, 'text'), photo }); toast('Memory saved'); });
}
function memoryView(m) {
  const c = get(m.contact);
  modal(`<div class="memview">${safePhoto(m.photo) ? `<img alt="${esc(m.text)}" src="${safePhoto(m.photo)}">` : ''}<div class="sect" style="margin-top:10px">${esc(fmtLong(parse(m.date)).toUpperCase())}${c ? ' · ' + esc(c.name) : ''}</div><p style="white-space:pre-wrap">${esc(m.text)}</p><div class="mrow">${B('DELETE', 'delMemory', 'red', `data-id="${m.id}" type="button"`)}${B('EDIT', 'editMemory', '', `data-id="${m.id}" type="button"`)}${B('CLOSE', 'cancel', 'wh', 'type="button"')}</div></div>`);
}

/* ---------- import contacts from vCard (.vcf) or CSV (Google, Outlook, phone exports) ---------- */
const CSV_COLS = [['name', 'Required. Full name. Or use first name / last name columns.', 'Arun Kumar'], ['nickname', '', 'Arun'], ['categories', 'One or more of: ' + Object.values(CATS).map(v => v[0].toLowerCase()).join(', ') + '. Separate several with a semicolon.', 'close;college'], ['phone', '', '+91 90000 00001'], ['email', '', 'arun@example.com'], ['birthday', 'YYYY-MM-DD is safest. 25/12/1986 is read as day/month/year. --06-25 means no year.', '1986-03-14'], ['anniversary', 'Same as birthday.', '2010-05-21'], ['city', 'Current city.', 'Chennai'], ['hometown', '', 'Madurai'], ['work', '', 'Software lead'], ['education', '', 'Anna University 2008'], ['tags', 'Comma separated, inside quotes.', '"cricket, hostel"'], ['likes', '', 'Filter coffee'], ['dislikes', '', 'Long calls'], ['keep_in_touch_days', 'Number of days. 0 turns reminders off. Empty uses the category default.', '15'], ['notes', '', 'Room-mate in first year']];
const csvHelp = () => `<details class="more" style="margin-top:16px;max-width:760px"><summary>CSV format and a sample file</summary><p class="muted" style="margin:8px 0">The first row holds the column names. Only <b>name</b> is required; leave out any column you don't need, in any order. Upper or lower case both work. Save the file as <b>CSV UTF-8</b> from Excel or Google Sheets. People whose name or phone number is already in your list are skipped.</p><p style="margin:6px 0">${`<a class="btn cy sm" href="/sample-contacts.csv" download="social-link-sample-contacts.csv"><span>DOWNLOAD SAMPLE CSV</span></a>`}</p><div style="overflow-x:auto"><table class="csvfmt"><thead><tr><th>Column</th><th>Example</th><th>Notes</th></tr></thead><tbody>${CSV_COLS.map(([k, n, ex]) => `<tr><td><code>${k}</code></td><td>${esc(ex)}</td><td class="muted">${esc(n)}</td></tr>`).join('')}</tbody></table></div><p class="muted" style="margin:6px 0"><b>Several categories:</b> write them in one cell with a semicolon between them, like <code>family;close</code>. The first one sets the person's colour. Google Contacts labels with the same names (Family, Friend, …) are picked up too.</p></details>`;
function normDate(v) {
  v = String(v || '').trim(); let m;
  if ((m = v.match(/^(\d{4})-?(\d{2})-?(\d{2})/))) return parse(`${m[1]}-${m[2]}-${m[3]}`) ? `${m[1]}-${m[2]}-${m[3]}` : '';
  if ((m = v.match(/^--(\d{2})-?(\d{2})/))) return `1900-${m[1]}-${m[2]}`;
  // 25/12/1990 or 25-12-1990: day first (Indian and UK order). If the first number can only be a month
  // (the second is over 12, as in US exports like 12/25/1990), read it month first instead.
  if ((m = v.match(/^(\d{1,2})[\/.-](\d{1,2})[\/.-](\d{4})$/))) { let [d, mo] = [+m[1], +m[2]]; if (mo > 12 && d <= 12) [d, mo] = [mo, d]; const s = `${m[3]}-${pad(mo)}-${pad(d)}`; return parse(s) ? s : ''; }
  return '';
}
function parseVcf(text) {
  const raw = text.replace(/\r\n?/g, '\n').split('\n'), lines = [];
  for (const l of raw) { const prev = lines[lines.length - 1];
    if (prev !== undefined && /QUOTED-PRINTABLE/i.test(prev.split(':')[0]) && prev.endsWith('=')) lines[lines.length - 1] = prev.slice(0, -1) + l;
    else if (/^[ \t]/.test(l) && prev !== undefined) lines[lines.length - 1] = prev + l.slice(1);
    else lines.push(l); }
  const dec = s => s.replace(/\\n/gi, '\n').replace(/\\([,;\\])/g, '$1');
  const qp = s => s.replace(/(=[0-9A-F]{2})+/gi, m => { try { return decodeURIComponent(m.replace(/=/g, '%')); } catch { return m; } });
  const out = []; let c = null;
  for (const line of lines) {
    if (/^BEGIN:VCARD/i.test(line)) { c = {}; continue; }
    if (/^END:VCARD/i.test(line)) { if (c && c.name) out.push(c); c = null; continue; }
    if (!c) continue; const i = line.indexOf(':'); if (i < 0) continue;
    const [k0, ...params] = line.slice(0, i).split(';'); const k = k0.replace(/^item\d+\./i, '').toUpperCase(); let v = line.slice(i + 1);
    if (params.some(p => /QUOTED-PRINTABLE/i.test(p))) v = qp(v);
    if (k === 'FN') c.name = dec(v).trim();
    else if (k === 'N' && !c.name) { const p = v.split(';').map(dec); c.name = [p[3], p[1], p[2], p[0]].filter(Boolean).join(' ').trim(); }
    else if (k === 'TEL' && !c.phone) c.phone = v.trim();
    else if (k === 'EMAIL' && !c.email) c.email = v.trim();
    else if (k === 'BDAY') c.birthday = normDate(v);
    else if (k === 'ANNIVERSARY' || k === 'X-ANNIVERSARY') c.anniv = normDate(v);
    else if (k === 'ORG' && !c.work) c.work = dec(v.split(';')[0]).trim();
    else if (k === 'NOTE') c.notes = dec(v).trim();
    else if (k === 'NICKNAME') c.nick = dec(v).trim();
    else if (k === 'ADR' && !c.city) c.city = dec(v.split(';')[3] || '').trim();
    else if (k === 'PHOTO') { if (/^data:image\//.test(v)) c.photoSrc = v; else if (params.some(p => /ENCODING=(B|BASE64)/i.test(p))) { const ty = (params.join(';').match(/(JPEG|PNG|GIF)/i) || ['', 'jpeg'])[1].toLowerCase(); c.photoSrc = `data:image/${ty};base64,` + v.replace(/\s+/g, ''); } }
  }
  return out;
}
function parseCsvRows(text) {
  const rows = []; let row = [], cell = '', q = false;
  text = text.replace(/^﻿/, '');
  for (let i = 0; i < text.length; i++) { const ch = text[i];
    if (q) { if (ch === '"') { if (text[i + 1] === '"') { cell += '"'; i++; } else q = false; } else cell += ch; }
    else if (ch === '"') q = true; else if (ch === ',') { row.push(cell); cell = ''; }
    else if (ch === '\n' || ch === '\r') { if (ch === '\r' && text[i + 1] === '\n') i++; row.push(cell); rows.push(row); row = []; cell = ''; }
    else cell += ch; }
  if (cell || row.length) { row.push(cell); rows.push(row); }
  return rows.filter(r => r.some(x => x.trim()));
}
function parseCsv(text) {
  const rows = parseCsvRows(text); if (rows.length < 2) return [];
  const h = rows[0].map(x => x.trim().toLowerCase().replace(/[_\s]+/g, ' '));
  const col = (r, ...res) => { for (const re of res) for (let i = 0; i < h.length; i++) if (re.test(h[i]) && (r[i] || '').trim()) return r[i].split(' ::: ')[0].trim(); return ''; };
  const whole = (r, re) => { for (let i = 0; i < h.length; i++) if (re.test(h[i]) && (r[i] || '').trim()) return r[i]; return ''; };
  return rows.slice(1).map(r => {
    const name = col(r, /^name$/, /^full name$/, /^display name$/) || [col(r, /^first name$/, /^given name$/), col(r, /^middle name$/, /^additional name$/), col(r, /^last name$/, /^family name$/)].filter(Boolean).join(' ');
    // several categories in one cell: "close;college" (also | , or Google's " ::: " between labels). Unknown words are skipped.
    const cats = [...new Set(whole(r, /^(categories|category|cats?|labels|group membership)$/).split(/\s*(?:;|\||,|:::)\s*/).map(catKey).filter(Boolean))];
    return { name, cats, anniv: normDate(col(r, /^anniversary$/)), home: col(r, /^(hometown|home town|native)$/), edu: col(r, /^(education|school|college)$/), tags: col(r, /^tags$/), likes: col(r, /^likes$/), dislikes: col(r, /^dislikes$/), keep: (col(r, /^keep in touch( days)?$/, /^keep$/).match(/^\d{1,3}$/) || [''])[0], phone: col(r, /^phone 1 - value$/, /^mobile phone$/, /^(mobile|phone|phone number|mobile number|primary phone)$/, /phone/), email: col(r, /^e-mail 1 - value$/, /^e-?mail( address)?$/, /e-?mail/), birthday: normDate(col(r, /^birthday$/, /date of birth|^dob$|birth/)), nick: col(r, /^nickname$/, /^nick$/), city: col(r, /^address 1 - city$/, /^(home )?city$/), work: col(r, /^organization name$/, /^organization 1 - name$/, /^(company|organization|organisation)$/), notes: col(r, /^notes?$/) };
  }).filter(c => c.name);
}
async function readContactsFile(file) {
  const text = await file.text();
  const list = /BEGIN:VCARD/i.test(text) ? parseVcf(text) : parseCsv(text);
  const names = new Set(people().map(c => (c.name || '').trim().toLowerCase())), phones = new Set(people().map(c => (c.phone || '').replace(/\D/g, '').slice(-10)).filter(x => x.length >= 6));
  const fresh = [], dup = [];
  for (const c of list) { const ph = (c.phone || '').replace(/\D/g, '').slice(-10); if (names.has(c.name.toLowerCase()) || (ph.length >= 6 && phones.has(ph))) dup.push(c); else { fresh.push(c); names.add(c.name.toLowerCase()); if (ph.length >= 6) phones.add(ph); } }
  return { fresh, dup };
}

/* ---------- phone app (PWA) and push notifications ---------- */
let installEvt = null;
addEventListener('beforeinstallprompt', e => { e.preventDefault(); installEvt = e; if (view === 'settings') soon(); });
addEventListener('appinstalled', () => { installEvt = null; toast('Installed. Open Social Link from your home screen.'); });
if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js').catch(() => {});
const standalone = () => matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
const isIOS = () => /iphone|ipad|ipod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const b64u = s => { const p = '='.repeat((4 - s.length % 4) % 4); const b = atob((s + p).replace(/-/g, '+').replace(/_/g, '/')); return Uint8Array.from(b, ch => ch.charCodeAt(0)); };
async function pushState() {
  const st = { supported: 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window, key: null, sub: null, perm: 'Notification' in window ? Notification.permission : 'denied' };
  try { st.key = (await api('GET', '/api/push/config')).publicKey; } catch {}
  if (st.supported) try { const reg = await navigator.serviceWorker.ready; st.sub = await reg.pushManager.getSubscription(); } catch {}
  return st;
}
async function fillPush() {
  const el = $('#pushbox'); if (!el) return; const p = await pushState(); if (!$('#pushbox')) return;
  let h;
  if (!p.key) h = '<p class="muted">Notifications are not set up on this server yet. The person who runs the server adds two keys (see DEPLOY.md), then this button appears.</p>';
  else if (!p.supported) h = `<p class="muted">${isIOS() && !standalone() ? 'On iPhone and iPad, install the app first (Share › Add to Home Screen), then open it from the home screen and come back here.' : 'This browser cannot show notifications.'}</p>`;
  else if (p.perm === 'denied') h = '<p class="muted">Notifications are blocked for this site. Allow them in your browser or phone settings, then reload.</p>';
  else if (p.sub) h = `<p>✓ This device gets a short summary each morning: birthdays, events, gift ideas, and on Mondays the people to catch up with.</p><div class="tools">${B('SEND A TEST', 'pushTest', 'cy sm')}${B('TURN OFF ON THIS DEVICE', 'pushOff', 'sm')}</div>`;
  else h = `<p class="muted">Get a short summary each morning, even when Social Link is closed.</p>${B('TURN ON NOTIFICATIONS', 'pushOn', 'red')}`;
  el.innerHTML = h;
}
async function pushOn(go) {
  const p = await pushState(); if (!p.key || !p.supported) return fillPush();
  if (!go && Notification.permission === 'default') return modal(`<h2>TURN ON NOTIFICATIONS?</h2><p>Social Link can send this device a short summary each morning: birthdays, events, gift ideas, and on Mondays the people to catch up with.</p><p>Next, your browser asks once whether this site may show notifications. Choose <b>Allow</b>. You can turn them off here any time.</p><div class="mrow">${B('NOT NOW', 'cancel', 'wh')}${B('CONTINUE', 'pushGo', 'red')}</div>`);
  const perm = await Notification.requestPermission(); if (perm !== 'granted') { toast('Notifications were not allowed', true); return fillPush(); }
  try { const reg = await navigator.serviceWorker.ready; const sub = p.sub || await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: b64u(p.key) });
    await api('POST', '/api/push/subscribe', { subscription: sub.toJSON(), tz: Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC' }); toast('Notifications are on'); }
  catch (e) { toast('Could not turn on notifications: ' + e.message, true); }
  fillPush();
}
async function pushOff() { const p = await pushState(); if (p.sub) { await api('POST', '/api/push/unsubscribe', { endpoint: p.sub.endpoint }).catch(() => {}); await p.sub.unsubscribe().catch(() => {}); } toast('Notifications are off on this device'); fillPush(); }
function appPanel() {
  const st = settings();
  const inst = standalone() ? '<p>✓ Installed on this device.</p>' : installEvt ? `<p class="muted">Add Social Link to your home screen. It opens full screen like a normal app.</p>${B('INSTALL APP', 'install', 'red')}` : isIOS() ? '<p class="muted">On iPhone or iPad: open this site in Safari, tap <b>Share</b>, then <b>Add to Home Screen</b>.</p>' : '<p class="muted">Use your browser menu and choose <b>Install app</b> or <b>Add to Home screen</b>. On a computer, look for the install icon in the address bar.</p>';
  return `<div class="sect">INSTALL ON YOUR PHONE</div>${inst}<div class="sect" style="margin-top:18px">NOTIFICATIONS</div><div id="pushbox"><p class="muted">Checking…</p></div>
  <div class="sect" style="margin-top:18px">WHAT TO SEND</div><div class="setlist">${swRow('push', 'Daily reminders', 'Birthdays, anniversaries, events and gift ideas, each morning.', st.push !== false)}${swRow('digest', 'Monday catch-up', 'On Mondays, the 3 people you have not talked to for the longest.', st.digest !== false)}</div>`;
}

/* ---------- swipe left/right: next or previous tab, or month on the calendar ---------- */
let sw = null;
document.addEventListener('touchstart', e => { if (e.touches.length !== 1 || $('#modal').classList.contains('open') || document.body.classList.contains('navopen')) { sw = null; return; }
  const t = e.target; if (!t.closest('#main') || t.closest('#net,.pills,.netchips,.cards,input,textarea,select,.utable,[data-noswipe]')) { sw = null; return; }
  sw = { x: e.touches[0].clientX, y: e.touches[0].clientY, t: Date.now() }; }, { passive: true });
document.addEventListener('touchend', e => { if (!sw) return; const p = e.changedTouches[0], dx = p.clientX - sw.x, dy = p.clientY - sw.y, dt = Date.now() - sw.t; sw = null;
  if (dt > 700 || Math.abs(dx) < 70 || Math.abs(dx) < Math.abs(dy) * 1.6) return;
  const dir = dx < 0 ? 1 : -1;
  if (view === 'calendar') return shiftMonth(dir);
  if (tabsOf(view).length) cycleTab(dir); }, { passive: true });

/* ---------- events ---------- */
const sleep = ms => new Promise(r => setTimeout(r, ms));
const QLEAVE = new Set(['rDone', 'rSnooze', 'ktSnooze', 'eventDone', 'eventSkip', 'calledBack', 'callTomorrow', 'missDismiss']);
function cycleTab(d) { const t = tabsOf(view); if (!t.length) return; notePill(); ui.tab[view] = ((ui.tab[view] || 0) + d + t.length) % t.length; refresh(true); }
function shiftMonth(n) { const m = ui.month || new Date(today().getFullYear(), today().getMonth(), 1); ui.month = new Date(m.getFullYear(), m.getMonth() + n, 1); const t = today(); ui.selDay = ymd(t.getFullYear() === ui.month.getFullYear() && t.getMonth() === ui.month.getMonth() ? t : ui.month); refresh(); }
function download(name, text) { const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([text], { type: 'application/json' })); a.download = name; document.body.append(a); a.click(); setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 500); }
// delete with an Undo button
async function removeWithUndo(items, label, after) {
  const saved = items.filter(Boolean).map(x => JSON.parse(JSON.stringify(x)));
  for (const x of saved) await del(x.id);
  after && await after();
  toast(label, false, { label: 'UNDO', fn: async () => { for (const x of saved) await put(x); toast('Restored'); } });
}
async function quickLog(id) {
  const c = get(id); if (!c) return;
  const it = { id: uid('i'), kind: 'inter', type: 'call', date: ymd(today()), people: [id], note: '' };
  await put(it); burst(innerWidth / 2, innerHeight / 2);
  toast('Call with ' + firstName(id) + ' logged', false, { label: 'UNDO', fn: () => del(it.id) });
}
document.addEventListener('click', async e => {
  if (!e.target.closest('input,textarea,select,a')) ripple(e.clientX, e.clientY);
  const au = e.target.closest('[data-auth]'); if (au) return authScreen(au.dataset.auth);
  const g = e.target.closest('[data-go]'); if (g) return go(g.dataset.go);
  const g2 = e.target.closest('[data-go2]'); if (g2) { if (g2.dataset.tabname) setTab(g2.dataset.go2, g2.dataset.tabname); if (g2.dataset.go2 === view) return refresh(true); return go(g2.dataset.go2); }
  const tb = e.target.closest('[data-tab]'); if (tb) { if (tb.classList.contains('on')) return; notePill(); ui.tab[view] = Number(tb.dataset.tab); return refresh(true); }
  const o = e.target.closest('[data-open]'); if (o && !e.target.closest('[data-act],a')) { openProfile(o.dataset.open); return; }
  const hs = e.target.closest('[data-hsel]'); if (hs) { ui.hsel = ui.hsel === hs.dataset.hsel ? null : hs.dataset.hsel; ui.hjust = ui.hsel; ui.revealDetail = true; return refresh(); }
  const qs = e.target.closest('[data-qsel]'); if (qs) { const id = qs.dataset.qsel;
    if (ui.qsel === id) { const box = $('.task.inline-detail'); if (box && !still) { box.classList.add('closing'); qs.classList.add('closing'); await sleep(200); } ui.qsel = null; return refresh(); } // tap again to close
    ui.qsel = ui.qjust = id; ui.revealDetail = true; return refresh(); }
  const cf = e.target.closest('[data-cfg]'); if (cf) { ui.cfg[tabOf('settings')] = cf.dataset.cfg; return refresh(); }
  const d = e.target.closest('[data-day]'); if (d) { if (ui.selDay === d.dataset.day) return; ui.selDay = d.dataset.day; return refresh(); }
  const ng = e.target.closest('[data-netg]'); if (ng) { ui.netGroup = ng.dataset.netg; $$('[data-netg]').forEach(b => b.classList.toggle('on', b === ng)); return N?.focusGroup && N.focusGroup(ui.netGroup); }
  const ns = e.target.closest('[data-netsel]'); if (ns) return N?.select && N.select(ns.dataset.netsel);
  const gs = e.target.closest('[data-gsel]'); if (gs && !e.target.closest('[data-act]')) { const id = gs.dataset.gsel; if (ui.gcommon) ui.groupSel = ui.groupSel.includes(id) ? ui.groupSel.filter(x => x !== id) : [...ui.groupSel, id]; else { ui.groupSel = ui.groupSel[0] === id ? [] : [id]; ui.revealDetail = !!ui.groupSel.length; } return refresh(); }
  const f = e.target.closest('[data-flip]'); if (f && !e.target.closest('[data-act],[data-open],a')) { const k = f.dataset.flip; ui.flip.has(k) ? ui.flip.delete(k) : ui.flip.add(k); f.classList.toggle('flip'); return; }
  if (e.target === $('#modal')) return closeModal();
  const a = e.target.closest('[data-act]'); if (!a) return; const id = a.dataset.id;
  // Requests: the finished request slides away before the list redraws
  if (view === 'reminders' && !still && QLEAVE.has(a.dataset.act) && a.closest('.task')) { $$('.qrow.on,.task.inline-detail').forEach(x => x.classList.add('leave')); await sleep(260); }
  try {
  switch (a.dataset.act) {
    case 'tabPrev': return cycleTab(-1);
    case 'tabNext': return cycleTab(1);
    case 'toggleLate': ui.late = !ui.late; return refresh();
    case 'newContact': return contactForm({ cat: 'friend', cats: ['friend'] });
    case 'editContact': return contactForm(get(id));
    case 'openSel': return openProfile(id);
    case 'goCircles': return go('groups');
    case 'catMove': { const list = [...catOrder()], i = list.indexOf(a.dataset.k), j = i + Number(a.dataset.v); if (i < 0 || j < 0 || j >= list.length) return; list.splice(j, 0, list.splice(i, 1)[0]); setOrder(list); return a.disabled ? $(`.co[data-k="${a.dataset.k}"] [data-v="${-a.dataset.v}"]`)?.focus() : a.focus(); }
    case 'catReset': { const st = { ...settings() }; delete st.catOrder; delete st.keepDays; orderMemo = null; await put(st); return toast('Back to the default order and days'); }
    case 'keepStep': { const k = a.dataset.k, cur = catKeep(k) || KEEP[k], d = Number(a.dataset.v), stepBy = cur < 14 || (cur === 14 && d < 0) ? 1 : cur < 60 || (cur === 60 && d < 0) ? 5 : 15; return setKeep(k, Math.max(1, Math.min(999, cur + d * stepBy))); }
    case 'addDay': { const g = a.dataset.g, inp = a.previousElementSibling, n = Math.round(Number(inp.value)); if (!inp.value || !(n >= 0 && n <= 365)) { inp.focus(); return toast('Type a number of days from 0 to 365', true); } const cur = settings()[g] || []; if (!cur.includes(n)) saveSettingsQuiet({ [g]: [...cur, n].sort((x, y) => y - x) }, dayLabel(n) + ': on'); return refresh(); }
    case 'openMissed': setTab('reminders', 'Missed'); ui.qsel = ui.qjust = id; ui.revealDetail = true; if (view === 'reminders') return refresh(true); return go('reminders', true);
    case 'quickLog': return quickLog(id);
    case 'delContact': { closeModal(); closeProfile(); const c = get(id); const rels = all('rel').filter(r => r.a === id || r.b === id); const groups = all('group').filter(g2 => (g2.members || []).includes(id)).map(g2 => JSON.parse(JSON.stringify(g2)));
      await removeWithUndo([c, ...rels, ...all('gift').filter(x => x.contact === id), ...all('memory').filter(x => x.contact === id)], (c?.name || 'Contact') + ' deleted', async () => { for (const g2 of groups) await put({ ...g2, members: g2.members.filter(m => m !== id) }); });
      return; }
    case 'logInter': return interForm(id ? [id] : (ui.sel ? [ui.sel] : []), a.dataset.kind || 'call');
    case 'logMissed': return interForm(ui.sel ? [ui.sel] : [], 'call', null, 'missed');
    case 'editInter': return interForm([], 'call', get(id));
    case 'delInter': closeModal(); ui.hsel = null; return removeWithUndo([get(id)], 'Deleted');
    case 'calledBack': { const x = get(id); if (!x) return; await put({ ...x, resolved: Date.now() }); await put({ id: uid('i'), kind: 'inter', type: x.type || 'call', date: ymd(today()), people: x.people || [], note: 'Called back' }); return toast('Logged the call back'); }
    case 'callTomorrow': { const x = get(id); if (!x) return; await put({ ...x, resolved: Date.now() }); await put({ id: uid('e'), kind: 'event', title: 'Call back ' + (x.people || []).map(firstName).join(', '), date: ymd(addDays(today(), 1)), people: x.people || [], remind: '0' }); return toast('Reminder set for tomorrow'); }
    case 'missDismiss': { const x = get(id); if (x) await put({ ...x, resolved: Date.now() }); return toast('Dismissed'); }
    case 'newGroup': return groupForm();
    case 'editGroup': return groupForm(get(id));
    case 'gCommon': ui.gcommon = !ui.gcommon; ui.groupSel = []; return refresh();
    case 'gClear': ui.groupSel = []; return refresh();
    case 'delGroup': closeModal(); ui.groupSel = []; return removeWithUndo([get(id)], 'Circle deleted');
    case 'groupNet': ui.pendingGroup = id; ui.netGroup = id; return go('network');
    case 'newRel': return relForm(id || ui.sel || people()[0]?.id);
    case 'netNames': ui.netNames = !ui.netNames; a.classList.toggle('on', ui.netNames); if (N) N.dirty = true; return;
    case 'netZoom': return N?.zoom && N.zoom(Number(a.dataset.v));
    case 'netFit': return N?.fit && N.fit();
    case 'newEvent': return eventForm({ date: a.dataset.date });
    case 'newEventWith': return eventForm({ people: [id] });
    case 'editEvent': return eventForm(get(id));
    case 'delEvent': closeModal(); return removeWithUndo([get(id)], 'Event deleted');
    case 'eventDone': { const ev = get(id); if (!ev) return; await put({ ...ev, status: 'met' }); if (ev.people?.length) await put({ id: uid('i'), kind: 'inter', type: 'meeting', date: ev.date, people: ev.people, note: ev.title }); burst(e.clientX, e.clientY); return toast(ev.people?.length ? 'Marked as met and logged for ' + ev.people.length + ' people' : 'Marked as met'); }
    case 'eventMissed': { const ev = get(id); if (!ev) return; await put({ ...ev, status: 'missed' }); setTab('reminders', 'Missed'); ui.qsel = 'm_' + id; return toast('Marked as missed. Reschedule it from Requests › Missed.', false, { label: 'RESCHEDULE', fn: () => eventForm({ ...get(id), date: ymd(addDays(today(), 1)) }) }); }
    case 'eventSkip': { const ev = get(id); if (ev) await put({ ...ev, status: 'skipped' }); return toast('Dismissed'); }
    case 'reschedule': { const ev = get(id); if (!ev) return; return eventForm({ ...ev, date: ymd(addDays(today(), 1)) }); }
    case 'prevMonth': return shiftMonth(-1);
    case 'nextMonth': return shiftMonth(1);
    case 'thisMonth': ui.month = null; ui.selDay = ymd(today()); return refresh();
    case 'clearSearch': ui.q = ''; ui.cat = 'all'; ui.late = false; return refresh();
    case 'rDone': { const rs = rstate(a.dataset.key); await put({ ...rs, done: Date.now() }); burst(e.clientX, e.clientY); return toast('Done for this year'); }
    case 'rSnooze': { const rs = rstate(a.dataset.key); await put({ ...rs, snooze: ymd(addDays(today(), 1)) }); return toast('Snoozed until tomorrow'); }
    case 'ktSnooze': await put({ id: 'kt_' + id, kind: 'kt', snooze: ymd(addDays(today(), 7)) }); return toast('OK, ' + (firstName(id) || 'they') + ' will come back in a week');
    case 'shareGroup': return shareForm(get(id));
    case 'unshare': await api('DELETE', `/api/shares/${encodeURIComponent(a.dataset.g)}/${a.dataset.u}`); await loadShares(); toast('Stopped sharing'); refresh(); return shareForm(get(a.dataset.g));
    case 'leaveShare': return modal(`<h2>LEAVE THIS CIRCLE?</h2><p>You will stop seeing its people and events. The owner can share it with you again.</p><div class="mrow">${B('CANCEL', 'cancel', 'wh')}${B('LEAVE', 'leaveYes', 'red', `data-o="${a.dataset.o}" data-g="${esc(a.dataset.g)}"`)}</div>`);
    case 'leaveYes': closeModal(); await api('DELETE', `/api/shared/${a.dataset.o}/${encodeURIComponent(a.dataset.g)}`); await loadShares(); refresh(); return toast('You left the circle');
    case 'sharedNew': { const sh = findShare(a.dataset.o, a.dataset.g); return sh && sharedEventForm(sh); }
    case 'editShared': { const sh = findShare(a.dataset.o, a.dataset.g); const ev = sh?.events.find(x => x.id === id); return sh && ev && sharedEventForm(sh, ev); }
    case 'delShared': closeModal(); await api('DELETE', `/api/shared/${a.dataset.o}/${encodeURIComponent(a.dataset.g)}/events/${encodeURIComponent(id)}`); await loadShares(); refresh(); return toast('Event deleted');
    case 'giftToggle': { const g2 = get(id); if (g2) await put({ ...g2, given: g2.given ? '' : ymd(today()) }); return; }
    case 'giftDel': return removeWithUndo([get(id)], 'Gift idea deleted');
    case 'newMemory': return memoryForm(id);
    case 'viewMemory': { const m = get(id); return m && memoryView(m); }
    case 'editMemory': { const m = get(id); return m && memoryForm(m.contact, m); }
    case 'delMemory': closeModal(); return removeWithUndo([get(id)], 'Memory deleted');
    case 'ctPreview': { const file = $('#ctf')?.files?.[0]; if (!file) return toast('Pick a file first', true); if (file.size > 30e6) return toast('That file is too big (30 MB max)', true); const r = await readContactsFile(file); ui.ctImport = r;
      $('#ctres').innerHTML = r.fresh.length ? `<div class="glass panel" style="margin-top:12px"><p><b>${r.fresh.length} new ${r.fresh.length === 1 ? 'person' : 'people'}</b> found${r.dup.length ? `, ${r.dup.length} already in your list (skipped)` : ''}.${(n => n ? ` ${n} have categories in the file; the rest go in the category picked above.` : '')(r.fresh.filter(c => c.cats?.length).length)}</p><p class="muted" style="font-size:var(--fs-s)">${r.fresh.slice(0, 12).map(c => esc(c.name)).join(', ')}${r.fresh.length > 12 ? '…' : ''}</p>${B('IMPORT ' + r.fresh.length, 'ctImport', 'red')}</div>` : `<p class="muted" style="margin-top:12px">No new people found in that file${r.dup.length ? ` (${r.dup.length} are already in your list)` : ''}.</p>`; return; }
    case 'ctImport': { const r = ui.ctImport; if (!r?.fresh.length) return; a.disabled = true; const cat = $('#ctcat')?.value || 'acquaintance'; toast('Importing ' + r.fresh.length + ' people…'); const items = [];
      for (const c of r.fresh) { let photo = ''; if (c.photoSrc) { const im = await loadImage(c.photoSrc); if (im) { const cv = document.createElement('canvas'); cv.width = cv.height = 160; const k = Math.max(160 / im.width, 160 / im.height); cv.getContext('2d').drawImage(im, (160 - im.width * k) / 2, (160 - im.height * k) / 2, im.width * k, im.height * k); photo = cv.toDataURL('image/jpeg', .85); } }
        const cats = c.cats?.length ? c.cats : [cat];
        items.push({ id: uid('c'), kind: 'contact', added: Date.now(), cats, cat: cats[0], home: c.home || '', edu: c.edu || '', tags: c.tags || '', likes: c.likes || '', dislikes: c.dislikes || '', keep: c.keep || '', name: c.name.slice(0, 120), nick: c.nick || '', phone: c.phone || '', email: c.email || '', birthday: c.birthday || '', anniv: c.anniv || '', city: c.city || '', work: c.work || '', notes: (c.notes || '').slice(0, 4000), photo }); }
      await bulk(items); ui.ctImport = null; return toast('Imported ' + items.length + ' people'); }
    case 'install': if (installEvt) { installEvt.prompt(); await installEvt.userChoice.catch(() => {}); installEvt = null; refresh(); } return;
    case 'pushOn': return pushOn();
    case 'pushGo': closeModal(); return pushOn(true);
    case 'pushOff': return pushOff();
    case 'pushTest': { const j = await api('POST', '/api/push/test'); return toast(j.devices ? 'Test sent. It should appear in a few seconds.' : 'No device is subscribed yet', !j.devices); }
    case 'close': return closeProfile();
    case 'cancel': return closeModal();
    case 'sample': if (people().length) return modal(`<h2>ADD SAMPLE DATA?</h2><p>You already have ${people().length} contacts. Sample people will be added next to them.</p><div class="mrow">${B('CANCEL', 'cancel', 'wh')}${B('ADD SAMPLES', 'sampleYes', 'red')}</div>`);
    // falls through
    case 'sampleYes': closeModal(); a.disabled = true; toast('Loading sample data…'); await bulk(sampleItems()); ui.flip.clear(); toast('Sample data loaded'); return refresh(true);
    case 'export': download('social-link-backup-' + ymd(today()) + '.json', JSON.stringify({ app: 'social-link', version: 2, exported: new Date().toISOString(), items: [...S.items.values()] }, null, 1)); return toast('Backup downloaded');
    case 'import': { const file = $('#impf')?.files?.[0]; if (!file) return toast('Pick a file first', true); let items; try { const j = JSON.parse(await file.text()); items = (Array.isArray(j) ? j : j.items).filter(it => it && typeof it.id === 'string' && it.kind); } catch { return toast('That is not a Social Link export', true); } await bulk(items); return toast('Imported ' + items.length + ' records'); }
    case 'wipeAll': return modal(`<h2>ERASE EVERYTHING?</h2><p>This deletes all ${S.items.size} records in your account. Download a backup first if you want a copy.</p><div class="mrow">${B('CANCEL', 'cancel', 'wh')}${B('ERASE', 'wipeYes', 'red')}</div>`);
    case 'wipeYes': closeModal(); closeProfile(); await api('DELETE', '/api/items'); await reload(); return toast('All data erased');
    case 'changePw': { e.preventDefault(); if (!formOk($('#pwf'))) return; const fd = new FormData($('#pwf')); if (fd.get('next') !== fd.get('next2')) return toast('The new passwords do not match', true); await api('POST', '/api/auth/password', { current: fd.get('current'), next: fd.get('next') }); $('#pwf').reset(); return toast('Password changed. Other devices are signed out.'); }
    case 'menu': { const o = document.body.classList.toggle('navopen'); a.setAttribute('aria-expanded', o); return; }
    case 'menuClose': document.body.classList.remove('navopen'); $('.burger')?.setAttribute('aria-expanded', 'false'); return;
    case 'logout': await api('POST', '/api/auth/logout'); S.user = null; Music.stop(); S.items = new Map(); return authScreen('login', 'Signed out.');
    case 'logoutAll': await api('POST', '/api/auth/logout-all'); S.user = null; Music.stop(); S.items = new Map(); return authScreen('login', 'Signed out on every device.');
    case 'createUser': { e.preventDefault(); const f2 = $('#nuf'); if (!formOk(f2)) return; const fd = new FormData(f2); await api('POST', '/api/admin/users', { name: val(fd, 'name'), email: val(fd, 'email'), password: fd.get('password'), role: val(fd, 'role') }); f2.reset(); return toast('Account created'); }
    case 'uToggle': await api('PATCH', '/api/admin/users/' + id, { disabled: a.dataset.v === '1' }); toast(a.dataset.v === '1' ? 'Account disabled' : 'Account enabled'); return loadAdmin();
    case 'uRole': await api('PATCH', '/api/admin/users/' + id, { role: a.dataset.v }); toast('Role changed'); return loadAdmin();
    case 'uPw': return modal(`<h2>RESET PASSWORD</h2><p>Set a new password for ${esc(a.dataset.name)}. They will be signed out everywhere.</p><form class="fg" style="grid-template-columns:1fr"><label>New password (8+)<input type="password" name="pw" minlength="8" autocomplete="new-password" required></label><div class="mrow">${B('CANCEL', 'cancel', 'wh', 'type="button"')}<button class="btn red" type="submit"><span>RESET</span></button></div></form>`, async fd => { try { await api('PATCH', '/api/admin/users/' + id, { password: fd.get('pw') }); closeModal(); toast('Password reset'); } catch (err) { toast(err.message, true); } });
    case 'uDel': return modal(`<h2>DELETE ACCOUNT?</h2><p>This removes ${esc(a.dataset.name)} and all of their records. It cannot be undone.</p><div class="mrow">${B('CANCEL', 'cancel', 'wh')}${B('DELETE', 'uDelYes', 'red', `data-id="${id}"`)}</div>`);
    case 'uDelYes': closeModal(); await api('DELETE', '/api/admin/users/' + id); toast('Account deleted'); return loadAdmin();
  }
  } catch (err) { if (err.status !== 401) toast(err.message, true); }
});
document.addEventListener('change', e => {
  if (e.target.id === 'fcat') { ui.cat = e.target.value; refresh(); }
  if (e.target.id === 'fsort') { ui.sort = e.target.value; refresh(); }
  if (e.target.dataset.setting) saveSettingsQuiet({ [e.target.dataset.setting]: e.target.checked }, e.target.checked ? 'Turned on' : 'Turned off');
  if (e.target.name === 'cats' && e.target.form) { const f = e.target.form, kp = f.elements.keep; if (kp) kp.placeholder = keepHint([...f.querySelectorAll('input[name="cats"]:checked')].map(x => x.value).filter(k => CATS[k])); }
  if (e.target.dataset.keepon) { const k = e.target.dataset.keepon; setKeep(k, e.target.checked ? (Number($(`[data-keep="${k}"]`)?.value) || KEEP[k]) : 0); }
  if (e.target.dataset.keep) { const k = e.target.dataset.keep, n = Math.round(Number(e.target.value)); if (n >= 1 && n <= 999) setKeep(k, n); else { e.target.value = catKeep(k) || KEEP[k]; toast('Use a number from 1 to 999', true); } }
  const tg = e.target.closest('[data-tgroup]'); if (tg && e.target.type === 'checkbox') { const g = tg.dataset.tgroup; const list = [...tg.querySelectorAll('input[type=checkbox]:checked')].map(x => Number(x.value)); if (!list.length) { e.target.checked = true; return toast('Keep at least one reminder', true); } saveSettingsQuiet({ [g]: list.sort((x, y) => y - x) }, dayLabel(Number(e.target.value)) + (e.target.checked ? ': on' : ': off')); const sm = $('#sum_' + g); if (sm) sm.textContent = daySummary(list); }
});
document.addEventListener('submit', e => { const f = e.target; if (f.classList.contains('giftf')) { e.preventDefault(); const t = f.gift.value.trim(); if (t) { ui.giftFocus = true; put({ id: uid('g'), kind: 'gift', contact: f.dataset.cid, text: t.slice(0, 200), given: '', created: Date.now() }); } return; } if (f.id === 'pwf' || f.id === 'nuf') { e.preventDefault(); f.querySelector('[data-act]')?.click(); } });
document.addEventListener('input', e => {
  if (e.target.id === 'q') { ui.q = e.target.value; const pos = e.target.selectionStart; refresh(); const q = $('#q'); q.focus(); q.setSelectionRange(pos, pos); }
  if (e.target.dataset.pf) { const s = e.target.value.toLowerCase(); $$('#pk_' + e.target.dataset.pf + ' label').forEach(l => l.style.display = l.textContent.toLowerCase().includes(s) ? '' : 'none'); }
});
document.addEventListener('keydown', e => {
  if (!S.user || !$('#main')) return;
  if (e.key === 'Escape') { if ($('#modal').classList.contains('open')) return closeModal(); if (document.body.classList.contains('navopen')) { document.body.classList.remove('navopen'); $('.burger')?.setAttribute('aria-expanded', 'false'); return; } return closeProfile(); }
  if ($('#modal').classList.contains('open')) { if (e.key === 'Tab') { const f = $$('#mbox input,#mbox select,#mbox textarea,#mbox button,#mbox summary').filter(x => x.offsetParent && !x.classList.contains('vh') && x.type !== 'hidden'); if (!f.length) return; const i = f.indexOf(document.activeElement); if (e.shiftKey && i <= 0) { e.preventDefault(); f[f.length - 1].focus(); } else if (!e.shiftKey && i === f.length - 1) { e.preventDefault(); f[0].focus(); } } return; }
  if (e.key === 'Enter' && e.target.closest?.('.dadd')) { e.preventDefault(); e.target.closest('.dadd').querySelector('[data-act=addDay]').click(); return; }
  const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement?.tagName); if (typing || e.ctrlKey || e.metaKey || e.altKey) return;
  const k = e.key.toLowerCase();
  if (e.key >= '1' && e.key <= '8') return go(VIEWS[e.key - 1][0]);
  if (k === 'q') return cycleTab(-1);
  if (k === 'e') return cycleTab(1);
  if (k === 'm') return Music.toggleMute();
  if (k === 'n') { e.preventDefault(); return contactForm({ cat: 'friend', cats: ['friend'] }); }
  if (k === 'l') { e.preventDefault(); return interForm(ui.sel ? [ui.sel] : []); }
  if (k === 'g' && view === 'groups') return groupForm();
  if (k === 'k' && view === 'network') return relForm(ui.sel || people()[0]?.id);
  if (k === 'f' && view === 'network') return N?.fit && N.fit();
  if (k === 'v' && view === 'calendar') return eventForm({ date: ui.selDay });
  if (k === 't' && view === 'calendar') { ui.month = null; ui.selDay = ymd(today()); return refresh(); }
  if (k === 'd' && view === 'reminders') { const b = $('.task [data-act]'); if (b) b.click(); return; }
  if (e.key === '/') { e.preventDefault(); if (view !== 'people') go('people'); setTimeout(() => $('#q')?.focus(), 400); return; }
  if (view === 'calendar' && (e.key === '[' || e.key === ']')) return shiftMonth(e.key === ']' ? 1 : -1);
  if (e.key === 'ArrowDown' || e.key === 'ArrowUp') { const items = $$('[data-list] > button'); if (!items.length) return; e.preventDefault(); let i = items.indexOf(document.activeElement); i = i < 0 ? 0 : Math.max(0, Math.min(items.length - 1, i + (e.key === 'ArrowDown' ? 1 : -1))); items[i].focus(); items[i].scrollIntoView({ block: 'nearest' }); if (view === 'reminders' || view === 'history') { items[i].click(); setTimeout(() => $$('[data-list] > button')[i]?.focus(), 0); } return; }
  const ae = document.activeElement; if ((e.key === 'Enter' || e.key === ' ') && ae && ae.tagName !== 'BUTTON' && ae.tagName !== 'A' && (ae.dataset.flip || ae.dataset.gsel || ae.getAttribute('role') === 'button')) { e.preventDefault(); ae.click(); }
});

/* ---------- living water: light rays, bubbles, falling shards, ripples ---------- */
const sea = $('#sea'), sx = sea.getContext('2d'); let bubbles = [], shards = [], ripples = [], sparks = [];
const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
let seaGrad = null;
function sizeSea() { const dpr = Math.min(1.5, devicePixelRatio || 1); seaGrad = null; sea.width = innerWidth * dpr; sea.height = innerHeight * dpr; sx.setTransform(dpr, 0, 0, dpr, 0, 0);
  bubbles = Array.from({ length: Math.round(innerWidth / 45) }, () => ({ x: Math.random() * innerWidth, y: Math.random() * innerHeight, r: 1 + Math.random() * 4, s: .2 + Math.random() * .6, w: Math.random() * 6 }));
  shards = Array.from({ length: Math.round(innerWidth / 70) }, () => newShard(true)); }
function newShard(any) { const s = 4 + Math.random() * 16; return { x: Math.random() * innerWidth, y: any ? Math.random() * innerHeight : -30, s, vy: .25 + Math.random() * .7, vx: (Math.random() - .5) * .3, a: Math.random() * 6.28, va: (Math.random() - .5) * .03, k: Math.random(), pts: [[0, -s], [s * .45, s * .3], [-s * .35, s * .6]] }; }
addEventListener('resize', () => { sizeSea(); placePill(); fitCards(); if (still) requestAnimationFrame(seaFrame); }); sizeSea();
document.fonts?.ready.then(() => placePill()); // pill widths change once the menu font arrives
function ripple(x, y) { if (!still) ripples.push({ x, y, t: 0 }); }
function burst(x, y) { if (still) return; for (let i = 0; i < 18; i++) { const a = Math.random() * 6.28, v = 2 + Math.random() * 5; sparks.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, a: Math.random() * 6, life: 1, s: 4 + Math.random() * 8 }); } ripple(x, y); }
function seaFrame(ts) {
  const t = ts / 1000, W = innerWidth, H = innerHeight; sx.clearRect(0, 0, W, H);
  if (!seaGrad) { seaGrad = sx.createLinearGradient(0, 0, 0, H); seaGrad.addColorStop(0, '#071647'); seaGrad.addColorStop(1, '#040A2C'); } sx.fillStyle = seaGrad; sx.fillRect(0, 0, W, H);
  sx.globalCompositeOperation = 'lighter';
  for (let i = 0; i < 6; i++) { const x = W * (.1 + i * .17) + Math.sin(t * .25 + i) * 60; sx.fillStyle = `rgba(63,216,255,${.035 + .02 * Math.sin(t * .6 + i * 1.7)})`; sx.beginPath(); sx.moveTo(x - 30, 0); sx.lineTo(x + 60, 0); sx.lineTo(x - 140 + Math.sin(t * .3 + i) * 40, H); sx.lineTo(x - 300 + Math.sin(t * .3 + i) * 40, H); sx.fill(); }
  sx.strokeStyle = 'rgba(201,244,255,.05)'; sx.lineWidth = 2; for (let k = 0; k < 5; k++) { sx.beginPath(); for (let x = 0; x <= W; x += 24) { const y = H * .12 + k * 26 + Math.sin(x / 90 + t * .8 + k) * 8 + Math.sin(x / 37 - t * 1.3) * 4; x ? sx.lineTo(x, y) : sx.moveTo(x, y); } sx.stroke(); }
  // shards: glassy triangles that drift down, spin and glint
  for (const s of shards) { s.y += s.vy; s.x += s.vx + Math.sin(t + s.k * 9) * .15; s.a += s.va; if (s.y > H + 30) Object.assign(s, newShard(false));
    const glint = Math.max(0, Math.sin(t * 1.6 + s.k * 20)); sx.save(); sx.translate(s.x, s.y); sx.rotate(s.a); sx.beginPath(); sx.moveTo(...s.pts[0]); sx.lineTo(...s.pts[1]); sx.lineTo(...s.pts[2]); sx.closePath();
    sx.fillStyle = s.k > .82 ? `rgba(255,46,138,${.10 + glint * .25})` : `rgba(95,242,255,${.06 + glint * .22})`; sx.fill(); sx.strokeStyle = `rgba(244,248,255,${.12 + glint * .4})`; sx.lineWidth = 1; sx.stroke(); sx.restore(); }
  sx.globalCompositeOperation = 'source-over';
  for (const b of bubbles) { b.y -= b.s; b.x += Math.sin(t * 1.5 + b.w) * .3; if (b.y < -10) { b.y = H + 10; b.x = Math.random() * W; } sx.strokeStyle = 'rgba(201,244,255,.35)'; sx.lineWidth = 1; sx.beginPath(); sx.arc(b.x, b.y, b.r, 0, 7); sx.stroke(); }
  sparks = sparks.filter(p => (p.life -= .02) > 0); for (const p of sparks) { p.x += p.vx; p.y += p.vy; p.vy += .12; p.a += .2; sx.save(); sx.translate(p.x, p.y); sx.rotate(p.a); sx.fillStyle = `rgba(244,248,255,${p.life})`; sx.beginPath(); sx.moveTo(0, -p.s); sx.lineTo(p.s * .4, p.s * .4); sx.lineTo(-p.s * .4, p.s * .3); sx.fill(); sx.restore(); }
  ripples = ripples.filter(r => (r.t += .016) < 1.2); for (const r of ripples) { for (let k = 0; k < 3; k++) { const p = r.t - k * .12; if (p <= 0) continue; sx.strokeStyle = `rgba(63,216,255,${Math.max(0, .5 - p * .42)})`; sx.lineWidth = 2; sx.beginPath(); sx.ellipse(r.x, r.y, p * 120, p * 48, 0, 0, 7); sx.stroke(); } }
  if (!still) requestAnimationFrame(seaFrame);
}
requestAnimationFrame(seaFrame);
/* ---------- background music ----------
   The song is a file the user picks on this device. It is kept in this browser's
   IndexedDB only: never uploaded to the server, never part of the repository. */
const Music = (() => {
  const KEY = 'sl.music2', a = $('#muAudio'), box = $('#music');
  if (!a || !box) return { toggleMute() {}, stop() {} };
  let pref = { vol: 60, muted: false, playing: true }; try { Object.assign(pref, JSON.parse(localStorage.getItem(KEY) || '{}')); } catch { }
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(pref)); } catch { } };
  const idb = (mode, fn) => new Promise((res, rej) => { const o = indexedDB.open('social-link-music', 1); o.onupgradeneeded = () => o.result.createObjectStore('song'); o.onerror = () => rej(o.error); o.onsuccess = () => { const tx = o.result.transaction('song', mode); const r = fn(tx.objectStore('song')); tx.oncomplete = () => { res(r?.result); o.result.close(); }; tx.onerror = () => rej(tx.error); }; });
  let url = null, waiting = false;
  const paint = () => {
    const has = !!a.src, on = has && !a.paused;
    box.classList.toggle('on', on); box.classList.toggle('muted', pref.muted);
    $('#muPlay').disabled = !has; if (paint.on !== on) { paint.on = on; $('#muPlay').innerHTML = on ? ICO.pause : ICO.play; $('#muSt').innerHTML = on ? ICO.pause : ICO.play; } $('#muPlay').setAttribute('aria-label', on ? 'Pause music' : 'Play music');
    $('#muMute').setAttribute('aria-pressed', String(pref.muted)); $('#muMute').setAttribute('aria-label', pref.muted ? 'Unmute' : 'Mute');
    $('#muVol').value = pref.muted ? 0 : pref.vol; $('#muVol').style.setProperty('--v', (pref.muted ? 0 : pref.vol) + '%');
  };
  // ears hear loudness on a log scale, so map the slider to decibels (-40 dB … 0 dB) for an even change all the way
  const gain = v => v <= 0 ? 0 : Math.pow(10, (v - 100) * 0.4 / 20);
  const apply = () => { a.volume = Math.min(1, gain(pref.vol)); a.muted = pref.muted; paint(); };
  // browsers block sound until the person clicks or presses a key, so wait for that once
  const kick = () => { if (!waiting) return; waiting = false; removeEventListener('pointerdown', kick, true); removeEventListener('keydown', kick, true); if (a.src && pref.playing && S.user) a.play().catch(() => { }); };
  const tryPlay = () => { if (!a.src || !pref.playing || !S.user) return; a.play().catch(() => { if (waiting) return; waiting = true; addEventListener('pointerdown', kick, true); addEventListener('keydown', kick, true); }); };
  const load = (blob, name) => { if (url) URL.revokeObjectURL(url); url = URL.createObjectURL(blob); a.src = url; $('#muName').textContent = (name || 'Music').replace(/\.[^.]+$/, '').toUpperCase(); $('#muSong').title = 'Change song'; apply(); };
  a.addEventListener('play', paint); a.addEventListener('pause', paint);
  $('#muSong').onclick = () => $('#muFile').click();
  $('#muFile').onchange = async e => {
    const f = e.target.files[0]; e.target.value = ''; if (!f) return;
    if (!/^audio\//.test(f.type) && !/\.(mp3|m4a|aac|ogg|oga|opus|wav|flac|webm)$/i.test(f.name)) return toast('Pick an audio file, like an MP3', true);
    if (f.size > 60 * 1024 * 1024) return toast('That file is over 60 MB. Pick a smaller one.', true);
    load(f, f.name); pref.playing = true; save(); a.play().catch(() => { }); paint();
    try { await idb('readwrite', st => st.put({ blob: f, name: f.name }, 'current')); toast('Music saved on this device'); } catch { toast('Playing, but this browser could not save the song for next time', true); }
  };
  const compact = matchMedia('(max-width:1100px),(pointer:coarse)');
  const setOpen = o => { box.classList.toggle('open', o); $('#muDisc').setAttribute('aria-expanded', String(o)); };
  $('#muDisc').onclick = () => { if (compact.matches) return setOpen(!box.classList.contains('open')); if (!a.src) return $('#muFile').click(); $('#muPlay').click(); };
  document.addEventListener('pointerdown', e => { if (box.classList.contains('open') && !box.contains(e.target)) setOpen(false); });
  document.addEventListener('keydown', e => { if (e.key === 'Escape' && box.classList.contains('open')) setOpen(false); });
  if (/iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)) box.classList.add('ios'); // iOS ignores page volume
  $('#muPlay').onclick = () => { if (!a.src) return; if (a.paused) { pref.playing = true; a.play().catch(() => toast('Could not play this file', true)); } else { pref.playing = false; a.pause(); } save(); };
  const toggleMute = () => { pref.muted = !pref.muted; if (!pref.muted && pref.vol === 0) pref.vol = 30; save(); apply(); };
  $('#muMute').onclick = toggleMute;
  $('#muVol').oninput = e => { pref.vol = +e.target.value; pref.muted = pref.vol === 0; save(); apply(); };
  apply();
  // a song picked on this device wins; otherwise use the site's default track if the server has one
  // (public/music/default.json + the audio file; that folder is kept out of git on purpose)
  const useDefault = () => fetch('/music/default.json', { cache: 'no-cache' }).then(r => r.ok ? r.json() : null).then(d => {
    if (!d?.file || a.src) return; a.src = '/music/' + encodeURIComponent(d.file); $('#muName').textContent = String(d.title || 'Music').toUpperCase(); $('#muSong').title = 'Pick a different song from this device'; apply(); tryPlay();
  }).catch(() => { });
  idb('readonly', st => st.get('current')).then(r => { if (r?.blob) { load(r.blob, r.name); tryPlay(); } else useDefault(); }).catch(useDefault);
  return { toggleMute, start: tryPlay, stop() { a.pause(); paint(); } };
})();
boot();
})();
