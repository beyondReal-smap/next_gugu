import Foundation
import QuartzCore
import Observation

// 구구 빙고 진행 (2.11.0, Android BingoEngine.kt 와 1:1)
// 규칙(BingoSession)·3×3 보드 탭·도장 연출·보상 저장·학습 기록을 잇는다.
// 2~19단 및 설정 「곱하는 수」(9/12/15/19) 지원, 60초 제한(RoundClock), 무료 체험은 맞힌 문제 수(MinigameTrial.questions).

@Observable
final class BingoEngine {
    enum Phase: Equatable {
        case ready
        case playing
    }

    enum CellLook: Equatable {
        case normal
        case stamped
        case winningLine
        case correctReveal
        case wrongReveal
    }

    static let resultDelaySec = 1.0
    static let maxFrameSec = 0.1
    static let solvedEchoSec = 0.85
    static let dangerSec = 10.0

    enum Hud {
        static let lines = (x: CGFloat(-250), width: CGFloat(280))
        static let time = (x: CGFloat(68), width: CGFloat(280))
        static let coin = (x: CGFloat(386), width: CGFloat(280))
        static let gap: CGFloat = 36
    }

    // MARK: - 상태

    private(set) var phase: Phase = .ready
    private(set) var order: ProblemOrder
    private(set) var paused = false
    private(set) var session: BingoSession
    private(set) var round = 0
    private(set) var trial: Int?
    private(set) var trialFinished = false
    @ObservationIgnored private var roundEndLogged = false

    private(set) var reward = RewardHudState()
    private(set) var linesBadge = HudBadgeState()
    private(set) var timeBadge = HudBadgeState()
    private(set) var banner = BannerState()
    private(set) var time: Double = 0
    private(set) var problemPulse: Double = 0
    private(set) var guguPose: GameArt.GuguPose = .idle
    private(set) var guguReactLeft: Double = 0
    private(set) var lastWrong: AttemptRecord?
    private(set) var wrongCellIndex: Int?
    private(set) var solvedText = ""
    private(set) var solvedLeft: Double = 0
    private(set) var boardVersion = 0
    private(set) var lastStampedIndex: Int?
    private(set) var stampPop: Double = 0
    private(set) var endedFor: Double = 0
    private(set) var result: GameResultContent?
    private(set) var resultShownFor: Double = 0
    private(set) var viewport: GameViewport?
    private(set) var learning: RoundLearningLog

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
    @ObservationIgnored private var autoplayLeft = BingoEngine.debugAutoplayCount()
    @ObservationIgnored private var autoplayWait = 0.5
    #endif

