import XCTest
@testable import Gugu

/// 보호자 리포트(단별 실력·한마디 경우)와 보호자 흐름(문·잠김·알림 이동) — 계획서 redesign-v1 2-2, 2-4, 6-1.
/// Android(GuardianTests.kt)와 같은 케이스를 미러링한다
final class GuardianTests: XCTestCase {

    /// 2026-11-24(화) — 14일 기간 첫날은 2026-11-11
    private let today = "2026-11-24"

    /// 단별 합계만 주면 그날 합계는 그 합으로 채운다
    private func day(_ date: String, _ tables: [Int: TableTally]?, misses: [String: Int] = [:],
                     correct: Int? = nil, wrong: Int? = nil) -> DayLogEntry {
        let values = Array((tables ?? [:]).values)
        return DayLogEntry(date: date,
                           correct: correct ?? values.map(\.correct).reduce(0, +),
                           wrong: wrong ?? values.map(\.wrong).reduce(0, +),
                           msSum: values.map(\.msSum).reduce(0, +),
                           misses: misses, tables: tables)
    }

    private func tally(_ correct: Int, of attempts: Int, ms: Int = 2000) -> TableTally {
        TableTally(correct: correct, wrong: attempts - correct, msSum: ms * attempts)
    }

    private func state(_ log: [DayLogEntry], mastery: [Int: TableMastery] = [:]) -> GameState {
        var s = GameState()
        s.dayLog = log
        s.tableMastery = mastery
        return s
    }

    // MARK: - TableSkills

    /// 오늘 포함 14일째(11-11)는 들어가고 15일째(11-10)와 오늘 뒤의 날(시계를 되돌린 기록)은 빠진다
    func testSkillWindowIsFourteenDaysIncludingToday() {
        XCTAssertEqual(TableSkills.windowStart(today: today), "2026-11-11")
        let log = [
            day("2026-11-10", [7: tally(100, of: 100)]),
            day("2026-11-11", [7: tally(3, of: 4, ms: 1000)]),
            day(today, [7: tally(2, of: 2, ms: 1500)]),
            day("2026-11-25", [7: tally(50, of: 50)]),
        ]
        let skill = TableSkills.build(log, today: today)[7]
        XCTAssertEqual(skill, TableSkill(table: 7, attempts: 6, correct: 5, msSum: 7000))
        XCTAssertEqual(skill?.avgMs, 1167)
    }

    /// 2~19단이 모두 나오고, 단별 합계가 없는 날(이 필드 전 저장본)과 범위 밖 단은 더하지 않는다
    func testSkillsCoverEveryTableAndSkipDaysWithoutTables() {
        let log = [
            day("2026-11-20", nil, misses: ["3x4": 2], correct: 20, wrong: 2),
            day("2026-11-21", [3: tally(4, of: 5), 1: tally(9, of: 9), 25: tally(9, of: 9)]),
        ]
        let skills = TableSkills.build(log, today: today)
        XCTAssertEqual(skills.keys.sorted(), Array(2...19))
        XCTAssertEqual(skills[3]?.attempts, 5)
        XCTAssertEqual(skills.values.map(\.attempts).reduce(0, +), 5)
        XCTAssertNil(skills[2]?.accuracy)
        XCTAssertNil(skills[2]?.avgMs)
        XCTAssertTrue(TableSkills.build(nil, today: today).values.allSatisfy { $0.status == .noRecord })
    }

    /// 문제 수 10개 미만은 판정하지 않고, 90% 이상 잘해요 · 70% 미만 약해요 · 그 사이 연습 중
    func testSkillStatusBoundaries() {
        func status(_ correct: Int, of attempts: Int) -> SkillStatus {
            TableSkill(table: 6, attempts: attempts, correct: correct, msSum: 0).status
        }
        XCTAssertEqual(status(0, of: 0), .noRecord)
        XCTAssertEqual(status(9, of: 9), .practicing, "9문제는 다 맞아도 연습 중")
        XCTAssertEqual(status(0, of: 9), .practicing, "9문제는 다 틀려도 약해요가 아니다")
        XCTAssertEqual(status(9, of: 10), .strong)
        XCTAssertEqual(status(89, of: 100), .practicing)
        XCTAssertEqual(status(7, of: 10), .practicing)
        XCTAssertEqual(status(14, of: 20), .practicing)
        XCTAssertEqual(status(69, of: 100), .weak)
        XCTAssertEqual(status(10, of: 10), .strong)
    }

