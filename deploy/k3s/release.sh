#!/usr/bin/env bash
# Install with root ownership as /usr/local/sbin/simbg5-k3s-release.
set -euo pipefail

[[ $# -eq 2 ]] || { echo 'Expected immutable image and migration checksum' >&2; exit 2; }
image=$1
migrations=$2
fail() {
    printf 'Production release: %s\n' "$1" >&2
    exit 1
}

[[ $image =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ ]] ||
    fail 'Invalid image tag or digest.'
[[ $migrations =~ ^[0-9a-f]{64}$ ]] || fail 'Invalid migration checksum format.'
state=/var/lib/simbg5-k3s
[[ -f $state/production-enabled ]] ||
    fail 'K3s production cutover has not completed. Follow deploy/README.md before retrying.'
[[ -f $state/approved-migrations.sha256 && -r $state/approved-migrations.sha256 ]] ||
    fail 'Approved migration checksum missing or unreadable. Review backup and migration approval.'
[[ $migrations == "$(<"$state/approved-migrations.sha256")" ]] || {
    echo 'Migration inputs changed. Review and approve the migration and rollback before release.' >&2
    exit 1
}

exec 9>/run/lock/simbg5-k3s-release.lock || fail 'Could not open the release lock.'
flock -n 9 || fail 'Could not acquire the release lock.'
compose=(docker compose --project-directory /home/ubuntu/simbg5)
compose_running=$("${compose[@]}" ps -q --status running simbg5) ||
    fail 'Could not determine ownership of the live backend from Docker Compose.'
[[ -z $compose_running ]] || {
    echo 'Compose still owns SIMBG5. Host requires a controlled cutover.' >&2
    exit 1
}
kube=(k3s kubectl -n simbg5)
smoke=(/usr/local/sbin/simbg5-k3s-smoke https://34.235.213.75 34.235.213.75:443:127.0.0.1)
deployment=deployment/simbg5
previous=$("${kube[@]}" get "$deployment" -o jsonpath='{.spec.template.spec.containers[0].image}') ||
    fail 'Could not read the current K3s deployment image.'
[[ $previous =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ ]] ||
    fail 'The previous deployment image is not pinned to a valid SIMBG5 digest.'

printf '%s\n' 'Production release: updating the image, waiting for rollout and running host HTTPS smoke.'
if "${kube[@]}" set image "$deployment" "simbg5=$image" &&
   "${kube[@]}" rollout status "$deployment" --timeout=240s &&
   "${smoke[@]}"; then
    "${kube[@]}" get pods -l app=simbg5 -o wide
    exit 0
fi

echo 'Release verification failed. Restoring previous image.' >&2
"${kube[@]}" set image "$deployment" "simbg5=$previous" || fail 'Rollback could not restore the image.'
"${kube[@]}" rollout status "$deployment" --timeout=240s || fail 'Rollback rollout failed.'
"${smoke[@]}" || fail 'Rollback HTTPS smoke failed.'
exit 1
