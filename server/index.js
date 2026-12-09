import { createApp } from './app.js';
import { migrate, getPool } from './db.js';
import { runDaily, pushReady } from './notify.js';

if (process.env.NODE_ENV === 'production' && (process.env.JWT_SECRET || '').length < 32) {
  console.error('Could not start: JWT_SECRET must be at least 32 random characters (openssl rand -hex 32)');
  process.exit(1);
}

const port = Number(process.env.PORT || 3000);
const app = createApp();

migrate()
  .then(() => {
    const server = app.listen(port, () => console.log(`Social Link listening on :${port}`));
    const stop = () => { console.log('Shutting down'); server.close(() => getPool().end().finally(() => process.exit(0))); setTimeout(() => process.exit(1), 10000).unref(); };
    process.on('SIGTERM', stop); process.on('SIGINT', stop);
    // self-hosted: check every 15 minutes and send each device its daily summary once, after PUSH_HOUR in its own time zone
    if (pushReady()) {
      const hour = Number(process.env.PUSH_HOUR ?? 8);
      const tick = () => runDaily(new Date(), { minHour: hour }).then((r) => r.sent && console.log(`[push] sent ${r.sent} daily summaries`)).catch((e) => console.error('[push]', e.message));
      setTimeout(tick, 30_000).unref(); setInterval(tick, 15 * 60_000).unref();
    }
  })
  .catch((e) => { console.error('Could not start:', e.message); process.exit(1); });