    /// 약한 순 — 정확도 오름차순, 같으면 단 오름차순. 연습 중·잘해요·문제 수 부족은 빠진다
    func testWeakTablesSortedWeakestFirst() {
        let log = [day(today, [
            8: tally(6, of: 10), 7: tally(6, of: 10), 6: tally(5, of: 10),
            9: tally(9, of: 10), 4: tally(0, of: 5), 5: tally(8, of: 10),
        ])]
        XCTAssertEqual(TableSkills.weak(TableSkills.build(log, today: today)), [6, 7, 8])
        XCTAssertEqual(TableSkills.weak(TableSkills.build(nil, today: today)), [])
    }

    // MARK: - GuardianReport

    /// 2~9단은 늘 행이 있고, 10~19단은 기간 안에 기록이 있을 때만 나온다
    func testReportRowsShowTwoToNineAndRecordedHigherTables() {
        let log = [
            day("2026-11-01", [15: tally(5, of: 5)]),   // 기간 밖
            day(today, [12: tally(3, of: 4), 3: tally(2, of: 2)]),
        ]
        let report = GuardianReport.build(state(log), today: today)
        XCTAssertEqual(report.rows.map(\.table), [2, 3, 4, 5, 6, 7, 8, 9, 12])
        XCTAssertEqual(report.rows.first(where: { $0.table == 12 })?.attempts, 4)
        XCTAssertEqual(GuardianReport.build(state([]), today: today).rows.map(\.table), Array(2...9))
    }

    /// 자주 틀린 문제 — 같은 14일(단별 합계가 없는 날 포함), 많이 틀린 순(같으면 키 순), 최대 5개, 읽을 수 없는 키 제외
    func testReportTopMissesUseWindowAndLimit() {
        let log = [
            day("2026-11-10", nil, misses: ["2x2": 50], correct: 1, wrong: 50),   // 기간 밖
            day("2026-11-12", nil, misses: ["7x8": 2, "6x9": 1, "bad": 9], correct: 1, wrong: 3),
            day(today, [7: tally(1, of: 9)], misses: ["7x8": 2, "8x7": 3, "6x7": 1, "9x9": 1, "3x4": 1, "5x5": 1]),
        ]
        let report = GuardianReport.build(state(log), today: today)
        XCTAssertEqual(report.topMisses, [
            MissCount(key: "7x8", count: 4), MissCount(key: "8x7", count: 3),
            MissCount(key: "3x4", count: 1), MissCount(key: "5x5", count: 1), MissCount(key: "6x7", count: 1),
        ])
    }

    /// 한마디 경우 5가지 — 기록 없음, 약한 단 2개, 약한 단 1개, 계속(다음 섬), 모두 잘함(섞어서)
    func testReportHeadlineCases() {
        // 기록 없음: 비었거나 기간 밖 기록만
        XCTAssertEqual(GuardianReport.build(state([]), today: today).headline, .noRecord)
        XCTAssertEqual(GuardianReport.build(state([day("2026-11-01", [7: tally(1, of: 10)])]), today: today).headline,
                       .noRecord)

        // 약한 단 2개 이상 → 가장 약한 둘 (V1 시제품: 7단 58%·8단 62%)
        let twoWeak = state([day(today, [7: tally(58, of: 100), 8: tally(62, of: 100), 6: tally(71, of: 100),
                                         2: tally(98, of: 100)])])
        XCTAssertEqual(GuardianReport.build(twoWeak, today: today).headline, .weak(first: 7, second: 8))
        XCTAssertEqual(GuardianReport.build(twoWeak, today: today).weak, [7, 8])
        let threeWeak = state([day(today, [7: tally(58, of: 100), 8: tally(62, of: 100), 5: tally(60, of: 100)])])
        XCTAssertEqual(GuardianReport.build(threeWeak, today: today).headline, .weak(first: 7, second: 5))
        // 약한 단 1개
        let oneWeak = state([day(today, [6: tally(5, of: 10), 3: tally(10, of: 10)])])
        XCTAssertEqual(GuardianReport.build(oneWeak, today: today).headline, .weak(first: 6, second: nil))

        // 약한 단 없음 → 오늘의 섬: 2단이 잘해요라 로드맵 다음인 5단
        let noWeak = state([day(today, [2: tally(10, of: 10), 3: tally(3, of: 4)])])
        XCTAssertEqual(GuardianReport.build(noWeak, today: today).headline, .keepGoing(next: 5))

        // 약한 단 없음 + 남은 단이 모두 별 3개 → 섞어서
        var full: [Int: TableMastery] = [:]
        for t in Hints.roadmapTables { full[t] = TableMastery(stars: 3, bestAccuracy: 1, bestAvgMs: 900, plays: 2) }
        let allStrong = state([day(today, [4: tally(9, of: 10)])], mastery: full)
        XCTAssertEqual(GuardianReport.build(allStrong, today: today).headline, .allStrong)
    }

