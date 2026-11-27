#!/bin/bash
# iOS 넘침 매트릭스 전체(계획서 .claude/plans/redesign-v1.md 6-4) — 조건 × 화면마다 overflow-ios.sh 를 돌린다.
# 사용: tools/redesign/overflow-matrix-ios.sh <저장 폴더> [조건 …]   (조건 생략 시 전부)
#   조건: c1_max c2_vi c2_hi c2_id c3_xxxl c4_vi_max_xxxl c5_se c6_ja_xxxl c7_ja_ax5
#   결과: <폴더>/<조건>/<화면>.png·-sN.png·.json·.check.txt, <폴더>/<조건>/summary.txt
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$1"; shift
CONDS=("$@"); (( ${#CONDS[@]} )) || CONDS=(c1_max c2_vi c2_hi c2_id c3_xxxl c4_vi_max_xxxl c5_se c6_ja_xxxl)
SE=E363A2CC-7EE9-4011-A36E-851525ED7F36
# 기본 기기(390×844). 그 시뮬이 멈췄을 때 같은 기종의 다른 시뮬로 돌리려면 IOS_DEVICE=<udid>
DEV=${IOS_DEVICE:-FAA29B9B-2A44-4219-BF47-EDF1E249E5EE}
XXXL=extra-extra-extra-large
AX5=accessibility-extra-extra-extra-large

for cond in "${CONDS[@]}"; do
  case "$cond" in
    c1_max) base=(--seed max --lang ko --device $DEV) ;;
    c2_vi) base=(--seed v1 --lang vi --device $DEV) ;;
    c2_hi) base=(--seed v1 --lang hi --device $DEV) ;;
    c2_id) base=(--seed v1 --lang id --device $DEV) ;;
    c3_xxxl) base=(--seed v1 --lang ko --size $XXXL --device $DEV) ;;
    c4_vi_max_xxxl) base=(--seed max --lang vi --size $XXXL --device $DEV) ;;
    c5_se) base=(--seed max --lang ko --device $SE) ;;
    c6_ja_xxxl) base=(--seed max --lang ja --size $XXXL --device $DEV) ;;
    c7_ja_ax5) base=(--seed max --lang ja --size $AX5 --device $DEV) ;;
    *) echo "모르는 조건: $cond" >&2; exit 2 ;;
  esac
  dir="$OUT/$cond"; mkdir -p "$dir"; : > "$dir/summary.txt"
  run() {   # run <화면 이름> [옵션…]
    local name="$1"; shift
    "$ROOT/tools/redesign/overflow-ios.sh" "$dir" "$name" "${base[@]}" --theme light --wait 4 "$@" >> "$dir/summary.txt"
  }
  run home --screen home GUGU_PREMIUM=1
  run map --screen map GUGU_PREMIUM=1
  run island-5 --screen island:5 GUGU_PREMIUM=1
  run island-19 --screen island:19 GUGU_PREMIUM=1
  run island-mixed --screen island:mixed GUGU_PREMIUM=1
  run sky --screen sky GUGU_PREMIUM=1
  run table-19 --screen island:19 GUGU_PREMIUM=1 --tap-help "구구단 표를 보고 소리로 외워요"
  run treasure --screen treasure GUGU_PREMIUM=1
  run gate --screen gate GUGU_PREMIUM=1 --no-scroll --modal
  run locked --screen locked:missing GUGU_PREMIUM=0 --no-scroll --modal
  run report --screen report GUGU_PREMIUM=1
  run settings --screen settings GUGU_PREMIUM=1
  run trialend GUGU_GAME=stairs GUGU_STAIRS_ORDER=sequential GUGU_STAIRS_AUTOPLAY=10 GUGU_PREMIUM=0 --wait 18 --no-scroll --modal
  echo "== $cond 끝: $(grep -c '^통과' "$dir/summary.txt") 통과 / $(grep -c '^실패' "$dir/summary.txt") 실패"
done
