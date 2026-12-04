#!/usr/bin/env bash
# 운영 서버에서 새 이미지로 API(블루/그린)·Worker를 교체한다.
#   사용: sudo /opt/nyummy/scripts/deploy.sh <ECR 이미지 URI>
#
# 순서: 이미지 받기 → Worker 멈춤 → 쉬는 색에 새 API 띄움 → 헬스 체크 → nginx 전환 → 옛 API 멈춤 → Worker 시작.
# Worker를 먼저 멈추는 것은 API 두 개를 겹쳐 띄울 메모리를 비우기 위해서다. 분석 작업은 DB 큐에 남아 이어서 처리한다.
# 전환 전에 실패하면 새 API를 멈추고 직전 이미지로 Worker를 다시 띄운다. 요청은 계속 지금 색이 받는다.
# 전환 뒤에 실패하면 되돌리지 않는다. 요청은 새 색이 받고 있다.
set -euo pipefail

IMAGE_URI="${1:?Image URI is required}"

AWS_REGION="ap-northeast-2"
APP_DIR="/opt/nyummy"
ACTIVE_COLOR_FILE="$APP_DIR/active-color"
UPSTREAM_FILE="$APP_DIR/nginx/upstream.conf"
LOCK_FILE="/run/lock/nyummy-deploy.lock"
HEALTH_TIMEOUT_SECONDS=180
# nginx의 옛 worker와 막 시작한 배치가 옛 색에 보낸 요청이 도착할 시간. 처리 중인 요청은 그 뒤 stop_grace_period 동안 기다린다.
DRAIN_SECONDS=10

# 임의의 이미지 주소나 셸 인자가 들어오지 않도록 검증한다(deploy-dev.sh와 같은 형식).
if [[ ! "$IMAGE_URI" =~ ^[0-9]{12}\.dkr\.ecr\.ap-northeast-2\.amazonaws\.com/nyummy-backend:[A-Za-z0-9._-]{1,128}$ ]]; then
    echo "Invalid image URI: $IMAGE_URI" >&2
    exit 1
fi

cd "$APP_DIR"

# 두 배포가 겹치면 서로 지금 요청을 받는 색을 다시 만들 수 있다.
exec 9>"$LOCK_FILE"
if ! flock -n 9; then
    echo "Another deployment is running" >&2
    exit 1
fi

compose() {
    docker compose --project-directory "$APP_DIR" -f "$APP_DIR/compose.yml" "$@"
}

is_running() {
    [[ -n "$(docker ps -q --filter "name=^nyummy-$1\$")" ]]
}

# compose.yml의 포트와 같다(run-batch.sh도 함께 고친다).
get_port() {
    case "$1" in
        blue) echo 8081 ;;
        green) echo 8082 ;;
    esac
}

wait_for_api() {
    local health_url="http://127.0.0.1:$(get_port "$1")/actuator/health"
    local deadline=$((SECONDS + HEALTH_TIMEOUT_SECONDS))
    until curl -fsS --max-time 3 "$health_url" >/dev/null 2>&1; do
        if (( SECONDS >= deadline )); then
            echo "API health check failed: $health_url" >&2
            return 1
        fi
        sleep 3
    done
}

write_image_uri() {
    # compose 치환용 .env에는 이미지 주소만 둔다(비밀값은 .env.prod).
    printf 'IMAGE_URI=%s\n' "$1" > "$APP_DIR/.env"
}

write_upstream() {
    cat > "$UPSTREAM_FILE.tmp" <<CONF
# scripts/deploy.sh가 쓴다. 손으로 고치지 않는다.
upstream nyummy_api {
    zone nyummy_api 64k;
    server api-$1:8080 resolve;
    keepalive 16;
}
CONF
    mv "$UPSTREAM_FILE.tmp" "$UPSTREAM_FILE"
}

switch_traffic() {
    write_upstream "$1"
    # 서버를 처음 준비할 때는 인증서가 없어 nginx가 아직 없을 수 있다.
    if ! is_running nginx; then
        echo "nginx is not running. It will use api-$1 when started"
        return 0
    fi
    compose exec -T nginx nginx -t && compose exec -T nginx nginx -s reload
}

