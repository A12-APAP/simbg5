# SIMBG5 deployment on EC2

The Compose PostgreSQL service and named volume remain the database of record. K3s Traefik handles application routing. Host Nginx terminates public TLS using the existing certificate and ACME configuration. The cluster does not bind public ports 80 and 443. `k3s.service` confines TCP 6443 to local and pod traffic by dropping requests arriving on the EC2 `ens5` interface.

## Pipeline and credentials

- `verify`, `integration`, and `package` are required before publishing. The image uses the tested JAR and is pushed to `dracoengine/simbg5` with the full commit as a tag. The publish artifact also records the image digest and the checksum of the Flyway inputs.
- The protected default branch permits a manual production deployment job. The feature branch can publish its own SHA tag when the already configured Docker Hub credentials are available to its pipeline. Keep deployment secrets protected.
- The production job consumes `SSH_PRIVATE_KEY` and `SSH_KNOWN_HOSTS` as protected GitLab file variables. Use a dedicated SSH key authorized for the release command and a pinned host key. Keep registry pull credentials in a restricted Kubernetes Secret if the image is private.
- Install `k3s/release.sh` as `/usr/local/sbin/simbg5-k3s-release` and `k3s/smoke.sh` as `/usr/local/sbin/simbg5-k3s-smoke`, root-owned and executable. The CI account should only receive permission to execute the release command. The host must have completed the first cutover before a CI release can run.

## First cutover

1. Verify the Compose PostgreSQL archive by restoring it in a disposable PostgreSQL instance. Record the archive's SHA-256 and leave the Compose data volume attached.
2. Start K3s with ServiceLB disabled. Match the control-plane interface configuration to the EC2 network before starting the unit. Wait for the node, CoreDNS and Traefik. Keep Traefik as an internal service.
3. Run `stage.sh` on EC2 as root with the exact `IMAGE_REF` from the publish job. The runtime script uses the Compose credentials and application URLs in memory to produce the Kubernetes Secret and ConfigMap. A selectorless ClusterIP service targets the existing Docker PostgreSQL address through an EndpointSlice. Refresh the endpoint with `runtime.py` if the PostgreSQL container gets a new address. A staging rollout leaves Flyway disabled and probes database readiness.
4. Run `preview-nginx.sh` to verify the loopback HTTPS listener on port 8443 using the existing certificate. Verify the candidate with the expected client roles and provider contracts before changing public traffic. Check that `/api/internal/anggaran` remains inaccessible via Traefik and Nginx.
5. Run `cutover.sh` with the exact `IMAGE_REF`, verified archive path and `MIGRATIONS_SHA`. It backs up Nginx, stops the Compose app before enabling Flyway in Kubernetes, validates the replacement, and checks that PostgreSQL kept its container and start time. Do not change the migration files during this first cutover. A failed critical check restores Nginx and the Compose app after the Kubernetes app has stopped.

Later releases use a `Recreate` deployment with one replica, an immutable image digest and an identical approved migration checksum. Review any migration change with a fresh backup and a compatible rollback before updating the approval. Verify the official Gateway and provider integrations separately from the loopback smoke test.
