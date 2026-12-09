import { migrate, getPool } from './db.js';
migrate().then(() => { console.log('Database is up to date'); return getPool().end(); }).catch((e) => { console.error(e.message); process.exit(1); });
