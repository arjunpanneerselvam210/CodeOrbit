#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

(cd api && ./mvnw -B clean verify)
npm --prefix web ci
npm --prefix web run lint
npm --prefix web test
npm --prefix web run build
