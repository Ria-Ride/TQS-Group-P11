#!/usr/bin/env bash
# Writes the env file of one environment (staging or production) for Docker Compose (KAN-2277, D5).
# Run by the Deploy workflow on the VM's runner. The values come from the secrets of the GitHub
# environment of the job, passed as environment variables; nothing is read from git.
#   deploy/write-env.sh <file>
#   Required: POSTGRES_PASSWORD APP_JWT_SECRET ADMIN_EMAIL ADMIN_PASSWORD FRONTEND_PORT
#             GRAFANA_ADMIN_PASSWORD GRAFANA_PORT (D6, KAN-2269)
#   Optional: DEMO_USERS_PASSWORD (without it, no demo account can log in)
# The file is created with mode 600 and the workflow deletes it at the end of the job: the
# containers keep the values they started with, so the file is not needed while they run.
set -euo pipefail

FILE="${1:?usage: deploy/write-env.sh <file>}"
: "${POSTGRES_PASSWORD:?}" "${APP_JWT_SECRET:?}" "${ADMIN_EMAIL:?}" "${ADMIN_PASSWORD:?}"
: "${FRONTEND_PORT:?}" "${GRAFANA_ADMIN_PASSWORD:?}" "${GRAFANA_PORT:?}"

# Every value is written between single quotes, so Docker Compose takes it as it is (no ${...}
# expansion of a "$" in a password). A single quote or a line break inside a value would end the
# quoting, so such a value is refused instead of written wrongly.
line() { # name value
  case "$2" in
    *"'"* | *$'\n'*)
      echo "::error::$1 contains a single quote or a line break; choose another value" >&2
      exit 1
      ;;
  esac
  printf "%s='%s'\n" "$1" "$2"
}

umask 077
{
  line POSTGRES_DB p11
  line POSTGRES_USER p11
  line POSTGRES_PASSWORD "$POSTGRES_PASSWORD"
  line APP_JWT_SECRET "$APP_JWT_SECRET"
  line ADMIN_EMAIL "$ADMIN_EMAIL"
  line ADMIN_PASSWORD "$ADMIN_PASSWORD"
  line DEMO_USERS_PASSWORD "${DEMO_USERS_PASSWORD:-}"
  line FRONTEND_PORT "$FRONTEND_PORT"
  line GRAFANA_ADMIN_PASSWORD "$GRAFANA_ADMIN_PASSWORD"
  line GRAFANA_PORT "$GRAFANA_PORT"
} >"$FILE"
echo "Wrote $FILE"
