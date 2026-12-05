import Foundation

// D 구구 기차 — 갈림길 정답 선로 규칙 (2.12.0, Android TrainSession.kt 와 1:1)
// 기차 앞 갈림길 3개(0 위·1 가운데·2 아래) 끝 역 표지판에 숫자 하나씩. 식(a × b)의 정답 선로를 누르면
// 그쪽으로 꺾어 들어가 몬스터 승객이 타고 칸이 하나 는다(점수 = 칸 수 = 맞힌 수). 60초 제한(RoundClock).
//
// 대표님 확정(2026-12-05):
//  - 오답: 엉뚱한 역에 들어갔다 돌아 나오는 동안(detourSec 2초) 입력을 막는다. 시계는 그대로 흐르고,
//    그 안에서 정답을 0.6초 보여 준다(RoundClock 공개). 돌아오면 같은 식을 보기만 섞어 다시 낸다.
//  - 빨라짐: 정답 뒤 다음 갈림길까지 걸리는 시간 travelSec(n) = max(0.6, 1.2 − 0.05 × (n − 1)), n = 맞힌 수.
//    틀려도 느려지지 않는다. 아이가 고를 때까지 기차는 신호 앞에서 기다린다(자동 오답 없음).
//  - 승객: 몬스터 도감에서 해금된 종만 차례로(난수 없음). 도감 기록에는 세지 않는다.
//  - 단 지정(단 시트) + 순서대로: 그 단 ×1 → ×topStep 을 반복(빙고·몬스터와 같음).
//
// 문제 순서(order, 시작 창에서 고름):
//  - 순서대로: 단 × 1 → × topStep. table nil 이면 시작 단 2~9 무작위, × topStep 다음은 직전과 다른 2~9단 × 1
//  - 무작위: StairsSession.randomProblem — 2~9단 × 1~topStep, 직전 식과 같으면 다시. 단 지정을 받지 않는다
//
// 보기는 StairsSession.makeChoices(standing: 0)·식 고르기는 StairsSession.randomProblem 을 그대로 쓴다 —
// 계단 규칙(오답 후보·난수 순서)을 바꾸면 이 파일의 골든 벡터(TrainTests)도 함께 바뀐다.
//
// 난수 소비 순서 — 골든 벡터가 기대는 계약(Android 도 같아야 함):
//  순서대로
//   생성: [table 이 nil 이면 시작 단 index(8)] → 보기
//   정답: [× topStep 였고 table 이 nil 이면 다음 단 index(8)(직전 단이 나오면 다시 뽑음)] → 보기
//  무작위
//   생성: 식(단 index(8) → 곱하는 수 index(topStep), 직전과 같으면 둘 다 다시) → 보기
//   정답: 식 → 보기
//  공통
//   보기(makeChoices): 오답 후보 섞기 → 정답 + 후보 앞 2개 섞기
//   우회가 끝난 tick: 같은 식으로 보기만
//   이동이 끝난 tick·승객 고르기: 난수를 쓰지 않는다

struct TrainQuestion: Equatable {
    let id: Int
    let problem: Problem
    /// 선로(0 위·1 가운데·2 아래)마다 역 표지판 숫자 하나
    let choices: [Int]
    let correctLane: Int
    /// 문제를 낸 시각(세션 playTime, 초) — 응답 시간 계산용. 이동이 끝나는 순간 다시 찍는다
    let issuedAt: Double

    init(id: Int, problem: Problem, choices: [Int], issuedAt: Double) {
        precondition(choices.count == TrainSession.lanes, "선로마다 숫자 하나씩이어야 함: \(choices)")
        guard let lane = choices.firstIndex(of: problem.a * problem.b) else {
            preconditionFailure("보기에 정답이 없음: \(problem) \(choices)")
        }
        self.id = id
        self.problem = problem
        self.choices = choices
        self.correctLane = lane
        self.issuedAt = issuedAt
    }

    fileprivate func restamped(at time: Double) -> TrainQuestion {
        TrainQuestion(id: id, problem: problem, choices: choices, issuedAt: time)
    }
}

