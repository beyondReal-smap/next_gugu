package site.smap.gugudan.core.games

import site.smap.gugudan.core.AnswerRecord
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Problems
import kotlin.math.max
import kotlin.random.Random

// D 구구 기차 — 갈림길 정답 선로 규칙 (2.12.0, iOS TrainSession.swift 와 1:1)
// 기차 앞 갈림길 3개(0 위·1 가운데·2 아래) 끝 역 표지판에 숫자 하나씩. 식(a × b)의 정답 선로를 누르면
// 그쪽으로 꺾어 들어가 몬스터 승객이 타고 칸이 하나 는다(점수 = 칸 수 = 맞힌 수). 60초 제한(RoundClock).
//
// 대표님 확정(2026-12-05):
//  - 오답: 엉뚱한 역에 들어갔다 돌아 나오는 동안(DETOUR_SEC 2초) 입력을 막는다. 시계는 그대로 흐르고,
//    그 안에서 정답을 0.6초 보여 준다(RoundClock 공개). 돌아오면 같은 식을 보기만 섞어 다시 낸다.
//  - 빨라짐: 정답 뒤 다음 갈림길까지 걸리는 시간 travelSec(n) = max(0.6, 1.2 − 0.05 × (n − 1)), n = 맞힌 수.
//    틀려도 느려지지 않는다. 아이가 고를 때까지 기차는 신호 앞에서 기다린다(자동 오답 없음).
//  - 승객: 몬스터 도감에서 해금된 종만 차례로(난수 없음). 도감 기록에는 세지 않는다.
//  - 단 지정(단 시트) + 순서대로: 그 단 ×1 → ×topStep 을 반복(빙고·몬스터와 같음).
//
// 보기는 StairsSession.makeChoices(standing = 0)·식 고르기는 StairsSession.randomProblem 을 그대로 쓴다 —
// 계단 규칙(오답 후보·난수 순서)을 바꾸면 이 파일의 골든 벡터(TrainTests)도 함께 바뀐다.
//
// 난수 소비 순서 — 골든 벡터가 기대는 계약(iOS 와 같아야 함):
//  순서대로
//   생성: [table 이 null 이면 시작 단 index(8)] → 보기
//   정답: [× topStep 였고 table 이 null 이면 다음 단 index(8)(직전 단이 나오면 다시 뽑음)] → 보기
//  무작위
//   생성: 식(단 index(8) → 곱하는 수 index(topStep), 직전과 같으면 둘 다 다시) → 보기
//   정답: 식 → 보기
//  공통
//   보기(makeChoices): 오답 후보 섞기 → 정답 + 후보 앞 2개 섞기
//   우회가 끝난 tick: 같은 식으로 보기만
//   이동이 끝난 tick·승객 고르기: 난수를 쓰지 않는다

data class TrainQuestion(
    val id: Int,
    val problem: Problem,
    /** 선로(0 위·1 가운데·2 아래)마다 역 표지판 숫자 하나 */
    val choices: List<Int>,
    /** 문제를 낸 시각(세션 playTime, 초) — 응답 시간 계산용. 이동이 끝나는 순간 다시 찍는다 */
    val issuedAt: Double,
) {
    val correctLane: Int = choices.indexOf(problem.a * problem.b)

    init {
        require(choices.size == TrainSession.LANES) { "선로마다 숫자 하나씩이어야 함: $choices" }
        require(correctLane >= 0) { "보기에 정답이 없음: $problem $choices" }
    }
}

/** 입력을 막는 이동 — 정답 뒤 다음 갈림길까지(Travel) 또는 오답 뒤 엉뚱한 역 다녀오기(Detour) */
sealed class TrainLock {
    abstract val remaining: Double

    data class Travel(override val remaining: Double) : TrainLock()
    data class Detour(override val remaining: Double, val lane: Int) : TrainLock()
}

data class TrainTapOutcome(
    val attempt: AttemptRecord,
    /** 정답이면 이번 탭으로 늘어난 칸 번호(0부터), 오답이면 null */
    val carIndex: Int?,
)

