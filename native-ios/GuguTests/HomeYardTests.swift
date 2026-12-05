import XCTest
@testable import Gugu

/// 홈 「구구네 마당」 (계획서 redesign-v1 3-2) — 아이가 홈에서 보고 누르는 결과를 저장본에서 바로 검사한다.
/// 첫 실행 빈 상태, 말풍선이 여는 섬, 구슬이 시작하는 게임, 보물상자가 단추가 되는 때, 무료·이용권 게임 문 칩.
final class HomeYardTests: XCTestCase {

    /// 2026-11-24(화): 미션 계단 10 · 몬스터 5 · 별 15
    private let tue = "2026-11-24"
    private var now: Date { localNoon(tue) }

    private func yard(_ state: GameState = GameState(), _ rewards: PlayRewards = PlayRewards(), premium: Bool = true) -> HomeYard {
        HomeYard(state: state, rewards: rewards, isPremium: premium, now: now)
    }

    /// 오늘 미션 진행도를 실제 판 기록 길(record)로 채운 보상 저장본
    private func rewards(stairs: Int = 0, monsters: Int = 0, stars: Int = 0, chestOpened: Bool = false) -> PlayRewards {
        var log = DailyMissionLog(day: tue)
        log.record(.stairs, score: stairs, stars: stars, bestStreak: 0)
        log.record(.monster, score: monsters, stars: 0, bestStreak: 0)
        log.chestOpened = chestOpened
        var r = PlayRewards()
        r.missionLog = log
        if chestOpened { r.chestDays = [tue] }
        return r
    }

    /// 단별 최근 기록 — 그 단을 attempts 문제 풀어 correct 개 맞힌 날 하나
    private func played(_ tables: [Int: (correct: Int, wrong: Int)], on day: String) -> DayLogEntry {
        let tallies = tables.mapValues { TableTally(correct: $0.correct, wrong: $0.wrong, msSum: ($0.correct + $0.wrong) * 3000) }
        let sum = tallies.values.reduce(TableTally.zero, +)
        return DayLogEntry(date: day, correct: sum.correct, wrong: sum.wrong, msSum: sum.msSum, misses: [:], tables: tallies)
    }

    // MARK: - 빈 상태 (첫 실행)

    /// 연속 0일(불 꺼짐), 코인 0, Lv.1, 말풍선 "2단 가 볼까?", 미션 0 / 3, 상자 잠김, 도장 빈칸(오늘 = 화요일 칸), 이용권 게임 문 칩 없음
    func testFirstLaunchShowsEmptyYard() {
        let y = yard()
        XCTAssertEqual(y.streak, 0)
        XCTAssertEqual(y.coins, 0)
        XCTAssertEqual(y.level, 1)
        XCTAssertEqual(y.bubble, .table(2))
        XCTAssertEqual(y.orbs.map(\.progress), [0, 0, 0])
        XCTAssertEqual(y.doneCount, 0)
        XCTAssertEqual(y.chest, .locked)
        XCTAssertEqual(y.week.count, 7)
        XCTAssertFalse(y.week.contains(where: \.stamped))
        XCTAssertEqual(y.week.firstIndex(where: \.isToday), 1, "월요일 다음 칸이 오늘(화)")
        XCTAssertEqual(y.doors.map(\.game), [.stairs, .monster, .bingo, .train])
        XCTAssertEqual(y.doors.map(\.chip), [nil, nil, nil, nil], "기록 0 이면 최고 기록 칩을 숨긴다")
    }

    /// 연속 칩은 어제·오늘 이어진 기록만 — 하루를 건너뛰면 0(불 꺼진 그림)
    func testStreakChipDropsToZeroAfterMissedDay() {
        var s = GameState()
        s.streak = 3
        s.lastPlayedDate = "2026-11-23"
        XCTAssertEqual(yard(s).streak, 3)
        s.lastPlayedDate = "2026-11-22"
        XCTAssertEqual(yard(s).streak, 0)
    }

    // MARK: - 말풍선 → 섬 시트

    /// 약한 단이 있으면 그 단, 없으면 로드맵의 다음 단(잘해요 단은 건너뜀), 남은 단이 모두 별 3개면 섞어서.
    /// 누르면 지도 탭으로 가서 그 섬 시트가 열린다
    func testBubbleOpensTodaysIsland() {
        // 7단 58% (12문제) — 약해요
        var weak = GameState()
        weak.dayLog = [played([7: (7, 5), 2: (10, 0)], on: "2026-11-20")]
        XCTAssertEqual(yard(weak).bubble, .table(7))

        // 약한 단 없음, 2단은 최근 잘해요 → 로드맵 다음 5단
        var strong2 = GameState()
        strong2.dayLog = [played([2: (10, 0)], on: "2026-11-20")]
        XCTAssertEqual(yard(strong2).bubble, .table(5))

        // 모든 단 별 3개 → 섞어서
        var mastered = GameState()
        for t in Hints.roadmapTables {
            mastered.tableMastery[t] = TableMastery(stars: 3, bestAccuracy: 1, bestAvgMs: 2000, plays: 3)
        }
        XCTAssertEqual(yard(mastered).bubble, .mixed)

        let router = Router()
        router.openIsland(yard(weak).bubble)
        XCTAssertEqual(router.tab, .map)
        XCTAssertEqual(router.islandSheet, .table(7))

        router.tab = .home
        router.islandSheet = nil
        router.openIsland(yard(mastered).bubble)
        XCTAssertEqual(router.tab, .map)
        XCTAssertEqual(router.islandSheet, .mixed)
    }

