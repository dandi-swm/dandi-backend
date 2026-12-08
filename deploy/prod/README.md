# 운영 서버 (EC2 1대)

새 AWS 계정(602224368718)의 EC2 `nyummy-prod-ec2` 한 대에서 API·Worker·Valkey·nginx를 Docker Compose로 띄운다.
DB는 RDS `nyummy-prod-mysql`, 사진은 S3 + CloudFront, 배치는 서버 cron이 맡는다.

| 파일 | 역할 |
|---|---|
| `compose.yml` | api-blue · api-green(블루/그린) · worker · valkey · nginx, 필요할 때만 admin · certbot |
| `nginx/api.conf` | 옛 ALB 규칙(`/api/*`, `/actuator/health`만, 나머지 404, HTTP→HTTPS) |
| `scripts/deploy.sh` | 이미지 교체(Worker 멈춤 → 쉬는 색에 새 API·헬스 체크 → nginx 전환 → 옛 색 멈춤 → Worker 시작) |
| `scripts/run-batch.sh` | cron이 부르는 내부 배치 호출, 실패 시 디스코드 알림 |
| `cron/nyummy` | 배치 5개(KST)와 인증서 갱신 |
| `alloy/config.alloy` | MySQL·Valkey·호스트·컨테이너 지표를 Grafana Cloud로 보내는 Alloy 설정 |
| `certbot/dns-wait-hook.sh` | 첫 인증서(DNS-01)를 받을 때 가비아 TXT 레코드가 생길 때까지 기다리는 훅 |
| `.env.prod.example` | 서버 `/opt/nyummy/.env.prod`에 넣을 키 목록 |

접속은 SSH 없이 Session Manager로 한다(보안 그룹은 80·443만 연다).

```bash
aws ssm start-session --target i-02ee7a298285249f2
```

## 1. 처음 한 번: 서버 준비

Session Manager 셸에서 root로 실행한다.

```bash
sudo -i

# Docker, Compose 플러그인, cron, git, tmux(오래 기다리는 작업을 세션이 끊겨도 유지), dig
dnf install -y docker cronie git tmux bind-utils
mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL -o /usr/local/lib/docker/cli-plugins/docker-compose \
  https://github.com/docker/compose/releases/download/v5.7.2/docker-compose-linux-aarch64
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
systemctl enable --now docker crond

# swap 2GB — 메모리가 튈 때 OOM으로 죽는 대신 잠깐 느려지게
dd if=/dev/zero of=/swapfile bs=1M count=2048
chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile swap swap defaults 0 0' >> /etc/fstab
echo 'vm.swappiness=10' > /etc/sysctl.d/99-swap.conf && sysctl --system
```

배포 파일을 받아 `/opt/nyummy`에 둔다(저장소는 공개).

```bash
git clone --depth 1 -b main https://github.com/dandi-swm/dandi-backend.git /opt/nyummy-src
mkdir -p /opt/nyummy/certbot/conf /opt/nyummy/certbot/www
cp -r /opt/nyummy-src/deploy/prod/{compose.yml,nginx,scripts,cron,alloy} /opt/nyummy/
chmod +x /opt/nyummy/scripts/*.sh
```

`nginx/upstream.conf`(nginx가 요청을 보낼 색)와 `active-color`(지금 요청을 받는 색)는 저장소에 없고 `deploy.sh`가 만든다.
그래서 설정을 다시 복사해도 지금 색이 덮어써지지 않는다.

cron은 여기서 켜지 않는다. 전환 전(리허설)에 켜면 운영 데이터 사본을 대상으로 실제 푸시가 나가 사용자에게 중복으로 간다.
다른 서버가 같은 배치를 돌리고 있으면 그쪽을 끈 직후 켠다(아래 "5. cron 켜기").

비밀값은 직접 넣는다. 키 목록은 `.env.prod.example`과 같다.

```bash
cp /opt/nyummy-src/deploy/prod/.env.prod.example /opt/nyummy/.env.prod
chmod 600 /opt/nyummy/.env.prod
vi /opt/nyummy/.env.prod
```

