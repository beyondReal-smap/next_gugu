package site.smap.gugudan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.SeededRandom
import site.smap.gugudan.core.games.ActionReject
import site.smap.gugudan.core.games.GameRandom
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.games.RoundClock
import site.smap.gugudan.core.games.RoundPhase
import site.smap.gugudan.core.games.StairsSession
import site.smap.gugudan.core.games.StarRules
import site.smap.gugudan.core.games.TrainLock
import site.smap.gugudan.core.games.TrainQuestion
import site.smap.gugudan.core.games.TrainSession
import site.smap.gugudan.core.games.TrainTapResult

/**
 * D 구구 기차(2.12.0) 순수 규칙 + 골든 벡터(iOS TrainTests.swift 와 같은 시드·같은 기대값).
 * 이 규칙은 설정 「곱하는 수」(Problems.maxB)를 읽지 않는다 — topStep 을 생성 때 받는다.
 */
class TrainTests {

    // 도우미

    private fun rng(seed: UInt): () -> Double = SeededRandom.mulberry32(seed)

    private fun seq(seed: UInt, topStep: Int = 9, table: Int? = null) =
        TrainSession(topStep = topStep, order = ProblemOrder.SEQUENTIAL, table = table, random = rng(seed))

    private fun wrongLane(q: TrainQuestion): Int = (q.correctLane + 1) % TrainSession.LANES

    /** 정답을 누르고 이동이 끝날 때까지 흘린다 */
    private fun correct(s: TrainSession): TrainTapResult {
        val r = s.tap(s.current.correctLane)
        assertEquals(true, r.attempt?.correct)
        s.tick(TrainSession.TRAVEL_START_SEC + 0.01)
        return r
    }

    /** 오답을 누르고 우회가 끝날 때까지 흘린다(같은 식이 보기만 바뀌어 다시 나옴) */
    private fun wrong(s: TrainSession) {
        assertEquals(false, s.tap(wrongLane(s.current)).attempt?.correct)
        s.tick(TrainSession.DETOUR_SEC + 0.01)
    }

    // 문제 순서

    @Test fun sequentialStartsAtTimesOneAndClimbsToTopStep() {
        val s = seq(42u)
        assertTrue(s.current.problem.a in TrainSession.RANDOM_TABLES)
        assertEquals(1, s.current.problem.b)
        val t = s.current.problem.a
        for (b in 2..9) {
            correct(s)
            assertEquals(Problem(t, b), s.current.problem)
        }
    }

    @Test fun sequentialFixedTableLoopsBackToTimesOne() {
        for (top in Problems.MAX_B_OPTIONS) {
            val s = seq(7u, topStep = top, table = 13)
            repeat(top) { correct(s) }
            assertEquals("고른 단은 ×$top 다음 다시 ×1", Problem(13, 1), s.current.problem)
        }
    }

    @Test fun sequentialNullTableChangesToOtherTableAfterTop() {
        for (seed in 1u..30u) {
            val s = seq(seed)
            val first = s.current.problem.a
            repeat(9) { correct(s) }
            assertEquals(1, s.current.problem.b)
            assertNotEquals("seed $seed: 직전 단과 다른 단", first, s.current.problem.a)
            assertTrue(s.current.problem.a in TrainSession.RANDOM_TABLES)
        }
    }

    @Test fun randomOrderRangeAndNoImmediateRepeat() {
        // 정답 1번에 이동 1.2초가 흐르므로 60초 안에 40번씩, 시드 여러 개로 나눈다
        for (seed in listOf(1u, 7u, 42u, 2026u, 31337u)) {
            val s = TrainSession(topStep = 12, order = ProblemOrder.RANDOM, random = rng(seed))
            var prev = s.current.problem
            repeat(40) {
                correct(s)
                val p = s.current.problem
                assertNotEquals(prev, p)
                assertTrue(p.a in TrainSession.RANDOM_TABLES)
                assertTrue(p.b in 1..12)
                prev = p
            }
        }
    }

