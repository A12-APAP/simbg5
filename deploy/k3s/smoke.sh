#!/usr/bin/env bash
set -euo pipefail

base=${1:?URL is required}
options=(--silent --show-error --connect-timeout 5 --max-time 12)
if [[ $# -eq 2 ]]; then options+=(--resolve "$2"); fi

fail() {
    printf 'Smoke test: %s\n' "$1" >&2
    exit 1
}

health=$(curl "${options[@]}" --fail "$base/actuator/health") ||
    fail 'Health endpoint did not return a successful response.'
printf '%s' "$health" | python3 -c 'import json,sys; sys.exit(json.load(sys.stdin).get("status") != "UP")' ||
    fail 'Expected JSON health status UP.'
for path in /api/sekolah /api/anggaran /api/claim /api/invoice /api/home /api/denda /api/denda/insiden; do
    status=$(curl "${options[@]}" -o /dev/null -w '%{http_code}' "$base$path") ||
        fail "Could not check anonymous access to $path."
    if [[ $status != 401 ]]; then
        printf 'Expected 401 for %s, got %s\n' "$path" "$status" >&2
        exit 1
    fi
done
internal_status=$(curl "${options[@]}" -o /dev/null \
    -w '%{http_code}' "$base/api/internal/anggaran") ||
    fail 'Could not check isolation of the internal API.'
case "$internal_status" in
    403|404)
        printf 'Internal API blocked: HTTP %s\n' "$internal_status"
        ;;
    *)
        printf 'Unexpected internal API status: HTTP %s\n' "$internal_status" >&2
        exit 1
        ;;
esac
printf 'Health UP, public API requires JWT, internal path isolated at %s\n' "$base"
