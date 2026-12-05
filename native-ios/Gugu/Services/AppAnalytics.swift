import Foundation
import StoreKit
import FirebaseAnalytics

// 이용 통계(Firebase Analytics) — 이벤트 이름·파라미터를 이 파일 한곳에서 정한다.
// Android services/AppAnalytics.kt 와 이름·파라미터를 똑같이 맞춘다 (GA 속성 하나에 두 앱 스트림이 모인다).
// 아동 대상 앱: 사용자 ID·이메일·자유 입력 문자열은 보내지 않는다. 파라미터는 정해 둔 열거값과 숫자만 쓴다.
// 광고 ID(IDFA)는 FirebaseAnalyticsCore 라 읽지 않고, IDFV·광고 개인화 신호는 Info.plist 에서 끈다 (project.yml).

/// 화면 이름 — screen_view 의 screen_name
enum AnalyticsScreen: String {
    case onboarding, home, map, treasure, island, tableStudy = "table_study", session, wardrobe
    case gameStairs = "game_stairs", gameMonster = "game_monster", gameBingo = "game_bingo", gameTrain = "game_train"
}

/// 페이월로 가는 요청이 어디서 나왔는지 — 보호자 확인 전 단계 (paywall_request)
enum PaywallSource: Equatable {
    /// 잠긴 학습 모드 카드 (모드 이름을 붙인다)
    case lockedMode(GameMode)
    /// 게임 체험 판(10문제)이 끝난 뒤
    case trialEnd(Minigame)
    /// 알림을 눌러 들어옴
    case push

    var value: String {
        switch self {
        case .lockedMode(let mode): return "locked_\(mode.rawValue)"
        case .trialEnd(let game): return "trial_\(game.rawValue)"
        case .push: return "push"
        }
    }
}

enum AnalyticsEvent: Equatable {
    case screen(AnalyticsScreen)
    case learnStart(mode: GameMode, table: Int?, review: Bool)
    case learnEnd(mode: GameMode, table: Int?, correct: Int, total: Int, durationMs: Int, partial: Bool)
    case gameStart(Minigame, table: Int?, trial: Bool)
    case gameEnd(Minigame, score: Int, trial: Bool, trialDone: Bool, partial: Bool)
    case paywallRequest(PaywallSource)
    case paywallView
    case purchaseResult(PurchaseResult)
    case restoreResult(success: Bool)
    case onboardingComplete

    /// GA 이벤트 이름 (40자 이하, 영문 소문자·밑줄)
    var name: String {
        switch self {
        case .screen: return AnalyticsEventScreenView
        case .learnStart: return "learn_start"
        case .learnEnd: return "learn_end"
        case .gameStart: return "game_start"
        case .gameEnd: return "game_end"
        case .paywallRequest: return "paywall_request"
        case .paywallView: return "paywall_view"
        case .purchaseResult: return "purchase_result"
        case .restoreResult: return "restore_result"
        case .onboardingComplete: return "onboarding_complete"
        }
    }

    /// GA 파라미터 — 단(table)은 섞어서(nil)를 0 으로 보낸다. 참·거짓은 0/1 (GA 보고서에서 숫자로 합산되게)
    var parameters: [String: AnyHashable] {
        switch self {
        case .screen(let screen):
            return [AnalyticsParameterScreenName: screen.rawValue, AnalyticsParameterScreenClass: screen.rawValue]
        case let .learnStart(mode, table, review):
            return ["mode": mode.rawValue, "table": table ?? 0, "review": review ? 1 : 0]
        case let .learnEnd(mode, table, correct, total, durationMs, partial):
            return ["mode": mode.rawValue, "table": table ?? 0, "correct": correct, "total": total,
                    "duration_sec": durationMs / 1000, "partial": partial ? 1 : 0]
        case let .gameStart(game, table, trial):
            return ["game": game.rawValue, "table": table ?? 0, "trial": trial ? 1 : 0]
        case let .gameEnd(game, score, trial, trialDone, partial):
            return ["game": game.rawValue, "score": score, "trial": trial ? 1 : 0,
                    "trial_done": trialDone ? 1 : 0, "partial": partial ? 1 : 0]
        case .paywallRequest(let source):
            return ["paywall_source": source.value]
        case .paywallView, .onboardingComplete:
            return [:]
        case .purchaseResult(let result):
            return ["result": result.analyticsValue]
        case .restoreResult(let success):
            return ["success": success ? 1 : 0]
        }
    }
}

