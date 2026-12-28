#!/usr/bin/env bash
# End-to-end check of the order <-> kitchen flow over RabbitMQ, against running services:
# auth-service (8080), order-service (8081), kitchen-service (8082), plus `docker compose up -d`.
# Run from coffeeshop-root: bash kitchen-service/smoke.sh
set -euo pipefail

AUTH=${AUTH_URL:-http://localhost:8080}
ORDER=${ORDER_URL:-http://localhost:8081}
KITCHEN_URL=${KITCHEN_URL:-http://localhost:8082}
set -a; source .env; set +a   # ADMIN_USERNAME, ADMIN_PASSWORD

BODY=""
# fetch <method> <url> [token] [json body]: sets $BODY and $STATUS, never fails (used by poll)
fetch() {
  local method=$1 url=$2 token=${3:-} data=${4:-}
  local args=(-s -o /tmp/smoke-body -w '%{http_code}' -X "$method" "$url")
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n $data ]] && args+=(-H 'Content-Type: application/json' -d "$data")
  STATUS=$(curl "${args[@]}") || { echo "FAIL $method $url -> no answer (is the service running?)"; exit 1; }
  BODY=$(cat /tmp/smoke-body)
}
# call <expected status> <method> <url> [token] [json body]
call() {
  local expected=$1; shift
  fetch "$@"
  if [[ ! " $expected " == *" $STATUS "* ]]; then
    echo "FAIL $1 $2 -> $STATUS (expected $expected)"; echo "$BODY"; exit 1
  fi
  echo "ok   $1 $2 -> $STATUS"
}
# field <name>: reads a string field from $BODY (enough for flat responses, no jq needed)
field() { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" <<<"$BODY"; }
# poll <description> <command...>: messages are async, so retry for up to 5 s
poll() {
  local what=$1; shift
  for _ in $(seq 50); do
    if "$@"; then echo "ok   $what"; return; fi
    sleep 0.1
  done
  echo "FAIL $what (not within 5 s)"; echo "$BODY"; exit 1
}
ticket_open()   { fetch GET "$KITCHEN_URL/api/v1/kitchen/tickets" "$KITCHEN"; [[ $BODY == *"$1"* ]]; }
ticket_gone()   { fetch GET "$KITCHEN_URL/api/v1/kitchen/tickets" "$KITCHEN"; [[ $BODY != *"$1"* ]]; }
order_status()  { fetch GET "$ORDER/api/v1/orders/$1" "$WAITER"; [[ $(field status) == "$2" ]]; }

ITEMS='{"tableNo":7,"items":[{"menuItemId":"00000000-0000-0000-0000-000000000003","quantity":2}]}'

# 1. users and tokens (409 = user already exists from an earlier run)
call 200 POST "$AUTH/api/v1/auth/login" "" "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}"
ADMIN=$(field accessToken)
call "201 409" POST "$AUTH/api/v1/auth/users" "$ADMIN" '{"username":"waiter01","password":"waiter-pass-123","role":"WAITER"}'
call "201 409" POST "$AUTH/api/v1/auth/users" "$ADMIN" '{"username":"kitchen01","password":"kitchen-pass-123","role":"KITCHEN_STAFF"}'
call 200 POST "$AUTH/api/v1/auth/login" "" '{"username":"waiter01","password":"waiter-pass-123"}'
WAITER=$(field accessToken)
call 200 POST "$AUTH/api/v1/auth/login" "" '{"username":"kitchen01","password":"kitchen-pass-123"}'
KITCHEN=$(field accessToken)

# 2. order -> kitchen: a placed order shows up as a ticket (ticket id = order id)
call 201 POST "$ORDER/api/v1/orders" "$WAITER" "$ITEMS"
ORDER_ID=$(field id)
poll "ticket $ORDER_ID is open" ticket_open "$ORDER_ID"

# 3. kitchen -> order: start and ready move the order along
call 204 POST "$KITCHEN_URL/api/v1/kitchen/tickets/$ORDER_ID/start" "$KITCHEN"
poll "order is PREPARING" order_status "$ORDER_ID" PREPARING
call 204 POST "$KITCHEN_URL/api/v1/kitchen/tickets/$ORDER_ID/ready" "$KITCHEN"
poll "order is READY" order_status "$ORDER_ID" READY
call 409 POST "$KITCHEN_URL/api/v1/kitchen/tickets/$ORDER_ID/start" "$KITCHEN"

# 4. a cancelled order leaves the kitchen's open list
call 201 POST "$ORDER/api/v1/orders" "$WAITER" "$ITEMS"
SECOND_ID=$(field id)
poll "ticket $SECOND_ID is open" ticket_open "$SECOND_ID"
call 204 POST "$ORDER/api/v1/orders/$SECOND_ID/cancel" "$WAITER"
poll "ticket $SECOND_ID is gone" ticket_gone "$SECOND_ID"

# 5. permissions: kitchen cannot take orders, waiter cannot start tickets
call 403 POST "$ORDER/api/v1/orders" "$KITCHEN" "$ITEMS"
call 403 POST "$KITCHEN_URL/api/v1/kitchen/tickets/$SECOND_ID/start" "$WAITER"

echo "all checks passed"
