#!/bin/bash
# 스토어 스크린샷 원본 촬영(Android, 재디자인 V1) — 디버그 APK 가 설치된 에뮬에서 장면 9개를 찍는다.
# 사용: capture-android.sh <serial> <ko|en|ja> <저장 폴더> [장면…]
#   장면: home map stairs monster island table wardrobe treasure report (기본 전부)
# 데모 상태는 iOS(capture-ios.sh)와 같다 — --seed v1 + 프리미엄 + 왕관 장신구.
# 상태바는 미리 데모 모드로 고정해 둔다(com.android.systemui.demo — 9:41, 배터리 100).
# shoot.sh 가 모르는 훅(게임·자동 풀기·순서)은 여기서 debug.gugu.* 속성으로 넣고, 장면마다 빈 값으로 되돌린다.
set -uo pipefail
DEV="$1"; L="$2"; OUT="$3"; shift 3
SCENES=("$@"); (( ${#SCENES[@]} )) || SCENES=(home map stairs monster island table wardrobe treasure report)
ROOT=/Users/genie/SmapSource/gugu-games
SH="$ROOT/tools/redesign/shoot.sh"
ADB=(${ADB:-$HOME/Library/Android/sdk/platform-tools/adb} -s "$DEV")
WORK="${TMPDIR:-/tmp}/gugu-store-android-$DEV-$L"
mkdir -p "$OUT" "$WORK"
BASE=(--seed v1 GUGU_PREMIUM=1 GUGU_PLAY_EQUIP=crown)
XW="${XW:-0}"   # 추가 대기(초) — 태블릿처럼 앱 시작이 느리면 시작 화면이 찍힌다(XW=4 로 다시)
EXTRA=(game stairs_order stairs_autoplay monster_order monster_autoplay)
RES="$ROOT/native-android/app/src/main/res"

str() {   # str <이름> — 그 언어 strings.xml 문구(&amp; 등은 풀어서)
  local dir=values; [[ "$L" != en ]] && dir="values-$L"
  /usr/bin/python3 - "$RES/$dir/strings.xml" "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
path, name = sys.argv[1:3]
node = next(e for e in ET.parse(path).getroot() if e.get("name") == name)
print("".join(node.itertext()))
PY
}
props() {   # props game=stairs stairs_autoplay=4 … — 나머지 EXTRA 는 빈 값
  local p v kv
  for p in "${EXTRA[@]}"; do
    v=""; for kv in "$@"; do [[ "${kv%%=*}" == "$p" ]] && v="${kv#*=}"; done
    "${ADB[@]}" shell setprop "debug.gugu.$p" "'$v'"
  done
}
s() { local name="$1"; shift; "$SH" android "$OUT" "$name" --device "$DEV" --lang "$L" --theme light "${BASE[@]}" "$@"; }
tap_text() {   # tap_text <문구> — 화면 트리에서 text/content-desc 가 같은(없으면 그 문구로 시작하는) 마지막 요소 가운데를 누른다
  "${ADB[@]}" shell uiautomator dump /sdcard/gugu-ui.xml >/dev/null
  "${ADB[@]}" exec-out cat /sdcard/gugu-ui.xml > "$WORK/ui.xml"
  local xy
  xy=$(/usr/bin/python3 - "$WORK/ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, want = sys.argv[1:3]
nodes = list(ET.parse(path).iter("node"))
def hit(n, exact):
    for a in ("text", "content-desc"):
        v = (n.get(a) or "").replace("\u2060", "")   # 일본어 줄바꿈 방지 문자(Word Joiner)는 비교에서 뺀다
        if (v == want) if exact else v.startswith(want): return True
    return False
found = [n for n in nodes if hit(n, True)] or [n for n in nodes if hit(n, False)]
if not found: sys.exit(f"없음: {want}")
x1, y1, x2, y2 = map(int, re.findall(r"\d+", found[-1].get("bounds")))
print((x1 + x2) // 2, (y1 + y2) // 2)
PY
) || { echo "  못 찾음: $1" >&2; return 1; }
  "${ADB[@]}" shell input tap $xy
  echo "  TAP '$1' ($xy)"
}

for scene in "${SCENES[@]}"; do
  case "$scene" in
  home) props; s home --screen home --wait $((5 + XW)) ;;
  map) props; s map --screen map --wait $((4 + XW)) ;;
  treasure) props; s treasure --screen treasure --wait $((4 + XW)) ;;
  report) props; s report --screen report --wait $((4 + XW)) ;;
  island) props; s island --screen island:5 --wait $((6 + XW)) ;;
  wardrobe) props game=wardrobe; s wardrobe --wait $((4 + XW)) ;;
  stairs) props game=stairs stairs_order=sequential stairs_autoplay=4; s stairs --wait $((8 + XW)) ;;
  monster) props game=monster monster_order=sequential monster_autoplay=2; s monster --wait $((11 + XW)) ;;
  table)
    # 5단 섬 → 표 보고 외우기 → 소리로 외우기(읽는 줄이 강조된 모습)
    props; s .island --screen island:5 --wait $((6 + XW)) >/dev/null
    tap_text "$(str table_listen)" || continue; sleep 2.5
    tap_text "$(str listen_learn)" || continue; sleep 4.5
    "${ADB[@]}" exec-out screencap -p > "$OUT/table.png"; echo "$OUT/table.png"
    tap_text "$(str stop)" ;;
  *) echo "모르는 장면: $scene" >&2; exit 2 ;;
  esac
done
props
mv "$OUT/.island.png" "$WORK/" 2>/dev/null || true
