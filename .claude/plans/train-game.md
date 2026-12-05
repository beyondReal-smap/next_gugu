> 상태: 확정(2026-12-05). 대표님 결정: 게임=구구 기차, 무료=10문제 체험, Q1=A(엉뚱한 역 다녀오기 2초 잠금·시계 계속), Q2=A(맞힌 수 기준 1.2→0.6초, 고를 때까지 신호 앞 대기), Q3=A(도감 해금 종만·도감 미기록), Q4=A(홈 2×2). Q5·기본안은 추천안(고른 단 반복, 보너스 코인 없음, 부 지표 최고 연속, 2.12.0, "Gugu Train").
> 작업 위치: 워크트리 /Users/genie/SmapSource/gugu-train, 브랜치 feature/2.12.0-train(기준 db8f225 — reminder-variety 미커밋분은 gugu-2110 에 그대로 둠).

# 구현 계획 초안: 구구 기차 (D)

대표님, 계획 초안입니다. 코드는 고치지 않았습니다. 미리 말씀드릴 점이 둘 있습니다.
- 셸 도구가 없어서 `git show --stat 613cf10`은 실행하지 못했습니다. 연결 지점은 iOS·Android 소스와 테스트에서 `Bingo/bingo`를 grep한 결과로 다시 정리했습니다.
- 메모리 기록상 `gugu-2110`에는 `feature/reminder-variety` 작업이 아직 커밋되지 않은 채 남아 있습니다. 같은 폴더에서 기차 작업을 시작하면 두 작업이 섞입니다(5절).

## 요구사항 요약
옆에서 보는 화면에서 기차가 갈림길 3개 앞에 서면, 식에 맞는 역 표지판을 눌러 그쪽 선로로 들어가는 60초 게임입니다. 맞히면 몬스터 승객이 타고 칸이 하나 늘며, 점수는 칸 수입니다. 2~19단, 「곱하는 수」, 순서대로/무작위, 10문제 체험은 기존 게임 3종과 같은 방식으로 지원합니다.

---

## 1. 규칙 명세 — `TrainSession`

### 1-1. 기존 규칙에서 가져오는 것 (코드 확인 결과)
- **문제 내기와 채점 흐름**은 `StairsSession`을 따릅니다. 보기 3개가 3칸에 하나씩 놓이고, 누른 순간 한 번만 채점하며, 틀리면 같은 식을 보기만 섞어 다시 냅니다.
- **보기 만들기**는 `StairsSession.makeChoices(p, standing: 0, topStep:)`를 그대로 부릅니다. `standing: 0`은 보기 후보에서 빠지는 값이 없다는 뜻입니다.
- **무작위 식 고르기**는 `StairsSession.randomProblem(topStep:previous:)`를 그대로 부릅니다. 새로 공통 모듈을 만들지 않습니다. 대신 계단 규칙을 바꾸면 기차 골든 벡터도 같이 깨지므로, 이 연결을 파일 머리 주석에 적어 둡니다.
- **시계**는 `RoundClock()`(60초)입니다. 첫 탭에 시작하고 정답 공개는 0.6초입니다.
- **별 코인**은 `StarRules.forCorrect(streak:)`만 씁니다. 보너스는 없음을 추천합니다(대표님 확인).
- **채점은 화면 연출과 분리**합니다. `StairsEngine.tap`처럼 `session.jump`에서 바로 채점하고, 그림(`stage.land`)은 결과만 받아 움직입니다(`StairsEngine.swift:314-364` 확인). 기차도 `tap(lane:)`에서 바로 채점하고, 연출 길이는 세션이 가진 잠금 시간에서 읽습니다.

### 1-2. 상수 (값은 한 곳에 모읍니다)
| 상수 | 값 | 비고 |
|---|---|---|
| `lanes` | 3 | 0 위·1 가운데·2 아래 선로 |
| `tables` | `Problems.minTable...Problems.maxTable` (2~19) | 단 시트에서 고를 수 있는 범위 |
| `randomTables` | 2...9 | |
| `detourSec` | **2.0** | 틀렸을 때 잠금 시간. 정답 공개 0.6초 포함 — **대표님 확인 Q1** |
| `travelStartSec` / `travelStepSec` / `travelMinSec` | **1.2 / 0.05 / 0.6** | 정답 뒤 다음 갈림길까지 걸리는 시간 — **대표님 확인 Q2** |
| `speedBannerEvery` | 5 | 화면 표시용("기차가 빨라졌어요!"), 규칙에는 영향 없음 |