/// 입력을 막는 이동 — 정답 뒤 다음 갈림길까지(travel) 또는 오답 뒤 엉뚱한 역 다녀오기(detour)
enum TrainLock: Equatable {
    case travel(remaining: Double)
    case detour(remaining: Double, lane: Int)

    var remaining: Double {
        switch self {
        case let .travel(r), let .detour(r, _): return r
        }
    }
}

struct TrainTapOutcome: Equatable {
    let attempt: AttemptRecord
    /// 정답이면 이번 탭으로 늘어난 칸 번호(0부터), 오답이면 nil
    let carIndex: Int?
}

enum TrainTapResult: Equatable {
    case rejected(ActionReject)
    case judged(TrainTapOutcome)

    var attempt: AttemptRecord? {
        if case let .judged(outcome) = self { return outcome.attempt }
        return nil
    }

    var reject: ActionReject? {
        if case let .rejected(reason) = self { return reason }
        return nil
    }
}

final class TrainSession {
    static let lanes = 3
    /// 단 시트에서 고를 수 있는 단 — 2~19단
    static let tables = Problems.minTable...Problems.maxTable
    /// 무작위로 고르는 단 — 2~9단
    static let randomTables = 2...9
    /// 오답 뒤 엉뚱한 역을 다녀오는 동안 입력을 막는 시간(정답 공개 0.6초 포함)
    static let detourSec: Double = 2.0
    static let travelStartSec: Double = 1.2
    static let travelStepSec: Double = 0.05
    static let travelMinSec: Double = 0.6

    let topStep: Int
    let order: ProblemOrder
    /// 단 지정(순서대로에서만) — nil 이면 2~9단을 돌아가며
    let table: Int?
    private(set) var clock = RoundClock()
    private(set) var current: TrainQuestion
    private(set) var lock: TrainLock?
    private(set) var issuedCount = 0
    /// 기차 칸 수 = 맞힌 수 = 점수
    private(set) var cars = 0
    private(set) var wrongCount = 0
    private(set) var streak = 0
    private(set) var bestStreak = 0
    /// 이번 판에 받은 별 코인(StarRules — 보너스 없음)
    private(set) var stars = 0
    private(set) var attempts: [AttemptRecord] = []
    /// 응답 시간 재기용 시계(초): 판을 연 뒤 tick 으로 흘린 시간. 쉬는 동안(tick 없음)·판 끝 뒤 제외
    private(set) var playTime: Double = 0

    private let random: () -> Double

    init(topStep: Int = Problems.defaultMaxB, order: ProblemOrder, table: Int? = nil,
         random: @escaping () -> Double = { Double.random(in: 0..<1) }) {
        precondition(Problems.maxBOptions.contains(topStep), "곱하는 수 범위 밖: \(topStep)")
        if let table {
            precondition(order == .sequential, "무작위 순서는 단 지정을 받지 않음: \(table)")
            precondition(Self.tables.contains(table), "단 지정은 \(Self.tables) 만: \(table)")
        }
        self.topStep = topStep
        self.order = order
        self.table = table
        self.random = random
        let first: Problem
        switch order {
        case .sequential:
            first = Problem(a: table ?? GameRandom.pick(Self.randomTables, excluding: nil, random: random), b: 1)
        case .random:
            first = StairsSession.randomProblem(topStep: topStep, previous: nil, random: random)
        }
        current = Self.makeQuestion(id: 0, problem: first, topStep: topStep, issuedAt: 0, random: random)
        issuedCount = 1
    }

    /// n 번째 정답 뒤 다음 갈림길까지 걸리는 시간(초) — 1.2초에서 정답마다 0.05초씩 줄어 0.6초까지
    static func travelSec(afterCorrect n: Int) -> Double {
        precondition(n >= 1, "맞힌 수는 1 이상: \(n)")
        return max(travelMinSec, travelStartSec - travelStepSec * Double(n - 1))
    }

    /// 화면 속도 배율 1.0~2.0 — 맞힌 수 0 이면 1.0
    static func speedFactor(cars: Int) -> Double {
        cars == 0 ? 1 : travelStartSec / travelSec(afterCorrect: cars)
    }