sealed class TrainTapResult {
    data class Rejected(val reason: ActionReject) : TrainTapResult()
    data class Judged(val outcome: TrainTapOutcome) : TrainTapResult()

    val attempt: AttemptRecord? get() = (this as? Judged)?.outcome?.attempt
    val reject: ActionReject? get() = (this as? Rejected)?.reason
}

class TrainSession(
    val topStep: Int = Problems.DEFAULT_MAX_B,
    val order: ProblemOrder,
    /** 단 지정(순서대로에서만) — null 이면 2~9단을 돌아가며 */
    val table: Int? = null,
    private val random: () -> Double = { Random.nextDouble() },
) {
    // 시계는 Swift struct 처럼 값으로 내보낸다(복사본) — 화면이 세션 상태를 바꾸지 못하게
    private val roundClock = RoundClock()
    val clock: RoundClock get() = roundClock.copy()

    var current: TrainQuestion
        private set
    var lock: TrainLock? = null
        private set
    var issuedCount = 0
        private set
    /** 기차 칸 수 = 맞힌 수 = 점수 */
    var cars = 0
        private set
    var wrongCount = 0
        private set
    var streak = 0
        private set
    var bestStreak = 0
        private set
    /** 이번 판에 받은 별 코인(StarRules — 보너스 없음) */
    var stars = 0
        private set
    private val attemptList = mutableListOf<AttemptRecord>()
    /** 채점 기록(복사본 — Swift 배열처럼 값으로 내보낸다) */
    val attempts: List<AttemptRecord> get() = attemptList.toList()
    /** 응답 시간 재기용 시계(초): 판을 연 뒤 tick 으로 흘린 시간. 쉬는 동안(tick 없음)·판 끝 뒤 제외 */
    var playTime = 0.0
        private set

    init {
        require(topStep in Problems.MAX_B_OPTIONS) { "곱하는 수 범위 밖: $topStep" }
        if (table != null) {
            require(order == ProblemOrder.SEQUENTIAL) { "무작위 순서는 단 지정을 받지 않음: $table" }
            require(table in TABLES) { "단 지정은 $TABLES 만: $table" }
        }
        val first = when (order) {
            ProblemOrder.SEQUENTIAL -> Problem(table ?: GameRandom.pick(RANDOM_TABLES, excluding = null, random = random), 1)
            ProblemOrder.RANDOM -> StairsSession.randomProblem(topStep, previous = null, random = random)
        }
        current = makeQuestion(id = 0, problem = first, topStep = topStep, issuedAt = 0.0, random = random)
        issuedCount = 1
    }

    /** lane 선로 표지판을 누름. 받아들이면 그 자리에서 정확히 한 번 채점한다(화면 연출 길이와 무관) */
    fun tap(lane: Int): TrainTapResult {
        roundClock.check(valid = lane in 0 until LANES)?.let { return TrainTapResult.Rejected(it) }
        if (lock != null) return TrainTapResult.Rejected(ActionReject.MOVING)

        roundClock.markAction()
        val attempt = AttemptRecord(
            id = attemptList.size, questionId = current.id, problem = current.problem,
            given = current.choices[lane], elapsed = roundClock.elapsed, responseSec = playTime - current.issuedAt,
        )
        attemptList.add(attempt)

        if (!attempt.correct) {
            wrongCount += 1
            streak = 0
            roundClock.beginReveal()
            lock = TrainLock.Detour(DETOUR_SEC, lane)
            return TrainTapResult.Judged(TrainTapOutcome(attempt, carIndex = null))
        }

        cars += 1
        streak += 1
        bestStreak = max(bestStreak, streak)
        stars += StarRules.forCorrect(streak)
        issue(nextProblem(after = current.problem))
        lock = TrainLock.Travel(travelSec(afterCorrect = cars))
        return TrainTapResult.Judged(TrainTapOutcome(attempt, carIndex = cars - 1))
    }

    /** dt(초) 만큼 진행. 순서: 시계 → 이동 잠금. 시간이 끝나면 잠금을 풀고 새 문제를 내지 않는다 */
    fun tick(dt: Double) {
        require(dt >= 0) { "dt 는 0 이상이어야 함: $dt" }
        if (roundClock.phase != RoundPhase.OVER) playTime += dt
        roundClock.tick(dt)  // 공개 끝 신호는 쓰지 않는다 — 다시 내는 시점은 우회가 끝날 때
        if (roundClock.phase == RoundPhase.OVER) {
            lock = null
            return
        }
        val held = lock ?: return
        val left = held.remaining - dt
        if (left > 0) {
            lock = when (held) {
                is TrainLock.Travel -> TrainLock.Travel(left)
                is TrainLock.Detour -> TrainLock.Detour(left, held.lane)
            }
            return
        }
        lock = null
        when (held) {
            is TrainLock.Travel -> current = current.copy(issuedAt = playTime)   // 응답 시간에 이동 시간을 넣지 않는다
            is TrainLock.Detour -> issue(current.problem)                          // 같은 식, 보기만 다시
        }
    }

    /** 결과 화면에 보여 줄 틀린 식 하나 */
    val missToShow: AttemptRecord? get() = AttemptRecord.mostMissed(attemptList)

    /** 학습 기록(commitSession)으로 넘길 채점 기록 */
    val answerRecords: List<AnswerRecord> get() = attemptList.map { it.answerRecord }

    private fun nextProblem(after: Problem): Problem = when (order) {
        ProblemOrder.RANDOM -> StairsSession.randomProblem(topStep, previous = after, random = random)
        ProblemOrder.SEQUENTIAL -> when {
            after.b != topStep -> Problem(after.a, after.b + 1)
            table != null -> Problem(table, 1)
            else -> Problem(GameRandom.pick(RANDOM_TABLES, excluding = after.a, random = random), 1)
        }
    }

    private fun issue(problem: Problem) {
        current = makeQuestion(id = issuedCount, problem = problem, topStep = topStep, issuedAt = playTime, random = random)
        issuedCount += 1
    }

    companion object {
        const val LANES = 3
        /** 단 시트에서 고를 수 있는 단 — 2~19단 */
        val TABLES = Problems.MIN_TABLE..Problems.MAX_TABLE
        /** 무작위로 고르는 단 — 2~9단 */
        val RANDOM_TABLES = 2..9
        /** 오답 뒤 엉뚱한 역을 다녀오는 동안 입력을 막는 시간(정답 공개 0.6초 포함) */
        const val DETOUR_SEC = 2.0
        const val TRAVEL_START_SEC = 1.2
        const val TRAVEL_STEP_SEC = 0.05
        const val TRAVEL_MIN_SEC = 0.6

        /** n 번째 정답 뒤 다음 갈림길까지 걸리는 시간(초) — 1.2초에서 정답마다 0.05초씩 줄어 0.6초까지 */
        fun travelSec(afterCorrect: Int): Double {
            require(afterCorrect >= 1) { "맞힌 수는 1 이상: $afterCorrect" }
            return max(TRAVEL_MIN_SEC, TRAVEL_START_SEC - TRAVEL_STEP_SEC * (afterCorrect - 1))
        }

        /** 화면 속도 배율 1.0~2.0 — 맞힌 수 0 이면 1.0 */
        fun speedFactor(cars: Int): Double = if (cars == 0) 1.0 else TRAVEL_START_SEC / travelSec(cars)

        /** 칸 번호 carIndex(0부터)에 탈 승객 — 해금된 종(unlocked 마리)을 차례로 돈다 */
        fun passenger(carIndex: Int, unlocked: Int): MonsterKind {
            require(carIndex >= 0) { "칸 번호는 0 이상: $carIndex" }
            val pool = unlocked.coerceIn(1, MonsterKind.entries.size)
            return MonsterKind.entries[carIndex % pool]
        }

        private fun makeQuestion(id: Int, problem: Problem, topStep: Int, issuedAt: Double, random: () -> Double): TrainQuestion {
            val choices = StairsSession.makeChoices(problem, standing = 0, topStep = topStep, random = random)
            return TrainQuestion(id, problem, choices, issuedAt)
        }
    }
}
