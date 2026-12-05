import XCTest
import SwiftUI
@testable import Gugu

/// 구구 기차 화면 엔진(TrainEngine)·선로 모양(TrainTrack) — 프레임 루프 없이(runsLoop: false) advance 를 직접 불러 확인한다.
/// 탭한 순간 채점(연출 전), 칸은 역을 지나는 순간 붙음, 엉뚱한 역 다녀오기 뒤 보기만 바뀜, 체험 10칸 끝,
/// 체험 전 시간 끝이면 일반 결과, 쉬는 동안 시계·잠금 정지, 결과 때 최고 기록·별 저장, 학습 기록 단 규칙, 승객은 해금 종만.
final class TrainEngineTests: XCTestCase {

    /// iPhone 17 Pro 크기·안전 영역(pt)
    private let viewport = GameViewport(size: CGSize(width: 402, height: 874),
                                        safeArea: EdgeInsets(top: 62, leading: 0, bottom: 34, trailing: 0))
    private let frame = 1.0 / 60

    // MARK: - 도우미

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

    private func makeEngine(_ store: PlayRewardsStore, start: MinigameStart = .standard, order: ProblemOrder = .sequential,
                            trial: Int? = nil, seed: UInt32 = 7, learning: LearningSpy = LearningSpy()) -> TrainEngine {
        let engine = TrainEngine(start: start, order: order, topStep: 9, rewards: store, commit: learning.commit,
                                 random: SeededRandom.mulberry32(seed), runsLoop: false)
        engine.setViewport(viewport)
        engine.start(trial: trial)
        return engine
    }

    private func run(_ engine: TrainEngine, seconds: Double) {
        var left = seconds
        while left > 0 {
            engine.advance(min(frame, left))
            left -= frame
        }
    }

    /// 정답 선로를 누르고 다음 갈림길에 설 때까지 진행
    private func correct(_ engine: TrainEngine) {
        engine.tapLane(engine.session.current.correctLane)
        run(engine, seconds: TrainSession.travelStartSec + 0.05)
    }

    private func wrongLane(_ engine: TrainEngine) -> Int { (engine.session.current.correctLane + 1) % TrainSession.lanes }

    // MARK: - 채점·연출

    func testTapScoredBeforeAnimationEnds() {
        let engine = makeEngine(makeStore())
        engine.tapLane(engine.session.current.correctLane)
        XCTAssertEqual(engine.session.cars, 1, "누른 순간 채점")
        XCTAssertEqual(engine.shownCars, 0, "칸은 역을 지날 때 붙는다")
        XCTAssertEqual(engine.junction, 1)
        XCTAssertFalse(engine.signalGreen)
        run(engine, seconds: TrainSession.travelStartSec + 0.05)
        XCTAssertEqual(engine.shownCars, 1)
        XCTAssertEqual(engine.motion, .idle)
        XCTAssertEqual(engine.headX, TrainTrack.restX(1), accuracy: 0.001)
        XCTAssertTrue(engine.signalGreen)
        XCTAssertEqual(engine.junctions[1]?.choices, engine.session.current.choices, "다음 갈림길 표지판 = 새 식의 보기")
    }

    func testTapDuringTravelIsRejected() {
        let engine = makeEngine(makeStore())
        engine.tapLane(engine.session.current.correctLane)
        engine.advance(frame)
        engine.tapLane(engine.session.current.correctLane)
        XCTAssertEqual(engine.session.cars, 1)
        XCTAssertEqual(engine.session.attempts.count, 1)
    }

    func testWrongTapDetoursThenReshufflesSameProblem() {
        let engine = makeEngine(makeStore())
        let problem = engine.session.current.problem
        let id = engine.session.current.id
        let lane = wrongLane(engine)
        engine.tapLane(lane)
        XCTAssertEqual(engine.motion, .detour(lane: lane, junction: 0, elapsed: 0))
        XCTAssertNotNil(engine.revealLanes)
        XCTAssertEqual(engine.route.y(TrainTrack.station), TrainTrack.laneY(lane), "엉뚱한 갈래로 들어간다")

        run(engine, seconds: TrainEngine.detourInSec + 0.1)
        XCTAssertEqual(engine.headX, TrainTrack.detourStop, accuracy: 0.001, "표지판 앞에서 멈춤")
        run(engine, seconds: TrainSession.detourSec)
        XCTAssertEqual(engine.motion, .idle)
        XCTAssertEqual(engine.headX, TrainTrack.restX(0), accuracy: 0.001, "기다리던 자리로 돌아옴")
        XCTAssertEqual(engine.session.current.problem, problem)
        XCTAssertNotEqual(engine.session.current.id, id)
        XCTAssertEqual(engine.junctions[0]?.choices, engine.session.current.choices, "표지판 숫자를 다시 낸 보기로")
        XCTAssertEqual(engine.junction, 0)
        XCTAssertEqual(engine.session.cars, 0)
    }

    // MARK: - 체험·시간

    func testTrialEndsAtTenCars() {
        let store = makeStore()
        let engine = makeEngine(store, trial: MinigameTrial.questions)
        for _ in 0..<MinigameTrial.questions { correct(engine) }
        XCTAssertTrue(engine.trialFinished)
        XCTAssertTrue(engine.roundOver)
        XCTAssertEqual(engine.trialLeft, 0)
        run(engine, seconds: TrainEngine.resultDelaySec + 0.1)
        XCTAssertNotNil(engine.result)
        XCTAssertEqual(store.best(.train), MinigameTrial.questions)
    }

