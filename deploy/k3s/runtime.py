"""Apply runtime settings from the active Compose project without printing secrets."""

from base64 import b64encode
from ipaddress import IPv4Address
import json
import subprocess
from urllib.parse import urlsplit, urlunsplit


COMPOSE = ('docker', 'compose', '--project-directory', '/home/ubuntu/simbg5')
NAMESPACE = 'simbg5'
UPSTREAM_KEYS = (
    'PROFILE_BASE_URL', 'MBG1_BASE_URL', 'MBG2_BASE_URL', 'MBG3_BASE_URL',
    'MBG4_BASE_URL', 'CORS_ALLOWED_ORIGINS', 'CLIENT_CONNECT_TIMEOUT',
    'CLIENT_READ_TIMEOUT', 'MBG2_PENALTY_LIST_PATH', 'MBG2_PENALTY_DETAIL_PATH',
    'BUKTI_PENGELUARAN_MAX_BYTES', 'BUKTI_PENGELUARAN_ALLOWED_TYPES',
)


def output(*command):
    return subprocess.check_output(command, text=True).strip()


def resource(api, kind, name, **fields):
    return {
        'apiVersion': api,
        'kind': kind,
        'metadata': {'namespace': NAMESPACE, 'name': name},
        **fields,
    }


services = json.loads(output(*COMPOSE, 'config', '--format', 'json'))['services']
env = services['simbg5']['environment']
database = services['postgres']['environment']
if any(not env.get(key) for key in ('DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET', 'API_KEY')):
    raise SystemExit('Required runtime values missing from Compose')
if (env['DB_USERNAME'], env['DB_PASSWORD']) != (database['POSTGRES_USER'], database['POSTGRES_PASSWORD']):
    raise SystemExit('Compose backend and PostgreSQL credentials differ')

jdbc = urlsplit(env['DB_URL'].removeprefix('jdbc:'))
if (jdbc.scheme, jdbc.hostname, jdbc.path) != ('postgresql', 'postgres', '/' + database['POSTGRES_DB']):
    raise SystemExit('Compose JDBC URL does not identify the expected database')
if jdbc.query or jdbc.username or jdbc.password or jdbc.fragment:
    raise SystemExit('Review the JDBC parameters and security options before deployment')
pg_id = output(*COMPOSE, 'ps', '-q', 'postgres')
if not pg_id:
    raise SystemExit('Existing PostgreSQL container must be running')
networks = json.loads(output('docker', 'inspect', '--format', '{{json .NetworkSettings.Networks}}', pg_id))
pg_target = IPv4Address(networks['simbg5_default']['IPAddress'])
if not pg_target.is_private:
    raise SystemExit('PostgreSQL must use a private address')
db_url = 'jdbc:' + urlunsplit((jdbc.scheme, 'existing-postgres.simbg5.svc:5432', jdbc.path, '', ''))

upstreams = resource('v1', 'ConfigMap', 'simbg5-upstreams', data={
    key: env[key] for key in UPSTREAM_KEYS if key in env and env[key] is not None
})
secret_values = {'DB_URL': db_url, **{key: env[key] for key in ('DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET', 'API_KEY')}}
secret = resource('v1', 'Secret', 'simbg5-secrets', type='Opaque', data={
    key: b64encode(value.encode()).decode() for key, value in secret_values.items()
})
endpoint = resource('discovery.k8s.io/v1', 'EndpointSlice', 'existing-postgres-compose',
                    addressType='IPv4', ports=[{'name': 'postgres', 'port': 5432, 'protocol': 'TCP'}],
                    endpoints=[{'addresses': [str(pg_target)], 'conditions': {'ready': True}}])
endpoint['metadata']['labels'] = {'kubernetes.io/service-name': 'existing-postgres'}

subprocess.run(('k3s', 'kubectl', 'apply', '--server-side', '-f', '-'), input=json.dumps({
    'apiVersion': 'v1', 'kind': 'List', 'items': [upstreams, secret, endpoint],
}), text=True, check=True, capture_output=True)
print('Created SIMBG5 runtime ConfigMap, Secret and PostgreSQL EndpointSlice.')
