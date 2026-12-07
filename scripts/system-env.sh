#!/usr/bin/env bash
# Writes the .env of the whole system (lesson 18-09, docker compose --profile system): one random secret for each
# client of the authorization server, for the user of the app and for the requestState of each server of the Aurora.
# The .env stays out of Git (.gitignore); an existing one is kept, so the running system keeps its secrets.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -e .env ]; then
  echo ".env exists: keeping it" >&2
  exit 0
fi
secret() { openssl rand -base64 48 | tr -d '\n/+='; }
umask 077
{
  for name in ASSISTANCE_SECRET ADJUSTER_SECRET SHOP_SECRET MARIA_PASSWORD \
    POLICY_STATE_SECRET CLAIMS_STATE_SECRET INSPECTION_STATE_SECRET; do
    echo "AURORA_$name=$(secret)"
  done
} > .env
echo ".env written with $(wc -l < .env) secrets" >&2