ACTIVE_COLOR=""
if [[ -f "$ACTIVE_COLOR_FILE" ]]; then
    ACTIVE_COLOR="$(<"$ACTIVE_COLOR_FILE")"
fi
case "$ACTIVE_COLOR" in
    blue) IDLE_COLOR="green" ;;
    green | "") IDLE_COLOR="blue" ;;
    *)
        echo "Invalid active color: $ACTIVE_COLOR" >&2
        exit 1
        ;;
esac

# 어드민까지 떠 있으면 API 두 개를 겹쳐 띄울 메모리가 모자란다. 쓰는 중일 수 있어 대신 끄지 않고 멈춘다.
if is_running admin; then
    echo "Admin is running. Stop it first: docker compose --profile admin stop admin" >&2
    exit 1
fi

PREVIOUS_IMAGE_URI=""
if [[ -f "$APP_DIR/.env" ]]; then
    PREVIOUS_IMAGE_URI="$(sed -n 's/^IMAGE_URI=//p' "$APP_DIR/.env")"
fi

REGISTRY="${IMAGE_URI%%/*}"
aws ecr get-login-password --region "$AWS_REGION" \
    | docker login --username AWS --password-stdin "$REGISTRY"

echo "Pulling: $IMAGE_URI"
docker pull "$IMAGE_URI"

IS_SWITCHED=false

# 전환 전에 어디서 실패하든 배포 전 상태로 되돌린다.
rollback_before_switch() {
    local status=$?
    if (( status == 0 )) || [[ "$IS_SWITCHED" == true ]]; then
        return
    fi
    set +e
    echo "Deployment failed before switching. Keeping: ${ACTIVE_COLOR:-none}" >&2
    compose logs --tail 100 "api-$IDLE_COLOR" >&2
    # 새 API를 멈추기 전에 nginx부터 지금 색으로 돌린다(reload와 기록 사이에서 실패했을 수 있다).
    if [[ -n "$ACTIVE_COLOR" ]]; then
        switch_traffic "$ACTIVE_COLOR"
    else
        rm -f "$UPSTREAM_FILE"
    fi
    compose stop "api-$IDLE_COLOR"
    if [[ -n "$PREVIOUS_IMAGE_URI" ]]; then
        write_image_uri "$PREVIOUS_IMAGE_URI"
        compose up -d --no-deps worker
    fi
}
trap rollback_before_switch EXIT

echo "Stopping worker (waits for in-flight analyses)"
compose stop worker || true

write_image_uri "$IMAGE_URI"

# api·worker는 --no-deps로 다시 만들어 compose의 depends_on이 적용되지 않는다.
# 첫 배포나 서버 재부팅 뒤에도 Valkey가 먼저 떠 있도록 띄우고 healthy까지 기다린다(이미 떠 있으면 그대로 둔다).
echo "Ensuring valkey is up"
compose up -d --wait valkey

echo "Starting api-$IDLE_COLOR (active: ${ACTIVE_COLOR:-none})"
compose up -d --no-deps --force-recreate "api-$IDLE_COLOR"
wait_for_api "$IDLE_COLOR"

echo "Switching traffic to api-$IDLE_COLOR"
switch_traffic "$IDLE_COLOR"
printf '%s\n' "$IDLE_COLOR" > "$ACTIVE_COLOR_FILE"
IS_SWITCHED=true

if [[ -n "$ACTIVE_COLOR" ]]; then
    echo "Stopping api-$ACTIVE_COLOR (waits for in-flight requests)"
    sleep "$DRAIN_SECONDS"
    compose stop "api-$ACTIVE_COLOR"
fi

echo "Starting worker"
compose up -d --no-deps --force-recreate worker

# 컨테이너가 쓰지 않고 72시간 지난 이미지를 지운다(디스크 30GB). 더 예전 이미지로 되돌릴 때는 ECR에서 다시 받는다.
docker image prune -af --filter "until=72h" >/dev/null || true

compose ps
echo "Deployed: $IMAGE_URI (api-$IDLE_COLOR)"
