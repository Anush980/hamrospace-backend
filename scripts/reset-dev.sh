#!/usr/bin/env bash
# Reset the LOCAL dev PostgreSQL database and restart the dev backend.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [[ ! -f .env ]]; then
  echo "Missing .env; cannot determine database." >&2
  exit 1
fi

# Read only the database-related variables; do not shell-evaluate .env.
get_env() {
  local key="$1" line k v
  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line%$'\r'}"
    [[ -z "$line" || "$line" == \#* || "$line" != *=* ]] && continue
    k="${line%%=*}"
    if [[ "$k" == "$key" ]]; then
      v="${line#*=}"
      printf '%s' "$v"
      return 0
    fi
  done < .env
}
DATABASE_URL="$(get_env DATABASE_URL)"
DB_USERNAME="$(get_env DB_USERNAME)"
DB_PASSWORD="$(get_env DB_PASSWORD)"

if [[ ! "$DATABASE_URL" =~ ^jdbc:postgresql://(localhost|127\.0\.0\.1)(:5432)?/hamrospace_db(\?.*)?$ ]]; then
  echo "Refusing to reset: DATABASE_URL must point to hamrospace_db on localhost/127.0.0.1." >&2
  echo "Current: $DATABASE_URL" >&2
  exit 1
fi

echo "Local database confirmed: host=localhost, name=hamrospace_db"
read -r -p "This will DROP and recreate hamrospace_db and restart dev seeding. Type YES to continue: " answer
if [[ "$answer" != "YES" ]]; then
  echo "Aborted."
  exit 1
fi

export PGPASSWORD="${DB_PASSWORD:-}"
export PGUSER="${DB_USERNAME:-postgres}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/hamrospace-backups}"
mkdir -p "$BACKUP_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
BACKUP="$BACKUP_DIR/hamrospace_db-dev-reset-$STAMP.dump"

echo "Backing up to $BACKUP ..."
pg_dump -h localhost -U "$PGUSER" -Fc -d hamrospace_db -f "$BACKUP"
pg_restore --list "$BACKUP" >/dev/null

echo "Stopping backend..."
if [[ -f logs/backend-local.pid ]]; then
  kill "$(cat logs/backend-local.pid)" 2>/dev/null || true
fi
PORT_VAL="$(get_env PORT)"; PORT_VAL="${PORT_VAL:-8080}"
PID="$(ss -ltnp 2>/dev/null | grep ":${PORT_VAL} " | sed -n 's/.*pid=\([0-9]*\).*/\1/p' || true)"
[[ -n "${PID:-}" ]] && kill "$PID" 2>/dev/null || true
sleep 2

psql -h localhost -U "$PGUSER" -d postgres -q -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname='hamrospace_db' AND pid <> pg_backend_pid();" >/dev/null
psql -h localhost -U "$PGUSER" -d postgres -q -c "DROP DATABASE IF EXISTS hamrospace_db;"
psql -h localhost -U "$PGUSER" -d postgres -q -c "CREATE DATABASE hamrospace_db;"
psql -h localhost -U "$PGUSER" -d hamrospace_db -q -c "CREATE EXTENSION IF NOT EXISTS postgis;"

echo "Database recreated. Starting dev backend with run-local.sh ..."
"$ROOT/run-local.sh"
