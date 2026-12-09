import pg from 'pg';

let pool;
let migrated = null;

export function getPool() {
  if (!pool) {
    const url = process.env.DATABASE_URL;
    if (!url) throw new Error('DATABASE_URL is not set');
    pool = new pg.Pool({
      connectionString: url,
      max: Number(process.env.DB_POOL_MAX || (process.env.VERCEL ? 3 : 10)),
      idleTimeoutMillis: 10_000,
      connectionTimeoutMillis: 10_000,
    });
    pool.on('error', (e) => console.error('[db] idle client error', e.message));
  }
  return pool;
}

export const q = (text, params) => getPool().query(text, params);

const SCHEMA = `
CREATE TABLE IF NOT EXISTS app_users (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email         text NOT NULL,
  name          text NOT NULL,
  password_hash text NOT NULL,
  role          text NOT NULL DEFAULT 'user' CHECK (role IN ('admin','user')),
  disabled      boolean NOT NULL DEFAULT false,
  token_version integer NOT NULL DEFAULT 0,
  created_at    timestamptz NOT NULL DEFAULT now(),
  last_login_at timestamptz
);
CREATE UNIQUE INDEX IF NOT EXISTS app_users_email_key ON app_users (lower(email));

CREATE TABLE IF NOT EXISTS items (
  user_id    uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
  id         text NOT NULL,
  kind       text NOT NULL,
  data       jsonb NOT NULL,
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, id)
);
CREATE INDEX IF NOT EXISTS items_user_kind ON items (user_id, kind);

CREATE TABLE IF NOT EXISTS audit_log (
  id         bigserial PRIMARY KEY,
  user_id    uuid,
  action     text NOT NULL,
  detail     jsonb,
  ip         text,
  at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS audit_log_at ON audit_log (at DESC);

-- a circle (group item) that its owner shares with another account
CREATE TABLE IF NOT EXISTS shares (
  owner_id   uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
  group_id   text NOT NULL,
  member_id  uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (owner_id, group_id, member_id)
);
CREATE INDEX IF NOT EXISTS shares_member ON shares (member_id);

-- browser push subscriptions (one per device)
CREATE TABLE IF NOT EXISTS push_subs (
  endpoint   text PRIMARY KEY,
  user_id    uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
  keys       jsonb NOT NULL,
  tz         text NOT NULL DEFAULT 'UTC',
  created_at timestamptz NOT NULL DEFAULT now(),
  last_sent  date
);
CREATE INDEX IF NOT EXISTS push_subs_user ON push_subs (user_id);
`;

export async function migrate() {
  if (!migrated) {
    migrated = (async () => {
      await q('CREATE EXTENSION IF NOT EXISTS pgcrypto').catch(() => {}); // gen_random_uuid on PG < 13
      await q(SCHEMA);
    })().catch((e) => { migrated = null; throw e; });
  }
  return migrated;
}

export async function audit(userId, action, detail, ip) {
  try {
    await q('INSERT INTO audit_log (user_id, action, detail, ip) VALUES ($1,$2,$3,$4)', [userId || null, action, detail ? JSON.stringify(detail) : null, ip || null]);
  } catch (e) { console.error('[audit]', e.message); }
}