    /// 칸 번호 carIndex(0부터)에 탈 승객 — 해금된 종(unlocked 마리)을 차례로 돈다
    static func passenger(carIndex: Int, unlocked: Int) -> MonsterKind {
        precondition(carIndex >= 0, "칸 번호는 0 이상: \(carIndex)")
        let pool = max(1, min(unlocked, MonsterKind.allCases.count))
        return MonsterKind.allCases[carIndex % pool]
    }

    /// lane 선로 표지판을 누름. 받아들이면 그 자리에서 정확히 한 번 채점한다(화면 연출 길이와 무관)
    func tap(lane: Int) -> TrainTapResult {
        if let reject = clock.check(valid: (0..<Self.lanes).contains(lane)) { return .rejected(reject) }
        if lock != nil { return .rejected(.moving) }

        clock.markAction()
        let attempt = AttemptRecord(
            id: attempts.count, questionId: current.id, problem: current.problem,
            given: current.choices[lane], elapsed: clock.elapsed, responseSec: playTime - current.issuedAt
        )
        attempts.append(attempt)

        guard attempt.correct else {
            wrongCount += 1
            streak = 0
            clock.beginReveal()
            lock = .detour(remaining: Self.detourSec, lane: lane)
            return .judged(TrainTapOutcome(attempt: attempt, carIndex: nil))
        }

        cars += 1
        streak += 1
        bestStreak = max(bestStreak, streak)
        stars += StarRules.forCorrect(streak: streak)
        issue(nextProblem(after: current.problem))
        lock = .travel(remaining: Self.travelSec(afterCorrect: cars))
        return .judged(TrainTapOutcome(attempt: attempt, carIndex: cars - 1))
    }

    /// dt(초) 만큼 진행. 순서: 시계 → 이동 잠금. 시간이 끝나면 잠금을 풀고 새 문제를 내지 않는다
    func tick(_ dt: Double) {
        precondition(dt >= 0, "dt 는 0 이상이어야 함: \(dt)")
        if clock.phase != .over { playTime += dt }
        clock.tick(dt)  // 공개 끝 신호는 쓰지 않는다 — 다시 내는 시점은 우회가 끝날 때
        if clock.phase == .over {
            lock = nil
            return
        }
        guard let held = lock else { return }
        let left = held.remaining - dt
        if left > 0 {
            switch held {
            case .travel: lock = .travel(remaining: left)
            case let .detour(_, lane): lock = .detour(remaining: left, lane: lane)
            }
            return
        }
        lock = nil
        switch held {
        case .travel:
            current = current.restamped(at: playTime)   // 응답 시간에 이동 시간을 넣지 않는다
        case .detour:
            issue(current.problem)                      // 같은 식, 보기만 다시
        }
    }

    /// 결과 화면에 보여 줄 틀린 식 하나
    var missToShow: AttemptRecord? { AttemptRecord.mostMissed(attempts) }

    /// 학습 기록(commitSession)으로 넘길 채점 기록
    var answerRecords: [AnswerRecord] { attempts.map(\.answerRecord) }

    private func nextProblem(after p: Problem) -> Problem {
        switch order {
        case .random:
            return StairsSession.randomProblem(topStep: topStep, previous: p, random: random)
        case .sequential:
            guard p.b == topStep else { return Problem(a: p.a, b: p.b + 1) }
            if let table { return Problem(a: table, b: 1) }
            return Problem(a: GameRandom.pick(Self.randomTables, excluding: p.a, random: random), b: 1)
        }
    }

    private func issue(_ problem: Problem) {
        current = Self.makeQuestion(id: issuedCount, problem: problem, topStep: topStep, issuedAt: playTime,
                                    random: random)
        issuedCount += 1
    }

    private static func makeQuestion(id: Int, problem: Problem, topStep: Int, issuedAt: Double,
                                     random: () -> Double) -> TrainQuestion {
        let choices = StairsSession.makeChoices(problem, standing: 0, topStep: topStep, random: random)
        return TrainQuestion(id: id, problem: problem, choices: choices, issuedAt: issuedAt)
    }
}
