#!/usr/bin/env sh
set -eu

case "${1:-}" in
    staging) release=/usr/local/sbin/simbg5-k3s-stage-release ;;
    production) release=/usr/local/sbin/simbg5-k3s-release ;;
    *) echo 'Expected staging or production' >&2; exit 2 ;;
esac

: "${SSH_PRIVATE_KEY:?Set SSH_PRIVATE_KEY as a protected GitLab file variable}"
: "${SSH_KNOWN_HOSTS:?Set SSH_KNOWN_HOSTS as a protected GitLab file variable}"
: "${IMAGE_REF:?Image digest missing from publish job}"
: "${MIGRATIONS_SHA:?Migration checksum missing from publish job}"
printf '%s\n' "$IMAGE_REF" | grep -Eq '^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$'
printf '%s\n' "$MIGRATIONS_SHA" | grep -Eq '^[0-9a-f]{64}$'
chmod 600 "$SSH_PRIVATE_KEY"

ssh -i "$SSH_PRIVATE_KEY" -o IdentitiesOnly=yes -o BatchMode=yes -o ConnectTimeout=10 \
    -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$SSH_KNOWN_HOSTS" \
    "${K3S_DEPLOY_USER:-ubuntu}@34.235.213.75" \
    "sudo -n $release '$IMAGE_REF' '$MIGRATIONS_SHA'"
if [ "$1" = production ]; then
    bash deploy/k3s/smoke.sh https://34.235.213.75
fi
