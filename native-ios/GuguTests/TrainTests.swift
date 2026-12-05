import XCTest
@testable import Gugu

/// D 구구 기차(2.12.0) 순수 규칙 + 골든 벡터(Android TrainTests.kt 와 같은 시드·같은 기대값).
/// 이 규칙은 설정 「곱하는 수」(Problems.maxB)를 읽지 않는다 — topStep 을 생성 때 받는다.
final class TrainTests: XCTestCase {

    // MARK: - 도우미

    private func rng(_ seed: UInt32) -> () -> Double { SeededRandom.mulberry32(seed) }

    private func seq(_ seed: UInt32, topStep: Int = 9, table: Int? = nil) -> TrainSession {
        TrainSession(topStep: topStep, order: .sequential, table: table, random: rng(seed))
    }

    private func wrongLane(_ q: TrainQuestion) -> Int { (q.correctLane + 1) % TrainSession.lanes }

    /// 정답을 누르고 이동이 끝날 때까지 흘린다
    @discardableResult
    private func correct(_ s: TrainSession, file: StaticString = #filePath, line: UInt = #line) -> TrainTapResult {
        let r = s.tap(lane: s.current.correctLane)
        XCTAssertEqual(r.attempt?.correct, true, file: file, line: line)
        s.tick(TrainSession.travelStartSec + 0.01)
        return r
    }

    /// 오답을 누르고 우회가 끝날 때까지 흘린다(같은 식이 보기만 바뀌어 다시 나옴)
    private func wrong(_ s: TrainSession, file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertEqual(s.tap(lane: wrongLane(s.current)).attempt?.correct, false, file: file, line: line)
        s.tick(TrainSession.detourSec + 0.01)
    }

    // MARK: - 문제 순서

    func testSequentialStartsAtTimesOneAndClimbsToTopStep() {
        let s = seq(42)
        XCTAssertTrue(TrainSession.randomTables.contains(s.current.problem.a))
        XCTAssertEqual(s.current.problem.b, 1)
        let t = s.current.problem.a
        for b in 2...9 {
            correct(s)
            XCTAssertEqual(s.current.problem, Problem(a: t, b: b))
        }
    }

    func testSequentialFixedTableLoopsBackToTimesOne() {
        for top in Problems.maxBOptions {
            let s = seq(7, topStep: top, table: 13)
            for _ in 1...top { correct(s) }
            XCTAssertEqual(s.current.problem, Problem(a: 13, b: 1), "고른 단은 ×\(top) 다음 다시 ×1")
        }
    }

    func testSequentialNilTableChangesToOtherTableAfterTop() {
        for seed: UInt32 in 1...30 {
            let s = seq(seed)
            let first = s.current.problem.a
            for _ in 1...9 { correct(s) }
            XCTAssertEqual(s.current.problem.b, 1)
            XCTAssertNotEqual(s.current.problem.a, first, "seed \(seed): 직전 단과 다른 단")
            XCTAssertTrue(TrainSession.randomTables.contains(s.current.problem.a))
        }
    }

    func testRandomOrderRangeAndNoImmediateRepeat() {
        // 정답 1번에 이동 1.2초가 흐르므로 60초 안에 40번씩, 시드 여러 개로 나눈다
        for seed: UInt32 in [1, 7, 42, 2026, 31337] {
            let s = TrainSession(topStep: 12, order: .random, random: rng(seed))
            var prev = s.current.problem
            for _ in 0..<40 {
                correct(s)
                let p = s.current.problem
                XCTAssertNotEqual(p, prev)
                XCTAssertTrue(TrainSession.randomTables.contains(p.a))
                XCTAssertTrue((1...12).contains(p.b))
                prev = p
            }
        }
    }

