#!/usr/bin/env bash
# Smoke check after a deploy (KAN-730): fails when the application does not answer.
#   deploy/smoke.sh [base-url] [grafana-url]      defaults http://localhost:80, no Grafana check
# It checks the web page and the backend's health through the proxy, as a browser would reach them,
# then the public GBFS feed (T9) as a trip planner on another site would, then that the metrics are
# not public and Grafana is read only for viewers (D6).
set -euo pipefail

BASE_URL="${1:-http://localhost:80}"
GRAFANA_URL="${2:-}"
ATTEMPTS="${SMOKE_ATTEMPTS:-24}"
PAUSE="${SMOKE_PAUSE:-5}"

for attempt in $(seq 1 "$ATTEMPTS"); do
  page=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$BASE_URL/" || true)
  health=$(curl -s --max-time 5 "$BASE_URL/api/actuator/health" || true)
  if [ "$page" = "200" ] && printf '%s' "$health" | grep -q '"status":"UP"'; then
    echo "Smoke check passed (attempt $attempt): page 200, backend UP"
    up=true
    break
  fi
  echo "Attempt $attempt/$ATTEMPTS: page=$page health=${health:-none}"
  sleep "$PAUSE"
done

if [ "${up:-false}" != true ]; then
  echo "::error::Smoke check failed: the application did not answer at $BASE_URL"
  exit 1
fi

# T9 (KAN-2275): the GBFS feed answers through the proxy without a token, other sites may read it
# (CORS), its URLs carry the public /api prefix, and the security headers of KAN-732 are still sent.
gbfs_fail() {
  echo "::error::Smoke check failed: GBFS feed: $1"
  exit 1
}
headers=$(mktemp)
trap 'rm -f "$headers"' EXIT
body=$(curl -s --max-time 5 -D "$headers" "$BASE_URL/api/gbfs/v3/gbfs.json" || true)
status=$(head -n 1 "$headers" | tr -d '\r' | cut -d ' ' -f 2)
[ "$status" = "200" ] || gbfs_fail "gbfs.json answered ${status:-nothing} without a token"
grep -qi '^access-control-allow-origin: \*' "$headers" ||
  gbfs_fail "no Access-Control-Allow-Origin: *, so sites on other origins cannot read it"
grep -qi '^cross-origin-resource-policy: cross-origin' "$headers" ||
  gbfs_fail "Cross-Origin-Resource-Policy is not cross-origin"
grep -qi '^x-content-type-options: nosniff' "$headers" ||
  gbfs_fail "the security headers of the proxy are missing"
printf '%s' "$body" | grep -qE '"url":"https?://[^"]+/api/gbfs/v3/station_status\.json"' ||
  gbfs_fail "the URLs in gbfs.json do not carry the public /api prefix"
# A path above the feed is an API path like any other: JSON (problem details), never an HTML page
# such as the redirect nginx makes for a location ending in a slash (KAN-734, ZAP rule 100001).
parent_type=$(curl -s -o /dev/null --max-time 5 -w '%{content_type}' "$BASE_URL/api/gbfs" || true)
case "$parent_type" in
  *json*) ;;
  *) gbfs_fail "/api/gbfs answered ${parent_type:-nothing}, not JSON" ;;
esac
echo "Smoke check passed: GBFS feed public at $BASE_URL/api/gbfs/v3/gbfs.json"

# D6 (KAN-2269): the backend's metrics are scraped on its management port, inside the Compose network
# only. Through the proxy they must never answer, whatever the caller.
metrics_fail() {
  echo "::error::Smoke check failed: observability: $1"
  exit 1
}
metrics=$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' "$BASE_URL/api/actuator/prometheus" || true)
case "$metrics" in
  401 | 403 | 404) ;;
  *) metrics_fail "/api/actuator/prometheus answered ${metrics:-nothing}, the metrics may be public" ;;
esac
echo "Smoke check passed: metrics not reachable through the proxy ($metrics)"

if [ -z "$GRAFANA_URL" ]; then
  exit 0
fi
# Grafana: up, the SLO dashboard readable without an account, and nothing writable without one.
for attempt in $(seq 1 "$ATTEMPTS"); do
  grafana=$(curl -s --max-time 5 "$GRAFANA_URL/api/health" || true)
  if printf '%s' "$grafana" | grep -q '"database": *"ok"'; then
    break
  fi
  echo "Attempt $attempt/$ATTEMPTS: Grafana health=${grafana:-none}"
  sleep "$PAUSE"
done
printf '%s' "$grafana" | grep -q '"database": *"ok"' || metrics_fail "Grafana did not answer at $GRAFANA_URL"
dashboard=$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' "$GRAFANA_URL/api/dashboards/uid/ria-ride-slo" || true)
[ "$dashboard" = "200" ] || metrics_fail "the SLO dashboard answered ${dashboard:-nothing} to a viewer"
write=$(curl -s -o /dev/null --max-time 5 -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
  -d '{"dashboard":{"title":"smoke"},"overwrite":true}' "$GRAFANA_URL/api/dashboards/db" || true)
case "$write" in
  401 | 403) ;;
  *) metrics_fail "a viewer saving a dashboard got ${write:-nothing}, not 401 or 403" ;;
esac
echo "Smoke check passed: Grafana at $GRAFANA_URL, dashboards read only for viewers"
