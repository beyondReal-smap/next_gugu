package site.smap.gugudan.core.games

import site.smap.gugudan.core.AnswerRecord
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Problems
import kotlin.random.Random

// C 구구 빙고 — 3×3 곱셈 빙고 규칙 (2.11.0, iOS BingoSession.swift 와 1:1)
// 3×3 빙고판(서로 다른 곱 9칸) 위에서 제시된 식(a × b = ?)의 정답 칸을 누르면 구구 도장이 찍힌다.
// 가로·세로·대각선 1줄이 완성될 때마다 빙고 +1 · 보너스 코인(+3). 9칸을 다 채우면 새 빙고판이 나온다.
// 2~19단 및 설정 「곱하는 수」(9/12/15/19)를 모두 지원한다. 60초 제한(RoundClock), 오답은 0.6초 정답 공개.

data class BingoCell(
    val value: Int,
    val problem: Problem,
    val stamped: Boolean = false,
)

data class BingoQuestion(
    val id: Int,
    val problem: Problem,
    /** 현재 빙고판에서 정답이 있는 칸(0~8) */
    val correctIndex: Int,
    /** 문제가 나온 시각(세션 playTime, 초) — 응답 시간 계산용 */
    val issuedAt: Double,
)

data class BingoTapOutcome(
    val attempt: AttemptRecord,
    /** 이번 정답으로 새로 완성된 빙고 줄 인덱스(0~7) */
    val newLines: List<Int>,
    /** 9칸을 다 채워 새 빙고판으로 넘어갔는지 */
    val boardCleared: Boolean,
    /** 이번 탭으로 받은 별 코인 */
    val starsEarned: Int,
)

sealed class BingoTapResult {
    data class Rejected(val reason: ActionReject) : BingoTapResult()
    data class Judged(val outcome: BingoTapOutcome) : BingoTapResult()

    val attempt: AttemptRecord? get() = (this as? Judged)?.outcome?.attempt
}

