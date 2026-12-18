#!/bin/sh
# Runs the browser tests inside the official Playwright image, so screenshots
# render with the same fonts locally and in CI (the baselines are *-linux.png).
# Needs the stack on 127.0.0.1:4201 (./preview.sh). Extra arguments go to
# `playwright test`, e.g. ./run-in-docker.sh --update-snapshots
set -eu
cd "$(dirname "$0")/../../.."
exec docker run --rm --network host --ipc host \
  -v "$PWD":/work -v /work/prueba/tests/e2e/node_modules -w /work/prueba/tests/e2e \
  -e CI="${CI:-}" -e E2E_BASE_URL -e E2E_PASSWORD \
  mcr.microsoft.com/playwright:v1.66.1-noble \
  sh -c 'npm ci --no-audit --no-fund >/dev/null && npx playwright test "$@"' -- "$@"