    @Test fun choicesValidForAllTablesAndTopSteps() {
        for (top in Problems.MAX_B_OPTIONS) {
            for (t in TrainSession.TABLES) {
                val s = seq((t * 100 + top).toUInt(), topStep = top, table = t)
                repeat(top) {
                    val q = s.current
                    assertEquals("${q.problem} 보기 중복", 3, q.choices.toSet().size)
                    assertEquals(q.problem.a * q.problem.b, q.choices[q.correctLane])
                    assertTrue(q.choices.all { it > 0 && it <= StairsSession.maxChoice(t, top) })
                    correct(s)
                }
            }
        }
    }

    // 채점·이동 잠금

    @Test fun correctTapJudgedImmediatelyAndStartsTravel() {
        val s = seq(5u)
        val before = s.current
        val r = s.tap(before.correctLane) as TrainTapResult.Judged
        assertTrue(r.outcome.attempt.correct)
        assertEquals(0, r.outcome.carIndex)
        assertEquals(1, s.cars)
        assertNotEquals("다음 문제는 탭하는 순간 정해진다", before.id, s.current.id)
        assertEquals(TrainLock.Travel(TrainSession.travelSec(1)), s.lock)
    }

    @Test fun tapDuringTravelIsRejectedAsMoving() {
        val s = seq(5u)
        s.tap(s.current.correctLane)
        assertEquals(ActionReject.MOVING, s.tap(s.current.correctLane).reject)
        s.tick(0.5)
        assertEquals(ActionReject.MOVING, s.tap(0).reject)
        assertEquals("잠금 중 탭은 기록하지 않는다", 1, s.attempts.size)
        s.tick(TrainSession.TRAVEL_START_SEC)
        assertNull(s.lock)
        assertTrue(s.tap(s.current.correctLane).attempt != null)
    }

    @Test fun travelCurveSpeedsUpToFloor() {
        assertEquals(1.2, TrainSession.travelSec(1), 1e-9)
        assertEquals(1.15, TrainSession.travelSec(2), 1e-9)
        assertEquals(0.65, TrainSession.travelSec(12), 1e-9)
        assertEquals(0.6, TrainSession.travelSec(13), 1e-9)
        assertEquals(0.6, TrainSession.travelSec(50), 1e-9)
        assertEquals(1.0, TrainSession.speedFactor(0), 0.0)
        assertEquals(2.0, TrainSession.speedFactor(13), 1e-9)
    }

    @Test fun wrongDoesNotSlowTrainDown() {
        val s = seq(9u)
        repeat(5) { correct(s) }
        wrong(s)
        s.tap(s.current.correctLane)
        assertEquals("속도는 맞힌 수 기준", TrainLock.Travel(TrainSession.travelSec(6)), s.lock)
    }

    @Test fun wrongDetoursTwoSecondsThenSameProblemReshuffled() {
        val s = seq(11u)
        val q = s.current
        val lane = wrongLane(q)
        val r = s.tap(lane) as TrainTapResult.Judged
        assertFalse(r.outcome.attempt.correct)
        assertNull(r.outcome.carIndex)
        assertEquals(TrainLock.Detour(TrainSession.DETOUR_SEC, lane), s.lock)
        assertEquals("처음 0.6초는 정답 공개", ActionReject.REVEALING, s.tap(q.correctLane).reject)
        s.tick(RoundClock.REVEAL_SEC + 0.01)
        assertEquals("공개가 끝나도 우회 중", ActionReject.MOVING, s.tap(q.correctLane).reject)
        assertEquals("우회가 끝나기 전에는 문제를 바꾸지 않는다", q, s.current)
        s.tick(TrainSession.DETOUR_SEC)
        assertNull(s.lock)
        assertEquals(q.problem, s.current.problem)
        assertEquals(q.id + 1, s.current.id)
        assertEquals(0, s.cars)
        assertEquals(1, s.wrongCount)
        assertEquals(0, s.streak)
    }