    /// 한마디 문장(한국어 원문) — 5경우. 약한 단 문장은 권하는 단(first)을 두 번 쓴다. 다른 언어는 CoreLocalizationTests
    func testReportHeadlineSentences() {
        XCTAssertEqual(ReportHeadline.noRecord.text, "최근 2주 동안 기록이 없어요. 아이와 함께 한 판 해 보세요.")
        XCTAssertEqual(ReportHeadline.weak(first: 7, second: nil).text,
                       "7단이 약해요. 오늘은 7단 「표 보고 외우기」부터 권해요.")
        XCTAssertEqual(ReportHeadline.weak(first: 7, second: 8).text,
                       "7단·8단이 약해요. 오늘은 7단 「표 보고 외우기」부터 권해요.")
        XCTAssertEqual(ReportHeadline.keepGoing(next: 5).text, "약한 단은 없어요. 오늘은 5단을 연습해 보세요.")
        XCTAssertEqual(ReportHeadline.allStrong.text, "모든 단을 잘해요! 섞어서 60초 챌린지에 도전해 보세요.")
    }

    /// 리포트가 권하는 단(약한 단 첫째)과 아이 말풍선(오늘의 섬)이 같은 단이고, 이번 주는 WeeklyReport 와 같다
    func testReportAgreesWithTodayIslandAndWeek() {
        let log = [day("2026-11-23", [9: tally(4, of: 10), 7: tally(5, of: 10)], misses: ["9x6": 3])]
        let s = state(log)
        let report = GuardianReport.build(s, today: today)
        XCTAssertEqual(report.headline, .weak(first: 9, second: 7))
        XCTAssertEqual(TodayIsland.pick(mastery: s.tableMastery, skills: TableSkills.build(s.dayLog, today: today)),
                       .table(9, reason: .weak))
        XCTAssertEqual(report.week, WeeklyReport.build(log, today: today))
    }

    // MARK: - GuardianFlow

    private let steps: [GuardianStep] = [
        .idle, .kidLocked(.missing), .holding(.report), .holding(.settings(focus: .notifications)), .holding(.paywall),
        .open(.report), .open(.settings(focus: .notifications)), .open(.paywall),
    ]
    private let events: [GuardianEvent] = [
        .tapKey, .tapLocked(.truefalse), .callGuardian, .holdCompleted, .birthYearPassed,
        .route(.report), .route(.settings(focus: .notifications)), .route(.paywall),
        .dismiss, .resumed(awaySeconds: 0), .resumed(awaySeconds: 299), .resumed(awaySeconds: 300), .resumed(awaySeconds: 3600),
    ]

