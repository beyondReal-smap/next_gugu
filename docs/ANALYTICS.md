# 앱 이용 통계 (Firebase용 Google 애널리틱스)

2026-11-30 도입. iOS·Android 네이티브 앱이 같은 GA4 속성에 같은 이벤트 이름으로 보낸다.

## 어디에 모이나

| 항목 | 값 |
|------|----|
| Firebase 프로젝트 | `gugu-adventure` (beyondrealsmap 계정) |
| GA 계정 / 속성 | 구구 어드벤처 (418534864, 2026-12-04 smap 계정에서 옮김 — 속성 번호·데이터 그대로) / **gugu-adventure (566243865)** |
| 스트림 | Android `16442828739` · iOS `16442830826` |
| 보고서 | https://analytics.google.com/analytics/web/#/a418534864p566243865/reports/intelligenthome |

## 아동 보호 설정 (변경 시 방침·스토어 신고도 같이 고칠 것)

| 위치 | 설정 |
|------|------|
| GA 속성 | Google 신호 끔 · 세부 위치·기기 데이터 끔 · 광고 개인 최적화 0/307 지역 · 이벤트·사용자 데이터 보관 2개월 |
| iOS | `FirebaseAnalyticsCore`(IDFA 없는 빌드) · Info.plist `GOOGLE_ANALYTICS_IDFV_COLLECTION_ENABLED=NO` · `GOOGLE_ANALYTICS_DEFAULT_ALLOW_AD_PERSONALIZATION_SIGNALS=NO` · 동의 기본값 `..._DEFAULT_ALLOW_AD_STORAGE`·`..._AD_USER_DATA=NO` · `GOOGLE_ANALYTICS_REGISTRATION_WITH_AD_NETWORK_ENABLED=NO` · `FirebaseAutomaticScreenReportingEnabled=NO` (모두 `native-ios/project.yml`) |
| Android | 매니페스트 `google_analytics_adid_collection_enabled` · `google_analytics_ssaid_collection_enabled` · `google_analytics_default_allow_ad_personalization_signals` · `google_analytics_automatic_screen_reporting_enabled` · `google_analytics_default_allow_ad_storage` · `google_analytics_default_allow_ad_user_data` = false · `AD_ID`·`ACCESS_ADSERVICES_AD_ID`·`ACCESS_ADSERVICES_ATTRIBUTION` 권한과 `android.ext.adservices` 라이브러리 제거 (`ManifestTests` 가 고정) |
| 공통 | 사용자 ID·이메일·자유 입력 문자열을 보내지 않는다. 파라미터는 열거값과 숫자만 |
| 보호자 끄기 | 보호자 화면 › 설정·계정 › **이용 통계 보내기** (기본 켜짐, 저장 키 `gugu.analytics`). 끄면 `setAnalyticsCollectionEnabled(false)` + `resetAnalyticsData()`(기기 통계·앱 인스턴스 ID 삭제), 싱크도 막는다. 다시 켜면 새 ID 로 시작. iOS `AppAnalytics.setAllowed` ← `PrefsStore.analyticsOn`, Android `AppAnalytics.setAllowed` ← `PrefsStore.updateAnalytics` |

## Debug 빌드

수집이 **꺼져** 있다 (시뮬레이터·화면 촬영 자동화 기록이 운영 통계에 섞이지 않게). DebugView 로 볼 때만 켠다.

- iOS: 실행 인자 `-FIRDebugEnabled` (이벤트 로그까지 보려면 `-FIRAnalyticsDebugEnabled` 추가)
- Android: `adb shell setprop debug.firebase.analytics.app site.smap.gugudan` 후 앱 재시작 (끄기: `setprop debug.firebase.analytics.app .none.`)
- 확인: GA → 관리 → 데이터 표시 → DebugView, 기기 목록에서 기기 선택

## 이벤트

코드: iOS `native-ios/Gugu/Services/AppAnalytics.swift`, Android `native-android/app/src/main/java/site/smap/gugudan/services/AppAnalytics.kt`. 이름·파라미터는 두 파일이 같아야 한다(양쪽 `AnalyticsTests` 가 고정).

