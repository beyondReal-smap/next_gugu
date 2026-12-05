import Foundation
import QuartzCore
import Observation

// 구구 기차 진행 (2.12.0, Android TrainEngine.kt 와 1:1)
// 규칙(TrainSession)·선로 탭·기차 움직임(달리기·엉뚱한 역 다녀오기)·승객 태우기·보상 저장·학습 기록을 잇는다.
// 채점은 탭한 순간 세션이 하고, 그림은 결과만 받아 움직인다 — 움직임 길이는 세션 잠금 시간(travelSec·detourSec)과 같다.
// 2~19단 및 설정 「곱하는 수」(9/12/15/19) 지원, 60초 제한(RoundClock), 무료 체험은 맞힌 문제 수(MinigameTrial.questions).

/// 구간 하나의 갈림길 — 표지판 숫자와 기차가 탄 갈래
struct TrainJunction: Equatable {
    var choices: [Int]
    var correctLane: Int
    /// 정답으로 탄 갈래(아직 고르지 않았으면 nil)
    var taken: Int?
}

/// 기차 머리의 움직임
enum TrainMotion: Equatable {
    case idle
    /// 정답 뒤 다음 갈림길까지
    case travel(from: Double, to: Double, duration: Double, elapsed: Double)
    /// 오답 뒤 엉뚱한 역에 들어갔다 돌아 나오기(TrainSession.detourSec 동안)
    case detour(lane: Int, junction: Int, elapsed: Double)
}

/// 굴뚝 연기 한 덩이
struct TrainPuff: Equatable {
    var x: Double
    var y: Double
    var age: Double
    let size: Double
}

@Observable
final class TrainEngine {
    enum Phase: Equatable {
        case ready
        case playing
    }

    static let resultDelaySec = 1.0
    static let maxFrameSec = 0.1
    static let dangerSec = 10.0
    /// 엉뚱한 역 다녀오기 나눔: 들어가기 → 멈춤 → 돌아 나오기 (합 = TrainSession.detourSec)
    static let detourInSec = 0.75
    static let detourHoldSec = 0.45
    /// 빨라졌다고 알려 주는 맞힌 수(마지막은 최고 속도)
    static let speedBanners = [5, 10]
    static var topSpeedCars: Int {
        Int(((TrainSession.travelStartSec - TrainSession.travelMinSec) / TrainSession.travelStepSec).rounded()) + 1
    }
    /// 화면에 그리는 칸 수 상한 — 그 뒤는 화면 왼쪽 밖이라 그리지 않는다(점수는 칸 배지로)
    static let maxDrawnCars = 12
    static let puffEverySec = 0.16
    static let puffLifeSec = 1.1

    enum Hud {
        static let cars = (x: CGFloat(-250), width: CGFloat(280))
        static let time = (x: CGFloat(68), width: CGFloat(280))
        static let coin = (x: CGFloat(386), width: CGFloat(280))
        static let gap: CGFloat = 36
    }

    // MARK: - 상태

    private(set) var phase: Phase = .ready
    private(set) var order: ProblemOrder
    private(set) var paused = false
    private(set) var session: TrainSession
    private(set) var round = 0
    private(set) var trial: Int?
    private(set) var trialFinished = false
    @ObservationIgnored private var roundEndLogged = false

    private(set) var reward = RewardHudState()
    private(set) var carsBadge = HudBadgeState()
    private(set) var timeBadge = HudBadgeState()
    private(set) var banner = BannerState()
    private(set) var time: Double = 0
    private(set) var problemPulse: Double = 0
    private(set) var guguPose: GameArt.GuguPose = .idle
    private(set) var guguReactLeft: Double = 0
    private(set) var lastWrong: AttemptRecord?
    private(set) var solvedText = ""
    private(set) var solvedLeft: Double = 0
    private(set) var endedFor: Double = 0
    private(set) var result: GameResultContent?
    private(set) var resultShownFor: Double = 0
    private(set) var viewport: GameViewport?
    private(set) var learning: RoundLearningLog

    // 기차 그림
    /// 기차가 기다리는(다음에 고를) 갈림길 번호
    private(set) var junction = 0
    private(set) var junctions: [Int: TrainJunction] = [:]
    private(set) var motion: TrainMotion = .idle
    /// 기차 머리 x(세계 설계 px)
    private(set) var headX: Double = TrainTrack.restX(0)
    /// 카메라가 보는 x — 머리를 부드럽게 따라간다
    private(set) var cameraX: Double = TrainTrack.restX(0)
    /// 화면에 붙어 있는 칸 수 — 정답 칸은 역을 지나는 순간 붙는다(세션 cars 보다 잠깐 늦다)
    private(set) var shownCars = 0
    private(set) var boardPop: Double = 0
    /// 표지판 숫자가 바뀐 순간(다시 낸 보기) 뒤집기 연출 0~1
    private(set) var signFlip: Double = 0
    private(set) var puffs: [TrainPuff] = []
    /// 도감에서 해금된 종 수 — 승객은 이 안에서 차례로 탄다(판 시작 때 읽음)
    private(set) var unlockedKinds: Int