    /// 계획서 2-2 표의 줄 — (지금, 사건, 다음)
    private var specRows: [(GuardianStep, GuardianEvent, GuardianStep)] {
        var rows: [(GuardianStep, GuardianEvent, GuardianStep)] = [
            (.idle, .tapKey, .holding(.report)),
            (.idle, .tapLocked(.truefalse), .kidLocked(.truefalse)),
            (.idle, .callGuardian, .holding(.paywall)),
            (.kidLocked(.missing), .callGuardian, .holding(.paywall)),
        ]
        for d in [GuardianDestination.report, .settings(focus: .notifications), .paywall] {
            rows.append((.idle, .route(d), .holding(d)))
        }
        for d in [GuardianDestination.report, .settings(focus: .notifications), .paywall] {
            rows.append((.holding(d), .holdCompleted, .open(d)))
            rows.append((.holding(d), .birthYearPassed, .open(d)))
        }
        for open in steps {
            guard case .open = open else { continue }
            for d in [GuardianDestination.report, .settings(focus: .notifications), .paywall] {
                rows.append((open, .route(d), .open(d)))
            }
        }
        for s in steps where s != .idle {
            rows.append((s, .dismiss, .idle))
            rows.append((s, .resumed(awaySeconds: 300), .idle))
            rows.append((s, .resumed(awaySeconds: 3600), .idle))
        }
        return rows
    }

    func testFlowFollowsSpecTable() {
        for (step, event, next) in specRows {
            XCTAssertEqual(GuardianFlow.reduce(step, event), next, "\(step) + \(event)")
        }
    }

    /// 표에 없는 조합은 모두 그대로 — 빠른 두 번 누르기 같은 정상 입력이라 무시한다
    func testFlowIgnoresEveryOtherCombination() {
        let rows = specRows
        var checked = 0
        for step in steps {
            for event in events where !rows.contains(where: { $0.0 == step && $0.1 == event }) {
                XCTAssertEqual(GuardianFlow.reduce(step, event), step, "\(step) + \(event)")
                checked += 1
            }
        }
        XCTAssertGreaterThan(checked, 40)
    }

    /// 앱을 떠났다 오면 300초 이상일 때만 잠근다 (299초 유지, 300초 잠금)
    func testFlowRelocksAfterFiveMinutesAway() {
        XCTAssertEqual(GuardianFlow.relockAfterAwaySeconds, 300)
        for step in [GuardianStep.kidLocked(.survival), .holding(.paywall), .open(.settings(focus: nil))] {
            XCTAssertEqual(GuardianFlow.reduce(step, .resumed(awaySeconds: 299)), step)
            XCTAssertEqual(GuardianFlow.reduce(step, .resumed(awaySeconds: 300)), .idle)
        }
        XCTAssertEqual(GuardianFlow.reduce(.idle, .resumed(awaySeconds: 9999)), .idle)
    }

    /// 열쇠 → 3초 → 리포트 → 알림으로 설정 이동(다시 묻지 않음) → 닫기 → 잠긴 타일 → 보호자 부르기 → 3초 → 결제 화면
    func testFlowWalkthrough() {
        var s = GuardianStep.idle
        for event: GuardianEvent in [.tapKey, .tapKey, .holdCompleted] { s = GuardianFlow.reduce(s, event) }
        XCTAssertEqual(s, .open(.report))
        s = GuardianFlow.reduce(s, .route(.settings(focus: .notifications)))
        XCTAssertEqual(s, .open(.settings(focus: .notifications)))
        for event: GuardianEvent in [.dismiss, .tapLocked(.challenge)] { s = GuardianFlow.reduce(s, event) }
        XCTAssertEqual(s, .kidLocked(.challenge))
        for event: GuardianEvent in [.callGuardian, .birthYearPassed] { s = GuardianFlow.reduce(s, event) }
        XCTAssertEqual(s, .open(.paywall))
    }
}

/// 체험 끝·결제 직전 확인 (계획서 redesign-v1 2-2, 2-3, 3-9, U9) — 결제 화면으로 가는 길은 보호자 흐름 하나뿐이고,
/// 돈이 나가기 바로 앞에서 출생연도를 묻는다
final class PaywallPathTests: XCTestCase {