| 이벤트 | 파라미터 | 언제 |
|--------|----------|------|
| `screen_view` | `screen_name`·`screen_class`: onboarding, home, map, treasure, island, table_study, session, wardrobe, game_stairs, game_monster, game_bingo | 맨 위 화면이 바뀔 때 (iOS RootView · Android RootScreen) |
| `learn_start` | `mode`, `table`(0=섞어서), `review`(0/1) | 학습 세션 한 판 시작 ("한 판 더" 포함) |
| `learn_end` | `mode`, `table`, `correct`, `total`, `duration_sec`, `partial`(0/1) | 학습 세션 끝 또는 중도 이탈(푼 문제가 있을 때만) |
| `game_start` | `game`(stairs/monster/bingo), `table`, `trial`(0/1) | 게임 한 판 시작·다시 하기 |
| `game_end` | `game`, `score`, `trial`, `trial_done`, `partial` | 결과 창이 뜰 때, 또는 결과 전에 나갈 때 (한 판에 한 번 — 엔진 `logRoundEnd` 가 막는다) |
| `paywall_request` | `paywall_source`: `locked_<mode>`, `trial_stairs`, `trial_monster`, `trial_bingo`, `push` | 아이가 보호자를 부름 / 결제 알림을 누름 (보호자 확인 전, 보호자 흐름이 비어 있을 때만 — 연타·중복 알림은 세지 않음) |
| `paywall_view` | — | 결제 화면이 뜸 (보호자 확인을 거친 요청 + 보호자 설정 → 평생 이용권에서 연 것) |
| `purchase_result` | `result`: ok, cancelled, pending, error | 구매 창이 끝남 |
| `in_app_purchase` | (Firebase 표준: 상품·금액·통화) | iOS: 검증된 StoreKit 2 거래를 `Analytics.logTransaction` · Android: Play 결제 자동 수집 — 실제 테스트 구매로 DebugView 확인 전 |
| `restore_result` | `success`(0/1) | 구매 복원 — 복원 뒤 이용권이 있는지(스토어 조회가 실패해도 이미 이용권이면 1) |
| `onboarding_complete` | — | 첫 화면 [시작하기] |

모드 값은 저장값(`practice`, `timeAttack`, `challenge`, `survival`, `missing`, `truefalse`)과 같다.

### 알려진 빈틈

- iOS 승인 요청(Ask to Buy)이 나중에 승인된 구매는 `in_app_purchase` 에 빠진다 (`purchase_result=pending` 으로만 보임). `Transaction.updates` 에서 기록하면 다른 기기·가족 공유 구매가 기기마다 매출로 겹쳐서 넣지 않았다.
- 보호자 화면(리포트·설정) 화면 이름은 남기지 않는다 — 여러 곳이 따로 띄운다.
- Android `in_app_purchase` 자동 수집은 Firebase 프로젝트의 **Google Play 연결**로 받는다 — 2026-11-30 연결함(Firebase › 프로젝트 설정 › 통합 › Google Play, 애널리틱스 통합만 켬, 앱 배포·Crashlytics 끔, "앱 1개 중 1개 연결됨"). 실제 테스트 구매로 아직 확인 안 함.

## 보고서에서 볼 것 (예시)

- 결제 깔때기: `paywall_request` → `paywall_view` → `purchase_result(ok)` (paywall_source 별, 설정에서 연 결제 화면이 view 에 섞이므로 1:1 은 아님)
- 체험 판 완주율: `game_end` 중 `trial=1` 이고 `trial_done=1` 인 비율
- 학습 이탈: `learn_end` 의 `partial=1` 비율 (mode 별)

맞춤 측정기준(mode·table·game·paywall_source·result 등)은 GA → 관리 → 맞춤 정의에서 이벤트 범위로 등록해야 보고서에 나온다.

## 스토어 신고 (2.10.1, 2026-11-30 반영함)

아래는 반영한 내용이다. 수집 항목을 바꾸면 같이 고칠 것.


- **App Store Connect · 앱 개인정보**: 기존 "기기 ID(앱 기능·개발자 광고, 연결됨)" 에 **분석** 목적 추가, **제품 상호작용(분석, 연결 안 됨, 추적 아님)**·**구매 내역(분석, 연결 안 됨)** 추가. 추적(Tracking) 없음 유지. `PrivacyInfo.xcprivacy` 와 같게.
- **Play Console · 데이터 보안**: 구매 내역·앱 상호작용·기기 또는 기타 ID 에 "애널리틱스" 목적 추가, 대략적인 위치(애널리틱스, 선택) 추가 — 모두 수집·공유 안 함·임시 처리 아님·사용자 선택 가능.
- **Play Console · 대상 연령·가족 정책**: Firebase Analytics 는 광고 SDK 가 아니지만 아동 대상 앱의 SDK 요건(광고 ID 미전송)을 매니페스트로 지킨다.
- **개인정보 방침**: 한·영·일 개정판 시행일 2026-11-30 으로 서버 `web/public`·`web/dist` 에 게시(2.10.1 운영 반영).
- **법률 검토 남음**: 이용 통계 기본 켜짐(사후 거부)이 괜찮은지 — 만 14세 미만 법정대리인 동의(방침 제11항), COPPA(앱 인스턴스 ID 가 '내부 운영 지원' 예외인지, 아니면 검증 가능한 보호자 동의 필요), GDPR 제8조 아동 동의(영어판 제15항은 '정당한 이익'으로 적음). 게시본에서는 내부 검토 주석을 뺐다.
- App Store 심사 메모 앞에 [2.10.1] 분석 문단 추가(IDFA·ATT·추적 없음, 보호자 끄기 경로).
