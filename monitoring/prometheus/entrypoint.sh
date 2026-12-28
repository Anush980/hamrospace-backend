#!/bin/sh
set -eu
: "${MONITORING_PASSWORD:?MONITORING_PASSWORD is required}"
: "${APP_METRICS_HOST:=host.docker.internal}"
: "${APP_METRICS_PORT:=8081}"

escape() {
  printf '%s' "$1" | sed -e 's/[\\&|]/\\&/g'
}

sed \
  -e "s|__MONITORING_USERNAME__|$(escape "${MONITORING_USERNAME:-prometheus}")|g" \
  -e "s|__MONITORING_PASSWORD__|$(escape "$MONITORING_PASSWORD")|g" \
  -e "s|__APP_METRICS_HOST__|$(escape "$APP_METRICS_HOST")|g" \
  -e "s|__APP_METRICS_PORT__|$(escape "$APP_METRICS_PORT")|g" \
  /etc/prometheus/prometheus.yml.tmpl > /tmp/prometheus.yml

exec /bin/prometheus \
  --config.file=/tmp/prometheus.yml \
  --storage.tsdb.path=/prometheus \
  --storage.tsdb.retention.time=15d \
  --storage.tsdb.retention.size=2GB \
  --web.enable-lifecycle
