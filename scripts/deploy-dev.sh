#!/usr/bin/env bash
# Build jwar:<version> (guest login, served under a path prefix) and bring the hosted DEV stack up.
#
#   scripts/deploy-dev.sh <version> [--no-build]
#
# Reads .env.dev (copy .env.dev.example). Never run under sudo.
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:?usage: scripts/deploy-dev.sh <version> [--no-build]}"
BUILD=1; [[ "${2:-}" == "--no-build" ]] && BUILD=0
ENV_FILE=".env.dev"
[[ -f "$ENV_FILE" ]] || { echo "ERROR: $ENV_FILE missing (copy .env.dev.example and fill it)"; exit 1; }
[[ "$(id -u)" != "0" ]] || { echo "ERROR: do not run as root"; exit 1; }

envval() { grep -E "^$1=" "$ENV_FILE" | tail -1 | cut -d= -f2- || true; }
BASE_PATH="$(envval VITE_BASE_PATH)"; BASE_PATH="${BASE_PATH:-/}"
PORT="$(envval APP_PORT)"; PORT="${PORT:-8080}"

FILES=(-f docker-compose.dev.yml)
[[ -f docker-compose.dev.override.yml ]] && FILES+=(-f docker-compose.dev.override.yml)
compose() { docker compose --env-file "$ENV_FILE" "${FILES[@]}" "$@"; }

if [[ "$BUILD" == "1" ]]; then
    echo "==> building jwar:${VERSION} (auth=guest, base=${BASE_PATH})"
    docker build --build-arg VITE_AUTH_MODE=guest --build-arg VITE_BASE_PATH="$BASE_PATH" -t "jwar:${VERSION}" .
fi
docker image inspect "jwar:${VERSION}" >/dev/null 2>&1 || { echo "ERROR: image jwar:${VERSION} not found"; exit 1; }

sed -i "s/^APP_VERSION=.*/APP_VERSION=${VERSION}/" "$ENV_FILE"

# A fresh named volume belongs to root; when the override runs postgres as another uid, hand the volume over once.
compose up --no-start postgres
PG_UID="$(compose config --format json | python3 -c 'import json,sys; print((json.load(sys.stdin)["services"]["postgres"].get("user") or "").split(":")[0])')"
if [[ -n "$PG_UID" ]]; then
    PG_IMAGE="$(compose config --images | grep -m1 '^postgres')"
    if [[ "$(docker run --rm -v jwar-dev_postgres_data:/v --entrypoint stat "$PG_IMAGE" -c %u /v)" != "$PG_UID" ]]; then
        echo "==> chown ${PG_UID} on volume jwar-dev_postgres_data"
        docker run --rm -v jwar-dev_postgres_data:/v --entrypoint chown "$PG_IMAGE" "${PG_UID}:${PG_UID}" /v
    fi
fi
compose up -d postgres
compose up -d --no-deps app

# Spring Boot took 122 s to start on a busy host: wait up to 5 minutes before calling it a failure.
echo "==> waiting for /api/health on 127.0.0.1:${PORT}"
for _ in $(seq 1 150); do
    if curl -fsS "http://127.0.0.1:${PORT}/api/health" >/dev/null 2>&1; then
        echo "==> OK: jwar:${VERSION} is up on 127.0.0.1:${PORT}"
        exit 0
    fi
    sleep 2
done
echo "ERROR: app did not become healthy. Logs: docker logs --tail 100 jwar-dev-app"
exit 1
