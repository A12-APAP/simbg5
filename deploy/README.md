# SIMBG5 deployment on EC2

The Compose PostgreSQL service and named volume remain the database of record. K3s Traefik handles application routing. Host Nginx terminates public TLS using the existing certificate and ACME configuration. The cluster does not bind public ports 80 and 443. `k3s.service` confines TCP 6443 to local and pod traffic by dropping requests arriving on the EC2 `ens5` interface.

## Pipeline and credentials

- `verify`, `integration`, and `package` are required before publishing. The image uses the tested JAR and is pushed to `dracoengine/simbg5` with the full commit as a tag. The publish artifact also records the image digest and the checksum of the Flyway inputs.
- A push to `dev` publishes its SHA image and deploys it to the initial K3s staging namespace. The protected default branch permits a manual production deployment job. The release validation branch can publish its own SHA tag when its configured Docker Hub credentials are available. Keep credentials protected and verify that GitLab exposes those variables to `dev` and its `staging` environment.
- The deployment jobs consume `SSH_PRIVATE_KEY` and `SSH_KNOWN_HOSTS` as protected GitLab file variables. Use a dedicated SSH key authorized for the appropriate release command and pin the host key. Keep registry pull credentials in a restricted Kubernetes Secret if the image is private.
- Install the `k3s/` files under `/usr/local/lib/simbg5-k3s` with root ownership. Install `stage-release.sh`, `release.sh`, and `smoke.sh` as root-owned executables under `/usr/local/sbin` named `simbg5-k3s-stage-release`, `simbg5-k3s-release`, and `simbg5-k3s-smoke`. Grant the CI account only the release command it needs. The first cutover enables production releases on the host.
- Staging verifies loopback HTTPS and restores the previous staging image after a failed rollout or smoke. The host rejects staging once production owns the namespace. Set the GitLab variable `SIMBG5_STAGING_ENABLED=false` after the first cutover while this namespace is assigned to production.

## First cutover

1. Verify the Compose PostgreSQL archive by restoring it in a disposable PostgreSQL instance. Record the archive's SHA-256 and leave the Compose data volume attached.
2. Start K3s with ServiceLB disabled. Match the control-plane interface configuration to the EC2 network before starting the unit. Wait for the node, CoreDNS and Traefik. Keep Traefik as an internal service.
3. Run `stage.sh` on EC2 as root with the exact `IMAGE_REF` from the publish job. The runtime script uses the Compose credentials and application URLs in memory to produce the Kubernetes Secret and ConfigMap. A selectorless ClusterIP service targets the existing Docker PostgreSQL address through an EndpointSlice. Refresh the endpoint with `runtime.py` if the PostgreSQL container gets a new address. A staging rollout leaves Flyway disabled and probes database readiness.
4. Run `preview-nginx.sh` to verify the loopback HTTPS listener on port 8443 using the existing certificate. Verify the candidate with the expected client roles and provider contracts before changing public traffic. Check that `/api/internal/anggaran` remains inaccessible via Traefik and Nginx.
5. Run `cutover.sh` with the exact `IMAGE_REF`, verified archive path and `MIGRATIONS_SHA`. It backs up Nginx, stops the Compose app before enabling Flyway in Kubernetes, validates the replacement, and checks that PostgreSQL kept its container and start time. Do not change the migration files during this first cutover. A failed critical check restores Nginx and the Compose app after the Kubernetes app has stopped.

Later releases use a `Recreate` deployment with one replica, an immutable image digest and an identical approved migration checksum. Review any migration change with a fresh backup and a compatible rollback before updating the approval. Verify the official Gateway and provider integrations separately from the loopback smoke test.

## Production still served by Compose

On 3 December 2026, the production release command for pipeline #306525 reached the EC2 host with the published digest and the matching Flyway checksum. The installed release script exits before rollout when the first-cutover state files are absent. Both `production-enabled` and `approved-migrations.sha256` were absent, and the Compose application still served public HTTPS. Treat this as a first cutover. Never create the state files to bypass it.

Before an authorized cutover:

1. Verify the backup by restoring it to disposable PostgreSQL. Approve V7/V8 and test rollback compatibility with the old Compose image.
2. Install the reviewed release and smoke scripts at the root-owned paths above. Apply the reviewed K3s manifests during staging and stage the exact published image with Flyway disabled. The existing PostgreSQL EndpointSlice held `172.18.0.2` while Docker reported PostgreSQL at `172.18.0.3`. Refresh the runtime resources using `runtime.py` and verify the pod can connect. Recheck the address after Docker restarts.
3. Test preview health, anonymous `401` for `/api/denda` and `/api/denda/insiden`, and internal denial from outside the allowlist. Verify authenticated denda list/detail via Gateway.
4. Review the active Nginx vhosts against `cutover.sh` before running it. The inspected HTTPS vhost had three Compose proxy targets due to the internal allowlist. The stock script expects exactly two and deliberately stops. It also does not update the separate :8085 listener if that listener is active. Prepare and validate a reviewed Nginx cutover and rollback for these actual vhosts. Route public paths through Traefik. Preserve the internal allowlist and API-key check for authorized callers, who need a backend route that does not rely on the public Traefik ingress. Verify the Gateway's actual upstream transport.
5. Perform the controlled cutover during the approved release window. Confirm the public response comes from the new pod and the persistent database stayed in place. The cutover records approval state after successful verification. Use subsequent manual GitLab production jobs only after this step.

The repository diagnostics do not update installed files on the host. A fresh pipeline without a successful first cutover will still stop before production rollout.
