#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

export CODEORBIT_BASE_URL="${CODEORBIT_BASE_URL:-http://127.0.0.1:${CODEORBIT_WEB_PORT:-8080}}"
cd web
npm exec --offline -- playwright test
