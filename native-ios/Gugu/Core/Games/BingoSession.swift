import Foundation

// C 구구 빙고 — 3×3 곱셈 빙고 규칙 (2.11.0, Android BingoSession.kt 와 1:1)
// 3×3 빙고판(서로 다른 곱 9칸) 위에서 제시된 식(a × b = ?)의 정답 칸을 누르면 구구 도장이 찍힌다.
// 가로·세로·대각선 1줄이 완성될 때마다 빙고 +1 · 보너스 코인(+3). 9칸을 다 채우면 새 빙고판이 나온다.
// 2~19단 및 설정 「곱하는 수」(9/12/15/19)를 모두 지원한다. 60초 제한(RoundClock), 오답은 0.6초 정답 공개.

struct BingoCell: Equatable {
    let value: Int
    let problem: Problem
    var stamped: Bool = false
}

struct BingoQuestion: Equatable {
    let id: Int
    let problem: Problem
    /// 현재 빙고판에서 정답이 있는 칸(0~8)
    let correctIndex: Int
    /// 문제가 나온 시각(세션 playTime, 초) — 응답 시간 계산용
    let issuedAt: Double
}

struct BingoTapOutcome: Equatable {
    let attempt: AttemptRecord
    /// 이번 정답으로 새로 완성된 빙고 줄 인덱스(0~7)
    let newLines: [Int]
    /// 9칸을 다 채워 새 빙고판으로 넘어갔는지
    let boardCleared: Bool
    /// 이번 탭으로 받은 별 코인
    let starsEarned: Int
}

enum BingoTapResult: Equatable {
    case rejected(ActionReject)
    case judged(BingoTapOutcome)

    var attempt: AttemptRecord? {
        if case let .judged(outcome) = self { return outcome.attempt }
        return nil
    }
}

final class BingoSession {
    static let gridSize = 3
    static let cellCount = gridSize * gridSize
    static let tables = Problems.minTable...Problems.maxTable
    static let randomTables = 2...9
    /// 빙고 1줄 완성 보너스 코인
    static let lineBonus = 3

    /// 3×3 빙고판의 8개 완성 줄(가로 3 · 세로 3 · 대각선 2)
    static let winningLines: [[Int]] = [
        [0, 1, 2], [3, 4, 5], [6, 7, 8],
        [0, 3, 6], [1, 4, 7], [2, 5, 8],
        [0, 4, 8], [2, 4, 6],
    ]

    private(set) var clock = RoundClock()
    private(set) var cells: [BingoCell] = []
    private(set) var completedLines: Set<Int> = []
    private(set) var current: BingoQuestion!
    private(set) var issuedCount = 0
    private(set) var lines = 0
    private(set) var boardsCleared = 0
    private(set) var correctCount = 0
    private(set) var wrongCount = 0
    private(set) var streak = 0
    private(set) var bestStreak = 0
    private(set) var stars = 0
    private(set) var attempts: [AttemptRecord] = []
    private(set) var playTime: Double = 0

    let topStep: Int
    let order: ProblemOrder
    let table: Int?