private extension PurchaseResult {
    var analyticsValue: String {
        switch self {
        case .ok: return "ok"
        case .cancelled: return "cancelled"
        case .pending: return "pending"
        case .error: return "error"
        }
    }
}

/// 학습·게임 엔진(메인 액터 밖 클래스)에서도 부르므로 액터에 묶지 않는다. Firebase logEvent 는 스레드 안전하다
enum AppAnalytics {
    /// 이벤트를 받는 곳 — 테스트는 기록용 클로저로 바꾼다. 기본은 Firebase (start() 전에는 아무것도 하지 않음)
    nonisolated(unsafe) static var sink: (AnalyticsEvent) -> Void = firebaseSink

    /// Firebase 를 구성하고 start() 를 마쳤는지 — 구성 파일 없는 Debug 빌드·단위 테스트는 false
    nonisolated(unsafe) private static var started = false

    /// 보호자 설정 › 이용 통계 보내기 — 저장값이 없으면 켜짐. 아동 앱이라 보호자가 언제든 끌 수 있게 둔다(개인정보 방침 제6항)
    static let allowedKey = "gugu.analytics"
    nonisolated(unsafe) private(set) static var allowed: Bool = (Persistence.string(allowedKey) ?? "1") == "1"

    static func log(_ event: AnalyticsEvent) { sink(event) }

    /// StoreKit 2 거래 — Firebase 가 자동으로 잡지 못해서 검증된 거래를 직접 넘긴다 (in_app_purchase 이벤트로 기록됨)
    static func logTransaction(_ transaction: Transaction) {
        guard started, allowed else { return }
        Analytics.logTransaction(transaction)
    }

    /// FirebaseApp.configure() 직후 한 번 (RemotePush.configure). Info.plist 에서 수집을 꺼 두었으므로 여기서 켠다.
    /// Debug 빌드는 시뮬레이터·화면 촬영 자동화 기록이 운영 통계에 섞이지 않게, -FIRDebugEnabled 실행 인자로
    /// DebugView 를 볼 때만 켠다. 설정은 기기에 남으므로 매 실행 명시적으로 정한다
    static func start() {
        started = true
        applyCollection()
    }

    /// 보호자가 스위치를 바꿀 때 (PrefsStore). 끄면 수집을 멈추고 기기에 쌓인 통계와 앱 인스턴스 ID 를 지운다 —
    /// 다시 켜면 새 ID 로 시작해 끄기 전 기록과 이어지지 않는다
    static func setAllowed(_ on: Bool) {
        allowed = on
        Persistence.setString(on ? "1" : "0", key: allowedKey)
        guard started else { return }
        applyCollection()
        if !on { Analytics.resetAnalyticsData() }
    }

    private static var buildAllows: Bool {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains("-FIRDebugEnabled")
        #else
        true
        #endif
    }

    private static func applyCollection() {
        let enabled = buildAllows && allowed
        Analytics.setAnalyticsCollectionEnabled(enabled)
        print("[Analytics] 수집", enabled ? "켜짐" : (allowed ? "꺼짐 (Debug — -FIRDebugEnabled 로 켬)" : "꺼짐 (보호자 설정)"))
    }

    private static func firebaseSink(_ event: AnalyticsEvent) {
        guard started, allowed else { return }
        Analytics.logEvent(event.name, parameters: event.parameters)
    }
}
