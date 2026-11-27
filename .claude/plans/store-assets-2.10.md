# 스토어 소개 자료 — 재디자인 V1(2.10.0) 판

대표님 결정(2026-11-27): ko·en·ja / 새 월드 스타일 배경 / 스크린샷 + Play 피처 그래픽 + App Store 헤더·검색 결과. 글꼴 SUITE(일본어는 M PLUS Rounded 1c — SUITE 에 일본어 글리프 없음).

## 산출물 (store-assets/)
- `screenshots-2.10.0/compose.py` · `raw/<기기>-<언어>/NN-장면.png` · `<언어>/<세트>/NN-장면.png`
  - ios-phone 1320×2868 (iPhone 17 Pro Max 시뮬 실캡처) 9장
  - ios-ipad 2064×2752 (iPad Pro 13 M5) 9장 목표(지금 7장 — 아래)
  - play-phone 1080×2400 (Pixel 9 Pro 1280×2856 캡처) 8장
  - play-tablet-7·10 1600×2560 (Pixel Tablet) 8장
- `creative-2.10.0/creative.py` — 피처 그래픽 1024×500, 헤더 21:9 3840×1646, 검색 결과 3:2 3840×2560 × ko·en·ja

## 장면 (iPhone 9 / 나머지 8 — report 앞 treasure 빼기)
1 home(로고) · 2 map · 3 stairs · 4 monster · 5 island(배우기·풀기·놀기) · 6 table(소리로 외우기) · 7 wardrobe · 8 treasure · 9 report (session 은 키패드만 보여 뺌)

## 단계
1. 빌드: iOS Debug(시뮬) · Android debug APK → 촬영 기기 설치
2. 촬영: tools/redesign/shoot.sh(--seed v1, GUGU_PREMIUM=1) · shoot-game-ios.sh · 상태바 고정(9:41, 배터리 가득)
3. 검수: 언어별 원본 대조표 — 번역 누락·잘림·디버그 흔적 없는지
4. 합성: compose.py → 대조표로 확인
5. 크리에이티브: creative.py
6. 기록: 메모리 release-status, 이 계획 삭제

## 진행 (2026-11-27)
- 1~5 완료: 원본 108장(raw/ 4기기×3언어×9장면), 합성 120장(언어마다 iPhone 9·iPad 7·Play 폰 8·Play 태블릿 7형/10형 각 8), 크리에이티브 9장. 커밋 9b827e1.
- iPad 세트는 몬스터·꾸미기 제외(앱 배치 결함 — 아래). 앱 고치면 capture-ios.sh <iPad udid> <언어> raw/ipad-<언어> monster wardrobe → compose.py 의 ios-ipad 목록 되돌리기.
- 발견한 앱 결함: ① iPad 13 몬스터 답 타일이 몬스터를 덮음 ② iPad 13 꾸미기 구구 그림이 제목을 덮음 ③ iOS ja 섬 시트 "九九モンスター" 장음 ー 가 혼자 줄바꿈.
- 촬영 기기: 시뮬 "Gugu Store 17PM"(76C5B5D2…, 새로 만듦)·iPad Pro 13 M5(2820796D…)·에뮬 Pixel 9 Pro·Pixel Tablet(세로 user_rotation 1).
- 업로드(대표님 지시, 11-27): ASC 2.10.0(cf222b30) ko·en-US·en-GB·ja 의 APP_IPHONE_67 9장·APP_IPAD_PRO_3GEN_129 7장 교체(64장 COMPLETE, 글은 gugu-b5 담당이라 안 건드림). Play edit 10253262499962202109 커밋 — 4개 언어 폰·7형·10형 8장씩 + 피처 그래픽. 헤더·검색 결과(21:9·3:2)는 ASC API 대상 아님 — 쓸 곳(Today 탭·인앱 이벤트·Apple Ads)이 생기면 그때 올림.
- 업로드 스크립트: 스크래치패드 store/asc_shots.py(--only·--types 로 세트 일부만 교체)·play_images.py. Play 키는 play.properties 경로가 아니라 ~/Downloads/코드·프로젝트/인증키/ 에 있음.
- 남은 것: gugu-b5 결함 수정 빌드 → iPad monster·wardrobe(3언어)·iPhone ja island 재촬영 → compose.py ios-ipad 목록 되돌림 → 재합성 → `asc_shots.py --types ipad` 전체 + `--only ja --types iphone` 재업로드(Play 는 Android 정상이라 그대로) → 커밋 → 이 계획 삭제.
- 헤더·검색 결과(11-27): 자산 보관함 `header-2100-*`·`search-2100-*` 6개 → 심사 제출 6cce8749(WAITING_FOR_REVIEW). 승인 + 2.10.0 출시 뒤 버전 페이지 언어별로 게시.
- 결함 수정 e4072a0 반영(11-27 20:2x): iPad monster·wardrobe(3언어)·iPhone ja island 재촬영 → compose.py ios-ipad 9장면 복귀·재합성 → ASC iPad 4개 언어 9장·ja iPhone 9장 교체(COMPLETE). Play 는 그대로.
- 남은 것: 헤더·검색 결과 심사(6cce8749) 승인 확인, 2.10.0 출시 후 이 계획 삭제.