    func testChoicesValidForAllTablesAndTopSteps() {
        for top in Problems.maxBOptions {
            for t in TrainSession.tables {
                let s = seq(UInt32(t * 100 + top), topStep: top, table: t)
                for _ in 1...top {
                    let q = s.current
                    XCTAssertEqual(Set(q.choices).count, 3, "\(q.problem) 보기 중복")
                    XCTAssertEqual(q.choices[q.correctLane], q.problem.a * q.problem.b)
                    XCTAssertTrue(q.choices.allSatisfy { $0 > 0 && $0 <= StairsSession.maxChoice(table: t, topStep: top) })
                    correct(s)
                }
            }
        }
    }

    // MARK: - 채점·이동 잠금

    func testCorrectTapJudgedImmediatelyAndStartsTravel() {
        let s = seq(5)
        let before = s.current
        guard case let .judged(out) = s.tap(lane: before.correctLane) else { return XCTFail("정답이 채점되지 않음") }
        XCTAssertTrue(out.attempt.correct)
        XCTAssertEqual(out.carIndex, 0)
        XCTAssertEqual(s.cars, 1)
        XCTAssertNotEqual(s.current.id, before.id, "다음 문제는 탭하는 순간 정해진다")
        XCTAssertEqual(s.lock, .travel(remaining: TrainSession.travelSec(afterCorrect: 1)))
    }

    func testTapDuringTravelIsRejectedAsMoving() {
        let s = seq(5)
        s.tap(lane: s.current.correctLane)
        XCTAssertEqual(s.tap(lane: s.current.correctLane).reject, .moving)
        s.tick(0.5)
        XCTAssertEqual(s.tap(lane: 0).reject, .moving)
        XCTAssertEqual(s.attempts.count, 1, "잠금 중 탭은 기록하지 않는다")
        s.tick(TrainSession.travelStartSec)
        XCTAssertNil(s.lock)
        XCTAssertNotNil(s.tap(lane: s.current.correctLane).attempt)
    }

    func testTravelCurveSpeedsUpToFloor() {
        XCTAssertEqual(TrainSession.travelSec(afterCorrect: 1), 1.2, accuracy: 1e-9)
        XCTAssertEqual(TrainSession.travelSec(afterCorrect: 2), 1.15, accuracy: 1e-9)
        XCTAssertEqual(TrainSession.travelSec(afterCorrect: 12), 0.65, accuracy: 1e-9)
        XCTAssertEqual(TrainSession.travelSec(afterCorrect: 13), 0.6, accuracy: 1e-9)
        XCTAssertEqual(TrainSession.travelSec(afterCorrect: 50), 0.6, accuracy: 1e-9)
        XCTAssertEqual(TrainSession.speedFactor(cars: 0), 1)
        XCTAssertEqual(TrainSession.speedFactor(cars: 13), 2, accuracy: 1e-9)
    }

    func testWrongDoesNotSlowTrainDown() {
        let s = seq(9)
        for _ in 0..<5 { correct(s) }
        wrong(s)
        s.tap(lane: s.current.correctLane)
        XCTAssertEqual(s.lock, .travel(remaining: TrainSession.travelSec(afterCorrect: 6)), "속도는 맞힌 수 기준")
    }

    func testWrongDetoursTwoSecondsThenSameProblemReshuffled() {
        let s = seq(11)
        let q = s.current
        let lane = wrongLane(q)
        guard case let .judged(out) = s.tap(lane: lane) else { return XCTFail() }
        XCTAssertFalse(out.attempt.correct)
        XCTAssertNil(out.carIndex)
        XCTAssertEqual(s.lock, .detour(remaining: TrainSession.detourSec, lane: lane))
        XCTAssertEqual(s.tap(lane: q.correctLane).reject, .revealing, "처음 0.6초는 정답 공개")
        s.tick(RoundClock.revealSec + 0.01)
        XCTAssertEqual(s.tap(lane: q.correctLane).reject, .moving, "공개가 끝나도 우회 중")
        XCTAssertEqual(s.current, q, "우회가 끝나기 전에는 문제를 바꾸지 않는다")
        s.tick(TrainSession.detourSec)
        XCTAssertNil(s.lock)
        XCTAssertEqual(s.current.problem, q.problem)
        XCTAssertEqual(s.current.id, q.id + 1)
        XCTAssertEqual(s.cars, 0)
        XCTAssertEqual(s.wrongCount, 1)
        XCTAssertEqual(s.streak, 0)
    }

