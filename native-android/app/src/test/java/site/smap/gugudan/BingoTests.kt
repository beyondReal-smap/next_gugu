package site.smap.gugudan

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.SeededRandom
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BingoSession
import site.smap.gugudan.core.games.BingoTapResult
import site.smap.gugudan.core.games.MonsterDex
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.PlayRewards
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.games.RoundClock
import site.smap.gugudan.core.games.Wardrobe
import site.smap.gugudan.store.GameOrderChoice
import site.smap.gugudan.store.Minigame

class BingoTests {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun boardHasNineDistinctProductsAndCorrectIndexMatches() {
        for (order in ProblemOrder.entries) {
            val s = BingoSession(topStep = 9, order = order, random = SeededRandom.mulberry32(42u))
            assertEquals(9, s.cells.size)
            assertEquals(9, s.cells.map { it.value }.toSet().size)
            val q = s.current
            assertEquals(q.problem.a * q.problem.b, s.cells[q.correctIndex].value)
        }
    }

    @Test
    fun completingFullBoardCountsAllEightLinesAndSpawnsNewBoard() {
        val s = BingoSession(topStep = 9, order = ProblemOrder.SEQUENTIAL, table = 7, random = SeededRandom.mulberry32(7u))
        for (step in 1..9) {
            val q = s.current
            assertEquals(Problem(7, step), q.problem)
            val res = s.tap(q.correctIndex) as BingoTapResult.Judged
            assertTrue(res.outcome.attempt.correct)
            if (step == 9) assertTrue(res.outcome.boardCleared)
        }
        assertEquals(9, s.correctCount)
        assertEquals(8, s.lines)
        assertEquals(1, s.boardsCleared)
        assertTrue(s.cells.none { it.stamped })
        assertTrue(s.stars >= 9 + 8 * BingoSession.LINE_BONUS)
    }

    @Test
    fun supportsUpToNineteenTablesAndMultiplierOptions() {
        for (top in Problems.MAX_B_OPTIONS) {
            val s = BingoSession(topStep = top, order = ProblemOrder.SEQUENTIAL, table = 19, random = SeededRandom.mulberry32(19u))
            assertEquals(Problem(19, 1), s.current.problem)
            assertEquals(9, s.cells.map { it.value }.toSet().size)
        }
        assertTrue(Minigame.BINGO.supports(19))
    }

    @Test
    fun wrongTapTriggersRevealAndDoesNotStamp() {
        val s = BingoSession(topStep = 9, order = ProblemOrder.RANDOM, random = SeededRandom.mulberry32(11u))
        val wrongIdx = (s.current.correctIndex + 1) % 9
        val res = s.tap(wrongIdx) as BingoTapResult.Judged
        assertFalse(res.outcome.attempt.correct)
        assertEquals(1, s.wrongCount)
        assertTrue(s.clock.isRevealing)
        assertFalse(s.cells[wrongIdx].stamped)
        s.tick(RoundClock.REVEAL_SEC + 0.01)
        assertFalse(s.clock.isRevealing)
    }

    @Test
    fun legacy2101SavesDecodeCleanly() {
        val orderJson = """{"stairs":"random","monster":"sequential"}"""
        val decodedOrder = json.decodeFromString(GameOrderChoice.serializer(), orderJson)
        assertEquals(ProblemOrder.RANDOM, decodedOrder.stairs)
        assertEquals(ProblemOrder.SEQUENTIAL, decodedOrder.monster)
        assertEquals(ProblemOrder.SEQUENTIAL, decodedOrder.bingo)

        val rewardsJson = """{"version":1,"stars":120,"ownedMask":63,"equipped":5,"dexTotal":70,"dexSeenMask":255,"stairsBest":20,"monsterBest":15,"adventureMigrated":true}"""
        val decodedRewards = json.decodeFromString(PlayRewards.serializer(), rewardsJson)
        assertEquals(Accessory.CROWN, decodedRewards.equippedAccessory)
        assertEquals(0, decodedRewards.best(PlayGame.BINGO))
        assertEquals(8, MonsterDex.seenCount(decodedRewards.dexSeenMask))
        assertEquals(24, MonsterDex.KINDS)
        assertEquals(24, Wardrobe.COUNT)
    }
}
