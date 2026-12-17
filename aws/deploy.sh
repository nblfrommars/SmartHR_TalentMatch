#!/usr/bin/env bash
# Chạy trên EC2 (qua AWS SSM, quyền root): kéo image mới từ ECR và khởi động lại service ứng dụng.
set -euo pipefail
cd "$(dirname "$0")/.."
source aws/release-inputs.sh

set -a; . ./.env.aws; set +a
release_sha="${1:?Usage: bash aws/deploy.sh <release-sha> [--selective]}"
mode="${2:-}"
if [[ "$#" -gt 2 || ( -n "$mode" && "$mode" != --selective ) ]]; then
  echo "Usage: bash aws/deploy.sh <release-sha> [--selective]" >&2
  exit 1
fi

if [[ ! "$release_sha" =~ ^[0-9a-f]{40}$ ]] ||
   [[ "$(sudo -u ubuntu git rev-parse HEAD)" != "$release_sha" ]]; then
  echo "Release SHA does not match the checked-out commit or is invalid." >&2
  exit 1
fi

export IMAGE_TAG="$release_sha"
export COMPOSE_FILE=docker-compose.aws.yml:docker-compose.apps.yml
dc() { docker compose --env-file .env.aws "$@"; }

apps=(job-service user-service api-gateway ai-matching notification-service frontend)
state_dir=/var/lib/smarthr
last_release="$state_dir/deployed-sha"
pending_release="$state_dir/deploy-in-progress"
mkdir -p "$state_dir"
exec 9>"$state_dir/deploy.lock"
flock -n 9

deployed_sha=
if [[ -f "$last_release" ]]; then
  read -r deployed_sha < "$last_release" || deployed_sha=
fi

full_deploy=true
selected_apps=("${apps[@]}")
if [[ "$mode" == --selective ]]; then
  if [[ -f "$pending_release" ]] ||
     [[ ! "$deployed_sha" =~ ^[0-9a-f]{40}$ ]] ||
     [[ "${OLD_COMMIT:-}" != "$deployed_sha" ]] ||
     [[ "${REUSE_BASE_SHA:-$deployed_sha}" != "$deployed_sha" ]] ||
     ! sudo -u ubuntu git cat-file -e "$deployed_sha^{commit}"; then
    echo "Full deploy: no confirmed baseline or previous deploy did not finish."
  elif ! sudo -u ubuntu git diff --quiet "$deployed_sha" "$release_sha" -- \
    docker-compose.aws.yml docker-compose.apps.yml .env.aws.example aws docker keycloak postgres .github/workflows/deploy.yml; then
    echo "Full deploy: deployment or infrastructure files changed."
  else
    running_services=$(dc ps --status running --services)
    full_deploy=false
    selected_apps=()
    for app in "${apps[@]}"; do
      if ! grep -Fxq "$app" <<< "$running_services"; then
        echo "Full deploy: $app is not running."
        full_deploy=true
        selected_apps=("${apps[@]}")
        break
      fi

      if app_image_changed "$app" "$deployed_sha" "$release_sha" sudo -u ubuntu; then
        selected_apps+=("$app")
      else
        status=$?
        if [[ "$status" -ne 1 ]]; then exit "$status"; fi
      fi
    done
  fi
fi

if [[ "${REQUIRE_SELECTIVE:-}" == true && "$full_deploy" == true ]]; then
  echo "Automatic rollout stopped. Use mode=deploy for a full deployment." >&2
  exit 1
fi

printf '%s\n' "$release_sha" > "$pending_release"
if (( ${#selected_apps[@]} )); then
  /snap/bin/aws ecr get-login-password --region ap-southeast-2 \
    | docker login --username AWS --password-stdin "$ECR_REGISTRY"
  echo "Updating: ${selected_apps[*]}"
  dc pull "${selected_apps[@]}"
  if [[ "$full_deploy" == true ]]; then
    dc up -d --wait --wait-timeout 180 qdrant "${selected_apps[@]}"
  else
    dc up -d --no-deps --wait --wait-timeout 180 "${selected_apps[@]}"
  fi
else
  echo "No application containers need an update."
fi

# Caddyfile là bind mount 1 file: đổi nội dung (git tạo file mới) thì phải tạo lại container
caddy_base="${deployed_sha:-${OLD_COMMIT:-}}"
if [[ -n "$caddy_base" ]] && ! sudo -u ubuntu git diff --quiet "$caddy_base" "$release_sha" -- aws/Caddyfile; then
  echo "Caddyfile đã đổi: tạo lại caddy"
  dc up -d --force-recreate caddy
fi

docker image prune -f >/dev/null
dc ps
printf '%s\n' "$release_sha" > "$last_release.tmp"
mv -f "$last_release.tmp" "$last_release"
rm -f "$pending_release"
