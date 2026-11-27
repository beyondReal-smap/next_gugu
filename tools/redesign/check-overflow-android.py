#!/usr/bin/python3
"""Android uiautomator dump XML 에서 글자 잘림·부모 상자 벗어남·말줄임·같은 줄 높이 불일치를 자동 판정한다.
(계획서 .claude/plans/redesign-v1.md 6-4, 3-0)

사용:
  /usr/bin/python3 tools/redesign/check-overflow-android.py <xml 파일 또는 폴더 …> [--json out.json] [--screen-size WxH]

판정 항목:
  1. ellipsis           : strings.xml 원문에 없는 "…" / "..." 말줄임이 화면 텍스트에 나타남
  2. screen_clip_x      : 글자·클릭 요소가 화면 좌우 끝(0..screen_w)을 벗어남
  3. squashed_text      : 비어 있지 않은 텍스트 요소의 폭 또는 높이가 2px 이하로 찌그러짐
  4. parent_escape_x/y  : 자식 글자·클릭 요소가 부모 상자 경계를 벗어남(세로 스크롤 컨테이너의 Y 클리핑 제외)
  5. row_height_mismatch: 같은 가로 줄에 나란히 놓인 카드·단추·칩·탭의 높이가 서로 다름 (3-0 규칙)
  6. sibling_overlap    : 같은 부모 아래 클릭 가능한 형제 요소끼리 20% 이상 겹침
  7. clickable_overlap  : 부모가 달라도 같은 화면 안의 클릭 가능한 요소끼리 20% 이상 겹침 (예: 떠 있는 단추가 아래 섬을 가림)

모든 입력 XML 의 위반이 0건이면 종료 코드 0, 1건 이상이면 종료 코드 1 을 반환한다.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Iterable

APP_PACKAGE = "site.smap.gugudan"
ROOT = Path(__file__).resolve().parents[2]
RES_DIR = ROOT / "native-android/app/src/main/res"

BOUNDS_RE = re.compile(r"^\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]$")
ELLIPSIS_RE = re.compile(r"(…|\.\.\.)")

# 픽셀 반올림·테두리/그림자 허용 오차
PARENT_TOL_PX = 4
SCREEN_TOL_PX = 2
ROW_HEIGHT_TOL_PX = 8
ROW_Y_ALIGN_TOL_PX = 16
OVERLAP_RATIO_LIMIT = 0.20


@dataclass(frozen=True)
class Rect:
    x1: int
    y1: int
    x2: int
    y2: int

    @property
    def w(self) -> int:
        return self.x2 - self.x1

    @property
    def h(self) -> int:
        return self.y2 - self.y1

    @property
    def area(self) -> int:
        return max(0, self.w) * max(0, self.h)

    @property
    def cy(self) -> float:
        return (self.y1 + self.y2) / 2.0

    def __str__(self) -> str:
        return f"[{self.x1},{self.y1}][{self.x2},{self.y2}]({self.w}x{self.h})"


@dataclass
class Issue:
    file: str
    kind: str
    detail: str
    node_label: str
    bounds: str
    parent_bounds: str = ""


def parse_bounds(raw: str | None) -> Rect | None:
    if not raw:
        return None
    m = BOUNDS_RE.match(raw.strip())
    if not m:
        return None
    return Rect(int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4)))


def clean_text(raw: str | None) -> str:
    """A1 일본어 덩어리 줄바꿈 보호용 Word Joiner(U+2060)를 걷어내고 비교한다."""
    if not raw:
        return ""
    return raw.replace("\u2060", "").strip()


def load_allowed_ellipsis_strings() -> set[str]:
    """strings.xml 원문 자체에 '…' 또는 '...' 이 들어 있는 문구만 허용 목록으로 읽는다."""
    allowed: set[str] = set()
    if not RES_DIR.is_dir():
        return allowed
    for xml_path in sorted(RES_DIR.glob("values*/strings.xml")):
        try:
            tree = ET.parse(xml_path)
        except ET.ParseError:
            continue
        for elem in tree.getroot().findall("string"):
            val = clean_text("".join(elem.itertext()))
            if val and ELLIPSIS_RE.search(val):
                allowed.add(val)
    return allowed


def is_allowed_ellipsis(text: str, allowed: set[str]) -> bool:
    if text in allowed:
        return True
    for item in allowed:
        if text.endswith(item):
            return True
    return False


def node_label(elem: ET.Element) -> str:
    txt = clean_text(elem.get("text"))
    desc = clean_text(elem.get("content-desc"))
    cls = (elem.get("class") or "").split(".")[-1]
    res_id = (elem.get("resource-id") or "").split("/")[-1]
    parts = [p for p in (f"text={txt!r}" if txt else "", f"desc={desc!r}" if desc else "", res_id, cls) if p]
    return " ".join(parts) or "<node>"


def infer_screen_size(root: ET.Element) -> tuple[int, int]:
    max_x = 0
    max_y = 0
    for elem in root.iter("node"):
        r = parse_bounds(elem.get("bounds"))
        if r and r.w > 0 and r.h > 0:
            max_x = max(max_x, r.x2)
            max_y = max(max_y, r.y2)
    return max_x, max_y


def intersect_area(a: Rect, b: Rect) -> int:
    ix = min(a.x2, b.x2) - max(a.x1, b.x1)
    iy = min(a.y2, b.y2) - max(a.y1, b.y1)
    if ix <= 0 or iy <= 0:
        return 0
    return ix * iy


def same_horizontal_row(a: Rect, b: Rect) -> bool:
    # 가로로 분리되어 있어야 같은 줄의 이웃 상자다
    if not (a.x2 <= b.x1 + 8 or b.x2 <= a.x1 + 8):
        return False
    min_h = min(a.h, b.h)
    if min_h <= 0:
        return False
    y_overlap = min(a.y2, b.y2) - max(a.y1, b.y1)
    if y_overlap < 0.5 * min_h:
        return False
    return abs(a.y1 - b.y1) <= ROW_Y_ALIGN_TOL_PX or abs(a.cy - b.cy) <= ROW_Y_ALIGN_TOL_PX


def cluster_horizontal_rows(items: list[tuple[ET.Element, Rect]]) -> list[list[tuple[ET.Element, Rect]]]:
    """같은 가로 줄에 나란히 놓인 형제들을 묶는다."""
    n = len(items)
    visited = [False] * n
    groups: list[list[tuple[ET.Element, Rect]]] = []
    for i in range(n):
        if visited[i]:
            continue
        comp = [i]
        visited[i] = True
        queue = [i]
        while queue:
            cur = queue.pop()
            for j in range(n):
                if not visited[j] and same_horizontal_row(items[cur][1], items[j][1]):
                    visited[j] = True
                    comp.append(j)
                    queue.append(j)
        if len(comp) >= 2:
            groups.append([items[k] for k in sorted(comp, key=lambda idx: items[idx][1].x1)])
    return groups


def has_scrollable_ancestor(ancestors: list[ET.Element]) -> bool:
    return any(a.get("scrollable") == "true" for a in ancestors)


def nearest_scroll_bounds(ancestors: list[ET.Element]) -> Rect | None:
    for a in reversed(ancestors):
        if a.get("scrollable") == "true":
            return parse_bounds(a.get("bounds"))
    return None


def is_occluded_at_edge(
    rect: Rect,
    scroll_rect: Rect | None,
    all_clickable_rects: list[Rect],
    sibling_rects: set[Rect],
) -> bool:
    """uiautomator 가 스크롤 끝이나 떠 있는 오버레이(탭 바·먹구름 쫓기 단추 등)로 잘라낸 가시 영역인지 판정한다."""
    if scroll_rect is not None:
        if rect.y2 >= scroll_rect.y2 - 4 or rect.y1 <= scroll_rect.y1 + 4:
            return True
    for other in all_clickable_rects:
        if other in sibling_rects:
            continue
        # 가로가 겹치는 다른 레이어 단추(플로팅 FAB·하단 탭 바)의 윗변에 딱 맞춰 잘린 경우
        if other.x1 < rect.x2 and other.x2 > rect.x1:
            if abs(rect.y2 - other.y1) <= 4 or abs(rect.y1 - other.y2) <= 4:
                return True
    return False


def check_xml(xml_path: Path, allowed_ellipsis: set[str], screen_override: tuple[int, int] | None = None) -> list[Issue]:
    issues: list[Issue] = []
    fname = xml_path.name
    try:
        tree = ET.parse(xml_path)
    except ET.ParseError as exc:
        return [Issue(fname, "parse_error", str(exc), "<root>", "")]

    root = tree.getroot()
    screen_w, screen_h = screen_override or infer_screen_size(root)
    app_nodes = [e for e in root.iter("node") if e.get("package") == APP_PACKAGE]
    if not app_nodes:
        return [Issue(fname, "no_app_nodes", f"package={APP_PACKAGE} 노드가 없음", "<root>", "")]

    all_clickable_rects = [
        r for e in app_nodes
        if e.get("clickable") == "true"
        for r in [parse_bounds(e.get("bounds"))]
        if r is not None and r.area > 0
    ]

    def walk(elem: ET.Element, parent: ET.Element | None, ancestors: list[ET.Element]) -> None:
        is_app = elem.get("package") == APP_PACKAGE
        rect = parse_bounds(elem.get("bounds"))
        txt = clean_text(elem.get("text"))
        desc = clean_text(elem.get("content-desc"))
        clickable = elem.get("clickable") == "true"
        cls = elem.get("class") or ""

        if is_app and rect is not None:
            # 1. 말줄임 검사
            if txt and ELLIPSIS_RE.search(txt) and not is_allowed_ellipsis(txt, allowed_ellipsis):
                issues.append(Issue(
                    fname, "ellipsis", f"예기치 않은 말줄임 감지: {txt!r}",
                    node_label(elem), str(rect),
                ))

            # 2. 찌그러진 텍스트 검사
            if txt and (rect.w <= 2 or rect.h <= 2):
                issues.append(Issue(
                    fname, "squashed_text", f"텍스트 영역이 2px 이하로 찌그러짐: {txt!r}",
                    node_label(elem), str(rect),
                ))

            # 3. 화면 좌우 클리핑 검사
            if (txt or clickable) and rect.area > 0 and screen_w > 0:
                if rect.x1 < -SCREEN_TOL_PX or rect.x2 > screen_w + SCREEN_TOL_PX:
                    issues.append(Issue(
                        fname, "screen_clip_x",
                        f"화면 좌우 폭(0..{screen_w}) 벗어남: x=[{rect.x1}, {rect.x2}]",
                        node_label(elem), str(rect),
                    ))

            # 4. 부모 상자 벗어남 검사
            if (txt or clickable or desc) and rect.area > 0 and parent is not None and parent.get("package") == APP_PACKAGE:
                prect = parse_bounds(parent.get("bounds"))
                if prect is not None and prect.area > 0:
                    if rect.x1 < prect.x1 - PARENT_TOL_PX or rect.x2 > prect.x2 + PARENT_TOL_PX:
                        issues.append(Issue(
                            fname, "parent_escape_x",
                            f"자식이 부모 좌우 경계를 벗어남 (child x=[{rect.x1},{rect.x2}] vs parent x=[{prect.x1},{prect.x2}])",
                            node_label(elem), str(rect), str(prect),
                        ))
                    in_scroll = parent.get("scrollable") == "true" or has_scrollable_ancestor(ancestors)
                    if not in_scroll and (rect.y1 < prect.y1 - PARENT_TOL_PX or rect.y2 > prect.y2 + PARENT_TOL_PX):
                        issues.append(Issue(
                            fname, "parent_escape_y",
                            f"자식이 부모 상하 경계를 벗어남 (child y=[{rect.y1},{rect.y2}] vs parent y=[{prect.y1},{prect.y2}])",
                            node_label(elem), str(rect), str(prect),
                        ))

        # 5 & 6. 직접 형제 간 같은 줄 높이 통일 & 클릭 겹침 검사
        app_children: list[tuple[ET.Element, Rect]] = []
        for child in elem.findall("node"):
            if child.get("package") != APP_PACKAGE:
                continue
            crect = parse_bounds(child.get("bounds"))
            if crect is not None and crect.area > 0:
                app_children.append((child, crect))

        # 5a. 클릭 가능한 형제들: 겹침 & 같은 줄 높이 통일
        click_siblings = [
            (c, r) for (c, r) in app_children
            if c.get("clickable") == "true" and r.w >= 32 and r.h >= 32
        ]
        # 겹침 검사
        for i in range(len(click_siblings)):
            c1, r1 = click_siblings[i]
            for j in range(i + 1, len(click_siblings)):
                c2, r2 = click_siblings[j]
                inter = intersect_area(r1, r2)
                if inter > 0:
                    min_a = min(r1.area, r2.area)
                    if min_a > 0 and (inter / min_a) > OVERLAP_RATIO_LIMIT:
                        issues.append(Issue(
                            fname, "sibling_overlap",
                            f"클릭 형제 겹침 ({inter / min_a:.0%}): {node_label(c1)} vs {node_label(c2)}",
                            node_label(c1), str(r1), str(r2),
                        ))
        # 같은 줄 높이 통일 검사 (클릭 가능한 카드·타일·탭·단추·구슬)
        scroll_rect = nearest_scroll_bounds(ancestors + ([elem] if is_app else []))
        sibling_rect_set = {r for _, r in click_siblings}
        for row_group in cluster_horizontal_rows(click_siblings):
            heights = [r.h for _, r in row_group]
            if max(heights) - min(heights) > ROW_HEIGHT_TOL_PX:
                # 스크롤 뷰포트 경계나 플로팅 오버레이(탭 바·먹구름 쫓기 등)에 가려 짧은 쪽 가시 사각형이 잘린 경우는 제외
                min_h = min(heights)
                shorter_occluded = any(
                    r.h == min_h and is_occluded_at_edge(r, scroll_rect, all_clickable_rects, sibling_rect_set)
                    for _, r in row_group
                )
                if shorter_occluded:
                    continue
                summary = ", ".join(f"{node_label(c)}={r.h}px" for c, r in row_group)
                issues.append(Issue(
                    fname, "row_height_mismatch",
                    f"같은 줄 클릭 상자 높이 불일치 (diff={max(heights) - min(heights)}px): {summary}",
                    node_label(row_group[0][0]), str(row_group[0][1]),
                ))

        # 5b. 비클릭 칩·타일 형제(예: StreakChip+CoinChip, StatTile, RecordsCard 타일) 같은 줄 높이 통일
        box_siblings = [
            (c, r) for (c, r) in app_children
            if c.get("clickable") != "true"
            and c.get("class") == "android.view.View"
            and clean_text(c.get("content-desc")) != ""
            and c.get("heading") != "true"
            and r.w >= 40 and r.h >= 40
            # 가로 전체 폭에 가까운 배너가 아닌 나란한 카드/칩만
            and (screen_w == 0 or r.w < screen_w * 0.75)
        ]
        for row_group in cluster_horizontal_rows(box_siblings):
            heights = [r.h for _, r in row_group]
            if max(heights) - min(heights) > ROW_HEIGHT_TOL_PX:
                summary = ", ".join(f"{node_label(c)}={r.h}px" for c, r in row_group)
                issues.append(Issue(
                    fname, "row_height_mismatch",
                    f"같은 줄 카드/칩 높이 불일치 (diff={max(heights) - min(heights)}px): {summary}",
                    node_label(row_group[0][0]), str(row_group[0][1]),
                ))

        next_ancestors = ancestors + ([elem] if is_app else [])
        for child in elem.findall("node"):
            walk(child, elem if is_app else parent, next_ancestors)

    for top in root.findall("node"):
        walk(top, None, [])

    # 7. 부모와 무관한 전역 클릭 요소 간 겹침 검사 (떠 있는 단추·오버레이가 다른 클릭 요소를 가리는 결함 포착)
    parent_map: dict[ET.Element, ET.Element] = {}
    for p_elem in root.iter("node"):
        for c_elem in p_elem.findall("node"):
            parent_map[c_elem] = p_elem

    def is_ancestor(maybe_anc: ET.Element, node: ET.Element) -> bool:
        cur = parent_map.get(node)
        while cur is not None:
            if cur is maybe_anc:
                return True
            cur = parent_map.get(cur)
        return False

    def enclosing_scroll_rect(node: ET.Element) -> Rect | None:
        cur = parent_map.get(node)
        while cur is not None:
            if cur.get("scrollable") == "true":
                r = parse_bounds(cur.get("bounds"))
                if r is not None and r.area > 0:
                    return r
            cur = parent_map.get(cur)
        return None

    def clip_rect(r: Rect, clip: Rect | None) -> Rect:
        if clip is None:
            return r
        x1 = max(r.x1, clip.x1)
        y1 = max(r.y1, clip.y1)
        x2 = min(r.x2, clip.x2)
        y2 = min(r.y2, clip.y2)
        if x2 <= x1 or y2 <= y1:
            return Rect(x1, y1, x1, y1)
        return Rect(x1, y1, x2, y2)

    # (elem, raw_rect, visible_rect, scroll_rect)
    global_clickables: list[tuple[ET.Element, Rect, Rect, Rect | None]] = []
    for e in app_nodes:
        if e.get("clickable") != "true":
            continue
        raw = parse_bounds(e.get("bounds"))
        if raw is None or raw.area <= 0:
            continue
        srect = enclosing_scroll_rect(e)
        vis = clip_rect(raw, srect)
        if vis.area <= 0:
            continue
        global_clickables.append((e, raw, vis, srect))

    for i in range(len(global_clickables)):
        c1, raw1, vis1, sr1 = global_clickables[i]
        p1 = parent_map.get(c1)
        for j in range(i + 1, len(global_clickables)):
            c2, raw2, vis2, sr2 = global_clickables[j]
            # 같은 부모 형제는 이미 sibling_overlap 에서 검사함
            if p1 is not None and p1 is parent_map.get(c2):
                continue
            # 포함 관계(조상-자손)는 정상 중첩이므로 제외
            if is_ancestor(c1, c2) or is_ancestor(c2, c1):
                continue

            # (a) 가시 영역이 20% 이상 직접 겹침
            if vis1.w >= 32 and vis1.h >= 32 and vis2.w >= 32 and vis2.h >= 32:
                inter = intersect_area(vis1, vis2)
                if inter > 0:
                    min_a = min(vis1.area, vis2.area)
                    if min_a > 0 and (inter / min_a) > OVERLAP_RATIO_LIMIT:
                        issues.append(Issue(
                            fname, "clickable_overlap",
                            f"다른 부모 클릭 요소 겹침 ({inter / min_a:.0%}): {node_label(c1)} vs {node_label(c2)}",
                            node_label(c1), str(vis1), str(vis2),
                        ))
                        continue

            # (b) uiautomator 가 떠 있는 오버레이에 가린 스크롤 안 단추의 경계를 32px 미만으로 잘라낸 경우 포착
            # (예: 떠 있는 먹구름 쫓기 단추가 4단 섬을 덮어 4단 섬이 [517,1055][635,1071](16px)로 찌그러짐)
            for (crushed_e, crushed_v, crushed_sr, overlay_e, overlay_v) in (
                (c1, vis1, sr1, c2, vis2),
                (c2, vis2, sr2, c1, vis1),
            ):
                if crushed_sr is None or overlay_v.w < 32 or overlay_v.h < 32:
                    continue
                if crushed_v.h >= 32 or crushed_v.w < 32:
                    continue
                # 스크롤 컨테이너 상/하단 경계에 걸려 잘린 것이 아니라, 스크롤 영역 안쪽의 떠 있는 오버레이 경계에 맞물려 잘린 경우
                horiz_overlap = min(crushed_v.x2, overlay_v.x2) - max(crushed_v.x1, overlay_v.x1)
                if horiz_overlap < crushed_v.w * 0.5:
                    continue
                flush_below_overlay = (
                    abs(crushed_v.y1 - overlay_v.y2) <= 4
                    and crushed_v.y1 > crushed_sr.y1 + 2
                    and crushed_v.y2 < crushed_sr.y2 - 2
                )
                flush_above_overlay = (
                    abs(crushed_v.y2 - overlay_v.y1) <= 4
                    and crushed_v.y1 > crushed_sr.y1 + 2
                    and crushed_v.y2 < crushed_sr.y2 - 2
                )
                if flush_below_overlay or flush_above_overlay:
                    issues.append(Issue(
                        fname, "clickable_overlap",
                        f"떠 있는 클릭 요소가 아래 클릭 요소를 가림(가시 높이 {crushed_v.h}px): {node_label(crushed_e)} vs {node_label(overlay_e)}",
                        node_label(crushed_e), str(crushed_v), str(overlay_v),
                    ))
                    break

    return issues


def collect_xml_files(inputs: Iterable[str]) -> list[Path]:
    files: list[Path] = []
    for raw in inputs:
        p = Path(raw)
        if p.is_dir():
            files.extend(sorted(p.rglob("*.xml")))
        elif p.is_file():
            files.append(p)
        else:
            print(f"경로를 찾을 수 없음: {p}", file=sys.stderr)
    return files


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Android uiautomator XML 넘침·잘림·높이 불일치 검사")
    parser.add_argument("inputs", nargs="+", help="검사할 .xml 파일 또는 폴더")
    parser.add_argument("--json", dest="json_out", help="결과를 JSON 파일로 저장")
    parser.add_argument("--screen-size", help="화면 해상도 강제 지정 (예: 1280x2856)")
    args = parser.parse_args(argv)

    screen_override = None
    if args.screen_size:
        w_s, h_s = args.screen_size.lower().split("x", 1)
        screen_override = (int(w_s), int(h_s))

    xml_files = collect_xml_files(args.inputs)
    if not xml_files:
        print("검사할 XML 파일이 없다.", file=sys.stderr)
        return 2

    allowed_ellipsis = load_allowed_ellipsis_strings()
    all_issues: list[Issue] = []
    per_file: dict[str, list[dict]] = {}

    for xp in xml_files:
        file_issues = check_xml(xp, allowed_ellipsis, screen_override)
        all_issues.extend(file_issues)
        per_file[str(xp)] = [asdict(i) for i in file_issues]
        status = "PASS" if not file_issues else f"FAIL ({len(file_issues)})"
        print(f"[{status}] {xp.name}")
        for issue in file_issues:
            print(f"  - {issue.kind}: {issue.detail} | {issue.node_label} {issue.bounds}")

    print(f"\n요약: XML {len(xml_files)}개 검사 · 위반 {len(all_issues)}건 (허용 말줄임 문구 {len(allowed_ellipsis)}종)")

    if args.json_out:
        out_path = Path(args.json_out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(
            json.dumps(
                {
                    "files_checked": len(xml_files),
                    "total_issues": len(all_issues),
                    "allowed_ellipsis_count": len(allowed_ellipsis),
                    "results": per_file,
                },
                ensure_ascii=False,
                indent=2,
            ),
            encoding="utf-8",
        )

    return 0 if not all_issues else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
