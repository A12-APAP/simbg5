#!/usr/bin/env bash
set -euo pipefail

image=${1:?Image is required}
[[ $image =~ ^dracoengine/simbg5:[0-9a-f]{40}@sha256:[0-9a-f]{64}$ || $image == local/simbg5:addd66c ]]
[[ ! -e /var/lib/simbg5-k3s/production-enabled ]]
scripts=$(cd "$(dirname "$0")" && pwd)
kube=(k3s kubectl -n simbg5)
k3s kubectl apply -k "$scripts"
python3 "$scripts/runtime.py"
"${kube[@]}" set image deployment/simbg5 "simbg5=$image"
"${kube[@]}" scale deployment/simbg5 --replicas=1
"${kube[@]}" rollout status deployment/simbg5 --timeout=240s
ingress=$(k3s kubectl -n kube-system get svc traefik -o jsonpath='{.spec.clusterIP}')
for attempt in $(seq 1 12); do
    if bash "$scripts/smoke.sh" "http://$ingress"; then exit 0; fi
    sleep 3
done
exit 1