    private var queue: [Int] = []
    private var seqTable: Int
    private var seqStartB: Int = 1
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
        self.seqTable = table ?? GameRandom.pick(Self.randomTables, excluding: nil, random: random)
        buildBoard()
    }

    func tap(cell index: Int) -> BingoTapResult {
        let valid = (0..<Self.cellCount).contains(index) && !cells[index].stamped
        if let reject = clock.check(valid: valid) { return .rejected(reject) }

        clock.markAction()
        let given = cells[index].value
        let attempt = AttemptRecord(
            id: attempts.count,
            questionId: current.id,
            problem: current.problem,
            given: given,
            elapsed: clock.elapsed,
            responseSec: playTime - current.issuedAt
        )
        attempts.append(attempt)

        if attempt.correct {
            cells[index].stamped = true
            correctCount += 1
            streak += 1
            bestStreak = max(bestStreak, streak)

            var newlyCompleted: [Int] = []
            for (lineIdx, line) in Self.winningLines.enumerated() where !completedLines.contains(lineIdx) {
                if line.allSatisfy({ cells[$0].stamped }) {
                    completedLines.insert(lineIdx)
                    newlyCompleted.append(lineIdx)
                }
            }
            lines += newlyCompleted.count
            let earned = StarRules.forCorrect(streak: streak) + newlyCompleted.count * Self.lineBonus
            stars += earned

            let boardCleared = cells.allSatisfy(\.stamped)
            if boardCleared {
                boardsCleared += 1
                advanceSequentialBatch()
                buildBoard()
            } else {
                issueNextFromQueue()
            }
            return .judged(BingoTapOutcome(attempt: attempt, newLines: newlyCompleted,
                                           boardCleared: boardCleared, starsEarned: earned))
        } else {
            wrongCount += 1
            streak = 0
            clock.beginReveal()
            return .judged(BingoTapOutcome(attempt: attempt, newLines: [], boardCleared: false, starsEarned: 0))
        }
    }

    func tick(_ dt: Double) {
        precondition(dt >= 0, "dt 는 0 이상이어야 함: \(dt)")
        if clock.phase != .over { playTime += dt }
        if clock.tick(dt) {
            // 오답 공개 후 같은 문제를 새 발급 시각으로 이어서 낸다
            current = BingoQuestion(id: issuedCount, problem: current.problem,
                                    correctIndex: current.correctIndex, issuedAt: playTime)
            issuedCount += 1
        }
    }

    var missToShow: AttemptRecord? { AttemptRecord.mostMissed(attempts) }
    var answerRecords: [AnswerRecord] { attempts.map(\.answerRecord) }

    private func advanceSequentialBatch() {
        guard order == .sequential else { return }
        if seqStartB + Self.cellCount <= topStep {
            seqStartB += Self.cellCount
        } else {
            seqStartB = 1
            if table == nil {
                seqTable = GameRandom.pick(Self.randomTables, excluding: seqTable, random: random)
            }
        }
    }

    private func buildBoard() {
        let problems = pickNineDistinctProblems()
        var orderIndices = Array(0..<Self.cellCount)
        GameRandom.shuffle(&orderIndices, random: random)

        var placed = [BingoCell](repeating: BingoCell(value: 0, problem: Problem(a: 2, b: 1)), count: Self.cellCount)
        var questionOrder = [Int](repeating: 0, count: Self.cellCount)
        for (seqIdx, p) in problems.enumerated() {
            let cellIdx = orderIndices[seqIdx]
            placed[cellIdx] = BingoCell(value: p.a * p.b, problem: p, stamped: false)
            questionOrder[seqIdx] = cellIdx
        }
        cells = placed
        completedLines = []
        if order == .random {
            GameRandom.shuffle(&questionOrder, random: random)
        }
        queue = questionOrder
        issueNextFromQueue()
    }

    private func issueNextFromQueue() {
        guard let nextCellIdx = queue.first else { preconditionFailure("빙고 문제 큐가 비어 있음") }
        queue.removeFirst()
        let cell = cells[nextCellIdx]
        current = BingoQuestion(id: issuedCount, problem: cell.problem, correctIndex: nextCellIdx, issuedAt: playTime)
        issuedCount += 1
    }

    private func pickNineDistinctProblems() -> [Problem] {
        switch order {
        case .sequential:
            var result: [Problem] = []
            var b = seqStartB
            while result.count < Self.cellCount {
                if b > topStep { b = 1 }
                let p = Problem(a: seqTable, b: b)
                if !result.contains(where: { $0.a * $0.b == p.a * p.b }) {
                    result.append(p)
                }
                b += 1
            }
            return result
        case .random:
            var pool: [Problem] = []
            for a in Self.randomTables {
                for b in 1...topStep {
                    pool.append(Problem(a: a, b: b))
                }
            }
            GameRandom.shuffle(&pool, random: random)
            var result: [Problem] = []
            var seenProducts: Set<Int> = []
            for p in pool {
                let prod = p.a * p.b
                if seenProducts.insert(prod).inserted {
                    result.append(p)
                    if result.count == Self.cellCount { break }
                }
            }
            return result
        }
    }
}