    /// 체험 끝 [보호자 부르기] → 문 카드 → (돌아가기) → 다시 부르기 → 3초 → 결제 화면 → 닫기 → 게임 화면(idle).
    /// 게임 화면의 지역 흐름 값이 지나는 길 그대로다
    func testTrialEndCallsGuardianThenPaywallThenBackToGame() {
        var s = GuardianStep.idle
        s = GuardianFlow.reduce(s, .callGuardian)
        XCTAssertEqual(s, .holding(.paywall), "체험 끝 창에서는 잠김 카드 없이 바로 문 카드")
        s = GuardianFlow.reduce(s, .dismiss)
        XCTAssertEqual(s, .idle, "아이 화면으로 돌아가기 → 체험 끝 창 그대로")
        for event: GuardianEvent in [.callGuardian, .callGuardian, .holdCompleted] { s = GuardianFlow.reduce(s, event) }
        XCTAssertEqual(s, .open(.paywall))
        s = GuardianFlow.reduce(s, .callGuardian)
        XCTAssertEqual(s, .open(.paywall), "결제 화면이 열린 뒤 다시 눌러도 그대로")
        s = GuardianFlow.reduce(s, .dismiss)
        XCTAssertEqual(s, .idle, "결제 화면을 닫으면 게임 화면으로")
    }

    /// 게임 화면(구구 계단·구구 몬스터) 지역 흐름 값이 앱 복귀 신호를 받는다 — 체험 끝 → 보호자 부르기 → 문 → 결제 화면에서
    /// 백그라운드 300초면 다시 잠기고(idle) 299초면 그대로. 백그라운드 없이 비활성만 거친 것(결제 창)은 떠난 것이 아니다
    func testGameScreenGuardianRelocksAfterFiveMinutesInBackground() {
        let left = Date(timeIntervalSinceReferenceDate: 1_000_000)
        let opened: [GuardianStep] = [.holding(.paywall), .open(.paywall)]
        for step in opened {
            for (away, expected) in [(299.9, step), (300.0, GuardianStep.idle), (3600.0, GuardianStep.idle)] {
                var clock = GuardianAwayClock()
                clock.wentBackground(at: left)
                let event = clock.becameActive(at: left.addingTimeInterval(away))
                XCTAssertEqual(event.map { GuardianFlow.reduce(step, $0) }, expected, "\(step) \(away)초")
                XCTAssertNil(clock.becameActive(at: left.addingTimeInterval(away + 1)), "한 번 떠남에 복귀 신호는 한 번")
            }
        }
        var inactiveOnly = GuardianAwayClock()
        XCTAssertNil(inactiveOnly.becameActive(at: left), "백그라운드를 안 거친 복귀(결제 창·알림 센터)는 신호 없음")
    }

    // MARK: - 소스 검사 (결제 길이 다시 생기지 않게 막는 구조 검사)

    /// 흐름 값을 든 곳(탭 화면·섬 시트·구구 계단·구구 몬스터)은 모두 GuardianPresenter 를 달고, 앱 복귀 신호는 GuardianPresenter
    /// 한 곳에서만 보낸다 — 게임 화면만 5분 재잠금에서 빠지는 일이 다시 생기지 않게(계획서 8절)
    func testEveryGuardianHolderGetsResumeThroughPresenter() throws {
        let lines = try codeLines()
        let holders = Set(lines.filter { $0.line.hasPrefix(".guardianPresenter(") }.map(\.path))
        XCTAssertEqual(holders, ["App/RootView.swift", "Features/Map/IslandSheet.swift",
                                 "Features/Games/Stairs/StairsView.swift", "Features/Games/Monster/MonsterView.swift",
                                 "Features/Games/Bingo/BingoView.swift", "Features/Games/Train/TrainView.swift"])
        let resumeSenders = lines.filter { $0.line.contains("becameActive(at:") || $0.line.contains(".resumed(awaySeconds:") }
        XCTAssertEqual(Set(resumeSenders.map(\.path)), ["Features/Guardian/GuardianPresenter.swift", "Core/Guardian/GuardianFlow.swift"])
    }

    private static let appRoot = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent().appendingPathComponent("Gugu")

    /// 앱 소스(.swift)의 주석을 뺀 코드 줄 — (상대 경로, 줄)
    private func codeLines() throws -> [(path: String, line: String)] {
        let root = Self.appRoot
        let files = try XCTUnwrap(FileManager.default.enumerator(at: root, includingPropertiesForKeys: nil))
            .compactMap { $0 as? URL }.filter { $0.pathExtension == "swift" }
        XCTAssertGreaterThan(files.count, 50, "앱 소스를 못 찾음: \(root.path)")
        return try files.flatMap { url in
            let rel = String(url.path.dropFirst(root.path.count + 1))
            return try String(contentsOf: url, encoding: .utf8).components(separatedBy: "\n")
                .map { $0.trimmingCharacters(in: .whitespaces) }
                .filter { !$0.hasPrefix("//") && !$0.hasPrefix("*") && !$0.hasPrefix("/*") }
                .map { (rel, $0) }
        }
    }

