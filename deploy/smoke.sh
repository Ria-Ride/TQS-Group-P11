#!/usr/bin/env bash
# Smoke check after a deploy (KAN-730): fails when the application does not answer.
#   deploy/smoke.sh [base-url]      default http://localhost:80
# It checks the web page and the backend's health through the proxy, as a browser would reach them.
set -euo pipefail

BASE_URL="${1:-http://localhost:80}"
ATTEMPTS="${SMOKE_ATTEMPTS:-24}"
PAUSE="${SMOKE_PAUSE:-5}"

for attempt in $(seq 1 "$ATTEMPTS"); do
  page=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$BASE_URL/" || true)
  health=$(curl -s --max-time 5 "$BASE_URL/api/actuator/health" || true)
  if [ "$page" = "200" ] && printf '%s' "$health" | grep -q '"status":"UP"'; then
    echo "Smoke check passed (attempt $attempt): page 200, backend UP"
    exit 0
  fi
  echo "Attempt $attempt/$ATTEMPTS: page=$page health=${health:-none}"
  sleep "$PAUSE"
done

echo "::error::Smoke check failed: the application did not answer at $BASE_URL"
exit 1