`travelSec(n) = max(0.6, 1.2 − 0.05 × (n − 1))`이며, n은 이번 정답까지 맞힌 수입니다. 첫 정답은 1.2초, 13번째 정답부터는 0.6초입니다. 화면 속도 배율은 `travelStartSec / travelSec(n)`으로 1.0~2.0배입니다.

### 1-3. 상태
`clock`, `current: TrainQuestion(id, problem, choices[3], correctLane, issuedAt)`, `cars`(= 맞힌 수 = 점수), `wrongCount`, `streak`, `bestStreak`, `stars`, `attempts`, `playTime`, `lock: TrainLock?`(`.travel(remaining)` 또는 `.detour(remaining, lane)`), `table`, `issuedCount`.

### 1-4. 문제 내는 규칙
- **순서대로**: 시작은 `table ?? pick(2...9)`의 ×1입니다. ×1부터 ×topStep까지 가고, 그 다음은
  - 단을 지정했으면 그 단 ×1로 돌아갑니다(빙고·몬스터 방식) — **Q5**
  - 지정하지 않았으면 직전 단과 다른 2~9단 ×1로 갑니다.
- **무작위**: `StairsSession.randomProblem`을 씁니다. 2~9단 × 1~topStep에서 고르고, 직전 식과 같으면 다시 뽑습니다. 단 지정은 받지 않습니다(precondition).

### 1-5. `tap(lane:)` 채점
1. 거절 순서: `clock.check(valid:)`(끝남 → 없는 칸 → 정답 공개 중) 다음에 `lock != nil`이면 **`.moving`**으로 거절합니다. `ActionReject`에 `moving` 한 줄을 추가합니다. iOS·Android 모두 `ActionReject`를 빠짐없이 나누는 switch/when이 없음을 grep으로 확인했습니다.
2. `markAction` 후 `AttemptRecord`를 하나 남깁니다(`given = choices[lane]`).
3. **정답**: `cars += 1`, 연속 정답과 별을 갱신하고, 다음 식과 보기를 이 자리에서 만듭니다(난수 사용). 그 다음 `lock = .travel(travelSec(cars))`로 잠급니다.
4. **오답**: `wrongCount += 1`, `streak = 0`, `clock.beginReveal()`을 부르고 `lock = .detour(2.0, lane)`로 잠급니다.
5. 반환값은 `.judged(TrainTapOutcome(attempt, carAdded))`입니다.

### 1-6. `tick(dt)` 순서
1. 끝나지 않았으면 `playTime += dt`, 그 다음 `clock.tick(dt)`. 0.6초 공개가 끝났다는 신호는 기차에서는 쓰지 않습니다.
2. 시계가 끝났으면 `lock = nil`로 두고 새 문제는 내지 않습니다(우회 중에 시간이 끝난 경우).
3. 잠금 시간을 줄여 0이 되면:
   - `.travel`: 이미 만들어 둔 `current`의 `issuedAt`만 지금 시각으로 다시 찍습니다. 응답 시간에 이동 시간이 섞이지 않게 하려는 것입니다.
   - `.detour`: 같은 식으로 보기만 새로 만들고(난수 사용) `id + 1`로 냅니다.

### 1-7. 승객 (난수 없음)
`static func passenger(carIndex:unlocked:) -> MonsterKind = allCases[carIndex % unlocked]`입니다. `unlocked = MonsterDex.unlockedCount(totalDefeated: rewards.dexTotal)`는 판을 시작할 때 엔진이 읽어 넘깁니다. 도감에는 기록하지 않습니다 — **Q3**.

### 1-8. 난수 쓰는 순서 (골든 벡터가 기대는 약속, Android도 같아야 함)
```
순서대로  생성: [table nil 이면 단 index(8)] → 보기
          정답: [×topStep 였고 table nil 이면 다음 단 index(8), 직전 단이면 다시] → 보기
무작위    생성: 식(단 index(8) → 곱하는 수 index(topStep), 직전과 같으면 둘 다 다시) → 보기
          정답: 식 → 보기
공통      보기(makeChoices): 오답 후보 섞기 → 정답+앞 2개 섞기
          우회가 끝난 tick: 같은 식으로 보기만
          이동 잠금이 끝날 때·승객 고르기: 난수 안 씀
```