    /// 결제 화면은 흐름의 open(.paywall)(GuardianPresenter)과 보호자 설정 › 평생 이용권 쪽(보호자 화면 안, 계획서 3-8)에서만 뜬다.
    /// 예전 PremiumStore.paywallOpen·openPaywall·closePaywall·gate 는 남아 있지 않다
    func testPaywallOpensOnlyThroughGuardianFlow() throws {
        let lines = try codeLines()
        let shown = Set(lines.filter { $0.line.contains("PaywallView()") }.map(\.path))
        XCTAssertEqual(shown, ["Features/Guardian/GuardianPresenter.swift", "Features/Settings/PremiumSettingsPage.swift"])
        XCTAssertTrue(lines.contains { $0.path.hasSuffix("GuardianPresenter.swift") && $0.line == "case .paywall: PaywallView()" })
        let legacy = lines.filter { l in ["paywallOpen", "openPaywall", "closePaywall", "premium.gate(", "func gate("].contains { l.line.contains($0) } }
        XCTAssertEqual(legacy.map { "\($0.path): \($0.line)" }, [])
    }

    /// 결제 화면의 스토어 결제(premium.purchase())는 출생연도 확인을 통과한 콜백 안에서만 부른다. 구매 복원은 묻지 않는다
    func testPurchaseRunsOnlyAfterBirthYear() throws {
        let paywall = try codeLines().filter { $0.path == "Features/Paywall/PaywallView.swift" }.map(\.line)
        XCTAssertEqual(paywall.filter { $0.contains("premium.purchase()") }.count, 1)
        XCTAssertEqual(paywall.filter { $0.contains("startPurchase()") },
                       [".birthYearGate(isPresented: $askBirthYear) { startPurchase() }", "private func startPurchase() {"])
        // purchase() 는 startPurchase 본문에 있다(다음 func 전까지)
        let start = try XCTUnwrap(paywall.firstIndex(of: "private func startPurchase() {"))
        let end = try XCTUnwrap(paywall[(start + 1)...].firstIndex { $0.hasPrefix("private func ") })
        XCTAssertTrue(paywall[start..<end].contains { $0.contains("premium.purchase()") })
        let restore = try XCTUnwrap(paywall.firstIndex(of: "private func onRestore() {"))
        XCTAssertFalse(paywall[restore...].prefix(12).contains { $0.contains("askBirthYear") })
    }

    /// opener 줄이 연 중괄호가 닫히기 전에 target 줄이 나오는지 — 그 블록(뒤따르는 클로저) 안에 있는지
    private func isInside(_ lines: [String], block opener: String, where target: (String) -> Bool) -> Bool {
        guard let start = lines.firstIndex(of: opener) else { return false }
        var depth = 0
        for line in lines[start...] {
            if line != opener && target(line) { return depth > 0 }
            depth += line.filter { $0 == "{" }.count - line.filter { $0 == "}" }.count
            if depth <= 0 { return false }
        }
        return false
    }

