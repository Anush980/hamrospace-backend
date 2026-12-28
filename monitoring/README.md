# HamroSpace monitoring stack

Prometheus, Alertmanager, Grafana and node-exporter for the HamroSpace backend. Actuator is
served on a **separate management port** (`MANAGEMENT_PORT`, default `8081`) and is never
published externally.

## 1. Start the backend with metrics enabled

The public app port is `8080` (health: `GET /api/v1/health`). Management port `8081` binds to
`127.0.0.1` by default (`MANAGEMENT_ADDRESS`), so it is not reachable from other hosts. If the app
runs in a container and Prometheus scrapes it over a private Docker network, set
`MANAGEMENT_ADDRESS=0.0.0.0` inside the container and never publish port `8081`. Set credentials:

```bash
export MANAGEMENT_PORT=8081
export MONITORING_USERNAME=prometheus
export MONITORING_PASSWORD='<strong-password>'
# normal backend env vars (DATABASE_URL, JWT keys, etc.)
java -jar target/hamrospace-0.0.1-SNAPSHOT.jar
```

If `MONITORING_PASSWORD` is empty, all `/actuator/**` requests are denied.
Metrics endpoint (from a private host only):
`http://<app-host>:8081/actuator/prometheus` with HTTP Basic.

## 2. Start Prometheus, Alertmanager, Grafana, node-exporter

```bash
cd monitoring
export MONITORING_USERNAME=prometheus
export MONITORING_PASSWORD='<same-password-as-app>'
export GRAFANA_ADMIN_USER=admin
export GRAFANA_ADMIN_PASSWORD='<strong-grafana-password>'
export APP_METRICS_HOST=host.docker.internal   # hostname of the app from Prometheus container
export APP_METRICS_PORT=8081

# real email alert receiver (no secrets are stored in the repo)
export ALERT_SMTP_SMARTHOST='smtp.example.com:587'
export ALERT_SMTP_FROM='hamrospace-alerts@example.com'
export ALERT_EMAIL_TO='ops@example.com'
export ALERT_SMTP_USERNAME='smtp-user'
export ALERT_SMTP_PASSWORD='smtp-password'
export ALERT_SMTP_REQUIRE_TLS=true

docker compose -f docker-compose.monitoring.yml up -d
```

All monitoring ports bind to `127.0.0.1` on the host:
- Grafana: http://127.0.0.1:3000 (login with `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`)
- Prometheus: http://127.0.0.1:9090
- Alertmanager: http://127.0.0.1:9093

Dashboards are provisioned automatically under **HamroSpace**:
- `HamroSpace API` — request rate, 5xx rate, p95 latency by route template, requests by status
- `HamroSpace JVM` — heap/non-heap memory, GC pause rate, process/system CPU, live threads
- `HamroSpace Database & Host` — PostgreSQL up + ping latency, Hikari pool active/idle/pending/max, host disk free %, host CPU
- `HamroSpace Business` — registrations, listings created, login failures, bookings by status, payment success/failure, email/push notification failures

Images are pinned (`prom/prometheus:v2.55.1`, `prom/alertmanager:v0.28.0`,
`grafana/grafana:11.4.0`, `prom/node-exporter:v1.8.2`). Data is kept in named volumes
(`prometheus-data`, `alertmanager-data`, `grafana-data`). Prometheus retention is limited to
15 days / 2 GB.

## 3. Alerts

Rules are in `prometheus/alerts.yml`:
`AppDown`, `HighErrorRate`, `SlowResponses`, `DbPoolExhausted`, `DatabaseDown`,
`LowDiskSpace`, `PaymentFailures`.

Notifications go to the email receiver configured through the `ALERT_*` environment variables
above (rendered at container start; no credentials in git). Change the SMTP values and restart
`alertmanager` to change recipients. `send_resolved: true` sends a recovery email.

Validate rules locally:

```bash
docker run --rm -v "$PWD/monitoring/prometheus/alerts.yml:/alerts.yml:ro" \
  prom/prometheus:v2.55.1 promtool check rules /alerts.yml
```

## 4. Production deployment notes

- Keep port `8081` off the public internet: firewall it to Prometheus only, or run it on a
  private Docker/Kubernetes network. The container image exposes only `8080`. Do not map
  `8081` in any public ingress/reverse proxy.
- The public health check remains `GET /api/v1/health` on port `8080` (no auth); the
  management port requires HTTP Basic auth for every endpoint including `/actuator/health`.
- On the monitoring host, run this compose stack with the same env vars (or equivalent
  orchestrator secrets). `node-exporter` needs `/` mounted read-only to report host disk.
- Pin/scan images via your normal registry process; upgrade by changing tags and
  `docker compose pull && docker compose up -d`.
- Back up `grafana-data` if you add panels/users beyond the provisioned files.

## Notes / not instrumented

- **SMS**: there is no SMS sender in the backend, so no SMS metric or dashboard panel is
  included. If an SMS provider is added later, add a `channel="sms"` counter alongside
  email/push.
- Business counters (registrations, listings created, payment outcomes) are recorded after
  the database transaction commits; repeated payment callbacks/verifications do not
  double-count terminal outcomes.