### 1-9. 판 끝·체험·기록 (`BingoEngine` 방식 그대로)
- 체험: `trialLeft = trial − cars`이고, `cars >= trial`이면 `trialFinished` → `TrialEndPanel`입니다. 체험 수 전에 시간이 끝나면 일반 결과 창과 [다시 하기]를 띄웁니다.
- 결과 창: 주 지표 "기차 칸" = cars, 부 지표 "최고 연속" = bestStreak(대표님 확인).
- 저장: `rewards.recordRound(.train, score: cars, …)`로 `trainBest`를 남깁니다.
- 학습 기록: `RoundLearningLog(mode: .train, table: 순서대로이고 단을 지정했을 때만 그 단)`입니다.

---

## 2. 파일 트리와 연결 지점

### 2-1. 새 파일
```
native-ios/                                   native-android/app/src/
├─ Gugu/Core/Games/TrainSession.swift          main/java/.../core/games/TrainSession.kt
├─ Gugu/Features/Games/Train/                  main/java/.../features/games/train/
│   TrainEngine · TrainStage · TrainScene        TrainEngine · TrainStage · TrainScene
│   · TrainView                                  · TrainScreen
├─ Resources/Assets.xcassets/Games/train_*,    main/res/drawable-nodpi/game_train_*.webp,
│   icon_train ; World/portal_train             game_icon_train.webp, world_portal_train.webp
└─ GuguTests/TrainTests · TrainEngineTests     test/.../TrainTests.kt · TrainEngineTests.kt
```
카메라는 가로로만 따라가므로 `TrainStage` 안에 둡니다(별도 Camera 파일 없음).

### 2-2. 빙고 선례 기준 연결 지점

| # | 할 일 | iOS (`native-ios/Gugu/`) | Android (`.../gugudan/`) |
|---|---|---|---|
| 1 | `GameMode.train`, `isGame` | `Core/Models.swift:9,13` | `core/Models.kt:37,43` (`@SerialName("train")`) |
| 2 | `ModeDef .train` (timed 60초) | `Core/Modes.swift:86` | `core/Modes.kt:66` |
| 3 | 서버 모드 매핑 | 자동(`LearningRecord.swift:41`이 rawValue로 매핑, 없으면 practice) | **`core/learning/LearningRecord.kt:49`에 TRAIN 추가** |
| 4 | `PlayGame.train`·`trainBest`·디코딩·음수 검사 | `Core/Games/PlayRewards.swift:8-12,35,65,86,94` | `core/games/PlayRewards.kt:16,46,55,83` |
| 5 | `recordRound` 최고 기록 | `Store/PlayRewardsStore.swift:82` | `store/PlayRewardsStore.kt:187` |
| 6 | 미션 기록 | `Core/Games/DailyMissions.swift:163` `.train: break` | `DailyMissions.kt:114` (if 방식이라 고칠 것 없음, 확인만) |
| 7 | 순서 선택 기억 `train`(decodeIfPresent)·디버그 | `Store/GameOrderStore.swift:11-27,55,72,81` | `store/GameOrderStore.kt:25,30,69,93` |
| 8 | `Minigame.train`·`supports(table:)` | `Store/Router.swift:26,36` | `store/Stores.kt:126,137` |
| 9 | Minigame↔PlayGame 대응 | `Features/Home/HomeYard.swift:88,96` | `features/home/HomeYard.kt:143,149` |
| 10 | 문 바탕·칩 낭독·그림 | `Features/Home/GameDoor.swift:61,73,117` | `features/home/GameDoor.kt:91,142,207` |
| 11 | **홈 문 4장 배치** | `Features/Home/HomeView.swift:271-290` (+HomeFill doorRows) | `features/home/HomeScreen.kt:214-231,745-770` |
| 12 | 문 그라데이션·`portalTrain` | `DesignSystem/WorldTheme.swift:67,177` | `designsystem/WorldTheme.kt:97-110,138,170,545,560` |
| 13 | 이름·소개·썸네일 | `Features/Games/GameStyle.swift:11,19,28` | `features/games/GameStyle.kt:19,27,35` |
| 14 | 섬 시트 게임 타일 색 | `Features/Map/MethodTile.swift:337` | **`features/map/MethodTile.kt:575-580` (else 분기)** |
| 15 | 보물 탭 최고 기록 | `Features/Treasure/TreasureView.swift:435` | `features/treasure/TreasureScreen.kt:804-822` |
| 16 | 이용 통계 화면 이름 | `Services/AppAnalytics.swift:13` | `services/AppAnalytics.kt:23` |
| 17 | 게임 띄우기·디버그 훅 | `App/RootView.swift:26-28,123,194,263` | `MainActivity.kt:32,284-286,299,392,420` |
| 18 | Xcode 프로젝트 | `project.yml`이 폴더 단위라 xcodegen 재생성 | — |
| 19 | 문구 | `Resources/Localizable.xcstrings` | `res/values{,-ko,-ja,-hi,-vi,-in}/strings.xml`, `tools/i18n/android-keys.json` |
| 20 | 기존 테스트 | `GameEntryTests:10`, `HomeYardTests:50,169`, `GameLearningTests:342,347`, `LegacySaveTests:61`, `GuardianTests:298-300`, `GameOrderTests`, `MinigameTrialTests` | 같은 이름 `.kt` 6개 |
| 21 | 정답 공개 외 잠금 | `Core/Games/RoundClock.swift:15-19` `case moving` | `core/games/RoundClock.kt` |

