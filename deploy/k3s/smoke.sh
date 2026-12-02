#!/usr/bin/env bash
set -euo pipefail

base=${1:?URL is required}
options=(--silent --show-error --connect-timeout 5 --max-time 12)
if [[ $# -eq 2 ]]; then options+=(--resolve "$2"); fi

health=$(curl "${options[@]}" --fail "$base/actuator/health")
printf '%s' "$health" | python3 -c 'import json,sys; sys.exit(json.load(sys.stdin).get("status") != "UP")'
[[ $(curl "${options[@]}" -o /dev/null -w '%{http_code}' "$base/api/sekolah") == 401 ]]
[[ $(curl "${options[@]}" -o /dev/null -w '%{http_code}' "$base/api/internal/anggaran") == 404 ]]
printf 'Health UP, public API requires JWT, internal path isolated at %s\n' "$base"
