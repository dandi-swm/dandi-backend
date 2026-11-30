#!/bin/sh
# certbot --manual-auth-hook (DNS-01).
# TXT 값을 /etc/letsencrypt/acme-txt-value.txt에 남기고, 가비아 네임서버에 레코드가 보일 때까지 기다린다(최대 48시간).
# 가비아는 팀원이 손으로 넣으므로, 사람이 Enter를 누를 필요 없이 certbot이 백그라운드에서 기다리게 한다.
set -eu
NAME="_acme-challenge.${CERTBOT_DOMAIN}"
printf '%s\n' "$CERTBOT_VALIDATION" > /etc/letsencrypt/acme-txt-value.txt
apk add --no-cache bind-tools >/dev/null
NS=$(dig +short NS nyummy.co.kr | head -n1)
i=0
while [ "$i" -lt 2880 ]; do
  if dig +short TXT "$NAME" @"$NS" | tr -d '"' | grep -qxF "$CERTBOT_VALIDATION"; then echo "TXT found on $NS"; sleep 60; exit 0; fi
  i=$((i+1)); sleep 60
done
echo "TXT not found within 48h"; exit 1
