#!/bin/sh
# Restore a backup into the running stack. Usage (from the project folder):
#   sh deploy/restore.sh backups/social-20260101-023000.sql.gz
# WARNING: replaces everything currently in the database.
set -eu
[ -f "${1:-}" ] || { echo "Usage: sh deploy/restore.sh <backup .sql.gz>"; exit 1; }
printf 'This replaces ALL current data with %s. Type YES to continue: ' "$1"; read -r ok
[ "$ok" = "YES" ] || { echo "Cancelled"; exit 1; }
docker compose stop app
docker compose exec -T db psql -U social -d social -v ON_ERROR_STOP=1 -c 'DROP SCHEMA public CASCADE; CREATE SCHEMA public;'
gunzip -c "$1" | docker compose exec -T db psql -U social -d social -v ON_ERROR_STOP=1 -q
docker compose start app
echo "Restored $1"
