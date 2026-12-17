#!/usr/bin/env bash
# Keep the build and the EC2 rollout on the same definition of an image change.
app_image_changed() {
  local app="$1" base="$2" release="$3"
  shift 3
  local -a paths
  case "$app" in
    job-service|api-gateway)
      paths=("backend/$app" backend/Dockerfile backend/Dockerfile.gateway)
      ;;
    user-service)
      paths=(backend/user-cv backend/Dockerfile)
      ;;
    *)
      paths=("$app")
      ;;
  esac
  # Maven loads all module POMs before selecting the modules to build.
  case "$app" in
    job-service|api-gateway|user-service)
      paths+=(backend/common-lib backend/pom.xml backend/.dockerignore
        backend/job-service/pom.xml backend/user-cv/pom.xml backend/api-gateway/pom.xml)
      ;;
  esac
  local status=0
  "$@" git diff --quiet "$base" "$release" -- "${paths[@]}" || status=$?
  case "$status" in
    0) return 1 ;;
    1) return 0 ;;
    *) return "$status" ;;
  esac
}

ecr_image_digest() {
  local response
  if response=$(aws ecr describe-images --repository-name "smarthr/$1" \
    --image-ids "imageTag=$2" --query 'imageDetails[0].imageDigest' --output text 2>&1); then
    if [[ "$response" =~ ^sha256:[0-9a-f]{64}$ ]]; then
      printf '%s\n' "$response"
    else
      echo "Invalid ECR digest for $1:$2" >&2
      return 2
    fi
  elif [[ "$response" == *'(ImageNotFoundException)'* ]]; then
    return 1
  else
    printf '%s\n' "$response" >&2
    return 2
  fi
}