- 따로 고칠 필요 없음: `PaywallSource.trialEnd(.train)`, GA의 `game` 값, `MinigameTrial`.
- **서버 변경 불필요**: `api/learning.py:120`의 mode Literal은 6가지 값뿐이고, `api/`에서 bingo·monster 문자열은 0건입니다. 즉 빙고도 서버를 고치지 않았고, 앱이 practice로 매핑해서 보냅니다. 기차도 같습니다.

---

## 3. 단계별 작업과 검증

| Phase | 작업 | 검증 기준 |
|---|---|---|
| 0 준비 | reminder-variety 미커밋분 처리(대표님 결정) → 새 워크트리 `gugu-train`, 브랜치 `feature/2.12.0-train`. 기준선 테스트 수 기록. 아트 의뢰를 병렬로 시작 | iOS·Android 전체 테스트 녹색, 숫자 기록 |
| 1 규칙 (양쪽 동시) | `TrainSession`·`ActionReject.moving` | **TrainTests (양쪽 같은 이름)**: `testSequentialStartsAtTimes1`, `testSequentialFixedTableLoops`, `testSequentialNilTableChangesAfterTop`, `testRandomOrderNoImmediateRepeat`, `testChoicesValidAllTablesAllTopSteps`(2~19 × 9/12/15/19), `testCorrectTapJudgedImmediatelyStartsTravel`, `testTapDuringTravelRejectedMoving`, `testTravelSecCurve`, `testWrongTapDetourThenSameProblemReshuffled`, `testTimeUpDuringDetourNoReissue`, `testIssuedAtRestampedAfterTravel`, `testPassengerCyclesUnlockedOnly`, `testRandomPlayNoDoubleJudge`(시드 5개×1,000탭), **골든 3개** `testGoldenSequentialSeed42Top9`·`testGoldenTable19Top12`·`testGoldenRandomSeed2026Top19`. 기대값 배열이 Swift·Kotlin에서 글자 그대로 같아야 함. 지금 BingoTests에는 골든 벡터가 없어서 이번에 기차부터 넣습니다 |
| 2 iOS 토대+화면 (임시 그림) | 연결 1-9·13·16·17·21, TrainEngine/Stage/Scene/View. 탭 큐 → ① 입력·채점 ② tick ③ 그림, 위아래 띠로 선로 판정. HUD는 [⏸]·칸·시간·코인(빙고 위치 재사용) | **TrainEngineTests**: `testTapScoredBeforeAnimationEnds`, `testTrialEndsAtTenCars`, `testTimeUpBeforeTrialShowsNormalResult`, `testPauseFreezesClockAndLock`, `testRestartDropsQueuedTaps`, `testAbandonCommitsPartialOnce`, `testResultSavesTrainBestAndStars`, `testLearningTableOnlyWhenFixedSequential`. 저장 호환: `LegacySaveTests`에 "train" 추가, trainBest·train 순서가 없는 옛 저장본이 0·순서대로로 읽히는지. 시뮬: `GUGU_GAME=train`, `GUGU_TRAIN_AUTOPLAY=10 GUGU_PREMIUM=0` → 체험 끝 창, `train:19` 넘침 없음, 쉬는 창 중 시계·잠금 정지, 백그라운드 복귀, `axe touch --down --up`으로 실제 탭 |
| 3 iOS 진입점 | 홈 문 4장, GameDoor, 섬 시트, 보물, MethodTile, GuardianTests 목록 | `GameEntryTests`(4종), `HomeYardTests`(문 4장·trainBest 칩), `GuardianTests`. 시뮬: iPhone SE·17·iPad 홈, 큰 글꼴 AX5, 밤 테마, 섬 시트 10단 이상에서 기차 열림 |
| 4 아트·현지화 | 최종 그림 넣기, 문구 약 40~50개 × 6개 언어 | `catalog.py check`, `LocalizationTests`·`CoreLocalizationTests`, ko·en·ja·hi 게임 화면 캡처 |
| 5 Android | 2~4를 그대로 옮김(MethodTile else 분기, LearningRecord 매핑 확인) | `testDebugUnitTest` 전체, 골든 일치, Pixel 에뮬레이터 `adb input tap`, `assembleRelease` |
| 6 버전·스토어 (마지막) | iOS 2.12.0(43) / Android vc34 제안, 출시 노트 4개 언어, 스크린샷, "게임 4종" 설명 | 심사 메모 4,000자 한도 확인, 2.11.0(iOS 42) 심사 결과 뒤 제출 |

