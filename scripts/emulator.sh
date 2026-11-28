#!/usr/bin/env bash
# Run the web console locally with no Firebase project: Auth + Firestore emulators and a demo coordinator.
# Then: (cd web && npm run dev) and open http://localhost:5173/?emulator&demo=seed
# AI calls need a real project; without one the console's merge falls back to rule-based grouping.
set -euo pipefail
cd "$(dirname "$0")/.."
EMAIL=coordinator@example.com PASSWORD=blackout-demo   # local emulator only, never a real account
firebase emulators:start --only auth,firestore --project demo-blackout &
trap 'kill %1' INT TERM
until curl -s 127.0.0.1:9099 >/dev/null && curl -s 127.0.0.1:8080 >/dev/null; do sleep 1; done
uid=$(curl -s -X POST 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo' \
  -H 'Content-Type: application/json' -d "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\"}" | sed -E 's/.*"localId": *"([^"]+)".*/\1/')
curl -s -X PATCH "http://127.0.0.1:8080/v1/projects/demo-blackout/databases/(default)/documents/coordinators/$uid" \
  -H 'Authorization: Bearer owner' -H 'Content-Type: application/json' -d '{"fields":{"name":{"stringValue":"Demo"}}}' >/dev/null
echo "Emulators ready. Coordinator sign-in: $EMAIL / $PASSWORD"
wait