    // MARK: - 구슬 → 게임

    /// 구슬 순서 = 미션 순서. 계단·몬스터 미션은 그 게임, 별 미션은 아직 못 끝낸 첫 게임. 누르면 그 게임이 기본 시작으로 뜬다
    func testOrbsStartTheirGame() {
        let fresh = yard()
        XCTAssertEqual(fresh.orbs.map(\.mission.kind), [.stairsSteps, .monstersDefeated, .starsEarned])
        XCTAssertEqual(fresh.orbs.map(\.game), [.stairs, .monster, .stairs])

        let stairsDone = yard(GameState(), rewards(stairs: 10, monsters: 3))
        XCTAssertEqual(stairsDone.orbs.map(\.progress), [10, 3, 0])
        XCTAssertEqual(stairsDone.orbs.map(\.done), [true, false, false])
        XCTAssertEqual(stairsDone.doneCount, 1)
        XCTAssertEqual(stairsDone.orbs.map(\.game), [.stairs, .monster, .monster], "별 미션은 남은 몬스터로")

        let router = Router()
        router.open(stairsDone.orbs[0].game)
        XCTAssertEqual(router.minigame?.game, .stairs, "다 한 미션도 시작")
        XCTAssertEqual(router.minigame?.start, .standard)
        router.open(stairsDone.orbs[2].game)
        XCTAssertEqual(router.minigame?.game, .monster)
    }

    /// 진행도는 목표에서 자른다 — "15 / 10" 이 되지 않는다
    func testOrbProgressCappedAtTarget() {
        let y = yard(GameState(), rewards(stairs: 25))
        XCTAssertEqual(y.orbs[0].progress, 10)
        XCTAssertTrue(y.orbs[0].done)
    }

    // MARK: - 보물상자

    /// 미션 3개를 다 하고 아직 안 열었을 때만 단추(ready). 하나라도 남으면 잠김, 연 뒤에는 opened + 오늘 도장
    func testChestIsButtonOnlyWhenReady() throws {
        XCTAssertEqual(yard(GameState(), rewards(stairs: 10, monsters: 5, stars: 14)).chest, .locked)
        XCTAssertEqual(yard(GameState(), rewards(stairs: 10, monsters: 5, stars: 15)).chest, .ready)

        // 실제 저장소로 열기 → 코인 +10, 상자 opened, 오늘 도장
        let key = "gugu.test.home.\(UUID().uuidString)"
        let adventureKey = "gugu.test.home.adv.\(UUID().uuidString)"
        addTeardownBlock {
            for k in [key, adventureKey] {
                UserDefaults.standard.removeObject(forKey: k)
                Persistence.clearQuarantine(key: k)
            }
        }
        let store = PlayRewardsStore(key: key, adventureKey: adventureKey)
        store.recordRound(.stairs, score: 10, stars: 15, bestStreak: 0, now: now)
        store.recordRound(.monster, score: 5, stars: 0, bestStreak: 0, now: now)
        let before = yard(GameState(), store.rewards)
        XCTAssertEqual(before.chest, .ready)
        XCTAssertEqual(before.coins, 15)

        XCTAssertEqual(try store.openChest(now: now), DailyMissionPlan.chestStars)
        let after = yard(GameState(), store.rewards)
        XCTAssertEqual(after.chest, .opened)
        XCTAssertEqual(after.coins, 25, "머리 줄 코인 칩이 +10")
        XCTAssertEqual(after.week.first(where: \.isToday)?.stamped, true)
    }

    // MARK: - 게임 문 칩 (무료 / 이용권)

    /// 무료는 기록과 상관없이 "10문제 체험", 이용권은 최고 기록(0 이면 칩 없음)
    func testDoorChipsDifferOnlyByPass() {
        var r = PlayRewards()
        r.stairsBest = 42
        XCTAssertEqual(yard(GameState(), r, premium: true).doors.map(\.chip), [.best(42), nil, nil, nil])
        XCTAssertEqual(yard(GameState(), r, premium: false).doors.map(\.chip),
                       [.trial(questions: PremiumConfig.minigameTrialQuestions),
                        .trial(questions: PremiumConfig.minigameTrialQuestions),
                        .trial(questions: PremiumConfig.minigameTrialQuestions),
                        .trial(questions: PremiumConfig.minigameTrialQuestions)])
        r.monsterBest = 18
        r.bingoBest = 7
        r.trainBest = 23
        XCTAssertEqual(yard(GameState(), r, premium: true).doors.map(\.chip), [.best(42), .best(18), .best(7), .best(23)])
    }
}

