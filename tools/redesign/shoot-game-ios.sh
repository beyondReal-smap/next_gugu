#!/bin/bash
# 게임 판 캡처(iOS U11b G1) — 계단·몬스터를 순서대로 + 자동 정답 N번으로 띄우고 글꼴 크기·언어를 바꿔 찍는다.
# 사용: tools/redesign/shoot-game-ios.sh <저장 폴더> <이름> <stairs|monster> <lang> <content_size> [자동 정답 수=2] [기다림 초=5] [udid]
#   content_size: large(기본)·extra-extra-extra-large·accessibility-extra-extra-extra-large 등(simctl ui content_size 값)
# 끝나면 글꼴 크기를 large 로 되돌린다.
set -euo pipefail
OUT="$1"; NAME="$2"; GAME="$3"; LANG_="$4"; SIZE="$5"; AUTO="${6:-2}"; WAIT="${7:-5}"
UDID="${8:-FAA29B9B-2A44-4219-BF47-EDF1E249E5EE}"
BUNDLE=site.smap.gugudan
mkdir -p "$OUT"
UPPER="$(echo "$GAME" | tr '[:lower:]' '[:upper:]')"
xcrun simctl terminate "$UDID" "$BUNDLE" 2>/dev/null || true
xcrun simctl ui "$UDID" content_size "$SIZE"
export SIMCTL_CHILD_GUGU_GAME="$GAME" SIMCTL_CHILD_GUGU_PREMIUM=1
export "SIMCTL_CHILD_GUGU_${UPPER}_ORDER=sequential" "SIMCTL_CHILD_GUGU_${UPPER}_AUTOPLAY=$AUTO"
xcrun simctl launch "$UDID" "$BUNDLE" -AppleLanguages "($LANG_)" >/dev/null
sleep "$WAIT"
xcrun simctl io "$UDID" screenshot "$OUT/$NAME.png" >/dev/null 2>&1
xcrun simctl ui "$UDID" content_size large
echo "$OUT/$NAME.png"