    init(start: MinigameStart, order: ProblemOrder, topStep: Int, rewards: PlayRewardsStore,
         commit: @escaping GameCommit, random: @escaping () -> Double = { Double.random(in: 0..<1) },
         runsLoop: Bool = true) {
        let table = start.table(defaultTable: nil)
        if let table {
            precondition(BingoSession.tables.contains(table), "구구 빙고 단 지정은 \(BingoSession.tables) 만: \(table)")
        }
        let played = Self.playedTable(order: order, chosen: table)
        self.topStep = topStep
        self.rewards = rewards
        self.commitSession = commit
        self.order = order
        self.table = table
        self.random = random
        self.runsLoop = runsLoop
        learning = RoundLearningLog(mode: .bingo, table: played)
        session = BingoSession(topStep: topStep, order: order, table: played, random: random)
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
    var trialLeft: Int? { trial.map { max(0, $0 - session.correctCount) } }
    var chosenTable: Int? { table }
    var playedTable: Int? { Self.playedTable(order: order, chosen: table) }
    var problemRevealing: Bool { session.clock.isRevealing && lastWrong != nil }

    var problemText: String {
        let p = session.current.problem
        if problemRevealing { return "\(p.a) × \(p.b) = \(p.a * p.b)" }
        return "\(p.a) × \(p.b) = ?"
    }

    var subText: String {
        if problemRevealing, let w = lastWrong {
            return String(localized: "고른 답 \(w.given)")
        }
        return solvedLeft > 0 ? solvedText : ""
    }

    func cellLook(_ index: Int) -> CellLook {
        if problemRevealing {
            if index == session.current.correctIndex { return .correctReveal }
            if index == wrongCellIndex { return .wrongReveal }
        }
        if session.cells[index].stamped {
            let inLine = session.completedLines.contains { BingoSession.winningLines[$0].contains(index) }
            return inLine ? .winningLine : .stamped
        }
        return .normal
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
        AppAnalytics.log(.gameStart(.bingo, table: playedTable, trial: trial != nil))
        Sound.shared.tap()
        startLoop()
    }

    func setOrder(_ next: ProblemOrder) {
        precondition(phase == .ready, "문제 순서는 시작 전에만 바꿈: \(phase)")
        guard next != order else { return }
        order = next
        learning = RoundLearningLog(mode: .bingo, table: playedTable)
        session = BingoSession(topStep: topStep, order: next, table: playedTable, random: random)
        resetRound()
    }

    func restart(trial: Int?) {
        guard restartArmed else { return }
        session = BingoSession(topStep: topStep, order: order, table: playedTable, random: random)
        resetRound()
        self.trial = trial
        AppAnalytics.log(.gameStart(.bingo, table: playedTable, trial: trial != nil))
        Sound.shared.tap()
        startLoop()
    }

    func tapCell(_ index: Int, from screenPoint: CGPoint? = nil) {
        guard phase == .playing, !paused, !roundOver, result == nil else { return }
        let p = session.current.problem
        switch session.tap(cell: index) {
        case .rejected(let reason):
            if reason == .revealing { Sound.shared.deny() }
        case .judged(let outcome):
            if outcome.attempt.correct {
                lastWrong = nil
                wrongCellIndex = nil
                lastStampedIndex = outcome.boardCleared ? nil : index
                stampPop = 1
                if outcome.boardCleared { boardVersion += 1 }
                problemPulse = 1
                solvedText = "\(p.a) × \(p.b) = \(p.a * p.b)"
                solvedLeft = Self.solvedEchoSec

                if let viewport {
                    let origin = screenPoint ?? viewport.safeCenter(x: 0, y: -120)
                    reward.earn(from: origin, to: coinBadgeIcon(viewport),
                                earned: outcome.starsEarned, total: session.stars, unit: viewport.unit)
                }

                if outcome.boardCleared {
                    banner.show(String(localized: "퍼펙트 빙고! 새 판 출발!"))
                    guguPose = .happy
                    guguReactLeft = 0.9
                    Sound.shared.complete()
                    Haptics.success()
                } else if !outcome.newLines.isEmpty {
                    let bonus = outcome.newLines.count * BingoSession.lineBonus
                    if outcome.newLines.count >= 2 {
                        banner.show(String(localized: "더블 빙고! +\(bonus) 코인"))
                    } else {
                        banner.show(String(localized: "빙고! +\(bonus) 코인"))
                    }
                    guguPose = .happy
                    guguReactLeft = 0.8
                    Sound.shared.complete()
                    Haptics.success()
                } else {
                    guguPose = .jump
                    guguReactLeft = 0.45
                    Sound.shared.correct()
                    Haptics.impact(.light)
                }
                if let trial, session.correctCount >= trial { trialFinished = true }
            } else {
                lastWrong = outcome.attempt
                wrongCellIndex = index
                guguPose = .oops
                guguReactLeft = 0.65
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
            let wasRevealing = session.clock.isRevealing
            session.tick(dt)
            if wasRevealing && !session.clock.isRevealing {
                wrongCellIndex = nil
            }
        }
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

    private func render(_ dt: Double, viewport: GameViewport) {
        let clock = session.clock
        if clock.phase == .over { banner.clear() }
        banner.update(dt)
        problemPulse = max(0, problemPulse - dt * 5)
        stampPop = max(0, stampPop - dt * 3.5)
        if !problemRevealing { solvedLeft = max(0, solvedLeft - dt) }
        if guguReactLeft > 0 {
            guguReactLeft = max(0, guguReactLeft - dt)
            if guguReactLeft <= 0 { guguPose = .idle }
        }

        linesBadge.setValue(session.lines)
        timeBadge.setValue(Int(clock.remaining.rounded(.up)))
        timeBadge.setDanger(clock.remaining <= Self.dangerSec && clock.phase != .over)
        linesBadge.update(dt)
        timeBadge.update(dt)
        for index in reward.update(dt, badgeIcon: coinBadgeIcon(viewport)) {
            Sound.shared.coin(step: index)
        }
        reward.followCombo(viewport.safeTop(x: -360, y: -575))
    }

    private func logRoundEnd(partial: Bool) {
        guard !roundEndLogged else { return }
        roundEndLogged = true
        AppAnalytics.log(.gameEnd(.bingo, score: session.lines, trial: trial != nil, trialDone: trialFinished, partial: partial))
    }

    private func resetRound() {
        roundEndLogged = false
        round += 1
        reward.reset()
        linesBadge.reset(0)
        timeBadge.reset(Int(RoundClock.durationSec))
        banner.clear()
        lastWrong = nil
        wrongCellIndex = nil
        solvedText = ""
        solvedLeft = 0
        lastStampedIndex = nil
        stampPop = 0
        problemPulse = 0
        guguPose = .idle
        guguReactLeft = 0
        endedFor = 0
        result = nil
        resultShownFor = 0
        trialFinished = false
        learning.reset()
    }

    private func showResult() {
        let record = rewards.recordRound(.bingo, score: session.lines, stars: session.stars, bestStreak: session.bestStreak)
        let commit = closeLearning(partial: false)
        logRoundEnd(partial: false)
        let miss = session.missToShow
        result = GameResultContent(
            note: GameResultContent.note(record),
            mainLabel: String(localized: "완성한 빙고"),
            mainValue: session.lines,
            subLabel: String(localized: "맞힌 문제"),
            subValue: session.correctCount,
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

    private static func debugAutoplayCount() -> Int {
        guard let raw = ProcessInfo.processInfo.environment["GUGU_BINGO_AUTOPLAY"] else { return 0 }
        guard let n = Int(raw), n >= 0 else { preconditionFailure("GUGU_BINGO_AUTOPLAY 는 0 이상 정수: \(raw)") }
        return n
    }

    private func autoplay(_ dt: Double) {
        guard autoplayLeft > 0, !roundOver, !session.clock.isRevealing else { return }
        autoplayWait -= dt
        guard autoplayWait <= 0 else { return }
        tapCell(session.current.correctIndex)
        autoplayWait = 0.45
        autoplayLeft -= 1
    }
    #endif
}
