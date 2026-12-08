#!/usr/bin/env bash
# Starts or updates one environment on the deployment VM with the images of one commit (KAN-730,
# staging and production since KAN-2277). Run by the Deploy workflow on the VM's runner, from a
# checkout of that commit.
#   DEPLOY_ENV   staging or production
#   IMAGE_OWNER  GHCR owner, lower case      IMAGE_TAG  commit SHA of the images
#   ENV_FILE     secrets of that environment (written by deploy/write-env.sh, never in git)
# Each environment is a Compose project of its own (riaride-staging, riaride-prod): its own
# containers, network and database volume. Staging starts from an empty database on every deploy;
# production keeps its data.
set -euo pipefail

: "${DEPLOY_ENV:?}" "${IMAGE_OWNER:?}" "${IMAGE_TAG:?}" "${ENV_FILE:?}"

case "$DEPLOY_ENV" in
  staging) project=riaride-staging ;;
  production) project=riaride-prod ;;
  *)
    echo "::error::DEPLOY_ENV must be staging or production, not '$DEPLOY_ENV'"
    exit 1
    ;;
esac

if [ ! -r "$ENV_FILE" ]; then
  echo "::error::$ENV_FILE is missing or not readable"
  exit 1
fi

compose() {
  docker compose -p "$project" --env-file "$ENV_FILE" \
    -f docker-compose.yml -f docker-compose.deploy.yml "$@"
}

compose pull
if [ "$DEPLOY_ENV" = staging ]; then
  # A clean start: the representative data is seeded again, and no test data is left behind.
  compose down --volumes --remove-orphans
fi
# --no-build: only the pushed images run, never a local build. --wait returns when every service
# with a health check is healthy, and fails when one does not become healthy in time.
compose up -d --no-build --remove-orphans --wait --wait-timeout 240
compose ps