    @Test fun clockKeepsRunningDuringDetour() {
        val s = seq(3u)
        s.tap(wrongLane(s.current))
        s.tick(TrainSession.DETOUR_SEC)
        assertEquals(TrainSession.DETOUR_SEC, s.clock.elapsed, 1e-9)
    }

    @Test fun timeUpDuringDetourClearsLockAndDoesNotReissue() {
        val s = seq(3u)
        correct(s)
        s.tick(RoundClock.DURATION_SEC - 1.5 - s.clock.elapsed)
        s.tap(wrongLane(s.current))
        val id = s.current.id
        s.tick(TrainSession.DETOUR_SEC)
        assertEquals(RoundPhase.OVER, s.clock.phase)
        assertNull(s.lock)
        assertEquals(id, s.current.id)
        assertEquals(ActionReject.OVER, s.tap(0).reject)
    }

    @Test fun issuedAtRestampedWhenTravelEnds() {
        val s = seq(8u)
        s.tap(s.current.correctLane)
        s.tick(0.7)
        s.tick(0.6)   // 이동 1.2초가 여기서 끝남
        assertEquals(s.playTime, s.current.issuedAt, 1e-9)
        s.tick(0.4)
        val r = s.tap(s.current.correctLane)
        assertEquals("응답 시간에 이동 시간이 섞이지 않는다", 0.4, r.attempt?.responseSec ?: -1.0, 1e-9)
    }

    @Test fun invalidLaneRejected() {
        val s = seq(1u)
        assertEquals(ActionReject.INVALID, s.tap(3).reject)
        assertEquals(ActionReject.INVALID, s.tap(-1).reject)
        assertEquals("잘못된 입력은 시계를 시작하지 않는다", RoundPhase.WAITING, s.clock.phase)
    }

    @Test fun clockStartsOnFirstTapAndEndsAtSixty() {
        val s = seq(1u)
        s.tick(10.0)
        assertEquals(0.0, s.clock.elapsed, 0.0)
        correct(s)
        s.tick(RoundClock.DURATION_SEC)
        assertEquals(RoundPhase.OVER, s.clock.phase)
    }

    @Test fun starsAndStreak() {
        val s = seq(4u)
        repeat(4) { correct(s) }
        wrong(s)
        correct(s)
        assertEquals(listOf(5, 1, 1, 4), listOf(s.cars, s.wrongCount, s.streak, s.bestStreak))
        assertEquals((1..4).sumOf { StarRules.forCorrect(it) } + StarRules.forCorrect(1), s.stars)
    }

    @Test fun passengerCyclesUnlockedKindsOnly() {
        assertEquals(MonsterKind.entries[0], TrainSession.passenger(0, 4))
        assertEquals(MonsterKind.entries[1], TrainSession.passenger(5, 4))
        assertEquals(MonsterKind.entries[6], TrainSession.passenger(30, 24))
        assertEquals("해금 0 이어도 첫 종", MonsterKind.entries[0], TrainSession.passenger(3, 0))
        for (i in 0 until 100) assertTrue(TrainSession.passenger(i, 8).ordinal < 8)
    }

    @Test fun answerRecordsForLearning() {
        val s = seq(6u, table = 7)
        correct(s)
        wrong(s)
        correct(s)
        assertEquals(listOf(true, false, true), s.answerRecords.map { it.correct })
        assertEquals(listOf(7, 7, 7), s.answerRecords.map { it.a })
    }