class BingoSession(
    val topStep: Int = Problems.DEFAULT_MAX_B,
    val order: ProblemOrder,
    val table: Int? = null,
    private val random: () -> Double = { Random.nextDouble() },
) {
    val clock = RoundClock()
    private val _cells = ArrayList<BingoCell>(CELL_COUNT)
    val cells: List<BingoCell> get() = _cells

    private val _completedLines = HashSet<Int>()
    val completedLines: Set<Int> get() = _completedLines

    lateinit var current: BingoQuestion
        private set
    var issuedCount = 0
        private set
    var lines = 0
        private set
    var boardsCleared = 0
        private set
    var correctCount = 0
        private set
    var wrongCount = 0
        private set
    var streak = 0
        private set
    var bestStreak = 0
        private set
    var stars = 0
        private set
    private val _attempts = ArrayList<AttemptRecord>()
    val attempts: List<AttemptRecord> get() = _attempts
    var playTime = 0.0
        private set

    private val queue = ArrayDeque<Int>()
    private var seqTable: Int
    private var seqStartB = 1

    init {
        require(topStep in Problems.MAX_B_OPTIONS) { "곱하는 수 범위 밖: $topStep" }
        if (table != null) {
            require(order == ProblemOrder.SEQUENTIAL) { "무작위 순서는 단 지정을 받지 않음: $table" }
            require(table in TABLES) { "단 지정은 $TABLES 만: $table" }
        }
        seqTable = table ?: GameRandom.pick(RANDOM_TABLES, excluding = null, random = random)
        buildBoard()
    }

    fun tap(cellIndex: Int): BingoTapResult {
        val valid = cellIndex in 0 until CELL_COUNT && !_cells[cellIndex].stamped
        clock.check(valid)?.let { return BingoTapResult.Rejected(it) }

        clock.markAction()
        val given = _cells[cellIndex].value
        val attempt = AttemptRecord(
            id = _attempts.size,
            questionId = current.id,
            problem = current.problem,
            given = given,
            elapsed = clock.elapsed,
            responseSec = playTime - current.issuedAt,
        )
        _attempts.add(attempt)

        if (attempt.correct) {
            _cells[cellIndex] = _cells[cellIndex].copy(stamped = true)
            correctCount += 1
            streak += 1
            if (streak > bestStreak) bestStreak = streak

            val newlyCompleted = ArrayList<Int>()
            for ((lineIdx, line) in WINNING_LINES.withIndex()) {
                if (lineIdx !in _completedLines && line.all { _cells[it].stamped }) {
                    _completedLines.add(lineIdx)
                    newlyCompleted.add(lineIdx)
                }
            }
            lines += newlyCompleted.size
            val earned = StarRules.forCorrect(streak) + newlyCompleted.size * LINE_BONUS
            stars += earned

            val cleared = _cells.all { it.stamped }
            if (cleared) {
                boardsCleared += 1
                advanceSequentialBatch()
                buildBoard()
            } else {
                issueNextFromQueue()
            }
            return BingoTapResult.Judged(BingoTapOutcome(attempt, newlyCompleted, cleared, earned))
        } else {
            wrongCount += 1
            streak = 0
            clock.beginReveal()
            return BingoTapResult.Judged(BingoTapOutcome(attempt, emptyList(), false, 0))
        }
    }

    fun tick(dt: Double) {
        require(dt >= 0.0) { "dt 는 0 이상이어야 함: $dt" }
        if (clock.phase != RoundPhase.OVER) playTime += dt
        if (clock.tick(dt)) {
            current = BingoQuestion(issuedCount, current.problem, current.correctIndex, playTime)
            issuedCount += 1
        }
    }

    val missToShow: AttemptRecord? get() = AttemptRecord.mostMissed(_attempts)
    val answerRecords: List<AnswerRecord> get() = _attempts.map { it.answerRecord }

    private fun advanceSequentialBatch() {
        if (order != ProblemOrder.SEQUENTIAL) return
        if (seqStartB + CELL_COUNT <= topStep) {
            seqStartB += CELL_COUNT
        } else {
            seqStartB = 1
            if (table == null) {
                seqTable = GameRandom.pick(RANDOM_TABLES, excluding = seqTable, random = random)
            }
        }
    }

    private fun buildBoard() {
        val problems = pickNineDistinctProblems()
        val orderIndices = (0 until CELL_COUNT).toMutableList()
        GameRandom.shuffle(orderIndices, random)

        val placed = MutableList(CELL_COUNT) { BingoCell(0, Problem(2, 1)) }
        val questionOrder = MutableList(CELL_COUNT) { 0 }
        for ((seqIdx, p) in problems.withIndex()) {
            val cellIdx = orderIndices[seqIdx]
            placed[cellIdx] = BingoCell(p.a * p.b, p, stamped = false)
            questionOrder[seqIdx] = cellIdx
        }
        _cells.clear()
        _cells.addAll(placed)
        _completedLines.clear()
        if (order == ProblemOrder.RANDOM) {
            GameRandom.shuffle(questionOrder, random)
        }
        queue.clear()
        queue.addAll(questionOrder)
        issueNextFromQueue()
    }

    private fun issueNextFromQueue() {
        val nextCellIdx = queue.removeFirst()
        val cell = _cells[nextCellIdx]
        current = BingoQuestion(issuedCount, cell.problem, nextCellIdx, playTime)
        issuedCount += 1
    }

    private fun pickNineDistinctProblems(): List<Problem> = when (order) {
        ProblemOrder.SEQUENTIAL -> {
            val result = ArrayList<Problem>(CELL_COUNT)
            var b = seqStartB
            while (result.size < CELL_COUNT) {
                if (b > topStep) b = 1
                val p = Problem(seqTable, b)
                if (result.none { it.a * it.b == p.a * p.b }) result.add(p)
                b += 1
            }
            result
        }
        ProblemOrder.RANDOM -> {
            val pool = ArrayList<Problem>()
            for (a in RANDOM_TABLES) {
                for (b in 1..topStep) pool.add(Problem(a, b))
            }
            GameRandom.shuffle(pool, random)
            val result = ArrayList<Problem>(CELL_COUNT)
            val seenProducts = HashSet<Int>()
            for (p in pool) {
                if (seenProducts.add(p.a * p.b)) {
                    result.add(p)
                    if (result.size == CELL_COUNT) break
                }
            }
            result
        }
    }

    companion object {
        const val GRID_SIZE = 3
        const val CELL_COUNT = GRID_SIZE * GRID_SIZE
        val TABLES = Problems.MIN_TABLE..Problems.MAX_TABLE
        val RANDOM_TABLES = 2..9
        const val LINE_BONUS = 3
        val WINNING_LINES: List<List<Int>> = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6),
        )
    }
}