- `JWT_SECRET_KEY`·`JWT_ENCRYPTION_KEY`는 옛 운영과 같은 값이어야 한다. 다르면 전환 순간 모든 사용자가 로그아웃된다.
- 여러 줄 값(`APPLE_PRIVATE_KEY` 등)은 옛 Secrets Manager에 저장된 형태 그대로 한 줄로 넣는다.
- `GRAFANA_PROM_PASSWORD`는 옛 계정 SSM 파라미터 `/nyummy/prod/alloy/prometheus-password`의 값이다.

Alloy가 MySQL 지표를 읽을 계정을 새 RDS에 만든다. 비밀번호는 서버에서 만들어 화면에 내지 않고 `.env.prod`에 바로 적는다.
덤프·복원은 `nyummy`·`metabase` 스키마만 옮기므로 계정은 따라오지 않는다. 복원을 다시 해도 계정은 남는다.

```bash
cd /opt/nyummy
env_value() { sed -n "s/^$1=//p" .env.prod | head -n 1 | sed -e "s/^'\(.*\)'$/\1/"; }
EXPORTER_PW="$(openssl rand -hex 24)"
MYSQL_PWD="$(env_value MYSQL_PASSWORD)" docker run --rm -i -e MYSQL_PWD mysql:8.4 \
  mysql -h "$(env_value MYSQL_HOST)" -u dbadmin <<SQL
CREATE USER IF NOT EXISTS 'mysqld_exporter'@'%' IDENTIFIED BY '$EXPORTER_PW' WITH MAX_USER_CONNECTIONS 3;
ALTER USER 'mysqld_exporter'@'%' IDENTIFIED BY '$EXPORTER_PW';
GRANT PROCESS, REPLICATION CLIENT, SELECT ON *.* TO 'mysqld_exporter'@'%';
SQL
sed -i '/^MYSQL_EXPORTER_PASSWORD=/d' .env.prod && echo "MYSQL_EXPORTER_PASSWORD='$EXPORTER_PW'" >> .env.prod
unset EXPORTER_PW
```

## 2. 처음 한 번: api 인증서

nginx는 인증서가 있어야 뜬다. 아래 둘 중 하나로 처음 발급한다.
첫 배포 전에는 compose가 쓸 `IMAGE_URI`가 없으므로 처음 발급은 `docker run`으로 한다(갱신은 cron이 compose로 한다).

**A. 전환 전에 DNS-01로 발급 (리허설에서 HTTPS까지 확인 가능)** — 가비아에 TXT 레코드를 넣어야 한다.

가비아는 사람이 손으로 넣으므로, certbot을 백그라운드로 띄우고 `certbot/dns-wait-hook.sh`가 레코드를 기다리게 한다.
훅은 TXT 값을 `certbot/conf/acme-txt-value.txt`에 남기고, 가비아 네임서버에 값이 보이면(최대 48시간) 끝나 발급이 이어진다.
대화형(`-it`, Enter 대기)으로 돌리면 세션이 끊기거나 Enter가 잘못 들어갈 때 검증이 실패하므로 쓰지 않는다.
Let's Encrypt는 만료 안내 메일을 보내지 않으므로 메일 주소는 등록하지 않는다.

```bash
cp /opt/nyummy-src/deploy/prod/certbot/dns-wait-hook.sh /opt/nyummy/certbot/ && chmod 755 /opt/nyummy/certbot/dns-wait-hook.sh
docker run -d --name certbot-dns \
  -v /opt/nyummy/certbot/conf:/etc/letsencrypt \
  -v /opt/nyummy/certbot/dns-wait-hook.sh:/hook.sh:ro \
  certbot/certbot:v5.10.0 certonly --manual --preferred-challenges dns -d api.nyummy.co.kr \
  --agree-tos --register-unsafely-without-email --non-interactive --manual-auth-hook /hook.sh
cat /opt/nyummy/certbot/conf/acme-txt-value.txt   # 이 값을 가비아 _acme-challenge.api TXT로 넣는다
docker logs -f certbot-dns                          # "Successfully received certificate"가 나오면 끝
docker rm certbot-dns
```

이렇게 받은 인증서는 자동 갱신이 안 된다. 전환 뒤 api DNS가 이 서버를 가리키면 HTTP-01로 다시 받아 갱신 방식을 바꾼다.