    @ObservationIgnored private var pendingBoardX: Double?
    @ObservationIgnored private var puffClock: Double = 0
    @ObservationIgnored private var shownQuestionId = 0
    @ObservationIgnored private let rewards: PlayRewardsStore
    @ObservationIgnored private let commitSession: GameCommit
    @ObservationIgnored private let topStep: Int
    @ObservationIgnored private let table: Int?
    @ObservationIgnored private let random: () -> Double
    @ObservationIgnored private let runsLoop: Bool
    @ObservationIgnored private var frameTimer: Timer?
    @ObservationIgnored private var lastTick: CFTimeInterval?
    @ObservationIgnored private var measuredCoinIcon: CGPoint?
    #if DEBUG
    @ObservationIgnored private var autoplayLeft = TrainEngine.debugAutoplayCount()
    @ObservationIgnored private var autoplayWait = 0.6
    #endif

    init(start: MinigameStart, order: ProblemOrder, topStep: Int, rewards: PlayRewardsStore,
         commit: @escaping GameCommit, random: @escaping () -> Double = { Double.random(in: 0..<1) },
         runsLoop: Bool = true) {
        let table = start.table(defaultTable: nil)
        if let table {
            precondition(TrainSession.tables.contains(table), "구구 기차 단 지정은 \(TrainSession.tables) 만: \(table)")
        }
        let played = Self.playedTable(order: order, chosen: table)
        self.topStep = topStep
        self.rewards = rewards
        self.commitSession = commit
        self.order = order
        self.table = table
        self.random = random
        self.runsLoop = runsLoop
        unlockedKinds = MonsterDex.unlockedCount(totalDefeated: rewards.dexTotal)
        learning = RoundLearningLog(mode: .train, table: played)
        session = TrainSession(topStep: topStep, order: order, table: played, random: random)
        resetRound()
    }

    private static func playedTable(order: ProblemOrder, chosen: Int?) -> Int? {
        order == .sequential ? chosen : nil
    }

    // MARK: - 읽기

    var roundOver: Bool { session.clock.phase == .over || trialFinished }
    var pauseButtonVisible: Bool { phase == .playing && !roundOver }
    var timeUpVisible: Bool { session.clock.phase == .over && result == nil }
    var restartArmed: Bool { result != nil && resultShownFor >= GameResultPanel.armDelaySec }
    var hintVisible: Bool { phase == .playing && session.clock.phase == .waiting }
    var trialLeft: Int? { trial.map { max(0, $0 - session.cars) } }
    var chosenTable: Int? { table }
    var playedTable: Int? { Self.playedTable(order: order, chosen: table) }
    var problemRevealing: Bool { session.clock.isRevealing && lastWrong != nil }
    /// 신호등 — 고를 수 있으면 초록
    var signalGreen: Bool { phase == .playing && !roundOver && session.lock == nil }

    var problemText: String {
        let p = session.current.problem
        if problemRevealing { return "\(p.a) × \(p.b) = \(p.a * p.b)" }
        return "\(p.a) × \(p.b) = ?"
    }

    var subText: String {
        if problemRevealing, let w = lastWrong {
            return String(localized: "고른 답 \(w.given)")
        }
        // 알림(빨라졌어요)은 같은 줄에 뜬다 — 겹치지 않게 그동안 푼 식은 숨긴다
        if banner.text != nil { return "" }
        return solvedLeft > 0 ? solvedText : ""
    }

    /// 오답 공개 중 표지판 색 — 정답 갈래·고른 갈래
    var revealLanes: (correct: Int, wrong: Int)? {
        guard problemRevealing, case let .detour(lane, j, _) = motion, j == junction else { return nil }
        return (session.current.correctLane, lane)
    }

    /// 지금 기차가 지나가는 길
    var route: TrainRoute {
        let junctions = junctions
        let detour: (lane: Int, junction: Int)? = if case let .detour(lane, j, _) = motion { (lane, j) } else { nil }
        return TrainRoute { index in
            if let detour, detour.junction == index { return detour.lane }
            return junctions[index]?.taken
        }
    }

