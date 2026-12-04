import XCTest
@testable import Gugu

/// 구구 빙고(2.11.0) 핵심 규칙 + 2.10.1 저장본 하위 호환 검사
final class BingoTests: XCTestCase {
    private func rng(_ seed: UInt32) -> () -> Double { SeededRandom.mulberry32(seed) }

    func testBoardHasNineDistinctProductsAndCorrectIndexMatches() {
        for order in ProblemOrder.allCases {
            let s = BingoSession(topStep: 9, order: order, random: rng(42))
            XCTAssertEqual(s.cells.count, 9)
            XCTAssertEqual(Set(s.cells.map(\.value)).count, 9, "3×3 보드의 9칸 곱은 모두 서로 다름")
            let q = s.current!
            XCTAssertEqual(s.cells[q.correctIndex].value, q.problem.a * q.problem.b)
        }
    }

    func testCompletingFullBoardCountsAllEightLinesAndSpawnsNewBoard() {
        let s = BingoSession(topStep: 9, order: .sequential, table: 7, random: rng(7))
        for step in 1...9 {
            let q = s.current!
            XCTAssertEqual(q.problem, Problem(a: 7, b: step))
            let res = s.tap(cell: q.correctIndex)
            guard case let .judged(out) = res else { return XCTFail("정답 탭 실패") }
            XCTAssertTrue(out.attempt.correct)
            if step == 9 {
                XCTAssertTrue(out.boardCleared)
            }
        }
        XCTAssertEqual(s.correctCount, 9)
        XCTAssertEqual(s.lines, 8, "3×3 9칸 모두 채우면 가로3+세로3+대각선2 = 8빙고")
        XCTAssertEqual(s.boardsCleared, 1)
        XCTAssertTrue(s.cells.allSatisfy { !$0.stamped }, "새 보드는 빈 칸으로 시작")
        XCTAssertGreaterThanOrEqual(s.stars, 9 + 8 * BingoSession.lineBonus)
    }

    func testSupportsUpToNineteenTablesAndMultiplierOptions() {
        for top in Problems.maxBOptions {
            let s = BingoSession(topStep: top, order: .sequential, table: 19, random: rng(19))
            XCTAssertEqual(s.current.problem, Problem(a: 19, b: 1))
            XCTAssertEqual(Set(s.cells.map(\.value)).count, 9)
        }
        XCTAssertTrue(Minigame.bingo.supports(table: 19))
    }

    func testWrongTapTriggersRevealAndDoesNotStamp() {
        let s = BingoSession(topStep: 9, order: .random, random: rng(11))
        let wrongIdx = (s.current.correctIndex + 1) % 9
        let res = s.tap(cell: wrongIdx)
        guard case let .judged(out) = res else { return XCTFail("오답 탭 실패") }
        XCTAssertFalse(out.attempt.correct)
        XCTAssertEqual(s.wrongCount, 1)
        XCTAssertTrue(s.clock.isRevealing)
        XCTAssertFalse(s.cells[wrongIdx].stamped)
        s.tick(RoundClock.revealSec + 0.01)
        XCTAssertFalse(s.clock.isRevealing)
    }

    func testLegacy2101GameOrderAndRewardsDecodeCleanly() throws {
        let orderJson = #"{"stairs":"random","monster":"sequential"}"#
        let decodedOrder = try JSONDecoder().decode(GameOrderChoice.self, from: Data(orderJson.utf8))
        XCTAssertEqual(decodedOrder.stairs, .random)
        XCTAssertEqual(decodedOrder.monster, .sequential)
        XCTAssertEqual(decodedOrder.bingo, .sequential)

        let rewardsJson = #"{"version":1,"stars":120,"ownedMask":63,"equipped":5,"dexTotal":70,"dexSeenMask":255,"stairsBest":20,"monsterBest":15,"adventureMigrated":true}"#
        let decodedRewards = try JSONDecoder().decode(PlayRewards.self, from: Data(rewardsJson.utf8))
        XCTAssertEqual(decodedRewards.equippedAccessory, .crown)
        XCTAssertEqual(decodedRewards.best(.bingo), 0)
        XCTAssertEqual(MonsterDex.seenCount(decodedRewards.dexSeenMask), 8)
    }
}
