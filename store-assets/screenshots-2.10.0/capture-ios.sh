#!/bin/bash
# 스토어 스크린샷 원본 촬영(iOS, 재디자인 V1) — 디버그 빌드가 설치된 시뮬에서 장면 10개를 찍는다.
# 사용: capture-ios.sh <udid> <ko|en|ja> <저장 폴더> [장면…]
#   장면: home map stairs monster island table session wardrobe treasure report (기본: session 뺀 9개 — 세션 화면은 숫자판뿐이라 스토어에 안 씀)
# 데모 상태 = --seed v1(Lv.8·3일째·별 코인 97·도감 5/8·미션 절반) + 프리미엄 + 왕관 장신구(모든 장면 같게).
# 상태바는 미리 고정해 둔다: xcrun simctl status_bar <udid> override --time 9:41 …
# 섬 시트 칸 누르기·답 누르기는 재디자인 U14 도우미(cap.sh)를 그대로 쓴다.
set -uo pipefail
D="$1"; L="$2"; OUT="$3"; shift 3
SCENES=("$@"); (( ${#SCENES[@]} )) || SCENES=(home map stairs monster island table wardrobe treasure report)
source /Users/genie/SmapSource/gugu-games/.claude/scratch/redesign/ios-u14/cap.sh
WORK="${TMPDIR:-/tmp}/gugu-store-ios-$D-$L"   # 섬 시트 트리·중간 캡처·탭 기록(tap-log.txt)은 원본 폴더 밖에 둔다
EV="$WORK"
mkdir -p "$OUT" "$WORK"
SH="$ROOT/tools/redesign/shoot.sh"
BASE=(--seed v1 GUGU_PREMIUM=1 GUGU_PLAY_EQUIP=crown)

label() {   # 카탈로그에서 그 언어 문구
  /usr/bin/python3 - "$ROOT/native-ios/Gugu/Resources/Localizable.xcstrings" "$1" "$L" <<'PY'
import json, sys
cat, key, lang = sys.argv[1:4]
loc = json.load(open(cat))["strings"][key]["localizations"]
print(loc[lang]["stringUnit"]["value"])
PY
}
s() { local name="$1"; shift; "$SH" ios "$OUT" "$name" --device "$D" --lang "$L" --theme light "${BASE[@]}" "$@" 2>&1 | grep -v cfprefsd; }

xcrun simctl ui "$D" content_size large
for scene in "${SCENES[@]}"; do
  case "$scene" in
  home) s home --screen home --wait 5 ;;
  map) s map --screen map --wait 4 ;;
  treasure) s treasure --screen treasure --wait 4 ;;
  report) s report --screen report --wait 4 ;;
  island) s island --screen island:5 --wait 4 ;;
  wardrobe) s wardrobe GUGU_GAME=wardrobe --wait 4 ;;
  stairs) s stairs GUGU_GAME=stairs GUGU_STAIRS_ORDER=sequential GUGU_STAIRS_AUTOPLAY=4 --wait 8 ;;
  monster) s monster GUGU_GAME=monster GUGU_MONSTER_ORDER=sequential GUGU_MONSTER_AUTOPLAY=2 --wait 7 ;;
  session)
    # 5단 섬 → 차근차근, 두 문제 맞힌 뒤 세 번째 문제(진행 막대가 차 있는 모습)
    open_tile "$D" "$WORK" "$L" large light 5 "$(label mode.practice.name)" .session "${BASE[@]}" || continue
    for n in 1 2; do tree "$D" "$WORK/s.json" >/dev/null; answer "$D" "$WORK/s.json" right; sleep 1.8; done
    shot "$D" "$OUT/session.png"; echo "$OUT/session.png" ;;
  table)
    # 5단 섬 → 표 보고 외우기 → 소리로 외우기(읽는 줄이 강조된 모습)
    open_tile "$D" "$WORK" "$L" large light 5 "$(label '표 보고 외우기')" .table "${BASE[@]}" || continue
    taplabel "$D" "$(label '소리로 외우기')" || continue
    sleep 4.5; shot "$D" "$OUT/table.png"; echo "$OUT/table.png"
    taplabel "$D" "$(label '멈추기')" ;;
  *) echo "모르는 장면: $scene" >&2; exit 2 ;;
  esac
done
