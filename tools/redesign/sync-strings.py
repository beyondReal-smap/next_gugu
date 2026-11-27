#!/usr/bin/env python3
"""재디자인 V1 iOS 단위의 문구 반영 — catalog.py sync 를 돌리고, iOS 에서 사라진 키가 Android 를 깨지 않게 정리한다
(계획서 .claude/plans/redesign-v1.md 4-3 "Android 순서 함정").

iOS 가 문구를 지우고 sync 하면 카탈로그에서 키가 빠진다. 그 키가
  - Android 코드가 아직 참조하는 리소스면 → tools/i18n/android-only.d/redesign-pending.json 으로 옮긴다
    (값·번역·주석을 지우기 직전 카탈로그에서 그대로 가져온다. Android 같은 단위가 끝나면 그 파일에서 지운다)
  - Android 가 참조하지 않는 리소스면 → tools/i18n/android-keys.json 에서 이름을 뺀다
    (남겨 두면 android.py gen 이 "android-keys.json 키가 원본에 없습니다"로 멈춘다)
반대로 보류 파일의 키가 다시 카탈로그에 들어오면(같은 문구를 iOS 가 다시 씀) 보류 파일에서 뺀다 — 두 곳에 있으면 android.py 가 멈춘다.

사용: python3 tools/redesign/sync-strings.py          sync + 정리
      python3 tools/redesign/sync-strings.py --dry    sync 없이 지금 카탈로그 기준으로 정리할 것만 보여 준다(파일 안 고침)
      python3 tools/redesign/sync-strings.py --pending tools/i18n/android-only.d/redesign-pending-u5.json --keep-keys
          Android 레인이 같은 때에 android.py name(android-keys.json 쓰기)·보류 파일을 고치고 있을 때.
          --pending: 기본 보류 파일 대신 이 단위 전용 파일에 옮긴다(같은 형식).
          --keep-keys: android-keys.json 을 고치지 않는다 — Android 가 참조하지 않는 키도 이름표에서 빼는 대신 보류 파일로 옮긴다
          (gen 은 참조하는 이름만 내보내므로 Android 화면은 그대로다. Android 같은 단위가 끝나면 그 파일에서 지운다)
"""
from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/i18n"))
import android  # noqa: E402  (tools/i18n/android.py)

CATALOG = ROOT / "native-ios/Gugu/Resources/Localizable.xcstrings"
PENDING = ROOT / "tools/i18n/android-only.d/redesign-pending.json"
LANGS = ("en", "ja", "hi", "vi", "id")


def live_strings(catalog: dict) -> dict:
    return {k: v for k, v in catalog["strings"].items() if v.get("extractionState") != "stale"}


def pending_entry(key: str, entry: dict, name: str) -> dict:
    locs = entry.get("localizations", {})
    out: dict = {"name": name}
    ko = android._unit(locs["ko"]) if "ko" in locs else key
    if ko != key:
        out["ko"] = ko
    translatable = entry.get("shouldTranslate", True)
    for lang in LANGS:
        if lang not in locs:
            if translatable:
                raise SystemExit(f"지운 키에 {lang} 번역이 없다 — Android 로 옮길 수 없음: {key!r}")
            # 번역하지 않는 키(shouldTranslate false, 예 "/ %lld") — android.py sources() 처럼 원문을 그대로 쓴다
            out[lang] = ko
            continue
        out[lang] = android._unit(locs[lang])
    # 주석은 strings.xml 에 그대로 찍히므로 원래 값을 둔다 — 바꾸면 Android 생성물이 달라져 android.py check 가 실패한다
    if entry.get("comment"):
        out["comment"] = entry["comment"]
    if not entry.get("shouldTranslate", True):
        out["translatable"] = False
    return out


def main(dry: bool, pending_path: Path, keep_keys: bool) -> None:
    before = live_strings(json.loads(CATALOG.read_text(encoding="utf-8")))
    if not dry:
        subprocess.run([sys.executable, str(ROOT / "tools/i18n/catalog.py"), "sync"], check=True)
    after = live_strings(json.loads(CATALOG.read_text(encoding="utf-8")))

    keys = android.load_keys()
    used = android.referenced()
    pending = json.loads(pending_path.read_text(encoding="utf-8")) if pending_path.exists() else {}

    removed = sorted(set(before) - set(after))
    moved, dropped = [], []
    for key in removed:
        name = keys.get(key)
        if name is None:
            continue
        if name in used or keep_keys:
            pending[key] = pending_entry(key, before[key], name)
            moved.append(f"{name}  {key!r}" + ("" if name in used else "  (Android 미참조)"))
        else:
            del keys[key]
            dropped.append(f"{name}  {key!r}")
    back = sorted(k for k in pending if k in after)
    for key in back:
        del pending[key]

    print(f"iOS 에서 사라진 키 {len(removed)}개 — Android 보류로 옮김 {len(moved)}, 이름표에서 뺌 {len(dropped)}, "
          f"카탈로그로 돌아와 보류에서 뺌 {len(back)}")
    for line in moved:
        print(f"  보류: {line}")
    for line in dropped:
        print(f"  이름 뺌: {line}")
    for key in back:
        print(f"  복귀: {key!r}")
    if dry:
        return
    if not keep_keys:
        android.save_keys(keys)
    pending_path.write_text(json.dumps(dict(sorted(pending.items())), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(pending_path.relative_to(ROOT))


if __name__ == "__main__":
    args = sys.argv[1:]
    path = PENDING
    if "--pending" in args:
        path = (ROOT / args[args.index("--pending") + 1]).resolve()
        if path.parent != PENDING.parent:
            raise SystemExit(f"--pending 은 {PENDING.parent.relative_to(ROOT)} 안의 파일이어야 android.py 가 읽는다: {path}")
    main("--dry" in args, path, "--keep-keys" in args)
