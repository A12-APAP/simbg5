#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd "$(dirname "$0")" && pwd)
site=/etc/nginx/conf.d/simbg5-k3s-preview.conf
ingress=$(k3s kubectl -n kube-system get svc traefik -o jsonpath='{.spec.clusterIP}')
[[ $ingress =~ ^[0-9.]+$ ]]
bash "$scripts/smoke.sh" "http://$ingress"
state=/var/lib/simbg5-k3s
install -d -m 700 "$state"
candidate=$state/nginx-preview.conf
python3 - "$ingress" > "$candidate" <<'PY'
from pathlib import Path
import sys

settings = Path('/etc/nginx/sites-available/simbg5').read_text()
old_listener = 'server {\n    listen 443 ssl default_server;'
start = settings.find(old_listener)
if start < 0 or settings.count('proxy_pass http://127.0.0.1:8085;') != 2:
    raise SystemExit('Expected the audited SIMBG5 Compose site')
preview = settings[start:].replace(old_listener, 'server {\n    listen 127.0.0.1:8443 ssl;', 1)
print(preview.replace('proxy_pass http://127.0.0.1:8085;', f'proxy_pass http://{sys.argv[1]}:80;'), end='')
PY
if [[ ! -e $site ]]; then
    install -o root -g root -m 644 "$candidate" "$site"
    if ! nginx -t || ! systemctl reload nginx; then
        mv "$site" "$state/nginx-preview-rejected.conf"
        exit 1
    fi
else
    cmp -s "$candidate" "$site"
fi

for attempt in $(seq 1 12); do
    if bash "$scripts/smoke.sh" https://34.235.213.75:8443 34.235.213.75:8443:127.0.0.1; then exit 0; fi
    sleep 2
done
exit 1
