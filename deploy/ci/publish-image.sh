#!/usr/bin/env sh
set -eu

image="dracoengine/simbg5:$CI_COMMIT_SHA"
username=${DOCKERHUB_USERNAME:-${DOCKER_HUB_USERNAME:-${DOCKER_USERNAME:-dracoengine}}}
token=${DOCKERHUB_TOKEN:-${DOCKER_HUB_TOKEN:-${DOCKERHUB_PASSWORD:-${DOCKER_HUB_PASSWORD:-${DOCKER_PASSWORD:-}}}}}
: "${token:?Configure DOCKER_PASSWORD or a supported Docker Hub token variable}"
docker version --format 'Docker daemon {{.Server.Version}}'
printf '%s' "$token" | docker login --username "$username" --password-stdin
trap 'docker logout >/dev/null 2>&1 || true' EXIT

mkdir -p build/image-context
cp build/libs/simbg5.jar build/image-context/app.jar
cp deploy/k3s/Dockerfile build/image-context/Dockerfile
docker build --pull --build-arg "REVISION=$CI_COMMIT_SHA" --tag "$image" build/image-context
docker push "$image"
digest=$(docker image inspect "$image" --format '{{index .RepoDigests 0}}')
digest=${digest##*@}
printf '%s\n' "$digest" | grep -Eq '^sha256:[0-9a-f]{64}$'
migrations=$(find src/main/resources/db/migration -type f | LC_ALL=C sort | xargs sha256sum | sha256sum)
printf 'IMAGE_REF=%s@%s\nMIGRATIONS_SHA=%s\n' "$image" "$digest" "${migrations%% *}" > release.env