```bash
cd /opt/nyummy
docker compose --profile certbot run --rm certbot certonly --webroot -w /var/www/certbot \
  -d api.nyummy.co.kr --force-renewal --non-interactive
docker compose exec -T nginx nginx -s reload
```

가비아에 넣은 `_acme-challenge.api` TXT 레코드는 발급이 끝나면 지워도 된다.

**B. 전환 때 HTTP-01로 발급** — DNS를 바꾼 직후 위 `--webroot` 명령으로 받는다. 그동안 nginx는 80만 열린 상태라 HTTPS가 1~2분 끊긴다.

갱신은 `cron/nyummy`가 하루 두 번 확인한다(`journalctl -t nyummy-certbot`). cron을 켜기 전에는 갱신도 돌지 않는다(첫 인증서는 90일 유효).

## 3. 배포

### GitHub Actions로 배포하기 (평소)

1. main에 머지하면 `build` 워크플로가 이미지를 올린다. 태그는 실행 화면의 Summary에 나온다.
2. Actions → `deploy-prod` → Run workflow(main) → 이미지 태그 입력 → `production` 환경 승인.
3. SSM 문서 `nyummy-deploy`가 서버의 `deploy.sh`를 부르고, 끝나면 health와 스모크 E2E를 확인한다.

- **되돌리기**: 같은 워크플로에 이전 태그를 넣는다. ECR은 최근 10개만 남기므로 그보다 오래된 이미지로는 되돌릴 수 없다.
- API는 블루/그린으로 바꾼다. 쉬는 색(`active-color`가 아닌 색)에 새 API를 띄우고, 헬스 체크를 통과하면 nginx가 그 색으로 요청을 보낸다. 옛 색은 10초 뒤 멈추고, 처리 중인 요청은 최대 60초 기다린다.
- 전환 전에 실패하면(헬스 체크, nginx 설정 오류, 중단) 새 API를 멈추고 직전 이미지로 Worker를 다시 띄운다. 요청은 계속 지금 색이 받는다.
- 전환 뒤 스모크가 실패하면 되돌리지 않고 실패로 끝나므로, 원인을 보고 사람이 정한다.
- 배포 뒤 서버에서 `docker compose ps`로 worker가 `Up`인지 본다. `Restarting`이면 `docker logs nyummy-worker`로 원인을 본다. worker는 배포 스크립트가 띄운 뒤 확인하지 않는다.
- 배포하는 동안 API는 끊기지 않지만 Worker가 1~2분 멈춘다(분석 작업은 DB 큐에 남는다). 배치가 옛 색에 걸리지 않게 매시 정각과 20:00·23:40·23:50은 피한다.
- 어드민이 떠 있으면 API 두 개를 겹쳐 띄울 메모리가 모자라 `deploy.sh`가 시작하지 않는다. 먼저 어드민을 끈다.
- 레포가 공개라 Actions 로그에 서버 로그를 남기지 않는다. 실패하면 Session Manager로 접속해 `docker compose logs`를 본다.
- 이미지 배포는 서버의 `compose.yml`·nginx·cron·스크립트를 바꾸지 않는다. 이 파일을 바꿨으면 서버에 따로 복사한다(1장).

### 서버에서 직접 배포하기 (Actions를 쓸 수 없을 때)

```bash
sudo /opt/nyummy/scripts/deploy.sh 602224368718.dkr.ecr.ap-northeast-2.amazonaws.com/nyummy-backend:<태그>
```

- 배포가 api를 바꾸기 전에 valkey가 떠 있는지 보고 없으면 먼저 띄운다(api는 `--no-deps`로 다시 만들어 의존을 따라 띄우지 않는다). 첫 배포는 직전 이미지가 없으므로 실패해도 되돌리지 않는다.
- nginx는 인증서가 준비되고 첫 배포로 `nginx/upstream.conf`가 생긴 뒤 처음 한 번 띄우고 설정을 검사한다. 이후 배포는 api·worker만 바꾸고 nginx는 다시 읽기만 한다.

  ```bash
  cd /opt/nyummy && docker compose up -d nginx && docker compose exec -T nginx nginx -t
  ```
