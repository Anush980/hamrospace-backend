#!/bin/sh
set -eu
: "${ALERT_EMAIL_TO:?ALERT_EMAIL_TO is required}"
: "${ALERT_SMTP_SMARTHOST:?ALERT_SMTP_SMARTHOST is required}"
: "${ALERT_SMTP_FROM:?ALERT_SMTP_FROM is required}"

cat > /tmp/alertmanager.yml <<YAML
global:
  smtp_smarthost: '${ALERT_SMTP_SMARTHOST}'
  smtp_from: '${ALERT_SMTP_FROM}'
  smtp_auth_username: '${ALERT_SMTP_USERNAME:-}'
  smtp_auth_password: '${ALERT_SMTP_PASSWORD:-}'
  smtp_require_tls: ${ALERT_SMTP_REQUIRE_TLS:-true}

route:
  receiver: hamrospace-email
  group_by: ['alertname', 'severity']
  group_wait: 10s
  group_interval: 1m
  repeat_interval: 4h

receivers:
  - name: hamrospace-email
    email_configs:
      - to: '${ALERT_EMAIL_TO}'
        send_resolved: true
YAML

exec /bin/alertmanager \
  --config.file=/tmp/alertmanager.yml \
  --storage.path=/alertmanager