    /** 시드 5개 × 1,000탭: 받아들인 탭마다 정확히 한 번 채점, 잠금 중 탭은 기록 없음 */
    @Test fun randomPlayNoDoubleOrMissingJudgement() {
        for (seed in listOf(1u, 2u, 3u, 42u, 2026u)) {
            val order = if (seed % 2u == 0u) ProblemOrder.RANDOM else ProblemOrder.SEQUENTIAL
            val s = TrainSession(topStep = 19, order = order, random = rng(seed))
            val pick = rng(seed + 99u)
            var accepted = 0
            for (i in 0 until 1000) {
                if (s.tap(GameRandom.index(4, pick)).attempt != null) accepted += 1
                s.tick(0.05 + pick() * 0.3)
                if (s.clock.phase == RoundPhase.OVER) break
            }
            assertEquals(accepted, s.attempts.size)
            assertEquals(accepted, s.cars + s.wrongCount)
            assertEquals(accepted, s.attempts.map { it.id }.toSet().size)
        }
    }

    // 골든 벡터 (iOS TrainTests.swift 와 같은 시드·같은 기대값)
    //
    // 스크립트: "c" = 정답 선로 → 이동이 끝날 때까지 tick, "w" = 정답 다음 선로((correctLane + 1) % 3) → 우회가 끝날 때까지 tick.
    // 기록: 생성 직후 + 글자마다 그 뒤의 지금 문제를 "단x곱하는수 [위, 가운데, 아래]" 로.

    private fun trace(s: TrainSession, script: String): List<String> {
        val lines = mutableListOf("${s.current.problem.a}x${s.current.problem.b} ${s.current.choices}")
        for (ch in script) {
            if (ch == 'c') correct(s) else wrong(s)
            lines.add("${s.current.problem.a}x${s.current.problem.b} ${s.current.choices}")
        }
        return lines
    }

    @Test fun goldenSequentialSeed42TopStep9() {
        val s = seq(42u)
        assertEquals(
            listOf(
                "6x1 [12, 6, 7]", "6x2 [14, 12, 18]", "6x3 [18, 15, 17]", "6x4 [25, 28, 24]", "6x5 [30, 25, 31]",
                "6x5 [29, 30, 25]",  // 오답 뒤 같은 식, 보기만 다시
                "6x6 [36, 37, 30]", "6x7 [42, 49, 35]", "6x8 [56, 47, 48]", "6x9 [53, 60, 54]",
                "5x1 [4, 10, 5]", "5x2 [11, 15, 10]",  // ×9 다음 다른 단
            ),
            trace(s, "ccccwcccccc"),
        )
        assertEquals(listOf(10, 1, 12, 6, 6), listOf(s.cars, s.wrongCount, s.stars, s.streak, s.bestStreak))
    }

    @Test fun goldenFixedTable19TopStep12() {
        val s = seq(2026u, topStep = 12, table = 19)
        assertEquals(
            listOf(
                "19x1 [19, 38, 20]", "19x2 [36, 37, 38]", "19x3 [54, 60, 57]", "19x4 [80, 95, 76]",
                "19x5 [114, 94, 95]", "19x6 [120, 133, 114]", "19x7 [126, 133, 134]", "19x8 [171, 144, 152]",
                "19x9 [180, 171, 170]", "19x10 [189, 190, 209]", "19x11 [209, 228, 208]", "19x12 [228, 240, 229]",
                "19x1 [19, 20, 18]", "19x2 [38, 40, 57]",  // 고른 단은 ×12 다음 다시 ×1
            ),
            trace(s, "ccccccccccccc"),
        )
    }

    @Test fun goldenRandomSeed2026TopStep19() {
        val s = TrainSession(topStep = 19, order = ProblemOrder.RANDOM, random = rng(2026u))
        assertEquals(
            listOf(
                "5x6 [30, 29, 36]", "4x1 [3, 4, 5]", "3x7 [28, 24, 21]",
                "3x7 [24, 20, 21]",  // 오답 뒤 같은 식
                "5x6 [31, 29, 30]", "4x15 [75, 60, 64]", "2x19 [19, 37, 38]",
            ),
            trace(s, "ccwccc"),
        )
    }
}
