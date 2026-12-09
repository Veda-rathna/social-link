// Integration tests. Needs an EMPTY throwaway database:
//   TEST_DATABASE_URL=postgres://user:pass@localhost:5432/social_test npm test
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';

const url = process.env.TEST_DATABASE_URL;
let base, server, pool;

before(async () => {
  if (!url) return;
  process.env.DATABASE_URL = url;
  const { createApp } = await import('../server/app.js');
  const db = await import('../server/db.js');
  await db.migrate(); pool = db.getPool();
  await pool.query('TRUNCATE app_users, items, audit_log, shares, push_subs CASCADE');
  server = createApp().listen(0); base = `http://127.0.0.1:${server.address().port}`;
});
after(async () => { server?.close(); await pool?.end(); });

const call = async (method, path, body, cookie) => {
  const r = await fetch(base + path, { method, headers: { ...(body ? { 'Content-Type': 'application/json' } : {}), ...(cookie ? { cookie } : {}) }, body: body ? JSON.stringify(body) : undefined });
  return { status: r.status, json: await r.json().catch(() => ({})), cookie: (r.headers.get('set-cookie') || '').split(';')[0] };
};

test('accounts, isolation, admin and CSRF', { skip: !url && 'set TEST_DATABASE_URL' }, async () => {
  assert.equal((await call('GET', '/api/auth/config')).json.firstUser, true);
  const admin = await call('POST', '/api/auth/register', { name: 'A', email: 'a@x.io', password: 'password123' });
  assert.equal(admin.status, 201); assert.equal(admin.json.user.role, 'admin');
  assert.equal((await call('POST', '/api/auth/register', { name: 'B', email: 'b@x.io', password: 'password123' })).status, 403, 'sign-up closes after first user');
  assert.equal((await call('POST', '/api/admin/users', { name: 'B', email: 'b@x.io', password: 'password123' }, admin.cookie)).status, 201);
  const b = await call('POST', '/api/auth/login', { email: 'b@x.io', password: 'password123' });
  assert.equal(b.status, 200);
  assert.equal((await call('PUT', '/api/items/c_1', { id: 'c_1', kind: 'contact', name: 'Secret' }, admin.cookie)).status, 200);
  assert.deepEqual((await call('GET', '/api/items', null, b.cookie)).json.items, [], 'users cannot see each other');
  assert.equal((await call('GET', '/api/admin/users', null, b.cookie)).status, 403);
  assert.equal((await call('PUT', '/api/items/x', { id: 'x', kind: 'nope' }, admin.cookie)).status, 400);
  const r = await fetch(base + '/api/items/c_2', { method: 'PUT', headers: { 'Content-Type': 'application/json', Origin: 'https://evil.example', cookie: admin.cookie }, body: '{"id":"c_2","kind":"contact"}' });
  assert.equal(r.status, 403, 'cross-site write refused');
  assert.equal((await call('POST', '/api/auth/logout-all', {}, b.cookie)).status, 200);
  assert.equal((await call('GET', '/api/items', null, b.cookie)).status, 401, 'old session ends after sign-out everywhere');
});

