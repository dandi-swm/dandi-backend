#!/usr/bin/env bash
# cron이 내부 배치 API를 호출한다. Jenkins 배치 잡(jenkins/batch/*.Jenkinsfile)을 옮긴 것이다.
#   사용: run-batch.sh <배치 경로> <설명>
#   예:   run-batch.sh meals/reminders "식사 리마인드 푸시"
#
# - 서버 안에서 지금 요청을 받는 색의 API 컨테이너를 바로 부른다. nginx·인터넷을 거치지 않는다.
# - 같은 배치가 겹쳐 돌지 않게 배치별로 잠근다(Jenkins disableConcurrentBuilds).
# - 호출 방식(재시도·타임아웃)은 scripts/trigger-batch.sh와 같고, 실패하면 디스코드로 알린다.
# - reports/reconciliation은 응답의 mismatchCount가 0이 아니면 실패로 본다(trigger-report-reconciliation.sh).
set -uo pipefail

BATCH_PATH="${1:?Batch path is required (e.g. meals/reminders)}"
BATCH_DESCRIPTION="${2:-$BATCH_PATH}"

ENV_FILE="/opt/nyummy/.env.prod"
ACTIVE_COLOR_FILE="/opt/nyummy/active-color"
LOCK_FILE="/run/lock/nyummy-batch-${BATCH_PATH//\//-}.lock"

if [[ ! "$BATCH_PATH" =~ ^[a-z-]+/[a-z-]+$ ]]; then
    echo "Invalid batch path: $BATCH_PATH" >&2
    exit 1
fi

# .env.prod를 source하지 않고 필요한 키만 읽는다(값에 공백·특수문자가 있어도 안전하게).
read_env() {
    sed -n "s/^$1=//p" "$ENV_FILE" | head -n 1 | sed -e 's/^"\(.*\)"$/\1/' -e "s/^'\(.*\)'$/\1/"
}

BATCH_SECRET="$(read_env NYUMMY_BATCH_SECRET)"
DISCORD_WEBHOOK_URL="$(read_env DISCORD_WEBHOOK_URL)"

notify_failure() {
    local detail="$1"
    [[ -z "$DISCORD_WEBHOOK_URL" ]] && return 0
    local payload
    payload=$(python3 -c 'import json,sys; print(json.dumps({"username":"Nyummy Batch","embeds":[{"title":"🚨 [배치 실패] "+sys.argv[1],"description":sys.argv[2]+" 배치 호출에 실패했습니다.\n서버 상태 및 로그를 점검하세요.\n\n"+sys.argv[3][:1500],"color":15158332,"footer":{"text":"Nyummy PROD (EC2 cron)"}}]}))' \
        "$BATCH_PATH" "$BATCH_DESCRIPTION" "$detail")
    curl -sS --max-time 10 -X POST "$DISCORD_WEBHOOK_URL" -H "Content-Type: application/json" -d "$payload" >/dev/null || true
}

exec 9>"$LOCK_FILE"
if ! flock -n 9; then
    echo "Already running: $BATCH_PATH"
    exit 0
fi

# compose.yml의 포트와 같다(deploy.sh도 함께 고친다).
ACTIVE_COLOR="$(cat "$ACTIVE_COLOR_FILE" 2>/dev/null)"
case "$ACTIVE_COLOR" in
    blue) ACTIVE_PORT=8081 ;;
    green) ACTIVE_PORT=8082 ;;
    *)
        echo "Invalid active color: $ACTIVE_COLOR" >&2
        notify_failure "지금 요청을 받는 색을 알 수 없습니다: $ACTIVE_COLOR"
        exit 1
        ;;
esac
TARGET_URL="http://127.0.0.1:${ACTIVE_PORT}/api/v1/internal/batch/${BATCH_PATH}"

echo "Triggering batch: $BATCH_PATH (api-$ACTIVE_COLOR)"
RESPONSE=$(curl -f -sS -X POST "$TARGET_URL" \
    -H "X-Internal-Batch-Key: $BATCH_SECRET" \
    --max-time 150 --retry 2 --retry-delay 30 --retry-all-errors 2>&1)
STATUS=$?

if (( STATUS != 0 )); then
    echo "Batch call failed: $RESPONSE" >&2
    notify_failure "curl exit $STATUS: $RESPONSE"
    exit 1
fi

if [[ "$BATCH_PATH" == "reports/reconciliation" ]] && ! grep -Eq '"mismatchCount":0[,}]' <<<"$RESPONSE"; then
    echo "Report mismatches found: $RESPONSE" >&2
    notify_failure "리포트 불일치: $RESPONSE"
    exit 1
fi

echo "Batch done: $BATCH_PATH"