    func testTimeUpBeforeTrialShowsNormalResult() {
        let engine = makeEngine(makeStore(), trial: MinigameTrial.questions)
        correct(engine)
        run(engine, seconds: RoundClock.durationSec + TrainEngine.resultDelaySec + 0.2)
        XCTAssertFalse(engine.trialFinished)
        XCTAssertEqual(engine.result?.mainValue, 1)
        XCTAssertEqual(engine.result?.subValue, 1, "부 지표 = 최고 연속")
    }

    func testPauseFreezesClockAndMotion() {
        let engine = makeEngine(makeStore())
        engine.tapLane(engine.session.current.correctLane)
        engine.advance(0.2)
        let elapsed = engine.session.clock.elapsed
        let head = engine.headX
        engine.openPause()
        engine.advance(0.5)
        XCTAssertEqual(engine.session.clock.elapsed, elapsed)
        XCTAssertEqual(engine.headX, head)
        engine.resume()
        engine.advance(0.1)
        XCTAssertGreaterThan(engine.headX, head)
    }

    // MARK: - 기록

    func testResultSavesTrainBestAndStars() {
        let store = makeStore()
        let before = store.stars
        let engine = makeEngine(store)
        for _ in 0..<3 { correct(engine) }
        run(engine, seconds: RoundClock.durationSec + TrainEngine.resultDelaySec + 0.2)
        XCTAssertEqual(store.best(.train), 3)
        XCTAssertEqual(store.stars, before + engine.session.stars)
        XCTAssertEqual(engine.result?.mainValue, 3)
    }

    func testLearningTableOnlyWhenFixedSequential() {
        let fixed = LearningSpy()
        let a = makeEngine(makeStore(), start: .table(13), order: .sequential, learning: fixed)
        correct(a)
        a.abandon()
        XCTAssertEqual(fixed.results.map(\.mode), [.train])
        XCTAssertEqual(fixed.results.first?.table, 13)
        XCTAssertEqual(fixed.results.first?.partial, true)

        let mixed = LearningSpy()
        let b = makeEngine(makeStore(), start: .standard, order: .random, learning: mixed)
        correct(b)
        run(b, seconds: RoundClock.durationSec + TrainEngine.resultDelaySec + 0.2)
        b.abandon()
        XCTAssertEqual(mixed.results.count, 1, "결과 때 한 번만")
        XCTAssertNil(mixed.results.first?.table)
        XCTAssertEqual(mixed.results.first?.partial, false)
    }

    func testPassengersComeFromUnlockedKindsOnly() {
        let store = makeStore()
        XCTAssertEqual(MonsterDex.unlockedCount(totalDefeated: store.dexTotal), 4, "새 저장본은 4종 해금")
        let engine = makeEngine(store)
        for _ in 0..<6 { correct(engine) }
        XCTAssertEqual(engine.shownCars, 6)
        let kinds = (0..<engine.shownCars).map { engine.passenger(position: $0) }
        XCTAssertTrue(kinds.allSatisfy { $0.rawValue < 4 })
        XCTAssertEqual(engine.passenger(position: engine.shownCars - 1), MonsterKind.allCases[0], "맨 뒤 칸 = 첫 승객")
    }

    /// 2.11.x 저장본(train 항목 없음)은 기차 순서 = 순서대로, 기차 최고 기록 = 0 으로 읽힌다
    func testLegacy211SavesWithoutTrainDecodeCleanly() throws {
        let orderJson = #"{"stairs":"random","monster":"sequential","bingo":"random"}"#
        let order = try JSONDecoder().decode(GameOrderChoice.self, from: Data(orderJson.utf8))
        XCTAssertEqual(order.bingo, .random)
        XCTAssertEqual(order.train, .sequential)

        let rewardsJson = #"{"version":1,"stars":120,"dexTotal":70,"dexSeenMask":255,"stairsBest":20,"monsterBest":15,"bingoBest":4,"adventureMigrated":true}"#
        let rewards = try JSONDecoder().decode(PlayRewards.self, from: Data(rewardsJson.utf8))
        XCTAssertEqual(rewards.best(.bingo), 4)
        XCTAssertEqual(rewards.best(.train), 0)

        let negative = #"{"version":1,"trainBest":-1}"#
        XCTAssertThrowsError(try JSONDecoder().decode(PlayRewards.self, from: Data(negative.utf8)))
    }

    // MARK: - 선로 모양

    func testTrackCurvesAreContinuous() {
        for lane in 0..<TrainSession.lanes {
            XCTAssertEqual(TrainTrack.y(local: 0, lane: lane), 0)
            XCTAssertEqual(TrainTrack.y(local: TrainTrack.station, lane: lane), TrainTrack.laneY(lane))
            XCTAssertEqual(TrainTrack.y(local: TrainTrack.segment, lane: lane), 0, accuracy: 1e-9)
            var prev = TrainTrack.y(local: 0, lane: lane)
            var local = 1.0
            while local <= TrainTrack.segment {
                let y = TrainTrack.y(local: local, lane: lane)
                XCTAssertLessThan(abs(y - prev), 5, "끊김 없이 이어진다 (lane \(lane), x \(local))")
                prev = y
                local += 1
            }
        }
    }

    func testPointsBehindFollowPathLength() {
        let route = TrainRoute { _ in 0 }
        let head = TrainTrack.restX(1)
        let xs = route.pointsBehind(headX: head, distances: [0, 100, 300])
        XCTAssertEqual(xs[0], head, accuracy: 0.001)
        // 위 갈래 곡선을 지나는 구간은 x 거리보다 실제 길이가 길어 x 차이가 거리보다 작다
        XCTAssertLessThan(head - xs[2], 300)
        XCTAssertGreaterThan(head - xs[2], 150)
        let flat = TrainRoute { _ in nil }
        let ys = flat.pointsBehind(headX: head, distances: [250])
        XCTAssertEqual(head - ys[0], 250, accuracy: 0.001, "평지에서는 거리 = x 차이")
    }
}
