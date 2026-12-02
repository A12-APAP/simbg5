#!/usr/bin/env bash
# Install with root ownership as /usr/local/sbin/simbg5-k3s-release.
set -euo pipefail

[[ $# -eq 2 ]] || { echo 'Expected immutable image and migration checksum' >&2; exit 2; }
image=$1
migrations=$2
[[ $image =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ && $migrations =~ ^[0-9a-f]{64}$ ]]
state=/var/lib/simbg5-k3s
[[ -f $state/production-enabled && -f $state/approved-migrations.sha256 ]]
[[ $migrations == "$(<"$state/approved-migrations.sha256")" ]] || {
    echo 'Migration inputs changed. Review and approve the migration and rollback before release.' >&2
    exit 1
}

exec 9>/run/lock/simbg5-k3s-release.lock
flock -n 9
compose=(docker compose --project-directory /home/ubuntu/simbg5)
[[ -z $("${compose[@]}" ps -q --status running simbg5) ]] || {
    echo 'Compose still owns SIMBG5. Host requires a controlled cutover.' >&2
    exit 1
}
kube=(k3s kubectl -n simbg5)
smoke=(/usr/local/sbin/simbg5-k3s-smoke https://34.235.213.75 34.235.213.75:443:127.0.0.1)
deployment=deployment/simbg5
previous=$("${kube[@]}" get "$deployment" -o jsonpath='{.spec.template.spec.containers[0].image}')
[[ $previous =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ ]]

if "${kube[@]}" set image "$deployment" "simbg5=$image" &&
   "${kube[@]}" rollout status "$deployment" --timeout=240s &&
   "${smoke[@]}"; then
    "${kube[@]}" get pods -l app=simbg5 -o wide
    exit 0
fi

echo 'Release verification failed. Restoring previous image.' >&2
"${kube[@]}" set image "$deployment" "simbg5=$previous"
"${kube[@]}" rollout status "$deployment" --timeout=240s
"${smoke[@]}"
exit 1
