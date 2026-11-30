import XCTest
import SwiftUI
@testable import Gugu

/// 이용 통계(AppAnalytics) — 이벤트 이름·파라미터 계약(Android 와 같은 이름), 게임 엔진이 판마다 시작·끝을 한 번씩 남기는지.
/// Firebase 대신 기록용 싱크를 끼워 확인한다
final class AnalyticsTests: XCTestCase {

    private var logged: [AnalyticsEvent] = []
    private var savedSink: ((AnalyticsEvent) -> Void)!

    override func setUp() {
        super.setUp()
        logged = []
        savedSink = AppAnalytics.sink
        AppAnalytics.sink = { [unowned self] in self.logged.append($0) }
    }

    override func tearDown() {
        AppAnalytics.sink = savedSink
        super.tearDown()
    }

    // MARK: - 계약

    /// 이름은 GA 규칙(40자 이하, 소문자·숫자·밑줄)을 지키고, Android 와 같은 이름을 쓴다
    func testEventNamesMatchContract() {
        let cases: [(AnalyticsEvent, String)] = [
            (.screen(.home), "screen_view"),
            (.learnStart(mode: .practice, table: 2, review: false), "learn_start"),
            (.learnEnd(mode: .practice, table: 2, correct: 8, total: 10, durationMs: 41_900, partial: false), "learn_end"),
            (.gameStart(.stairs, table: nil, trial: true), "game_start"),
            (.gameEnd(.monster, score: 5, trial: false, trialDone: false, partial: true), "game_end"),
            (.paywallRequest(.push), "paywall_request"),
            (.paywallView, "paywall_view"),
            (.purchaseResult(.cancelled), "purchase_result"),
            (.restoreResult(success: true), "restore_result"),
            (.onboardingComplete, "onboarding_complete"),
        ]
        for (event, name) in cases {
            XCTAssertEqual(event.name, name)
            XCTAssertLessThanOrEqual(event.name.count, 40)
            XCTAssertNotNil(event.name.range(of: "^[a-z][a-z0-9_]*$", options: .regularExpression), event.name)
            for key in event.parameters.keys {
                XCTAssertNotNil(key.range(of: "^[a-z][a-z0-9_]*$", options: .regularExpression), key)
            }
        }
    }

    /// 섞어서(nil) 단은 0, 참·거짓은 0/1, 시간은 초 단위로 보낸다
    func testParameters() {
        XCTAssertEqual(AnalyticsEvent.learnEnd(mode: .timeAttack, table: nil, correct: 7, total: 10,
                                               durationMs: 41_900, partial: true).parameters,
                       ["mode": "timeAttack", "table": 0, "correct": 7, "total": 10, "duration_sec": 41, "partial": 1])
        XCTAssertEqual(AnalyticsEvent.screen(.tableStudy).parameters,
                       ["screen_name": "table_study", "screen_class": "table_study"])
        XCTAssertEqual(AnalyticsEvent.paywallRequest(.lockedMode(.survival)).parameters, ["paywall_source": "locked_survival"])
        XCTAssertEqual(AnalyticsEvent.paywallRequest(.trialEnd(.monster)).parameters, ["paywall_source": "trial_monster"])
        XCTAssertEqual(AnalyticsEvent.purchaseResult(.pending).parameters, ["result": "pending"])
        XCTAssertEqual(AnalyticsEvent.gameStart(.stairs, table: 7, trial: false).parameters,
                       ["game": "stairs", "table": 7, "trial": 0])
    }

    /// 보호자가 끄면 저장값 "0" 으로 남아 다음 실행에도 꺼진 채로 시작하고, 다시 켜면 "1"
    func testGuardianSwitchPersists() {
        let before = AppAnalytics.allowed
        defer { AppAnalytics.setAllowed(before) }
        AppAnalytics.setAllowed(false)
        XCTAssertFalse(AppAnalytics.allowed)
        XCTAssertEqual(Persistence.string(AppAnalytics.allowedKey), "0")
        XCTAssertFalse(PrefsStore().analyticsOn)
        AppAnalytics.setAllowed(true)
        XCTAssertEqual(Persistence.string(AppAnalytics.allowedKey), "1")
        XCTAssertTrue(PrefsStore().analyticsOn)
    }

    // MARK: - 게임 엔진

    private let viewport = GameViewport(size: CGSize(width: 402, height: 874),
                                        safeArea: EdgeInsets(top: 62, leading: 0, bottom: 34, trailing: 0))

    private func makeStore() -> PlayRewardsStore {
        let key = "gugu.test.play.\(UUID().uuidString)"
        let adventureKey = "gugu.test.adventure.\(UUID().uuidString)"
        addTeardownBlock {
            for k in [key, adventureKey] {
                UserDefaults.standard.removeObject(forKey: k)
                Persistence.clearQuarantine(key: k)
            }
        }
        return PlayRewardsStore(key: key, adventureKey: adventureKey)
    }

    private func makeStairs(trial: Int?) -> StairsEngine {
        let engine = StairsEngine(start: .table(2), order: .sequential, topStep: 9, rewards: makeStore(),
                                  commit: LearningSpy().commit, random: SeededRandom.mulberry32(7), runsLoop: false)
        engine.setViewport(viewport)
        engine.start(trial: trial)
        return engine
    }

    private func gameEnds() -> [AnalyticsEvent] {
        logged.filter { if case .gameEnd = $0 { return true } else { return false } }
    }

    /// 체험 판: 시작 1번(trial=1), 결과 1번(trial_done=1) — 결과 뒤에 나가도 game_end 가 겹치지 않는다
    func testStairsTrialRoundLogsStartAndEndOnce() {
        let engine = makeStairs(trial: 2)
        XCTAssertEqual(logged.first, .gameStart(.stairs, table: 2, trial: true))
        for _ in 0..<2 {
            engine.enqueueTap(CGPoint(x: StairsCamera(size: viewport.size, centerY: 0)
                .laneCenterX(engine.session.current.correctLane), y: 600))
            engine.advance(1.0 / 60)
        }
        var i = 0
        while engine.result == nil && i < 10_000 { engine.advance(0.05); i += 1 }
        XCTAssertNotNil(engine.result)
        engine.abandon()
        XCTAssertEqual(gameEnds(), [.gameEnd(.stairs, score: 2, trial: true, trialDone: true, partial: false)])
    }

    /// 판 중간에 나가면 partial=1 로 한 번 — 나가기가 두 번 불려도(연타·화면 정리) 한 번
    func testStairsAbandonMidRoundLogsPartialEnd() {
        let engine = makeStairs(trial: nil)
        engine.abandon()
        engine.abandon()
        XCTAssertEqual(gameEnds(), [.gameEnd(.stairs, score: 0, trial: false, trialDone: false, partial: true)])
    }
}