    func testClockKeepsRunningDuringDetour() {
        let s = seq(3)
        s.tap(lane: wrongLane(s.current))
        s.tick(TrainSession.detourSec)
        XCTAssertEqual(s.clock.elapsed, TrainSession.detourSec, accuracy: 1e-9)
    }

    func testTimeUpDuringDetourClearsLockAndDoesNotReissue() {
        let s = seq(3)
        correct(s)
        s.tick(RoundClock.durationSec - 1.5 - s.clock.elapsed)
        s.tap(lane: wrongLane(s.current))
        let id = s.current.id
        s.tick(TrainSession.detourSec)
        XCTAssertEqual(s.clock.phase, .over)
        XCTAssertNil(s.lock)
        XCTAssertEqual(s.current.id, id)
        XCTAssertEqual(s.tap(lane: 0).reject, .over)
    }

    func testIssuedAtRestampedWhenTravelEnds() {
        let s = seq(8)
        s.tap(lane: s.current.correctLane)
        s.tick(0.7)
        s.tick(0.6)   // 이동 1.2초가 여기서 끝남
        XCTAssertEqual(s.current.issuedAt, s.playTime, accuracy: 1e-9)
        s.tick(0.4)
        let r = s.tap(lane: s.current.correctLane)
        XCTAssertEqual(r.attempt?.responseSec ?? -1, 0.4, accuracy: 1e-9, "응답 시간에 이동 시간이 섞이지 않는다")
    }

    func testInvalidLaneRejected() {
        let s = seq(1)
        XCTAssertEqual(s.tap(lane: 3).reject, .invalid)
        XCTAssertEqual(s.tap(lane: -1).reject, .invalid)
        XCTAssertEqual(s.clock.phase, .waiting, "잘못된 입력은 시계를 시작하지 않는다")
    }

    func testClockStartsOnFirstTapAndEndsAtSixty() {
        let s = seq(1)
        s.tick(10)
        XCTAssertEqual(s.clock.elapsed, 0)
        correct(s)
        s.tick(RoundClock.durationSec)
        XCTAssertEqual(s.clock.phase, .over)
    }

    func testStarsAndStreak() {
        let s = seq(4)
        for _ in 0..<4 { correct(s) }
        wrong(s)
        correct(s)
        XCTAssertEqual([s.cars, s.wrongCount, s.streak, s.bestStreak], [5, 1, 1, 4])
        XCTAssertEqual(s.stars, (1...4).map { StarRules.forCorrect(streak: $0) }.reduce(0, +) + StarRules.forCorrect(streak: 1))
    }

    func testPassengerCyclesUnlockedKindsOnly() {
        XCTAssertEqual(TrainSession.passenger(carIndex: 0, unlocked: 4), MonsterKind.allCases[0])
        XCTAssertEqual(TrainSession.passenger(carIndex: 5, unlocked: 4), MonsterKind.allCases[1])
        XCTAssertEqual(TrainSession.passenger(carIndex: 30, unlocked: 24), MonsterKind.allCases[6])
        XCTAssertEqual(TrainSession.passenger(carIndex: 3, unlocked: 0), MonsterKind.allCases[0], "해금 0 이어도 첫 종")
        for i in 0..<100 {
            XCTAssertLessThan(TrainSession.passenger(carIndex: i, unlocked: 8).rawValue, 8)
        }
    }

    func testAnswerRecordsForLearning() {
        let s = seq(6, table: 7)
        correct(s)
        wrong(s)
        correct(s)
        XCTAssertEqual(s.answerRecords.map(\.correct), [true, false, true])
        XCTAssertEqual(s.answerRecords.map { $0.a }, [7, 7, 7])
    }