/// 키 큰 화면 채우기(대표님 지시 A) — 남는 높이는 문 그림 칸(최대 164)부터, 그다음 블록 사이 간격 넷에 고르게.
/// 기준 화면(390×844)에 이미 남는 여백까지는 채우지 않고, 내용이 더 길면 아무것도 늘리지 않는다(스크롤)
final class HomeFillTests: XCTestCase {
    private let rest = HomeFill.restingSlack
    private let artRoom = GameDoor.artMaxHeight - GameDoor.artHeight   // 26

    private func fill(spare: CGFloat, rows: Int = 1) -> HomeFill {
        HomeFill(room: .init(viewport: 700 + rest + spare, natural: 700), doorRows: rows)
    }

    func testNothingGrowsBeforeMeasuringOrWhenContentIsLonger() {
        for f in [HomeFill(room: nil, doorRows: 1), fill(spare: 0), fill(spare: -300)] {
            XCTAssertEqual(f.art, 0)
            XCTAssertEqual(f.gap, 0)
            XCTAssertEqual(f.bottom, 0)
            XCTAssertEqual(f.scene, 0)
        }
    }

    func testReferenceScreenStaysAsDesigned() {
        // 390×844 기본 글꼴 ko 에서 잰 값 — 남는 23⅓ 은 그대로 둔다
        let f = HomeFill(room: .init(viewport: 686.67, natural: 663.33), doorRows: 1)
        XCTAssertEqual(f.total(doorRows: 1), 0)
        XCTAssertEqual(f.scene, 0)
    }

    /// 조금 긴 휴대폰 — 간격이 상한(48) 아래면 넷 다 고르게 늘고 장면은 그대로(상한 전과 같음)
    func testShortSpareStillSpreadsEvenlyBelowTheCap() {
        let f = fill(spare: artRoom + 20)
        XCTAssertEqual(f.gap, 5, accuracy: 0.001)
        XCTAssertEqual(f.bottom, 5, accuracy: 0.001)
        XCTAssertEqual(f.scene, 0, accuracy: 0.001)
    }

    /// 세로 태블릿(대표님 결정 2026-11-25) — 간격 넷의 실제 크기가 모두 48 에서 멈추고 나머지는 마당 장면 위 하늘로.
    /// 아래 여백의 실제 크기는 안쪽 여백 16 + 남겨 두는 빈칸 24 + 늘린 양
    func testTallScreenCapsEveryGapAt48AndGivesTheRestToTheScene() {
        let f = fill(spare: artRoom + 400)
        XCTAssertEqual(f.art, artRoom)
        XCTAssertEqual(HomeFill.blockSpacing + f.gap, 48, accuracy: 0.001)
        XCTAssertEqual(HomeFill.bottomPadding + rest + f.bottom, 48, accuracy: 0.001)
        XCTAssertEqual(f.scene, 400 - 38 * 3 - 8, accuracy: 0.001)
        // 합계 = 보이는 높이 − 자연 높이 − 남겨 두는 빈칸 (늘린 뒤 내용이 화면에 꼭 맞는다)
        XCTAssertEqual(f.total(doorRows: 1), artRoom + 400, accuracy: 0.001)
    }

    func testDoorArtGrowsFirstUpToDesignHeight() {
        let small = fill(spare: 20)
        XCTAssertEqual(small.art, 20)
        XCTAssertEqual(small.gap, 0)

        let tall = fill(spare: artRoom + 100)
        XCTAssertEqual(tall.art, artRoom)
        XCTAssertEqual(tall.gap, 25, accuracy: 0.001)   // 100 을 간격 넷에 고르게(한 몫 25)
        XCTAssertEqual(tall.bottom, 8, accuracy: 0.001)  // 아래 여백은 16 + 24 + 8 = 48 에서 멈춘다
        XCTAssertEqual(tall.scene, 17, accuracy: 0.001)  // 멈춘 만큼은 장면으로
        XCTAssertEqual(tall.total(doorRows: 1), artRoom + 100, accuracy: 0.001)
    }

    func testStackedDoorsShareTheSpareHeight() {
        // 접근성 큰 글꼴(문 세로 두 줄)은 그림 칸 하나가 늘 때 내용이 두 배로 길어진다
        let f = fill(spare: 30, rows: 2)
        XCTAssertEqual(f.art, 15)
        XCTAssertEqual(f.total(doorRows: 2), 30, accuracy: 0.001)
    }
}
