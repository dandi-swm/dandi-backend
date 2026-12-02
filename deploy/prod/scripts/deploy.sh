#!/usr/bin/env bash
# 운영 서버에서 새 이미지로 API·Worker를 교체한다.
#   사용: sudo /opt/nyummy/scripts/deploy.sh <ECR 이미지 URI>
#
# 순서: 이미지 받기 → Worker 멈춤 → API 교체 → 헬스 체크 → Worker 시작.
# Worker를 먼저 멈추는 것은 2단계(API 블루/그린)에서 API 두 개를 겹쳐 띄울 메모리를 비우기 위해서다.
# 1단계에서는 API를 다시 만드는 수십 초 동안 요청이 끊긴다. 분석 작업은 DB 큐에 남아 Worker가 다시 뜨면 이어서 처리한다.
# 헬스 체크가 실패하면 직전 이미지로 되돌리고 실패로 끝난다.
set -euo pipefail

IMAGE_URI="${1:?Image URI is required}"

AWS_REGION="ap-northeast-2"
APP_DIR="/opt/nyummy"
HEALTH_URL="http://127.0.0.1:8080/actuator/health"
HEALTH_TIMEOUT_SECONDS=180

# 임의의 이미지 주소나 셸 인자가 들어오지 않도록 검증한다(deploy-dev.sh와 같은 형식).
if [[ ! "$IMAGE_URI" =~ ^[0-9]{12}\.dkr\.ecr\.ap-northeast-2\.amazonaws\.com/nyummy-backend:[A-Za-z0-9._-]{1,128}$ ]]; then
    echo "Invalid image URI: $IMAGE_URI" >&2
    exit 1
fi

cd "$APP_DIR"

compose() {
    docker compose --project-directory "$APP_DIR" -f "$APP_DIR/compose.yml" "$@"
}

wait_for_api() {
    local deadline=$((SECONDS + HEALTH_TIMEOUT_SECONDS))
    until curl -fsS --max-time 3 "$HEALTH_URL" >/dev/null 2>&1; do
        if (( SECONDS >= deadline )); then
            return 1
        fi
        sleep 3
    done
}

write_image_uri() {
    # compose 치환용 .env에는 이미지 주소만 둔다(비밀값은 .env.prod).
    printf 'IMAGE_URI=%s\n' "$1" > "$APP_DIR/.env"
}

PREVIOUS_IMAGE_URI=""
if [[ -f "$APP_DIR/.env" ]]; then
    PREVIOUS_IMAGE_URI="$(sed -n 's/^IMAGE_URI=//p' "$APP_DIR/.env")"
fi

REGISTRY="${IMAGE_URI%%/*}"
aws ecr get-login-password --region "$AWS_REGION" \
    | docker login --username AWS --password-stdin "$REGISTRY"

echo "Pulling: $IMAGE_URI"
docker pull "$IMAGE_URI"

echo "Stopping worker (waits for in-flight analyses)"
compose stop worker || true

write_image_uri "$IMAGE_URI"

# api·worker는 --no-deps로 다시 만들어 compose의 depends_on이 적용되지 않는다.
# 첫 배포나 서버 재부팅 뒤에도 Valkey가 먼저 떠 있도록 띄우고 healthy까지 기다린다(이미 떠 있으면 그대로 둔다).
echo "Ensuring valkey is up"
compose up -d --wait valkey

echo "Recreating api"
compose up -d --no-deps --force-recreate api

if ! wait_for_api; then
    echo "API health check failed: $HEALTH_URL" >&2
    compose logs --tail 100 api >&2 || true
    if [[ -n "$PREVIOUS_IMAGE_URI" && "$PREVIOUS_IMAGE_URI" != "$IMAGE_URI" ]]; then
        echo "Rolling back to: $PREVIOUS_IMAGE_URI" >&2
        write_image_uri "$PREVIOUS_IMAGE_URI"
        compose up -d --no-deps --force-recreate api worker
    fi
    exit 1
fi

# nginx가 새 api 컨테이너 주소를 바로 쓰게 한다(api.conf의 resolve에 더한 안전장치).
compose exec -T nginx nginx -s reload >/dev/null 2>&1 || true

echo "Starting worker"
compose up -d --no-deps --force-recreate worker

# 컨테이너가 쓰지 않고 72시간 지난 이미지를 지운다(디스크 30GB). 더 예전 이미지로 되돌릴 때는 ECR에서 다시 받는다.
docker image prune -af --filter "until=72h" >/dev/null || true

compose ps
echo "Deployed: $IMAGE_URI"
