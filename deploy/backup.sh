#!/bin/sh
# Nightly Postgres backup with retention.
#   sh backup.sh once   -> one backup now
#   sh backup.sh loop   -> one backup now, then every night at 02:30 (server time)
set -eu
KEEP="${BACKUP_KEEP_DAYS:-14}"
OUT=/backups
mkdir -p "$OUT"

backup_once() {
  f="$OUT/social-$(date +%Y%m%d-%H%M%S).sql.gz"
  if pg_dump --no-owner --no-privileges | gzip -9 > "$f.part"; then
    mv "$f.part" "$f"
    echo "$(date) backup ok: $f ($(du -h "$f" | cut -f1))"
  else
    rm -f "$f.part"; echo "$(date) BACKUP FAILED" >&2
  fi
  find "$OUT" -name 'social-*.sql.gz' -mtime "+$KEEP" -delete
}

if [ "${1:-once}" = "loop" ]; then
  until pg_isready -q; do sleep 3; done
  backup_once
  while true; do
    now=$(date +%s)
    next=$(date -d "$(date +%Y-%m-%d) 02:30" +%s 2>/dev/null || echo $((now + 86400)))
    [ "$next" -le "$now" ] && next=$((next + 86400))
    sleep $((next - now))
    backup_once
  done
else
  backup_once
fi
