#!/bin/bash
# iOS 넘침 매트릭스 한 칸 (계획서 .claude/plans/redesign-v1.md 6-4) — 글꼴 크기를 정하고 shoot.sh 로 화면을 띄운 뒤
# 첫 화면 캡처 + 화면 읽기 트리(axe describe-ui JSON) + 아래로 넘기며 캡처(내용이 더 안 바뀔 때까지, 최대 8장)를 남기고
# check-overflow-ios.py 로 판정한다. 끝나면 글꼴 크기를 large 로 되돌린다.
#
# 사용: tools/redesign/overflow-ios.sh <저장 폴더> <이름> [--size <content_size>] [--device <udid>] [--no-scroll] [shoot.sh 옵션…]
#   --size  simctl ui content_size 값(large·extra-extra-extra-large·accessibility-extra-extra-extra-large …), 기본 large
#   --up     위로 넘기며 찍는다(맨 아래·오늘의 섬에서 여는 지도) — 장마다 트리(<이름>-sN.json)도 남겨 같이 판정한다
#   --trees  아래로 넘길 때도 장마다 트리를 남겨 같이 판정한다(가운데에서 여는 지도의 아래쪽)
#   --modal  창 화면(보호자 문·잠김 카드·체험 끝) — 창 뒤 가린 화면 글·단추와의 겹침 판정(text_overlap·tap_overlap)은 끄고 눈으로 본다
#   --tap-help <한국어 키>  띄운 뒤 화면 읽기 도움말(hint)이 그 키의 번역(--lang 언어)인 요소를 한 번 누르고 찍는다
#                           (예: 섬 시트 → 표 시트 "구구단 표를 보고 소리로 외워요")
#   결과: <폴더>/<이름>.png, <이름>-s1.png…, <이름>.json, <이름>.check.txt(판정), 종료 코드는 판정 결과
# axe 경로는 AXE=<경로> 로 바꿀 수 있다(기본: XcodeBuildMCP 번들 axe).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
AXE="${AXE:-$(ls -d "$HOME"/.npm/_npx/*/node_modules/xcodebuildmcp/bundled/axe 2>/dev/null | head -1)}"
[[ -x "$AXE" ]] || { echo "axe 를 찾지 못함 — AXE=<경로>" >&2; exit 2; }
OUT="$1"; NAME="$2"; shift 2
SIZE=large; DEVICE=FAA29B9B-2A44-4219-BF47-EDF1E249E5EE; SCROLL=1; UP=0; TREES=0; PASS=(); TAP_HELP=""; LANG_=ko; CHECK_ARGS=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --size) SIZE="$2"; shift 2 ;;
    --device) DEVICE="$2"; PASS+=(--device "$2"); shift 2 ;;
    --no-scroll) SCROLL=0; shift ;;
    --up) UP=1; TREES=1; shift ;;
    --trees) TREES=1; shift ;;
    --modal) CHECK_ARGS+=(--skip text_overlap --skip tap_overlap); shift ;;
    --tap-help) TAP_HELP="$2"; shift 2 ;;
    --lang) LANG_="$2"; PASS+=(--lang "$2"); shift 2 ;;
    *) PASS+=("$1"); shift ;;
  esac