    /// 칸 position(0 = 기관차 바로 뒤)에 탄 승객
    func passenger(position: Int) -> MonsterKind {
        TrainSession.passenger(carIndex: shownCars - 1 - position, unlocked: unlockedKinds)
    }

    var answerRecords: [AnswerRecord] { session.answerRecords }
    var roundDurationMs: Int { Int((session.clock.elapsed * 1000).rounded()) }

    // MARK: - 조작

    func setViewport(_ viewport: GameViewport) {
        guard self.viewport != viewport else { return }
        self.viewport = viewport
    }

    func setCoinBadgeIcon(_ point: CGPoint) { measuredCoinIcon = point }

    func start(trial: Int?) {
        precondition(phase == .ready, "이미 시작한 판: \(phase)")
        precondition(viewport != nil, "화면 크기를 먼저 알려야 함(setViewport)")
        self.trial = trial
        phase = .playing
        AppAnalytics.log(.gameStart(.train, table: playedTable, trial: trial != nil))
        Sound.shared.tap()
        startLoop()
    }

    func setOrder(_ next: ProblemOrder) {
        precondition(phase == .ready, "문제 순서는 시작 전에만 바꿈: \(phase)")
        guard next != order else { return }
        order = next
        learning = RoundLearningLog(mode: .train, table: playedTable)
        session = TrainSession(topStep: topStep, order: next, table: playedTable, random: random)
        resetRound()
    }

    func restart(trial: Int?) {
        guard restartArmed else { return }
        unlockedKinds = MonsterDex.unlockedCount(totalDefeated: rewards.dexTotal)
        session = TrainSession(topStep: topStep, order: order, table: playedTable, random: random)
        resetRound()
        self.trial = trial
        AppAnalytics.log(.gameStart(.train, table: playedTable, trial: trial != nil))
        Sound.shared.tap()
        startLoop()
    }

    /// lane 선로(표지판)를 누름. screenPoint 는 코인이 날아갈 출발점
    func tapLane(_ lane: Int, from screenPoint: CGPoint? = nil) {
        guard phase == .playing, !paused, !roundOver, result == nil else { return }
        let p = session.current.problem
        let at = junction
        let starsBefore = session.stars
        switch session.tap(lane: lane) {
        case .rejected(let reason):
            if reason == .moving || reason == .revealing { Sound.shared.deny() }
        case .judged(let outcome):
            if outcome.attempt.correct {
                lastWrong = nil
                junctions[at]?.taken = lane
                junction = at + 1
                junctions[junction] = Self.junction(session.current)
                shownQuestionId = session.current.id
                junctions = junctions.filter { $0.key >= junction - 2 }   // 화면 밖으로 지난 구간은 버린다
                motion = .travel(from: headX, to: TrainTrack.restX(junction),
                                 duration: TrainSession.travelSec(afterCorrect: session.cars), elapsed: 0)
                pendingBoardX = TrainTrack.stationX(at)
                problemPulse = 1
                solvedText = "\(p.a) × \(p.b) = \(p.a * p.b)"
                solvedLeft = 1.0

                if let viewport {
                    let origin = screenPoint ?? viewport.safeCenter(x: 0, y: 0)
                    reward.earn(from: origin, to: coinBadgeIcon(viewport),
                                earned: session.stars - starsBefore, total: session.stars, unit: viewport.unit)
                }

                if session.cars == Self.topSpeedCars {
                    banner.show(String(localized: "최고 속도로 달려요!"))
                } else if Self.speedBanners.contains(session.cars) {
                    banner.show(String(localized: "기차가 빨라졌어요!"))
                }
                guguPose = .happy
                guguReactLeft = 0.6
                Sound.shared.correct()
                Haptics.impact(.light)
                if let trial, session.cars >= trial { trialFinished = true }
            } else {
                lastWrong = outcome.attempt
                motion = .detour(lane: lane, junction: at, elapsed: 0)
                guguPose = .oops
                guguReactLeft = TrainSession.detourSec - 0.2
                Sound.shared.wrong()
                Haptics.error()
            }
            reward.setStreak(session.streak)
        }
    }

    func openPause() {
        guard pauseButtonVisible, !paused else { return }
        paused = true
        stopLoop()
    }

    func resume() {
        guard paused else { return }
        paused = false
        startLoop()
    }

    func sceneBecameInactive() {
        if pauseButtonVisible && !paused { openPause() } else { stopLoop() }
    }

    func sceneBecameActive() {
        guard phase == .playing, !paused else { return }
        startLoop()
    }