- Alloy도 처음 한 번 띄운다. 배포(`deploy.sh`)는 api·worker만 바꾸므로 Alloy는 그대로 돈다.

  ```bash
  cd /opt/nyummy
  docker run --rm -v "$PWD/alloy:/cfg" grafana/alloy:v1.20.1 fmt /cfg/config.alloy >/dev/null && echo "문법 OK"
  docker compose up -d valkey alloy        # valkey는 루프백 6379를 열려고 다시 만들어진다
  curl -s 127.0.0.1:12345/-/ready           # "Alloy is ready."
  docker compose logs --tail 50 alloy | grep -i -E 'error|warn' || echo "오류 없음"
  ```

  설정을 바꾸면 파일을 고친 뒤 `docker compose restart alloy`로 다시 읽는다.

## 4. 운영

```bash
cd /opt/nyummy
docker compose ps
cat active-color                              # 지금 요청을 받는 색(blue·green)
docker compose logs -f --tail 100 "api-$(cat active-color)"
journalctl -t nyummy-batch --since today      # 배치 결과
/opt/nyummy/scripts/run-batch.sh meals/reminders "수동 실행"   # 배치를 손으로 돌릴 때
```

어드민은 쓸 때만 띄우고, 노트북에서 포트 포워딩으로 붙는다.

```bash
# 서버
cd /opt/nyummy && docker compose --profile admin up -d admin
# 노트북
aws ssm start-session --target i-02ee7a298285249f2 \
  --document-name AWS-StartPortForwardingSession --parameters portNumber=18080,localPortNumber=18080
# 다 쓰면 서버에서
docker compose --profile admin stop admin
```

### JVM 진단

앱 컨테이너(api-blue, api-green, worker, admin)에는 JDK가 들어 있어 `docker exec`로 jcmd를 쓴다. java는 컨테이너의 1번 프로세스다.
GC 로그(`gc.log`)와 JVM 오류 파일을 `/app/diag`에 쓰라는 옵션은 이미지(`Dockerfile`의 `ENTRYPOINT`)에 있고, 힙 설정(`JDK_JAVA_OPTIONS`)은 `compose.yml`에 있다. 로그 옵션을 바꾸면 이미지 배포로 나가고, 힙 설정을 바꾸면 `compose.yml`을 서버에 복사한다.
`compose.yml`이 서비스마다 따로 볼륨(`nyummy_diag-<서비스>`)을 `/app/diag`에 붙여서, 컨테이너를 새로 만들어도 파일이 남는다.
볼륨은 이 서버의 디스크에만 있다. 서버를 바꾸거나 볼륨을 지우면 GC 로그도 사라진다.

```bash
cd /opt/nyummy
C="nyummy-api-$(cat active-color)"                     # 요청을 받는 api. worker는 nyummy-worker, 어드민은 nyummy-admin

docker stats --no-stream "$C"                          # jcmd 전에 메모리 사용량과 한도(MEM USAGE / LIMIT)
docker exec "$C" jcmd 1 VM.flags                       # 적용된 JVM 옵션(힙 최대 MaxHeapSize, GC 종류, ErrorFile)
docker exec "$C" jcmd 1 VM.command_line                # 넘긴 옵션(JDK_JAVA_OPTIONS와 ENTRYPOINT)
docker exec "$C" jcmd 1 GC.heap_info                   # 힙 영역별 크기와 사용량
docker exec "$C" jcmd 1 GC.class_histogram | head -30  # 무엇이 힙을 차지하나(클래스별 개수와 바이트). 전체 GC를 한 번 일으킨다
docker exec "$C" jcmd 1 Thread.print > /tmp/threads.txt   # 스레드 상태
```

- jcmd는 한 번 띄울 때마다 컨테이너 메모리를 약 50~60MiB 더 쓰고 0.1초 안에 돌려준다(로컬 측정). 명령과 상관없이 jcmd를 띄우는 값이다.
- 그래서 먼저 `docker stats --no-stream`으로 한도까지 남은 양을 본다. 100MiB가 안 남았으면 치지 않는다. 한도를 넘어 죽는다면 jcmd가 아니라 앱이 죽는다.

GC 로그를 읽는다. 멈춘 컨테이너(쉬는 색 api)도 `docker cp`로 볼륨의 파일을 꺼낼 수 있다.