done
mkdir -p "$OUT"
describe() {   # describe <파일> — axe 가 원격 자동화 세션을 못 만들면(시뮬 여럿을 같이 쓸 때) 세 번까지 다시 한다
  local n
  for n in 1 2 3; do
    "$AXE" describe-ui --udid "$DEVICE" > "$1" 2>"$1.err" && [[ -s "$1" ]] && { mv "$1.err" "$OUT/.last-axe.err"; return 0; }
    sleep 5
  done
  xcrun simctl ui "$DEVICE" content_size large; echo "실패 $1 — axe describe-ui 를 세 번 다 못 읽음: $(cat "$1.err")"; exit 3
}
xcrun simctl ui "$DEVICE" content_size "$SIZE"
"$ROOT/tools/redesign/shoot.sh" ios "$OUT" "$NAME" "${PASS[@]}" 2>&1 | grep -v cfprefsd >/dev/null
if [[ -n "$TAP_HELP" ]]; then
  describe "$OUT/$NAME.pre.json"
  read -r TX TY < <(/usr/bin/python3 - "$OUT/$NAME.pre.json" "$ROOT/native-ios/Gugu/Resources/Localizable.xcstrings" "$TAP_HELP" "$LANG_" <<'PY'
import json, sys
tree, catalog, key, lang = sys.argv[1:5]
loc = json.load(open(catalog))["strings"].get(key, {}).get("localizations", {})
want = loc[lang]["stringUnit"]["value"] if lang in loc else key
def walk(n):
    if (n.get("help") or "") == want and n.get("frame"):
        f = n["frame"]; print(int(f["x"] + f["width"] / 2), int(f["y"] + f["height"] / 2)); sys.exit(0)
    for c in n.get("children") or []: walk(c)
for r in json.load(open(tree)): walk(r)
sys.exit(f"도움말 '{want}' 요소를 찾지 못함")
PY
)
  mv "$OUT/$NAME.pre.json" "$OUT/$NAME.before-tap.json"
  "$AXE" tap -x "$TX" -y "$TY" --tap-style physical --udid "$DEVICE" >/dev/null 2>&1 || "$AXE" tap -x "$TX" -y "$TY" --udid "$DEVICE" >/dev/null
  sleep 2
  xcrun simctl io "$DEVICE" screenshot "$OUT/$NAME.png" >/dev/null 2>&1
fi
describe "$OUT/$NAME.json"
if (( SCROLL )); then
  H=$(/usr/bin/python3 -c "import json,sys; print(int(json.load(open(sys.argv[1]))[0]['frame']['height']))" "$OUT/$NAME.json")
  W=$(/usr/bin/python3 -c "import json,sys; print(int(json.load(open(sys.argv[1]))[0]['frame']['width']))" "$OUT/$NAME.json")
  prev="$OUT/$NAME.png"
  # 위로: 화면 50% → 84%(탭 바 위) — 큰 글꼴에서 머리가 화면 절반 가까이 차지해 35% 에서 시작하면 머리를 끌어 지도가 안 움직였다
  FROM=70; TO=35; (( UP )) && { FROM=50; TO=84; }
  for i in 1 2 3 4 5 6 7 8; do
    "$AXE" swipe --start-x $((W / 2)) --start-y $((H * FROM / 100)) --end-x $((W / 2)) --end-y $((H * TO / 100)) \
      --duration 1.2 --udid "$DEVICE" >/dev/null 2>&1
    sleep 1.5
    shot="$OUT/$NAME-s$i.png"
    xcrun simctl io "$DEVICE" screenshot "$shot" >/dev/null 2>&1
    (( TREES )) && describe "$OUT/$NAME-s$i.json"
    # 앞 장과 거의 같으면(움직이는 장식만 다름, 바뀐 화소 1% 미만) 끝까지 내려온 것 — 표시용으로 이름만 바꿔 둔다
    if /usr/bin/python3 - "$prev" "$shot" <<'PY'
import sys
from PIL import Image, ImageChops
a, b = (Image.open(p).convert("L").resize((195, 422)) for p in sys.argv[1:3])
diff = ImageChops.difference(a, b).point(lambda v: 255 if v > 30 else 0)
sys.exit(0 if sum(1 for v in diff.getdata() if v) / (195 * 422) < 0.01 else 1)
PY
    then
      mv "$shot" "$OUT/$NAME-s$i.same.png"
      break
    fi
    prev="$shot"
  done
fi
xcrun simctl ui "$DEVICE" content_size large
/usr/bin/python3 "$ROOT/tools/redesign/check-overflow-ios.py" "$OUT/$NAME.json" ${CHECK_ARGS[@]+"${CHECK_ARGS[@]}"} > "$OUT/$NAME.check.txt"
status=$?
if (( TREES )); then
  for j in "$OUT/$NAME"-s*.json; do
    [[ -e "$j" ]] || continue
    { echo "== $(basename "$j")"; /usr/bin/python3 "$ROOT/tools/redesign/check-overflow-ios.py" "$j" ${CHECK_ARGS[@]+"${CHECK_ARGS[@]}"}; } >> "$OUT/$NAME.check.txt" || status=1
  done
fi
head -1 "$OUT/$NAME.check.txt"
(( TREES )) && grep -c '^== ' "$OUT/$NAME.check.txt" | sed 's/^/넘긴 장 트리 판정: /'
exit $status