    /// 시드 5개 × 1,000탭: 받아들인 탭마다 정확히 한 번 채점, 잠금 중 탭은 기록 없음
    func testRandomPlayNoDoubleOrMissingJudgement() {
        for seed: UInt32 in [1, 2, 3, 42, 2026] {
            let s = TrainSession(topStep: 19, order: seed % 2 == 0 ? .random : .sequential, random: rng(seed))
            let pick = rng(seed &+ 99)
            var accepted = 0
            for _ in 0..<1000 {
                if s.tap(lane: GameRandom.index(4, random: pick)).attempt != nil { accepted += 1 }
                s.tick(0.05 + pick() * 0.3)
                if s.clock.phase == .over { break }
            }
            XCTAssertEqual(s.attempts.count, accepted)
            XCTAssertEqual(s.cars + s.wrongCount, accepted)
            XCTAssertEqual(Set(s.attempts.map(\.id)).count, accepted)
        }
    }

    // MARK: - 골든 벡터 (Android TrainTests.kt 와 같은 시드·같은 기대값)
    //
    // 스크립트: "c" = 정답 선로 → 이동이 끝날 때까지 tick, "w" = 정답 다음 선로((correctLane + 1) % 3) → 우회가 끝날 때까지 tick.
    // 기록: 생성 직후 + 글자마다 그 뒤의 지금 문제를 "단x곱하는수 [위, 가운데, 아래]" 로.

    private func trace(_ s: TrainSession, _ script: String) -> [String] {
        var lines = ["\(s.current.problem.a)x\(s.current.problem.b) \(s.current.choices)"]
        for ch in script {
            if ch == "c" { correct(s) } else { wrong(s) }
            lines.append("\(s.current.problem.a)x\(s.current.problem.b) \(s.current.choices)")
        }
        return lines
    }

    func testGoldenSequentialSeed42TopStep9() {
        let s = seq(42)
        XCTAssertEqual(trace(s, "ccccwcccccc"), [
            "6x1 [12, 6, 7]", "6x2 [14, 12, 18]", "6x3 [18, 15, 17]", "6x4 [25, 28, 24]", "6x5 [30, 25, 31]",
            "6x5 [29, 30, 25]",  // 오답 뒤 같은 식, 보기만 다시
            "6x6 [36, 37, 30]", "6x7 [42, 49, 35]", "6x8 [56, 47, 48]", "6x9 [53, 60, 54]",
            "5x1 [4, 10, 5]", "5x2 [11, 15, 10]",  // ×9 다음 다른 단
        ])
        XCTAssertEqual([s.cars, s.wrongCount, s.stars, s.streak, s.bestStreak], [10, 1, 12, 6, 6])
    }

    func testGoldenFixedTable19TopStep12() {
        let s = seq(2026, topStep: 12, table: 19)
        XCTAssertEqual(trace(s, "ccccccccccccc"), [
            "19x1 [19, 38, 20]", "19x2 [36, 37, 38]", "19x3 [54, 60, 57]", "19x4 [80, 95, 76]",
            "19x5 [114, 94, 95]", "19x6 [120, 133, 114]", "19x7 [126, 133, 134]", "19x8 [171, 144, 152]",
            "19x9 [180, 171, 170]", "19x10 [189, 190, 209]", "19x11 [209, 228, 208]", "19x12 [228, 240, 229]",
            "19x1 [19, 20, 18]", "19x2 [38, 40, 57]",  // 고른 단은 ×12 다음 다시 ×1
        ])
    }

    func testGoldenRandomSeed2026TopStep19() {
        let s = TrainSession(topStep: 19, order: .random, random: rng(2026))
        XCTAssertEqual(trace(s, "ccwccc"), [
            "5x6 [30, 29, 36]", "4x1 [3, 4, 5]", "3x7 [28, 24, 21]",
            "3x7 [24, 20, 21]",  // 오답 뒤 같은 식
            "5x6 [31, 29, 30]", "4x15 [75, 60, 64]", "2x19 [19, 37, 38]",
        ])
    }
}
