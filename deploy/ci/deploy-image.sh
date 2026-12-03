#!/usr/bin/env sh
set -eu

fail() {
    printf 'Deploy preflight: %s\n' "$1" >&2
    exit 1
}

case "${1:-}" in
    staging) release=/usr/local/sbin/simbg5-k3s-stage-release ;;
    production) release=/usr/local/sbin/simbg5-k3s-release ;;
    *) echo 'Expected staging or production' >&2; exit 2 ;;
esac

: "${SSH_PRIVATE_KEY:?Set SSH_PRIVATE_KEY as a protected GitLab file variable}"
: "${SSH_KNOWN_HOSTS:?Set SSH_KNOWN_HOSTS as a protected GitLab file variable}"
: "${IMAGE_REF:?Image digest missing from publish job}"
: "${MIGRATIONS_SHA:?Migration checksum missing from publish job}"
printf '%s\n' "$IMAGE_REF" | grep -Eq '^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$' ||
    fail 'IMAGE_REF must be an immutable SIMBG5 commit tag and digest from publish-image.'
printf '%s\n' "$MIGRATIONS_SHA" | grep -Eq '^[0-9a-f]{64}$' ||
    fail 'MIGRATIONS_SHA must be a SHA-256 from publish-image.'
[ -f "$SSH_PRIVATE_KEY" ] && [ -r "$SSH_PRIVATE_KEY" ] && [ -s "$SSH_PRIVATE_KEY" ] ||
    fail 'SSH_PRIVATE_KEY must be a readable, nonempty GitLab File variable.'
[ -f "$SSH_KNOWN_HOSTS" ] && [ -r "$SSH_KNOWN_HOSTS" ] && [ -s "$SSH_KNOWN_HOSTS" ] ||
    fail 'SSH_KNOWN_HOSTS must be a readable, nonempty GitLab File variable.'
chmod 600 "$SSH_PRIVATE_KEY" 2>/dev/null || fail 'Could not secure the SSH key file.'

printf 'Deploy %s: invoking host release over SSH.\n' "$1"
if ssh -i "$SSH_PRIVATE_KEY" -o IdentitiesOnly=yes -o BatchMode=yes -o ConnectTimeout=10 \
    -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$SSH_KNOWN_HOSTS" \
    "${K3S_DEPLOY_USER:-ubuntu}@34.235.213.75" \
    "sudo -n $release '$IMAGE_REF' '$MIGRATIONS_SHA'"; then
    printf 'Deploy %s: host release completed.\n' "$1"
else
    status=$?
    if [ "$status" -eq 255 ]; then
        printf 'Deploy %s: SSH failed. Check reachability, host key and authentication.\n' "$1" >&2
    else
        printf 'Deploy %s: remote sudo or release failed (exit %s).\n' "$1" "$status" >&2
        if [ "$1" = production ]; then
            printf '%s\n' 'Check the installed release script and first-cutover prerequisites in deploy/README.md.' >&2
        fi
    fi
    exit "$status"
fi
if [ "$1" = production ]; then
    printf '%s\n' 'Deploy production: running public HTTPS smoke test.'
    bash deploy/k3s/smoke.sh https://34.235.213.75 ||
        { printf '%s\n' 'Deploy production: public HTTPS smoke failed.' >&2; exit 1; }
fi
