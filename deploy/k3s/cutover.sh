#!/usr/bin/env bash
set -euo pipefail

[[ $# -eq 3 ]] || { echo 'Expected immutable image, verified archive, and migration checksum' >&2; exit 2; }
image=$1
archive=$2
migration_sha=$3
[[ $image =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ && -s $archive && -s $archive.sha256 ]]
sha256sum --check "$archive.sha256"
cd /home/ubuntu/simbg5
dirty=$(git -c safe.directory=/home/ubuntu/simbg5 status --porcelain -- src/main/resources/db/migration)
[[ -z $dirty ]]
migrations=$(find src/main/resources/db/migration -type f | LC_ALL=C sort | xargs sha256sum | sha256sum)
[[ $migration_sha == "${migrations%% *}" ]] || { echo 'Candidate Flyway files differ from Compose.' >&2; exit 1; }

exec 9>/run/lock/simbg5-k3s-release.lock
flock -n 9
composition=(docker compose)
kube=(k3s kubectl -n simbg5)
deployment=deployment/simbg5
site=/etc/nginx/sites-available/simbg5
state=/var/lib/simbg5-k3s
scripts=$(cd "$(dirname "$0")" && pwd)
[[ ! -e $state/production-enabled ]]
[[ -n $("${composition[@]}" ps -q --status running simbg5) ]]
pg_id=$("${composition[@]}" ps -q --status running postgres)
[[ -n $pg_id ]]
pg_started=$(docker inspect --format '{{.State.StartedAt}}' "$pg_id")
[[ $("${kube[@]}" get "$deployment" -o jsonpath='{.spec.template.spec.containers[0].image}') == "$image" ]]
"${kube[@]}" rollout status "$deployment" --timeout=120s
ingress=$(k3s kubectl -n kube-system get svc traefik -o jsonpath='{.spec.clusterIP}')
[[ $ingress =~ ^[0-9.]+$ ]]
bash "$scripts/smoke.sh" "http://$ingress"
bash "$scripts/smoke.sh" https://34.235.213.75:8443 34.235.213.75:8443:127.0.0.1

umask 077
install -d -m 700 "$state"
backup="$state/nginx-$(date -u +%Y%m%dT%H%M%SZ).conf"
cp -p "$site" "$backup"
next="$state/nginx-candidate.conf"
python3 - "$site" "$ingress" > "$next" <<'PY'
from pathlib import Path
import sys

settings = Path(sys.argv[1]).read_text()
original = 'proxy_pass http://127.0.0.1:8085;'
if settings.count(original) != 2:
    raise SystemExit('Expected exactly two existing SIMBG5 proxy locations')
print(settings.replace(original, f'proxy_pass http://{sys.argv[2]}:80;'), end='')
PY

public_smoke() {
    for attempt in $(seq 1 18); do
        if bash "$scripts/smoke.sh" https://34.235.213.75 34.235.213.75:443:127.0.0.1; then return 0; fi
        sleep 3
    done
    return 1
}

quiesce_backend() {
    "${kube[@]}" scale "$deployment" --replicas=0 || return 1
    local pending
    for attempt in $(seq 1 60); do
        pending=$("${kube[@]}" get pods -l app=simbg5 -o name) || return 1
        [[ -z $pending ]] && return 0
        sleep 2
    done
    return 1
}

rollback() {
    trap - ERR HUP INT TERM
    set +e
    echo 'Cutover verification failed. Restoring Compose backend and Nginx.' >&2
    cp -p "$backup" "$site"
    nginx -t && systemctl reload nginx
    quiesce_backend || exit 1
    "${composition[@]}" start simbg5
    public_smoke
    exit 1
}
trap rollback ERR HUP INT TERM

# Stop both app instances before enabling Flyway. PostgreSQL stays running.
quiesce_backend
"${composition[@]}" stop simbg5
"${kube[@]}" set env "$deployment" SPRING_FLYWAY_ENABLED=true
"${kube[@]}" scale "$deployment" --replicas=1
"${kube[@]}" rollout status "$deployment" --timeout=240s
bash "$scripts/smoke.sh" "http://$ingress"
install -o root -g root -m 644 "$next" "$site"
nginx -t
systemctl reload nginx
public_smoke
[[ $pg_id == "$("${composition[@]}" ps -q --status running postgres)" ]]
[[ $pg_started == "$(docker inspect --format '{{.State.StartedAt}}' "$pg_id")" ]]
printf '%s\n' "${migrations%% *}" > "$state/approved-migrations.sha256"
touch "$state/production-enabled"
trap - ERR HUP INT TERM
printf 'Cutover complete. Original Nginx config: %s\n' "$backup"