    /// 기록 초기화·계정 삭제(계획서 2-3) — 실행 줄은 GuardedActionRow 의 확인 단계 안에만 있고, 확인 단계는 출생연도를 통과한
    /// 콜백에서만 열린다. 줄을 누르면 출생연도만 묻고(동작마다 다시 묻는다), 출생연도 창은 유효한 연도일 때만 통과를 알린다
    func testResetAndDeleteAccountRunOnlyAfterBirthYear() throws {
        let lines = try codeLines()
        func file(_ path: String) -> [String] { lines.filter { $0.path == path }.map(\.line) }
        let settings = file("Features/Settings/SettingsView.swift")
        let row = file("Features/Settings/GuardedActionRow.swift")

        // 되돌릴 수 없는 호출은 앱 전체에서 한 곳씩
        XCTAssertEqual(lines.filter { $0.line.contains(".resetProgress()") && !$0.line.contains("func ") }.map(\.path),
                       ["Features/Settings/SettingsView.swift"])
        XCTAssertEqual(lines.filter { $0.line.contains("auth.deleteAccount(") }.map(\.path),
                       ["Features/Settings/GuardedActionRow.swift"])

        // 그 호출은 확인 단계(GuardedActionRow 뒤 클로저) 안에 있다
        XCTAssertTrue(isInside(settings, block: "GuardedActionRow(action: .resetProgress, confirming: $confirmReset) {",
                               where: { $0.contains("game.resetProgress()") }))
        let deleteRow = "GuardedActionRow(action: .deleteAccount, confirming: $confirming) {"
        XCTAssertTrue(isInside(row, block: deleteRow, where: { $0.contains("action: deleteAccount)") }))
        XCTAssertTrue(isInside(row, block: "private func deleteAccount() {", where: { $0.contains("auth.deleteAccount(") }))
        XCTAssertFalse(isInside(row, block: deleteRow, where: { $0.contains("auth.deleteAccount(") }),
                       "블록 밖 줄은 안으로 치지 않는다 — 검사가 헛돌지 않는지")
        XCTAssertEqual(row.filter { $0.contains("deleteAccount)") || ($0.contains("deleteAccount()") && !$0.contains("func ")) },
                       ["destructive: true, fillsHeight: true, action: deleteAccount)"],
                       "삭제 함수를 부르는 곳은 확인 단계의 [삭제 확인] 하나")

        // 확인 단계를 여는 길은 출생연도 통과 콜백 하나. 줄을 누르면 출생연도만 묻는다
        XCTAssertEqual(row.filter { $0.contains("confirming = true") }, [".birthYearGate(isPresented: $askBirthYear) { confirming = true }"])
        XCTAssertTrue(isInside(row, block: "Button {", where: { $0 == "askBirthYear = true" }))
        for path in ["Features/Settings/SettingsView.swift", "Features/Settings/GuardedActionRow.swift"] {
            XCTAssertEqual(file(path).filter { $0.contains("confirmReset = true") || $0.contains(".toggle()") }, [], path)
        }
        XCTAssertTrue(settings.contains { $0.contains("confirmReset") }, "초기화 확인 값 이름이 바뀌면 이 검사도 고칠 것")

        // 출생연도 창 — 연도가 유효하지 않으면 통과(onPass)를 부르지 않고 돌아간다
        let gate = file("Features/Guardian/BirthYearGateView.swift")
        let confirm = try XCTUnwrap(gate.firstIndex(of: "private func confirm() {"))
        let body = Array(gate[confirm...].prefix { !$0.hasPrefix("extension View") })
        let guardLine = try XCTUnwrap(body.firstIndex(of: "guard GuardianGate.isValidBirthYear(birthYear) else {"))
        let pass = try XCTUnwrap(body.firstIndex(of: "onPass()"))
        XCTAssertLessThan(guardLine, pass)
        XCTAssertTrue(body[guardLine..<pass].contains("return"))
    }

    /// 아이 화면의 새 문구가 6개 언어 모두 번역돼 실제 표에 들어 있다 — 체험 끝 창·시작 전 안내·단추
    func testTrialCopyIsTranslatedInEveryLanguage() throws {
        let keys = ["더 놀고 싶으면 어른이랑 같이 열어요.", "체험이 끝나면 어른이랑 같이 열 수 있어요.", "보호자 부르기"]
        for code in ["en", "ja", "hi", "vi", "id"] {
            let path = try XCTUnwrap(Bundle.main.path(forResource: "Localizable", ofType: "strings", inDirectory: nil, forLocalization: code))
            let strings = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
            for key in keys {
                let value = try XCTUnwrap(strings[key], "\(code) 에 없음: \(key)")
                XCTAssertNotEqual(value, key, "\(code) 번역 안 됨: \(key)")
            }
            XCTAssertNil(strings["평생 이용권 보기"], "\(code): 체험 끝 창의 이용권 단추 문구가 남아 있다")
        }
    }
}
