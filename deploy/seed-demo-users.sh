#!/usr/bin/env bash
# Creates one demo account per role on a fresh deployment (KAN-730), through the admin API.
# Needs ADMIN_EMAIL, ADMIN_PASSWORD (the platform admin from .env) and DEMO_USERS_PASSWORD (the
# password of the demo accounts, chosen on the VM, never in git). Safe to run again: an account
# that exists already (409) is left as it is. The demo accounts use a reserved example domain.
#   deploy/seed-demo-users.sh [base-url]      default http://localhost:80
set -euo pipefail

BASE_URL="${1:-http://localhost:80}"
: "${ADMIN_EMAIL:?}" "${ADMIN_PASSWORD:?}" "${DEMO_USERS_PASSWORD:?}"

json() { python3 -c 'import json,sys; print(json.dumps(dict(zip(sys.argv[1::2], sys.argv[2::2]))))' "$@"; }

token=$(curl -fsS --max-time 10 -H 'Content-Type: application/json' \
  -d "$(json email "$ADMIN_EMAIL" password "$ADMIN_PASSWORD")" "$BASE_URL/api/auth/login" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')

create() { # name email role fieldTechnician
  body=$(python3 -c 'import json,sys; n,e,r,f=sys.argv[1:5]; print(json.dumps({"name":n,"email":e,"password":sys.argv[5],"role":r,"fieldTechnician":f=="true"}))' \
    "$1" "$2" "$3" "$4" "$DEMO_USERS_PASSWORD")
  code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 10 -X POST \
    -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
    -d "$body" "$BASE_URL/api/admin/users")
  case "$code" in
    201) echo "created $2 ($3)" ;;
    409) echo "exists  $2 ($3)" ;;
    *) echo "::error::creating $2 failed with HTTP $code"; exit 1 ;;
  esac
}

# The personas of the Product Specs (KAN-2351). In staging and production the backend makes Ines,
# Rui and Martha work on their own (app.demo.activity), and Helena read the KPIs.
create "Rui Carvalho" "rui.carvalho@demo.example" OPERATOR false
create "Inês Duarte" "ines.duarte@demo.example" OPERATOR true
create "Helena Sousa" "helena.sousa@demo.example" CLIENT_MANAGER false
create "Martha Keller" "martha.keller@demo.example" END_USER false