    func abandon() {
        guard phase == .playing else { return }
        closeLearning(partial: !roundOver)
        logRoundEnd(partial: !roundOver)
    }

    func teardown() { stopLoop() }

    // MARK: - 프레임

    func advance(_ rawDt: Double) {
        guard phase == .playing, !paused, let viewport else { return }
        let dt = min(rawDt, Self.maxFrameSec)
        time += dt

        #if DEBUG
        autoplay(dt)
        #endif

        if !roundOver {
            session.tick(dt)
            // 엉뚱한 역에서 돌아오면 세션이 같은 식을 보기만 섞어 다시 낸다 → 표지판 숫자를 바꾼다
            if session.current.id != shownQuestionId {
                shownQuestionId = session.current.id
                junctions[junction] = Self.junction(session.current)
                signFlip = 1
                lastWrong = nil
            }
        }
        moveTrain(dt)
        if roundOver {
            if result == nil {
                endedFor += dt
                if endedFor >= Self.resultDelaySec { showResult() }
            } else {
                resultShownFor += dt
            }
        }

        render(dt, viewport: viewport)
    }

    /// 머리 위치·카메라·승객 태우기·연기
    private func moveTrain(_ dt: Double) {
        switch motion {
        case .idle:
            break
        case let .travel(from, to, duration, elapsed):
            let e = min(duration, elapsed + dt)
            headX = from + (to - from) * Self.easeInOut(e / duration)
            motion = e >= duration ? .idle : .travel(from: from, to: to, duration: duration, elapsed: e)
        case let .detour(lane, j, elapsed):
            let e = min(TrainSession.detourSec, elapsed + dt)
            headX = Self.detourX(junction: j, elapsed: e)
            motion = e >= TrainSession.detourSec ? .idle : .detour(lane: lane, junction: j, elapsed: e)
        }

        if let board = pendingBoardX, headX >= board {
            pendingBoardX = nil
            shownCars += 1
            boardPop = 1
            Sound.shared.coin(step: 0)
        }

        cameraX += (headX - cameraX) * (1 - exp(-dt * 4.5))

        // 연기 — 달릴 때 자주, 서 있을 때 가끔
        let moving = motion != .idle
        puffClock += dt
        let every = moving ? Self.puffEverySec / TrainSession.speedFactor(cars: session.cars) : Self.puffEverySec * 4
        if puffClock >= every {
            puffClock = 0
            let chimney = TrainArtGeometry.chimney(headX: headX, route: route)
            puffs.append(TrainPuff(x: chimney.x, y: chimney.y, age: 0, size: moving ? 1 : 0.7))
        }
        puffs = puffs.compactMap { puff in
            var p = puff
            p.age += dt
            p.y += dt * 120
            p.x -= dt * 40
            return p.age < Self.puffLifeSec ? p : nil
        }
    }

    /// 엉뚱한 역 다녀오기 중 머리 x — 들어가며 느려지고(감속), 잠깐 멈췄다, 천천히 출발해 돌아 나온다
    static func detourX(junction j: Int, elapsed e: Double) -> Double {
        let rest = TrainTrack.restX(j)
        let stop = Double(j) * TrainTrack.segment + TrainTrack.detourStop
        let backSec = TrainSession.detourSec - detourInSec - detourHoldSec
        if e < detourInSec {
            let t = e / detourInSec
            return rest + (stop - rest) * (1 - (1 - t) * (1 - t))
        }
        if e < detourInSec + detourHoldSec { return stop }
        let t = min(1, (e - detourInSec - detourHoldSec) / backSec)
        return stop + (rest - stop) * easeInOut(t)
    }

    static func easeInOut(_ t: Double) -> Double {
        let c = min(max(t, 0), 1)
        return 0.5 - 0.5 * cos(c * .pi)
    }

    private static func junction(_ q: TrainQuestion) -> TrainJunction {
        TrainJunction(choices: q.choices, correctLane: q.correctLane, taken: nil)
    }

    private func render(_ dt: Double, viewport: GameViewport) {
        let clock = session.clock
        if clock.phase == .over { banner.clear() }
        banner.update(dt)
        problemPulse = max(0, problemPulse - dt * 5)
        boardPop = max(0, boardPop - dt * 3)
        signFlip = max(0, signFlip - dt * 3)
        if !problemRevealing { solvedLeft = max(0, solvedLeft - dt) }
        if guguReactLeft > 0 {
            guguReactLeft = max(0, guguReactLeft - dt)
            if guguReactLeft <= 0 { guguPose = .idle }
        }

        carsBadge.setValue(session.cars)
        timeBadge.setValue(Int(clock.remaining.rounded(.up)))
        timeBadge.setDanger(clock.remaining <= Self.dangerSec && clock.phase != .over)
        carsBadge.update(dt)
        timeBadge.update(dt)
        for index in reward.update(dt, badgeIcon: coinBadgeIcon(viewport)) {
            Sound.shared.coin(step: index)
        }
        reward.followCombo(viewport.safeTop(x: -360, y: -575))
    }

