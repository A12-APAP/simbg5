#!/usr/bin/env bash
# Install with root ownership as /usr/local/sbin/simbg5-k3s-stage-release.
set -euo pipefail

[[ $# -eq 2 ]] || { echo 'Expected immutable image and migration checksum' >&2; exit 2; }
image=$1
[[ $image =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ && $2 =~ ^[0-9a-f]{64}$ ]]

exec 9>/run/lock/simbg5-k3s-release.lock
flock -n 9
[[ ! -e /var/lib/simbg5-k3s/production-enabled ]] || {
    echo 'Production owns this namespace. A separate staging environment is required.' >&2
    exit 1
}
cd /home/ubuntu/simbg5
[[ -n $(docker compose ps -q --status running simbg5) ]]
dirty=$(git -c safe.directory=/home/ubuntu/simbg5 status --porcelain -- src/main/resources/db/migration)
[[ -z $dirty ]]
migrations=$(find src/main/resources/db/migration -type f | LC_ALL=C sort | xargs sha256sum | sha256sum)
[[ "${migrations%% *}" == "$2" ]] || { echo 'Candidate Flyway files differ from Compose.' >&2; exit 1; }

scripts=/usr/local/lib/simbg5-k3s
kube=(k3s kubectl -n simbg5)
deployment=deployment/simbg5
previous=$("${kube[@]}" get "$deployment" -o jsonpath='{.spec.template.spec.containers[0].image}')
[[ $previous =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ || $previous == local/simbg5:addd66c ]]
if bash "$scripts/stage.sh" "$image" && bash "$scripts/preview-nginx.sh"; then
    "${kube[@]}" get "$deployment" -o jsonpath='{.spec.template.spec.containers[0].image}{"\n"}'
    exit 0
fi

echo 'Staging verification failed. Restoring the previous staging image.' >&2
"${kube[@]}" set image "$deployment" "simbg5=$previous"
"${kube[@]}" scale "$deployment" --replicas=1
"${kube[@]}" rollout status "$deployment" --timeout=240s
bash "$scripts/preview-nginx.sh"
exit 1
