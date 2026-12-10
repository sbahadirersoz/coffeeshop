#!/usr/bin/env bash
# End-to-end check against running services: auth-service (8080) and order-service (8081).
# Tokens come from auth; order-service verifies their signature with auth's public key (JWKS).
# Run from coffeeshop-root: bash order-service/smoke.sh
set -euo pipefail

AUTH=${AUTH_URL:-http://localhost:8080}
ORDER=${ORDER_URL:-http://localhost:8081}
set -a; source .env; set +a   # ADMIN_USERNAME, ADMIN_PASSWORD

BODY=""
# call <expected status> <method> <url> [token] [json body]; the response body lands in $BODY
call() {
  local expected=$1 method=$2 url=$3 token=${4:-} data=${5:-}
  local args=(-s -o /tmp/smoke-body -w '%{http_code}' -X "$method" "$url")
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n $data ]] && args+=(-H 'Content-Type: application/json' -d "$data")
  local status
  status=$(curl "${args[@]}") || { echo "FAIL $method $url -> no answer (is the service running?)"; exit 1; }
  BODY=$(cat /tmp/smoke-body)
  if [[ ! " $expected " == *" $status "* ]]; then
    echo "FAIL $method $url -> $status (expected $expected)"; echo "$BODY"; exit 1
  fi
  echo "ok   $method $url -> $status"
}
# field <name>: reads a string field from $BODY (enough for these flat responses, no jq needed)
field() { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" <<<"$BODY"; }

# 1. users and tokens (409 = user already exists from an earlier run)
call 200 POST "$AUTH/api/v1/auth/login" "" "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}"
ADMIN=$(field accessToken)
call "201 409" POST "$AUTH/api/v1/auth/users" "$ADMIN" '{"username":"waiter01","password":"waiter-pass-123","role":"WAITER"}'
call "201 409" POST "$AUTH/api/v1/auth/users" "$ADMIN" '{"username":"kitchen01","password":"kitchen-pass-123","role":"KITCHEN_STAFF"}'
call 200 POST "$AUTH/api/v1/auth/login" "" '{"username":"waiter01","password":"waiter-pass-123"}'
WAITER=$(field accessToken)
call 200 POST "$AUTH/api/v1/auth/login" "" '{"username":"kitchen01","password":"kitchen-pass-123"}'
KITCHEN=$(field accessToken)

# 2. waiter places an order
call 201 POST "$ORDER/api/v1/orders" "$WAITER" '{"tableNo":5,"waiterUsername":"hacker","items":[{"menuItemId":"00000000-0000-0000-0000-000000000001","quantity":2},{"menuItemId":"00000000-0000-0000-0000-000000000002","quantity":1},{"menuItemId":"00000000-0000-0000-0000-000000000003","quantity":1}]}'
ORDER_ID=$(field id)
[[ $(field total) == 285.00 ]] || { echo "FAIL total: $BODY"; exit 1; }

# 3. anyone logged in reads it; waiterUsername comes from the token, not the body
call 200 GET "$ORDER/api/v1/orders/$ORDER_ID" "$KITCHEN"
[[ $(field waiterUsername) == waiter01 ]] || { echo "FAIL waiterUsername: $BODY"; exit 1; }

# 4. permissions from the token: kitchen cannot cancel, waiter can, only once
call 403 POST "$ORDER/api/v1/orders/$ORDER_ID/cancel" "$KITCHEN"
call 204 POST "$ORDER/api/v1/orders/$ORDER_ID/cancel" "$WAITER"
call 409 POST "$ORDER/api/v1/orders/$ORDER_ID/cancel" "$WAITER"

# 5. unknown order, no token
call 404 GET "$ORDER/api/v1/orders/00000000-0000-0000-0000-000000000999" "$WAITER"
call 401 GET "$ORDER/api/v1/orders/$ORDER_ID"

echo "all checks passed"