    private func logRoundEnd(partial: Bool) {
        guard !roundEndLogged else { return }
        roundEndLogged = true
        AppAnalytics.log(.gameEnd(.train, score: session.cars, trial: trial != nil, trialDone: trialFinished, partial: partial))
    }

    private func resetRound() {
        roundEndLogged = false
        round += 1
        reward.reset()
        carsBadge.reset(0)
        timeBadge.reset(Int(RoundClock.durationSec))
        banner.clear()
        lastWrong = nil
        solvedText = ""
        solvedLeft = 0
        problemPulse = 0
        guguPose = .idle
        guguReactLeft = 0
        endedFor = 0
        result = nil
        resultShownFor = 0
        trialFinished = false
        junction = 0
        junctions = [0: Self.junction(session.current)]
        shownQuestionId = session.current.id
        motion = .idle
        headX = TrainTrack.restX(0)
        cameraX = headX
        shownCars = 0
        boardPop = 0
        signFlip = 0
        puffs = []
        pendingBoardX = nil
        learning.reset()
    }

    private func showResult() {
        let record = rewards.recordRound(.train, score: session.cars, stars: session.stars, bestStreak: session.bestStreak)
        let commit = closeLearning(partial: false)
        logRoundEnd(partial: false)
        let miss = session.missToShow
        result = GameResultContent(
            note: GameResultContent.note(record),
            mainLabel: String(localized: "기차 칸"),
            mainValue: session.cars,
            subLabel: String(localized: "최고 연속"),
            subValue: session.bestStreak,
            miss: miss?.problem,
            missGiven: miss.map { String(localized: "고른 답 \($0.given)") },
            stars: session.stars,
            starTotal: record.starTotal,
            xpEarned: commit?.xpEarned,
            missionNote: GameResultContent.missionNote(record)
        )
        resultShownFor = 0
        Sound.shared.complete()
    }

    @discardableResult
    private func closeLearning(partial: Bool) -> CommitResult? {
        learning.close(answers: session.answerRecords, maxCombo: session.bestStreak,
                       durationMs: roundDurationMs, partial: partial, using: commitSession)
    }

    private func coinBadgeIcon(_ viewport: GameViewport) -> CGPoint {
        measuredCoinIcon ?? viewport.safeTop(x: Hud.coin.x - Hud.coin.width / 2 + HudBadgeState.height / 2, y: PauseLayout.hudRowY)
    }

    private func startLoop() {
        guard runsLoop else { return }
        stopLoop()
        lastTick = nil
        let timer = Timer(timeInterval: 1.0 / 60.0, repeats: true) { [weak self] _ in
            self?.tickFromTimer()
        }
        RunLoop.main.add(timer, forMode: .common)
        frameTimer = timer
    }

    private func stopLoop() {
        frameTimer?.invalidate()
        frameTimer = nil
        lastTick = nil
    }

    private func tickFromTimer() {
        let now = CACurrentMediaTime()
        defer { lastTick = now }
        guard let last = lastTick else { return }
        advance(now - last)
    }

    #if DEBUG
    func debugAutoStart(trial: Int?) {
        guard autoplayLeft > 0, phase == .ready, viewport != nil else { return }
        start(trial: trial)
    }

    /// GUGU_TRAIN_AUTOPLAY=N — N 번 자동으로 누른다(4번째마다 일부러 틀려 엉뚱한 역 연출도 본다)
    private static func debugAutoplayCount() -> Int {
        guard let raw = ProcessInfo.processInfo.environment["GUGU_TRAIN_AUTOPLAY"] else { return 0 }
        guard let n = Int(raw), n >= 0 else { preconditionFailure("GUGU_TRAIN_AUTOPLAY 는 0 이상 정수: \(raw)") }
        return n
    }

    private func autoplay(_ dt: Double) {
        guard autoplayLeft > 0, !roundOver, session.lock == nil else { return }
        autoplayWait -= dt
        guard autoplayWait <= 0 else { return }
        let correct = session.current.correctLane
        let lane = autoplayLeft % 4 == 0 ? (correct + 1) % TrainSession.lanes : correct
        tapLane(lane)
        autoplayWait = 0.35
        autoplayLeft -= 1
    }
    #endif
}
