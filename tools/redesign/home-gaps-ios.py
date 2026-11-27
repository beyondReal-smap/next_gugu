#!/usr/bin/python3
"""iOS 홈 블록 간격 재기 — axe describe-ui JSON 에서 머리 줄·마당·미션 판·게임 문·탭 바 사이 거리를 센다.
(키 큰 화면 간격 상한 48, .claude/scratch/redesign/spec-homefill-cap.md · HomeView.swift HomeFill)

사용:
  /usr/bin/python3 tools/redesign/home-gaps-ios.py --ref <기준 휴대폰 json> <잴 json …>

화면 읽기 트리에는 카드 바탕·마당 장면 사각형이 없어 각 블록 안의 보이는 요소로 잰다:
  머리 줄 아래 = 연속·코인·보호자 단추 아래 끝,  마당 위 = 오늘의 섬 말풍선 위 끝,
  마당 아래 = Lv 딱지 아래 끝,  미션 판 위 = "오늘의 미션" 머리글 위 끝,  미션 판 아래 = 이번 주 도장 줄 아래 끝,
  문 위·아래 = 게임 문 단추,  탭 바 위 = 휴대폰 탭 바 묶음 위 끝(iPad 는 탭 단추 위 끝 − 기준에서 잰 차이),
  문 그림 칸 = 138 + (문 높이 − 기준 문 높이).
요소와 블록 끝 사이 안쪽 여백은 --ref(같은 언어, 늘리지 않은 기준 휴대폰 — 블록 간격 10)로 빼 실제 간격을 낸다.
머리 줄↔마당 값에는 마당 위 하늘에 더한 높이(HomeFill.scene)가 같이 들어 있다(장면 위에 붙는 여백이라 따로 안 보인다).
문↔탭 바는 보이는 거리 그대로(아래 안쪽 여백 16 + 내용 아래 빈칸 restingSlack 포함).
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

BLOCK_SPACING = 10.0
ART_HEIGHT = 138.0   # GameDoor.artHeight


def nodes(path: Path):
    stack = list(json.loads(path.read_text()))
    while stack:
        n = stack.pop()
        yield n
        stack += n.get("children") or []


def frame(n: dict) -> tuple[float, float, float, float]:
    f = n["frame"]
    return f["x"], f["y"], f["x"] + f["width"], f["y"] + f["height"]


def anchors(path: Path) -> dict[str, float]:
    by_id: dict[str, dict] = {}
    lv = heading = tab_bar = None
    plain: list[dict] = []
    screen_h = 0.0
    for n in nodes(path):
        uid, label, kind = n.get("AXUniqueId") or "", n.get("AXLabel") or "", n.get("type")
        if kind == "Application":
            screen_h = n["frame"]["height"]
        if uid:
            by_id.setdefault(uid, n)
        # 같은 이름 요소가 둘(숨은 탭)일 수 있어 홈 문 단추 밑 그림·첫 머리글만 쓴다
        if kind == "GenericElement" and uid == "" and n.get("children") and any(
                c.get("type") == "StaticText" and (c.get("AXLabel") or "").startswith(("Lv", "Cấp", "स्तर", "Level", "レベル"))
                for c in n["children"]):
            lv = lv or n
        if kind == "Heading" and heading is None and any(
                (c.get("AXLabel") or "") == "Games/flag" for c in n.get("children") or []):
            heading = n
        if kind == "GenericElement" and not uid and n.get("children"):
            plain.append(n)   # 이름 없는 묶음 — 도장 줄 후보
        if kind == "Group" and any((c.get("AXUniqueId") or "") == "tab.home" for c in n.get("children") or []):
            tab_bar = n   # 휴대폰 탭 바 묶음(iPad 는 이 묶음이 트리에 없다)
    chest_bottom, door_top = frame(by_id["home.chest"])[3], frame(by_id["home.door.stairs"])[1]
    # 도장 줄 = 보물상자 아래·문 위의 이름 없는 묶음
    stamps = next((n for n in sorted(plain, key=lambda n: n["frame"]["y"]) if chest_bottom <= n["frame"]["y"] < door_top), None)
    tab = by_id.get("tab.home")
    missing = [k for k, v in {"Lv": lv, "미션 머리글": heading, "도장 줄": stamps, "탭": tab}.items() if v is None]
    if missing:
        raise SystemExit(f"{path}: 못 찾음 {missing}")
    head_bottom = max(frame(by_id[k])[3] for k in ("home.streak", "home.coins", "guardian.key"))
    door = frame(by_id["home.door.stairs"])
    return {
        "screen_h": screen_h,
        "head→scene": frame(by_id["home.bubble"])[1] - head_bottom,
        "scene→missions": frame(heading)[1] - frame(lv)[3],
        "missions→doors": door[1] - frame(stamps)[3],
        "doors→tab_button": frame(tab)[1] - door[3],
        "tab_bar_inset": (frame(tab)[1] - frame(tab_bar)[1]) if tab_bar else None,
        "door_h": door[3] - door[1],
    }


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--ref", required=True, help="같은 언어 기준 휴대폰(늘리지 않음) describe-ui json")
    ap.add_argument("paths", nargs="+")
    args = ap.parse_args()
    ref = anchors(Path(args.ref))
    # 기준 화면의 블록 간격은 10 — 잰 거리 − 10 이 요소 ↔ 블록 끝 안쪽 여백
    inset = {k: ref[k] - BLOCK_SPACING for k in ("head→scene", "scene→missions", "missions→doors")}
    # 탭 바 위 끝은 휴대폰 트리에만 있다 — 탭 단추 위 끝과의 차이를 기준에서 재서 쓴다
    if ref["tab_bar_inset"] is None:
        raise SystemExit("--ref 에 탭 바 묶음이 없다(휴대폰 캡처를 기준으로)")
    print(f"기준 {args.ref}: 안쪽 여백 " + ", ".join(f"{k} {v:+.1f}" for k, v in inset.items()))
    for p in map(Path, args.paths):
        a = anchors(p)
        gaps = {k: a[k] - inset[k] for k in inset}
        # 문 그림 칸 = 기준 138 + 문 높이 늘어난 양(이름판 높이는 같은 언어라 같다). portal 그림 사각형은 잘림(clipped)을 안 따라 쓰지 않는다
        art = ART_HEIGHT + a["door_h"] - ref["door_h"]
        print(f"{p.name}: 화면 높이 {a['screen_h']:.0f}, 문 {a['door_h']:.1f} → 문 그림 칸 {art:.1f}")
        for k, v in gaps.items():
            note = " (하늘에 더한 높이 포함)" if k == "head→scene" else ""
            print(f"    {k:15s} {v:6.1f}{note}")
        print(f"    {'doors→tab':15s} {a['doors→tab_button'] - ref['tab_bar_inset']:6.1f} (보이는 거리, 탭 바 위 끝 = 탭 단추 − {ref['tab_bar_inset']:.0f})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