```bash
docker exec "$C" tail -f /app/diag/gc.log              # 떠 있는 컨테이너
docker exec "$C" ls -lt /app/diag                      # 최근에 쓴 파일부터
docker cp nyummy-api-green:/app/diag /tmp/diag-api-green   # 멈춘 색의 파일을 서버로 꺼낸다
docker system df -v | grep diag                        # 볼륨마다 쓰는 디스크
```

- 파일이 10MB를 넘을 때와 JVM이 다시 뜰 때(배포, 재시작) 지금 파일이 `gc.log.00`~`gc.log.19` 중 다음 번호로 넘어간다. 서비스마다 `gc.log`까지 10MB 파일 21개(약 210MB, 네 서비스면 약 840MB)까지이고 그 뒤로는 가장 오래된 번호를 덮어쓰므로, 번호는 시간 순서가 아니다.
- 다시 뜰 때마다 번호 하나를 쓰므로, 재시작이 되풀이되면 최근 21번 띄운 것까지 남고 그 앞의 기록은 덮인다.
- `/app/diag`에 `gc.log`를 열 수 없으면 JVM이 뜨지 않고 `Error opening log file '/app/diag/gc.log'`로 죽는다(볼륨을 읽기 전용으로 붙여 확인).

JVM 오류 파일은 JVM이 치명 오류(SIGSEGV 같은)로 스스로 죽을 때 생긴다.

- 이름은 늘 `/app/diag/hs_err_1.log`다(java의 pid가 늘 1이다). 치명 오류가 다시 나면 앞의 파일을 덮어쓰므로, 생겼으면 바로 서버로 꺼낸다.
- 컨테이너가 메모리 한도로 죽을 때(커널이 죽인다)와 Java 힙 부족 오류(`OutOfMemoryError`)로는 오류 파일이 생기지 않는다. 이때는 GC 로그가 죽기 전에 쓴 줄까지 남는다.

일정 시간 기록(JFR)과 힙 덤프는 `/app/diag`에 떠서 서버로 꺼낸다.

```bash
df -h /                                                # 디스크에 힙 최대보다 넉넉히 남았나
docker stats --no-stream "$C"                          # 메모리가 한도의 80% 아래인가
docker exec "$C" jcmd 1 JFR.start name=diag duration=60s filename=/app/diag/recording.jfr   # 60초 뒤 파일이 생긴다
docker exec "$C" jcmd 1 JFR.check                      # 돌고 있는 기록
docker exec "$C" jcmd 1 GC.heap_dump /app/diag/heap.hprof

docker cp "$C":/app/diag/recording.jfr /tmp/           # 서버로 꺼낸다
docker cp "$C":/app/diag/heap.hprof /tmp/
docker exec "$C" rm /app/diag/recording.jfr /app/diag/heap.hprof   # 꺼낸 뒤 컨테이너의 것을 지운다
rm /tmp/recording.jfr /tmp/heap.hprof                  # 다 본 뒤 서버의 것도 지운다
```

- api의 힙은 요청을 받는 색에서만 볼 수 있다. 쉬는 색은 평소 멈춰 있고, 띄우면 다른 JVM이라 보려던 힙이 아니다.
- 힙 덤프와 `GC.class_histogram`은 전체 GC를 일으켜 뜨는 동안 요청이 멈춘다(로컬에서 힙 139MB에 0.4초, 힙이 크면 더 길다). 요청이 적을 때 뜬다.
- 뜨기 전에 디스크와 함께 메모리가 한도의 80% 아래인지 본다. 힙 덤프는 힙 사용량만큼 또는 그보다 큰 파일이 생기고(로컬에서 힙 139MB에 257MB 파일), 힙 최대는 api 약 1GB, worker 약 1.25GB다.
- 힙 덤프에는 사용자 데이터와 토큰이 그대로 들어 있다. 비밀값처럼 다루고 다 본 뒤 지운다.

## 5. cron 켜기

서버를 옮길 때는 이전 서버의 배치를 끈 직후에 켠다. 둘이 겹치면 리마인더·리텐션 푸시가 두 번 나간다.

```bash
cp /opt/nyummy/cron/nyummy /etc/cron.d/nyummy && chmod 644 /etc/cron.d/nyummy
systemctl reload crond
```
