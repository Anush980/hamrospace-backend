#!/usr/bin/env bash
# Start the HamroSpace backend and monitoring stack from the repo-local .env.
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$DIR"

if [[ ! -f .env ]]; then
  echo "Missing $DIR/.env. Copy .env.example to .env and fill in the values." >&2
  exit 1
fi

# Load .env without shell-evaluating values (values may contain spaces, JSON, etc.).
while IFS= read -r line || [[ -n "$line" ]]; do
  line="${line%$'\r'}"
  [[ -z "$line" || "$line" == \#* || "$line" != *=* ]] && continue
  key="${line%%=*}"
  value="${line#*=}"
  [[ "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]] || continue
  export "$key=$value"
done < .env

PORT="${PORT:-8080}"
MANAGEMENT_PORT="${MANAGEMENT_PORT:-8081}"
mkdir -p logs

if ! curl -fsS -m 3 "http://127.0.0.1:${PORT}/api/v1/health" >/dev/null 2>&1; then
  if [[ ! -f target/hamrospace-0.0.1-SNAPSHOT.jar ]]; then
    echo "Building backend jar..."
    mvn -o -q -DskipTests package
  fi
  echo "Starting backend on port ${PORT} (management ${MANAGEMENT_PORT})..."
  nohup java -jar target/hamrospace-0.0.1-SNAPSHOT.jar > logs/backend-local.log 2>&1 &
  echo $! > logs/backend-local.pid
  for _ in $(seq 1 60); do
    code="$(curl -s -m 2 -o /dev/null -w '%{http_code}' "http://127.0.0.1:${PORT}/api/v1/health" || true)"
    if [[ "$code" == "200" ]]; then
      break
    fi
    sleep 2
  done
  if [[ "${code:-}" != "200" ]]; then
    echo "Backend did not become healthy. Last log lines:" >&2
    tail -n 40 logs/backend-local.log >&2 || true
    exit 1
  fi
else
  echo "Backend already healthy on port ${PORT}; skipping start."
fi

echo "Starting monitoring stack..."
cd "$DIR/monitoring"
docker compose --env-file "$DIR/.env" -f docker-compose.monitoring.yml up -d >/dev/null

for _ in $(seq 1 30); do
  if curl -fsS -m 2 http://127.0.0.1:3000/api/health >/dev/null 2>&1; then
    break
  fi
  sleep 2
done

python3 - <<'PY'
import json, time, urllib.request

for attempt in range(30):
    try:
        with urllib.request.urlopen('http://127.0.0.1:9090/api/v1/targets', timeout=5) as r:
            targets = json.load(r)['data']['activeTargets']
        health = {t['labels']['job']: t['health'] for t in targets}
        if all(health.get(job) == 'up' for job in ('hamrospace', 'prometheus', 'alertmanager', 'node')):
            print('Prometheus targets:', ', '.join(f'{k}={v}' for k, v in sorted(health.items())))
            break
    except Exception:
        pass
    time.sleep(2)
else:
    raise SystemExit('Prometheus targets did not all become UP')
PY

echo "Backend health:  http://127.0.0.1:${PORT}/api/v1/health"
echo "Prometheus:      http://127.0.0.1:9090"
echo "Alertmanager:    http://127.0.0.1:9093"
echo "Grafana:         http://127.0.0.1:3000 (user: ${GRAFANA_ADMIN_USER:-admin}; password from .env)"
