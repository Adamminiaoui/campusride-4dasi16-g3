#!/usr/bin/env sh
# Construit puis publie les images sur Docker Hub (1.0.0 et latest). Faire "docker login" avant.
# Usage : scripts/push-images.sh <utilisateur-dockerhub> [version]
set -eu
user="${1:?Usage : scripts/push-images.sh <utilisateur-dockerhub> [version]}"
tag="${2:-1.0.0}"
cd "$(dirname "$0")/../Backend"
DOCKERHUB_USER="$user" TAG="$tag" COMPOSE_PROFILES=full docker compose build
for s in eureka-server gateway-service user-service vehicle-driver-service ride-service booking-service \
         payment-service review-service recommendation-service frontend; do
  docker tag "$user/campusride-$s:$tag" "$user/campusride-$s:latest"
  docker push "$user/campusride-$s:$tag"
  docker push "$user/campusride-$s:latest"
done
