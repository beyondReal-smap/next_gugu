#!/usr/bin/python3
"""iOS 화면 읽기 트리(axe describe-ui JSON)에서 글 넘침·겹침·같은 줄 높이 불일치를 자동으로 센다.
(계획서 .claude/plans/redesign-v1.md 6-4, 3-0 — Android 는 check-overflow-android.py)

사용:
  /usr/bin/python3 tools/redesign/check-overflow-ios.py <json 파일 또는 폴더 …> [--json out.json] [--allow 규칙:글]…

입력: axe describe-ui --udid <시뮬> 출력(JSON 배열). 스크롤 안 내용도 전체 좌표로 들어 있어 화면 밖 칸까지 본다.

판정 항목:
  1. ellipsis         : 글 요소 이름에 "…" / "..." 가 있음(문구 원문에 말줄임이 있는 키는 --allow 로 뺀다)
  2. screen_clip_x    : 글·누르는 요소가 화면 좌우 끝(0..화면 폭)을 벗어남
  3. squashed_text    : 비어 있지 않은 글 요소의 폭 또는 높이가 2pt 이하
  4. parent_escape    : 글이 자기를 담은 요소(단추·묶음 요소·머리글·칸)의 사각형을 벗어남
  5. text_overlap     : 같은 층·같은 스크롤 창 안의 서로 다른 글 요소 둘이 작은 쪽 넓이의 20% 넘게 겹침
                        (시트 뒤 화면, 고정 머리·떠 있는 단추 밑을 지나가는 스크롤 내용은 뺀다)
  6. row_height       : 같은 부모 아래 나란히(위 끝 같고 좌우로 안 겹침) 놓인 같은 종류 요소(단추끼리·묶음 요소끼리)의 높이가 다름(3-0)
  7. tap_overlap      : 같은 층의 누르는 요소(단추·탭·스위치 …) 둘이 부모와 상관없이 겹침(지도 U12 — 섬과 떠 있는 단추처럼
                        부모가 달라 6 의 형제 비교로는 못 잡는 것). 스크롤 창 안 요소는 그 창에서 실제로 보이는 부분(창 사각형에서
                        화면 위·아래 끝에 붙은 가로 막대 — 탭 바 등 — 를 뺀 곳)만 겹침으로 센다. 같은 스크롤 창 안끼리는 같이 움직여서
                        자르지 않고 그대로 비교한다. 누르는 요소 안에 든 누르는 요소(탭 안 탭 이름)는 바깥 것만 본다

화면 읽기 트리는 SwiftUI 의 그리는 상자를 다 보여 주지 않는다(Canvas 안 글·낱말 중간 줄바꿈은 안 보임).
낱말 끊김·그림 위 겹침은 캡처를 눈으로 본다 — 이 도구는 그 눈 검사와 같이 쓴다.
위반이 0건이면 종료 코드 0, 있으면 1.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import asdict, dataclass
from pathlib import Path

TEXT_TYPES = {"StaticText", "Heading"}
OWNER_TYPES = {"Button", "GenericElement", "Heading", "Cell", "Tab", "RadioButton", "Switch", "Link", "Slider"}
ROW_TYPES = {"Button", "GenericElement", "Cell", "Tab", "RadioButton"}
TAP_TYPES = {"Button", "Link", "Tab", "RadioButton", "Switch", "Slider", "TextField", "SecureTextField", "CheckBox",
             "PopUpButton", "Toggle"}
ELLIPSIS_RE = re.compile(r"(…|\.\.\.)")
TOL = 2.0            # 반올림·테두리 허용(pt)
ROW_Y_TOL = 4.0
ROW_H_TOL = 4.0
OVERLAP_LIMIT = 0.20


@dataclass(frozen=True)
class Rect:
    x: float
    y: float
    w: float
    h: float

    @property
    def x2(self) -> float:
        return self.x + self.w

    @property
    def y2(self) -> float:
        return self.y + self.h

    @property
    def empty(self) -> bool:
        return self.w <= 0 and self.h <= 0

    def inter(self, o: "Rect") -> float:
        w = min(self.x2, o.x2) - max(self.x, o.x)
        h = min(self.y2, o.y2) - max(self.y, o.y)
        return w * h if w > 0 and h > 0 else 0.0


@dataclass
class Issue:
    file: str
    kind: str
    label: str
    detail: str


def rect(node: dict) -> Rect:
    f = node.get("frame") or {}
    return Rect(float(f.get("x", 0)), float(f.get("y", 0)), float(f.get("width", 0)), float(f.get("height", 0)))


def name(node: dict) -> str:
    return (node.get("AXLabel") or node.get("AXValue") or node.get("AXUniqueId") or "").replace("\n", "⏎")


def check(path: Path, allow: list[tuple[str, str]]) -> list[Issue]:
    roots = json.loads(path.read_text())
    if not isinstance(roots, list) or not roots:
        raise SystemExit(f"{path}: axe describe-ui JSON 배열이 아니다")
    screen = rect(roots[0])
    issues: list[Issue] = []
    # (요소, 사각형, 층, 스크롤 창 사각형, 조상 id 들) — 층: 앱 바로 아래 묶음의 몇 번째 가지(시트·창은 뒤 화면과 다른 층)
    texts: list[tuple[dict, Rect, int, Rect | None, frozenset[int]]] = []

    def add(kind: str, node: dict, detail: str) -> None:
        label = name(node)
        if any(k == kind and a in label for k, a in allow):
            return
        issues.append(Issue(path.name, kind, label, detail))

    def walk(node: dict, owner: tuple[dict, Rect] | None, depth: int = 0, layer: int = 0,
             clip: Rect | None = None, ancestors: frozenset[int] = frozenset()) -> None:
        kind = node.get("type", "")
        r = rect(node)
        if not r.empty:
            label = name(node)
            if kind in TEXT_TYPES and label and not (kind == "Heading" and node.get("children")):
                # 단추 이름을 그대로 물려받은 글(사각형이 자기 단추와 같음)은 위치 정보가 없어 겹침 판정에서 뺀다
                merged = owner is not None and abs(r.x - owner[1].x) <= TOL and abs(r.y - owner[1].y) <= TOL \
                    and abs(r.w - owner[1].w) <= TOL and abs(r.h - owner[1].h) <= TOL
                if not merged:
                    texts.append((node, r, layer, clip, ancestors))
                if ELLIPSIS_RE.search(label):
                    add("ellipsis", node, label)
                if r.w <= 2 or r.h <= 2:
                    add("squashed_text", node, f"{r.w:.0f}x{r.h:.0f}")
            if (kind in TEXT_TYPES or kind in OWNER_TYPES) and label:
                if r.x < screen.x - TOL or r.x2 > screen.x2 + TOL:
                    add("screen_clip_x", node, f"x {r.x:.1f}..{r.x2:.1f} / 화면 {screen.w:.0f}")
            # 그림은 카드 가장자리에 걸쳐 잘리게 둔 장식이 있어(게임 문 몬스터) 글만 본다
            if owner and kind in TEXT_TYPES:
                o_node, o = owner
                if r.x < o.x - TOL or r.y < o.y - TOL or r.x2 > o.x2 + TOL or r.y2 > o.y2 + TOL:
                    add("parent_escape", node,
                        f"{r.x:.0f},{r.y:.0f} {r.w:.0f}x{r.h:.0f} ⊄ {o_node.get('type')} '{name(o_node)}' "
                        f"{o.x:.0f},{o.y:.0f} {o.w:.0f}x{o.h:.0f}")
        children = node.get("children") or []
        rows = [(c, rect(c)) for c in children if c.get("type") in ROW_TYPES and not rect(c).empty]
        for i, (a, ra) in enumerate(rows):
            for b, rb in rows[i + 1:]:
                side = ra.x2 <= rb.x + TOL or rb.x2 <= ra.x + TOL
                # 같은 종류끼리만 비교 — 상자(카드·단추·칩)끼리가 3-0 대상이고, 바탕 없는 그림(보물상자 묶음 등)은 뺀다
                same = a.get("type") == b.get("type")
                if same and side and abs(ra.y - rb.y) <= ROW_Y_TOL and abs(ra.h - rb.h) > ROW_H_TOL:
                    add("row_height", a, f"'{name(a)}' {ra.h:.0f}pt ≠ '{name(b)}' {rb.h:.0f}pt (y {ra.y:.0f})")
        next_owner = (node, r) if kind in OWNER_TYPES and not r.empty else owner
        next_clip = r if kind == "ScrollArea" and not r.empty else clip
        for i, c in enumerate(children):
            walk(c, next_owner, depth + 1, i if depth == 1 else layer, next_clip, ancestors | {id(node)})

    for root in roots:
        walk(root, None)
    check_taps(roots, screen, add)

    for i, (a, ra0, la, ca, aa) in enumerate(texts):
        for b, rb0, lb, cb, ab in texts[i + 1:]:
            # 다른 층(시트 뒤 화면)끼리, 한 요소가 다른 요소를 품는 경우(묶인 이름)는 겹침이 아니다.
            # 스크롤 창이 다르면(스크롤 내용 ↔ 고정 머리·떠 있는 단추) 내용이 그 밑을 지나가는 설계라 넘침이 아니다
            if la != lb or id(a) in ab or id(b) in aa or ca is not cb:
                continue
            ra, rb = ra0, rb0
            small = min(ra.w * ra.h, rb.w * rb.h)
            if small > 0 and ra.inter(rb) / small > OVERLAP_LIMIT:
                add("text_overlap", a, f"'{name(a)}' ∩ '{name(b)}' {ra.inter(rb) / small:.0%}")
    return issues


def check_taps(roots: list[dict], screen: Rect, add) -> None:
    """7. tap_overlap — 같은 층의 누르는 요소 쌍 겹침(부모와 상관없이)."""
    # (요소, 사각형, 층, 스크롤 창 요소 또는 None)
    taps: list[tuple[dict, Rect, int, dict | None]] = []
    scrolls: dict[int, Rect] = {}
    bars: list[tuple[int, Rect]] = []   # (층, 화면 위·아래 끝에 붙은 가로 막대 — 스크롤 밖)

    def walk(node: dict, depth: int, layer: int, scroll: dict | None, in_tap: bool) -> None:
        kind = node.get("type", "")
        r = rect(node)
        if kind == "ScrollArea" and not r.empty:
            scrolls[id(node)] = r
            scroll = node
        is_tap = kind in TAP_TYPES and not r.empty
        if is_tap and not in_tap:
            taps.append((node, r, layer, scroll))
        if scroll is None and not is_tap and kind != "ScrollArea" and r.w >= screen.w * 0.9 and r.h < screen.h * 0.5 \
                and (r.y <= screen.y + TOL or r.y2 >= screen.y2 - TOL) and _has_tap(node):
            bars.append((layer, r))
        for i, c in enumerate(node.get("children") or []):
            walk(c, depth + 1, i if depth == 1 else layer, scroll, in_tap or is_tap)

    for root in roots:
        walk(root, 0, 0, None, False)

    def visible(scroll: dict, layer: int) -> Rect:
        v = scrolls[id(scroll)]
        y, y2 = max(v.y, screen.y), min(v.y2, screen.y2)
        for bl, b in bars:
            if bl != layer:
                continue
            if b.y2 >= screen.y2 - TOL:      # 아래 막대(탭 바)
                y2 = min(y2, b.y)
            elif b.y <= screen.y + TOL:      # 위 막대
                y = max(y, b.y2)
        return Rect(v.x, y, v.w, max(0.0, y2 - y))

    def clip(r: Rect, v: Rect) -> Rect:
        x, y = max(r.x, v.x), max(r.y, v.y)
        x2, y2 = min(r.x2, v.x2), min(r.y2, v.y2)
        return Rect(x, y, max(0.0, x2 - x), max(0.0, y2 - y))

    for i, (a, ra, la, sa) in enumerate(taps):
        for b, rb, lb, sb in taps[i + 1:]:
            if la != lb:
                continue
            if sa is not sb:
                # 다른 스크롤 창(또는 고정 요소 ↔ 스크롤 내용) — 지금 보이는 부분끼리만
                ra2 = clip(ra, visible(sa, la)) if sa is not None else ra
                rb2 = clip(rb, visible(sb, lb)) if sb is not None else rb
            else:
                ra2, rb2 = ra, rb
            w = min(ra2.x2, rb2.x2) - max(ra2.x, rb2.x)
            h = min(ra2.y2, rb2.y2) - max(ra2.y, rb2.y)
            if w > TOL and h > TOL:
                add("tap_overlap", a, f"'{name(a)}' {ra.x:.0f},{ra.y:.0f} {ra.w:.0f}x{ra.h:.0f} ∩ '{name(b)}' "
                                      f"{rb.x:.0f},{rb.y:.0f} {rb.w:.0f}x{rb.h:.0f} ({w:.0f}x{h:.0f})")


def _has_tap(node: dict) -> bool:
    return any(c.get("type") in TAP_TYPES or _has_tap(c) for c in node.get("children") or [])


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("paths", nargs="+")
    ap.add_argument("--json")
    ap.add_argument("--allow", action="append", default=[], help="규칙:글 — 그 규칙에서 이름에 글이 든 요소는 뺀다")
    ap.add_argument("--skip", action="append", default=[],
                    help="규칙 — 그 규칙을 끈다. 창(보호자 문·잠김 카드·체험 끝)은 text_overlap 을 끈다: 화면 읽기 트리에 "
                         "창 뒤 어둡게 가린 화면 글이 같은 층으로 들어 있어 창 글과 겹쳐 보인다(눈 검사로 대신). "
                         "같은 까닭으로 창은 tap_overlap 도 끈다(가린 화면 단추 ↔ 창 단추)")
    args = ap.parse_args()
    allow = [tuple(a.split(":", 1)) for a in args.allow] + [(k, "") for k in args.skip]
    files: list[Path] = []
    for p in map(Path, args.paths):
        files += sorted(p.rglob("*.json")) if p.is_dir() else [p]
    all_issues: list[Issue] = []
    for f in files:
        found = check(f, allow)
        all_issues += found
        print(f"{'통과' if not found else '실패'} {f}  ({len(found)}건)")
        for i in found:
            print(f"    [{i.kind}] {i.label} — {i.detail}")
    if args.json:
        Path(args.json).write_text(json.dumps([asdict(i) for i in all_issues], ensure_ascii=False, indent=1))
    print(f"합계: 파일 {len(files)}개, 위반 {len(all_issues)}건")
    return 1 if all_issues else 0


if __name__ == "__main__":
    sys.exit(main())
