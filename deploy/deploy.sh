#!/usr/bin/env bash
# Starts or updates the stack on the deployment VM with the images of one commit (KAN-730).
# Run by the Deploy workflow on the VM's runner, from a checkout of that commit.
#   IMAGE_OWNER  GHCR owner, lower case      IMAGE_TAG  commit SHA of the images
#   ENV_FILE     secrets of this VM          (default /opt/ria-ride/.env, never in git)
set -euo pipefail

: "${IMAGE_OWNER:?}" "${IMAGE_TAG:?}"
ENV_FILE="${ENV_FILE:-/opt/ria-ride/.env}"

if [ ! -r "$ENV_FILE" ]; then
  echo "::error::$ENV_FILE is missing or not readable; create it from .env.example (see docs/deployment.md)"
  exit 1
fi

compose() {
  docker compose -p ria-ride --env-file "$ENV_FILE" \
    -f docker-compose.yml -f docker-compose.deploy.yml "$@"
}

compose pull
# --no-build: only the pushed images run, never a local build. --wait returns when every service
# with a health check is healthy, and fails when one does not become healthy in time.
compose up -d --no-build --remove-orphans --wait --wait-timeout 240
compose ps