---

## 4. 아트 목록

**다시 쓰는 그림**
- 승객: `monster_<24종>`
- 기관사: `gugu_idle/happy/oops/jump`, 그리고 `DressedGugu`로 옷장 장신구를 쓴 모습 — 운전석 창에 코드로 얹습니다
- 연기·구름: `sky_cloud_puff`
- 원경: `grass_hill`, `forest`, `sky_balloon/bird/rainbow`
- 문제 판·HUD: `card_jelly`, `badge_pill`
- 그 밖: `icon_coin`, `icon_hourglass`, `combo_flame`, `sparkle`, `star`

**새로 그릴 그림**
| 이름 | 용도 | 비고 |
|---|---|---|
| `train_engine` | 기관차 옆모습 | 운전석 창은 비워 둠(구구를 코드로 얹음) |
| `train_car` | 객차(몬스터가 앉아 고개를 내밂) | 1장만 그리고 단 색(`StairsEngine.tableColors`)을 입힘 |
| `train_sign` | 역 표지판(기둥+판) | 판은 비워 두고 숫자는 코드로 |
| `train_station` | 작은 역 지붕·승강장 | 3곳에 같이 씀 |
| `icon_train` | HUD 칸 배지·섬 시트 썸네일·시작 창 | Games |
| `portal_train` | 홈 문 그림(역·터널 입구) | World, `import-art-ios.py` SIZES에 추가 |
| (2차) `train_tunnel` 등 | 배경 변화 | 선택 |

**코드로 그리는 것**: 레일·침목·세 갈래 곡선(Path), 신호등, 속도선. 갈림 곡선은 화면 크기에 따라 모양이 달라져서 그림보다 코드가 맞습니다.

**만드는 방법**: 과거 관례를 따릅니다.
- codex-agy 스킬로 만듭니다. agy가 콘셉트를 만들고, 할당량에 막히면 codex image_generation으로 바꾸되 기존 그림을 view_image로 보여 화풍을 맞춥니다.
- 원본은 RGBA PNG(2000px 안팎)로 `.claude/scratch/train/art-final/`에 둡니다.
- iOS Games 그림은 universal 1x imageset, World 그림은 `import-art-ios.py`(pt×3 축소)로 넣습니다. Android는 `drawable-nodpi/game_*.webp`, `world_*.webp`입니다.
- 성공 여부는 위임 결과의 status가 아니라 **산출물 파일이 실제로 있는지**로 판정합니다(lessons 기록).
- 그림이 늦으면 같은 크기의 자리표시로 진행하고 Phase 4에서 바꿉니다.

---

## 5. 위험·미결정 사항