test('shared circles: members see limited data and can edit only that circle\'s events', { skip: !url && 'set TEST_DATABASE_URL' }, async () => {
  const a = await call('POST', '/api/auth/login', { email: 'a@x.io', password: 'password123' });
  assert.equal((await call('POST', '/api/admin/users', { name: 'C', email: 'c@x.io', password: 'password123' }, a.cookie)).status, 201);
  const c = await call('POST', '/api/auth/login', { email: 'c@x.io', password: 'password123' });
  const C = (m, p, b) => call(m, p, b, c.cookie), A = (m, p, b) => call(m, p, b, a.cookie);
  await A('POST', '/api/items/bulk', { items: [
    { id: 'p1', kind: 'contact', name: 'Amma', phone: '+911234', notes: 'private', birthday: '1960-05-01' },
    { id: 'p2', kind: 'contact', name: 'Outsider' },
    { id: 'fam', kind: 'group', name: 'Family', members: ['p1'] },
    { id: 'work', kind: 'group', name: 'Work', members: ['p2'] },
    { id: 'e1', kind: 'event', title: 'Pongal', date: '2027-01-14', group: 'fam' },
    { id: 'e2', kind: 'event', title: 'Office', date: '2027-01-15', group: 'work' }] });
  assert.equal((await A('POST', '/api/shares', { groupId: 'nope', email: 'c@x.io' })).status, 404);
  assert.equal((await A('POST', '/api/shares', { groupId: 'fam', email: 'nobody@x.io' })).status, 404);
  assert.equal((await A('POST', '/api/shares', { groupId: 'fam', email: 'c@x.io' })).status, 201);
  const sh = (await C('GET', '/api/shares')).json.in;
  assert.equal(sh.length, 1); assert.equal(sh[0].contacts.length, 1);
  assert.equal(sh[0].contacts[0].phone, undefined, 'phone not shared'); assert.equal(sh[0].contacts[0].notes, undefined, 'notes not shared');
  assert.deepEqual(sh[0].events.map((e) => e.id), ['e1']);
  const owner = sh[0].ownerId;
  assert.equal((await C('PUT', `/api/shared/${owner}/fam/events/e9`, { title: 'Diwali', date: '2027-10-29' })).status, 200);
  assert.equal((await C('PUT', `/api/shared/${owner}/fam/events/e2`, { title: 'hijack', date: '2027-01-01' })).status, 403, 'cannot touch events of another circle');
  assert.equal((await C('PUT', `/api/shared/${owner}/fam/events/p1`, { title: 'hijack', date: '2027-01-01' })).status, 403, 'cannot overwrite a contact');
  assert.equal((await C('PUT', `/api/shared/${owner}/work/events/e5`, { title: 'x', date: '2027-01-01' })).status, 403, 'circle not shared');
  const mine = (await A('GET', '/api/items')).json.items;
  assert.equal(mine.find((x) => x.id === 'e9').by, 'C');
  assert.equal((await C('DELETE', `/api/shared/${owner}/fam/events/e9`)).status, 200);
  await A('DELETE', '/api/items/fam');
  assert.equal((await C('GET', '/api/shares')).json.in.length, 0, 'deleting the circle ends the share');
});

test('push config, subscription checks and cron guard', { skip: !url && 'set TEST_DATABASE_URL' }, async () => {
  const a = await call('POST', '/api/auth/login', { email: 'a@x.io', password: 'password123' });
  assert.equal((await call('GET', '/api/push/config', null, a.cookie)).json.publicKey, null);
  assert.equal((await call('GET', '/api/cron/daily')).status, 404);
  const { dailyLines, digestPicks } = await import('../server/notify.js');
  const items = [{ kind: 'contact', id: 'x', name: 'Ravi Kumar', birthday: '1990-01-08', cat: 'close' }, { kind: 'gift', contact: 'x', text: 'Watch' }, { kind: 'event', id: 'ev', title: 'Lunch', date: '2027-01-01' }];
  const lines = dailyLines(items, '2027-01-01', { monday: true });
  assert.ok(lines.some((l) => l.includes("Ravi Kumar's birthday is in 7 days")));
  assert.ok(lines.some((l) => l.startsWith('Gift idea for Ravi')));
  assert.ok(lines.includes('Today: Lunch'));
  assert.ok(lines.some((l) => l.startsWith('This week, catch up with Ravi Kumar')));
  assert.equal(digestPicks(items, '2027-01-01').length, 1);
  const { validSubscription } = await import('../server/notify.js');
  assert.equal(validSubscription({ endpoint: 'https://fcm.googleapis.com/fcm/send/abc', keys: { p256dh: 'x', auth: 'y' } }), true);
  assert.equal(validSubscription({ endpoint: 'https://169.254.169.254/latest', keys: { p256dh: 'x', auth: 'y' } }), false);
});
