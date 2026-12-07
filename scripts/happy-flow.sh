#!/usr/bin/env bash
# End-to-end happy flow against a running stack (docker compose up -d --wait).
# Usage: ./scripts/happy-flow.sh [base-url]
set -euo pipefail

BASE="${1:-http://localhost:8080}"
API="$BASE/api/v1"
TZ_NAME="Asia/Kolkata"
SUFFIX=$(date +%s)

TOKEN=""
auth() { [ -n "$TOKEN" ] && printf 'Authorization: Bearer %s' "$TOKEN" || printf 'X-No-Auth: 1'; }
post() { curl -s -X POST -H 'Content-Type: application/json' -H "$(auth)" "$@"; }
get()  { curl -s -H "$(auth)" "$@"; }
# extract a top-level numeric field from JSON without needing jq
field() { sed -E "s/.*\"$1\":([0-9]+).*/\1/"; }
day() { # day N -> date N days ago in the user's timezone (GNU or BSD date)
  TZ=$TZ_NAME date -d "-$1 day" +%F 2>/dev/null || TZ=$TZ_NAME date -v-"$1"d +%F
}
step() { printf '\n\033[1m== %s\033[0m\n' "$*"; }

step "0. Unauthenticated request is rejected"
curl -s -o /dev/null -w '  GET /users/1/stats without token -> HTTP %{http_code} (expected 401)\n' "$API/users/1/stats"

step "1. Register (returns a JWT)"
REG_JSON=$(post "$API/auth/register" -d "{\"username\":\"asha$SUFFIX\",\"email\":\"asha$SUFFIX@example.com\",\"password\":\"s3cret-pass\",\"timezone\":\"$TZ_NAME\"}")
echo "$REG_JSON" | sed -E 's/"token":"[^"]{20}[^"]*"/"token":"<jwt…>"/'
TOKEN=$(echo "$REG_JSON" | sed -E 's/.*"token":"([^"]+)".*/\1/')
USER_ID=$(echo "$REG_JSON" | sed -E 's/.*"user":\{"id":([0-9]+).*/\1/')

step "2. Create habit"
HABIT_JSON=$(post "$API/users/$USER_ID/habits" -d '{"name":"Read 20 pages","description":"Every evening"}')
echo "$HABIT_JSON"; HABIT_ID=$(echo "$HABIT_JSON" | field id)
H="$API/users/$USER_ID/habits/$HABIT_ID"

step "3. Complete: 2 days ago + yesterday (back-fill), then today"
post "$H/completions" -d "{\"date\":\"$(day 2)\"}"; echo
post "$H/completions" -d "{\"date\":\"$(day 1)\"}"; echo
post "$H/completions" -d '{"note":"Finished chapter 3"}' -w '\n  -> HTTP %{http_code} in %{time_total}s (streak not computed yet: async)\n'

step "4. Duplicate completion for today is rejected"
post "$H/completions" -d '{}' -o /dev/null -w '  -> HTTP %{http_code} (expected 409)\n'

step "5. Wait for the Kafka consumers"
sleep 2

step "6. Streak (served from Redis)"
get "$H/streak"; echo

step "7. User stats (served from Redis)"
get "$API/users/$USER_ID/stats"; echo

step "8. Completion history"
get "$H/completions"; echo

step "9. 50 more reads -> cache hits"
for _ in $(seq 1 25); do get -o /dev/null "$H/streak"; get -o /dev/null "$API/users/$USER_ID/stats"; done
curl -s "$BASE/actuator/prometheus" | grep -E '^cache_gets_total.*result="(hit|miss)"' | sed -E 's/.*cache="([a-zA-Z]+)".*result="([a-z]+)".* ([0-9.]+)$/  \1 \2 = \3/'

step "10. Another user's data is forbidden"
OTHER=$((USER_ID == 1 ? 2 : 1))
get -o /dev/null -w "  GET /users/$OTHER/stats with my token -> HTTP %{http_code} (expected 403)\n" "$API/users/$OTHER/stats"

step "11. Logout revokes the token"
post "$API/auth/logout" -o /dev/null -w '  POST /auth/logout -> HTTP %{http_code}\n'
get -o /dev/null -w '  GET /auth/me with the old token -> HTTP %{http_code} (expected 401)\n' "$API/auth/me"