### 위험
| 위험 | 대응 |
|---|---|
| **iOS 문구 키 충돌**: `"최고 %lld칸"`·`"%lld칸"`은 이미 계단용(영어 "steps")으로 카탈로그에 있습니다(`Localizable.xcstrings:2867, 22492`). 같은 한국어 원문을 쓰면 기차가 "steps"로 번역됩니다 | 기차는 다른 원문을 씁니다(예: "최고 %lld칸 기차", "기차 %lld칸"). Android는 plurals 이름을 따로 둡니다(`best_cars`, `train_cars`) |
| 컴파일러가 못 잡는 곳: Android `MethodTile.kt:579`가 `else` 분기라 기차 타일이 조용히 빙고 분홍색으로 나옵니다. Android 미션은 if 방식입니다 | 2-2 표의 굵은 칸을 체크리스트로 따로 확인 |
| 홈 문 4장 → 화면 높이가 늘어나 작은 화면에서 스크롤이 생깁니다. HomeFill 줄 수 계산과 `tools/redesign/home-gaps-ios.py`도 영향을 받습니다 | 2×2로 줄 수를 2(세로로 쌓이면 4)로 고정, SE 캡처로 확인 |
| 세로 화면에서 칸이 늘면 기차가 화면 밖으로 나갑니다 | 보이는 칸 수에 상한을 두고 칸 배지로 총 수를 보여 줌 |
| 잠금 중 탭이 거절되면 아이는 "안 눌린다"고 느낄 수 있습니다 | 잠금이 끝날 때 신호등과 표지판이 뒤집히는 연출, 거절 소리는 약하게 |
| 계단 보기 함수를 같이 씀 | 계단 골든이 바뀌면 기차 골든도 함께 고침(주석 명시) |
| `gugu-2110`의 미커밋 reminder-variety와 섞임 | Phase 0에서 정리 후 새 워크트리 |

### 대표님께 여쭐 것 (각각 추천안 포함)
1. **오답 2초 손해 방식**
   - (추천 A) 우회 잠금 2초: 기차가 틀린 역으로 들어갔다 돌아 나오는 2초 동안 입력을 막고, 시계는 그대로 흐릅니다. 정답 공개 0.6초가 그 안에 들어갑니다. 기획의 "돌아가며"와 화면이 맞고, 공용 시계를 고치지 않아도 됩니다.
   - (B) 시계에서 2초를 바로 빼고 "−2초"를 띄운 뒤, 잠금은 0.6초만 둡니다.
2. **"빨라짐"의 뜻**
   - (추천 A) 정답 뒤 다음 갈림길까지 1.2초에서 정답마다 0.05초씩 줄어 최저 0.6초. 맞힌 수 기준이라 틀려도 느려지지 않습니다. 고르지 않으면 기차는 신호 앞에서 멈춰 기다립니다.
   - (B) 연속 정답 기준(틀리면 느려짐).
   - (C) 갈림길에 닿을 때까지 못 고르면 자동 오답 — 다른 게임에 없는 규칙이라 추천하지 않습니다.
3. **승객 몬스터**
   - (추천 A) 도감에서 해금된 종만 차례로 태우고, 도감·누적 처치에는 세지 않습니다. 전설 몬스터를 미리 보여 주지 않기 위해서입니다.
   - (B) 24종 모두 등장.
   - (C) 태운 승객을 도감에 "만남"으로 기록.
4. **홈 배치**
   - (추천 A) 2×2 격자(계단·몬스터 / 빙고·기차).
   - (B) 지금 2장 아래에 빙고·기차를 전체 폭으로 2줄.
5. **단을 고르고 순서대로 시작했을 때**
   - (추천 A) 고른 단 ×1 → ×「곱하는 수」를 반복합니다(빙고·몬스터와 같음). 학습 기록의 단도 그 단으로 남습니다.
   - (B) 계단처럼 끝나면 다른 단으로 넘어갑니다.

이견 없으시면 그대로 진행할 기본안: 보너스 코인 없음, 결과 창 부 지표는 "최고 연속", 새 미션 종류 없음(별·연속 미션에만 반영), 버전 2.12.0, 영어 이름 "Gugu Train"(일본어 이름은 번역 단계에서 제안).

---
이 계획에 의견이 있으시면 말씀해 주세요. 수정이 필요한 부분은 함께 논의하겠습니다.
## 6. 진행 기록 (2026-12-05)

- Phase 1~5 완료: 규칙 양쪽(TrainTests), iOS 화면·연결(545 통과), 문구 6개 언어, Android 이식(578 통과, Pixel 9 Pro 에뮬레이터 확인).
- Phase 6 버전·출시 노트: iOS 2.12.0(43)·Android 2.12.0(vc34), Play 출시 노트 ko·en-US·en-GB·ja.
- iOS 「이번 버전의 새로운 기능」은 제출 때 ASC 에 넣는다 — Play 출시 노트와 같은 문구(ko·en·ja).
- 스토어 스크린샷: 2.11.0 처럼 이번에는 바꾸지 않는다(대표님 결정 전). 기차 장면을 넣으려면 별도 촬영.
- iOS 제출은 2.11.0(42) 심사 결과 뒤. Android 는 vc34 업로드 가능.
