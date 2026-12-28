#!/usr/bin/env bash
# Race check: a waiter cancels an order while the kitchen starts its ticket, many times.
# After each round both services must agree: order CANCELLED <=> ticket no longer open.
# Needs the same running services as smoke.sh (run smoke.sh once first: it creates the users).
# Run from coffeeshop-root: bash kitchen-service/race.sh [rounds]
# A round that settles only after ~1 s means the listener lost the lock race and its retry fixed it.
set -euo pipefail

AUTH=${AUTH_URL:-http://localhost:8080}
ORDER=${ORDER_URL:-http://localhost:8081}
KITCHEN_URL=${KITCHEN_URL:-http://localhost:8082}
ROUNDS=${1:-30}
STEP_MS=${STEP_MS:-10}   # the start waits 0, 1, ... 5 steps after the cancel; smaller steps = start wins more often
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

# post <url> <token> [json]: prints "<status> <body>", never fails
post() {
  local args=(-s -o "$TMP/b$$$RANDOM" -w '%{http_code}' -X POST "$1" -H "Authorization: Bearer $2")
  [[ -n ${3:-} ]] && args+=(-H 'Content-Type: application/json' -d "$3")
  local out=${args[2]} code; code=$(curl "${args[@]}") || code=000
  echo "$code $(cat "$out" 2>/dev/null)"
}
get() { curl -s -H "Authorization: Bearer $2" "$1"; }
field() { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" <<<"$2"; }
login() { field accessToken "$(curl -s -X POST "$AUTH/api/v1/auth/login" -H 'Content-Type: application/json' -d "{\"username\":\"$1\",\"password\":\"$2\"}")"; }

WAITER=$(login waiter01 waiter-pass-123)
KITCHEN=$(login kitchen01 kitchen-pass-123)
[[ -n $WAITER && -n $KITCHEN ]] || { echo "FAIL login (run smoke.sh once to create the users)"; exit 1; }
ITEMS='{"tableNo":5,"items":[{"menuItemId":"00000000-0000-0000-0000-000000000003","quantity":1}]}'

bad=0; kitchen_first=0; cancel_first=0; http_lock=0; retried=0
for i in $(seq "$ROUNDS"); do
  id=$(field id "$(post "$ORDER/api/v1/orders" "$WAITER" "$ITEMS" | cut -d' ' -f2-)")
  for _ in $(seq 50); do [[ $(get "$KITCHEN_URL/api/v1/kitchen/tickets" "$KITCHEN") == *"$id"* ]] && break; sleep 0.1; done

  # fire both at once; the start goes out 0-5 steps later, because the cancel has one more hop (order -> RabbitMQ -> kitchen)
  delay=$(printf '0.%03d' $(( (i % 6) * STEP_MS )))
  post "$ORDER/api/v1/orders/$id/cancel" "$WAITER" > "$TMP/cancel" &
  ( sleep "$delay"; post "$KITCHEN_URL/api/v1/kitchen/tickets/$id/start" "$KITCHEN" > "$TMP/start" ) &
  wait
  cancel=$(cut -d' ' -f1 "$TMP/cancel"); start=$(cut -d' ' -f1 "$TMP/start")
  [[ $start == 204 ]] && kitchen_first=$((kitchen_first + 1)) || cancel_first=$((cancel_first + 1))
  grep -q 'Kitchen.ConcurrentUpdate' "$TMP/start" && http_lock=$((http_lock + 1))

  # retry waits 1 s between tries, so give the kitchen up to 5 s to settle
  ok=no; t0=$(date +%s%3N)
  while (( $(date +%s%3N) - t0 < 5000 )); do
    status=$(field status "$(get "$ORDER/api/v1/orders/$id" "$WAITER")")
    open=no; [[ $(get "$KITCHEN_URL/api/v1/kitchen/tickets" "$KITCHEN") == *"$id"* ]] && open=yes
    if [[ $status == CANCELLED && $open == no ]] || [[ $status != CANCELLED && $open == yes ]]; then ok=yes; break; fi
    sleep 0.1
  done
  [[ $ok == yes ]] && (( $(date +%s%3N) - t0 >= 800 )) && retried=$((retried + 1))
  if [[ $ok == no ]]; then
    bad=$((bad + 1)); echo "FAIL round $i: order $id is $status, ticket open=$open (cancel $cancel, start $start)"
  fi
done

echo "rounds $ROUNDS: start won $kitchen_first, cancel won $cancel_first, start got Kitchen.ConcurrentUpdate $http_lock"
echo "rounds that settled only after a listener retry (>= 0.8 s): $retried"
[[ $bad -eq 0 ]] && echo "all rounds consistent" || { echo "$bad of $ROUNDS rounds left the services disagreeing"; exit 1; }
