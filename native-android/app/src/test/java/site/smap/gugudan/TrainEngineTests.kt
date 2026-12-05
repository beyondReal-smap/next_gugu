package site.smap.gugudan

import androidx.compose.ui.geometry.Size
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Test
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.SeededRandom
import site.smap.gugudan.core.games.MonsterDex
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.PlayRewards
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.games.RoundClock
import site.smap.gugudan.core.games.TrainSession
import site.smap.gugudan.features.games.shared.GameInsets
import site.smap.gugudan.features.games.shared.GameViewport
import site.smap.gugudan.features.games.train.TrainEngine
import site.smap.gugudan.features.games.train.TrainMotion
import site.smap.gugudan.features.games.train.TrainRoute
import site.smap.gugudan.features.games.train.TrainTrack
import site.smap.gugudan.features.paywall.MinigameTrial
import site.smap.gugudan.services.Sound
import site.smap.gugudan.store.GameOrderChoice
import site.smap.gugudan.store.MinigameStart
import site.smap.gugudan.store.PlayRewardsStorage
import site.smap.gugudan.store.PlayRewardsStore
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 구구 기차 화면 엔진(TrainEngine)·선로 모양(TrainTrack) — iOS TrainEngineTests.swift 와 같은 의미.
 * 프레임 루프 없이 advance 를 직접 불러 확인한다: 탭한 순간 채점(연출 전), 칸은 역을 지나는 순간 붙음, 엉뚱한 역 다녀오기 뒤 보기만 바뀜,
 * 체험 10칸 끝, 체험 전 시간 끝이면 일반 결과, 쉬는 동안 시계·잠금 정지, 결과 때 최고 기록·별 저장, 학습 기록 단 규칙, 승객은 해금 종만.
 */
class TrainEngineTests {

    /** 에뮬레이터(1280×2856 px) 크기·안전 영역 */
    private val viewport = GameViewport(Size(1280f, 2856f), GameInsets(top = 156f, bottom = 63f))
    private val frame = 1.0 / 60
    private val strings = TestStrings(AppLanguage.KO)

    @Before fun quiet() {
        Sound.setEnabled(false)   // JVM 테스트에는 AudioTrack 이 없다
    }

    // MARK: 도우미

    private class MemoryRewardsStorage : PlayRewardsStorage {
        val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) {
            values[key] = value
        }
        override fun quarantine(key: String, raw: String, cause: Throwable) = error("격리될 저장본이 없어야 함: $key")
    }

    private fun makeStore() = PlayRewardsStore(MemoryRewardsStorage(), key = "gugu.test.play", adventureKey = "gugu.test.adventure")

    private fun makeEngine(
        store: PlayRewardsStore,
        start: MinigameStart = MinigameStart.Default,
        order: ProblemOrder = ProblemOrder.SEQUENTIAL,
        trial: Int? = null,
        seed: UInt = 7u,
        learning: LearningSpy = LearningSpy(),
    ): TrainEngine {
        val engine = TrainEngine(start, order, 9, store, strings, learning::commit, random = SeededRandom.mulberry32(seed))
        engine.setViewport(viewport)
        engine.start(trial)
        return engine
    }

    /** 프레임 상한(0.1초)에 걸리지 않게 sec 만큼 60fps 로 흘린다 */
    private fun run(engine: TrainEngine, sec: Double) {
        repeat(ceil(sec / frame).toInt()) { engine.advance(frame) }
    }

    /** 정답 선로를 누르고 다음 갈림길에 설 때까지 진행 */
    private fun correct(engine: TrainEngine) {
        engine.tapLane(engine.session.current.correctLane)
        run(engine, TrainSession.TRAVEL_START_SEC + 0.05)
    }

    private fun wrongLane(engine: TrainEngine): Int = (engine.session.current.correctLane + 1) % TrainSession.LANES

    private fun assertNear(expected: Double, actual: Double, message: String? = null) =
        assertTrue(abs(expected - actual) < 0.001, "${message ?: ""} 기대 $expected, 실제 $actual")

    // MARK: 채점·연출

    @Test fun tapScoredBeforeAnimationEnds() {
        val engine = makeEngine(makeStore())
        engine.tapLane(engine.session.current.correctLane)
        assertEquals(1, engine.session.cars, "누른 순간 채점")
        assertEquals(0, engine.shownCars, "칸은 역을 지날 때 붙는다")
        assertEquals(1, engine.junction)
        assertFalse(engine.signalGreen)
        run(engine, TrainSession.TRAVEL_START_SEC + 0.05)
        assertEquals(1, engine.shownCars)
        assertEquals(TrainMotion.Idle, engine.motion)
        assertNear(TrainTrack.restX(1), engine.headX)
        assertTrue(engine.signalGreen)
        assertEquals(engine.session.current.choices, engine.junctions[1]?.choices, "다음 갈림길 표지판 = 새 식의 보기")
    }

    @Test fun tapDuringTravelIsRejected() {
        val engine = makeEngine(makeStore())
        engine.tapLane(engine.session.current.correctLane)
        engine.advance(frame)
        engine.tapLane(engine.session.current.correctLane)
        assertEquals(1, engine.session.cars)
        assertEquals(1, engine.session.attempts.size)
    }

    @Test fun wrongTapDetoursThenReshufflesSameProblem() {
        val engine = makeEngine(makeStore())
        val problem = engine.session.current.problem
        val id = engine.session.current.id
        val lane = wrongLane(engine)
        engine.tapLane(lane)
        assertEquals(TrainMotion.Detour(lane = lane, junction = 0, elapsed = 0.0), engine.motion)
        assertNotNull(engine.revealLanes)
        assertEquals(TrainTrack.laneY(lane), engine.route.y(TrainTrack.STATION), "엉뚱한 갈래로 들어간다")

        run(engine, TrainEngine.DETOUR_IN_SEC + 0.1)
        assertNear(TrainTrack.DETOUR_STOP, engine.headX, "표지판 앞에서 멈춤")
        run(engine, TrainSession.DETOUR_SEC)
        assertEquals(TrainMotion.Idle, engine.motion)
        assertNear(TrainTrack.restX(0), engine.headX, "기다리던 자리로 돌아옴")
        assertEquals(problem, engine.session.current.problem)
        assertNotEquals(id, engine.session.current.id)
        assertEquals(engine.session.current.choices, engine.junctions[0]?.choices, "표지판 숫자를 다시 낸 보기로")
        assertEquals(0, engine.junction)
        assertEquals(0, engine.session.cars)
    }

    // MARK: 체험·시간

    @Test fun trialEndsAtTenCars() {
        val store = makeStore()
        val engine = makeEngine(store, trial = MinigameTrial.questions)
        repeat(MinigameTrial.questions) { correct(engine) }
        assertTrue(engine.trialFinished)
        assertTrue(engine.roundOver)
        assertEquals(0, engine.trialLeft)
        run(engine, TrainEngine.RESULT_DELAY_SEC + 0.1)
        assertNotNull(engine.result)
        assertEquals(MinigameTrial.questions, store.best(PlayGame.TRAIN))
    }

    @Test fun timeUpBeforeTrialShowsNormalResult() {
        val engine = makeEngine(makeStore(), trial = MinigameTrial.questions)
        correct(engine)
        run(engine, RoundClock.DURATION_SEC + TrainEngine.RESULT_DELAY_SEC + 0.2)
        assertFalse(engine.trialFinished)
        assertEquals(1, engine.result?.mainValue)
        assertEquals(1, engine.result?.subValue, "부 지표 = 최고 연속")
    }

    @Test fun pauseFreezesClockAndMotion() {
        val engine = makeEngine(makeStore())
        engine.tapLane(engine.session.current.correctLane)
        engine.advance(0.2)
        val elapsed = engine.session.clock.elapsed
        val head = engine.headX
        engine.openPause()
        engine.advance(0.5)
        assertEquals(elapsed, engine.session.clock.elapsed)
        assertEquals(head, engine.headX)
        engine.resume()
        engine.advance(0.1)
        assertTrue(engine.headX > head)
    }

    /** Android 뒤로 가기 = 쉬는 창(시작 전·결과 뒤에는 화면을 닫게 false) */
    @Test fun backOpensPauseWhilePlaying() {
        val engine = makeEngine(makeStore())
        assertTrue(engine.pressBack())
        assertTrue(engine.paused)
    }

    // MARK: 기록

    @Test fun resultSavesTrainBestAndStars() {
        val store = makeStore()
        val before = store.stars
        val engine = makeEngine(store)
        repeat(3) { correct(engine) }
        run(engine, RoundClock.DURATION_SEC + TrainEngine.RESULT_DELAY_SEC + 0.2)
        assertEquals(3, store.best(PlayGame.TRAIN))
        assertEquals(before + engine.session.stars, store.stars)
        assertEquals(3, engine.result?.mainValue)
    }

    @Test fun learningTableOnlyWhenFixedSequential() {
        val fixed = LearningSpy()
        val a = makeEngine(makeStore(), start = MinigameStart.Table(13), order = ProblemOrder.SEQUENTIAL, learning = fixed)
        correct(a)
        a.abandon()
        assertEquals(listOf(GameMode.TRAIN), fixed.results.map { it.mode })
        assertEquals(13, fixed.results.first().table)
        assertEquals(true, fixed.results.first().partial)

        val mixed = LearningSpy()
        val b = makeEngine(makeStore(), start = MinigameStart.Default, order = ProblemOrder.RANDOM, learning = mixed)
        correct(b)
        run(b, RoundClock.DURATION_SEC + TrainEngine.RESULT_DELAY_SEC + 0.2)
        b.abandon()
        assertEquals(1, mixed.results.size, "결과 때 한 번만")
        assertNull(mixed.results.first().table)
        assertEquals(false, mixed.results.first().partial)
    }

    @Test fun passengersComeFromUnlockedKindsOnly() {
        val store = makeStore()
        assertEquals(4, MonsterDex.unlockedCount(store.dexTotal), "새 저장본은 4종 해금")
        val engine = makeEngine(store)
        repeat(6) { correct(engine) }
        assertEquals(6, engine.shownCars)
        val kinds = (0 until engine.shownCars).map { engine.passenger(it) }
        assertTrue(kinds.all { it.ordinal < 4 })
        assertEquals(MonsterKind.entries[0], engine.passenger(engine.shownCars - 1), "맨 뒤 칸 = 첫 승객")
    }

    /** 2.11.x 저장본(train 항목 없음)은 기차 순서 = 순서대로, 기차 최고 기록 = 0 으로 읽힌다 */
    @Test fun legacy211SavesWithoutTrainDecodeCleanly() {
        val json = Json { ignoreUnknownKeys = true }
        val order = json.decodeFromString(GameOrderChoice.serializer(), """{"stairs":"random","monster":"sequential","bingo":"random"}""")
        assertEquals(ProblemOrder.RANDOM, order.bingo)
        assertEquals(ProblemOrder.SEQUENTIAL, order.train)

        val rewards = json.decodeFromString(
            PlayRewards.serializer(),
            """{"version":1,"stars":120,"dexTotal":70,"dexSeenMask":255,"stairsBest":20,"monsterBest":15,"bingoBest":4,"adventureMigrated":true}""",
        )
        assertEquals(4, rewards.best(PlayGame.BINGO))
        assertEquals(0, rewards.best(PlayGame.TRAIN))

        assertFailsWith<IllegalArgumentException> {
            json.decodeFromString(PlayRewards.serializer(), """{"version":1,"trainBest":-1}""")
        }
    }

    // MARK: 선로 모양

    @Test fun trackCurvesAreContinuous() {
        for (lane in 0 until TrainSession.LANES) {
            assertEquals(0.0, TrainTrack.y(0.0, lane))
            assertEquals(TrainTrack.laneY(lane), TrainTrack.y(TrainTrack.STATION, lane))
            assertTrue(abs(TrainTrack.y(TrainTrack.SEGMENT, lane)) < 1e-9)
            var prev = TrainTrack.y(0.0, lane)
            var local = 1.0
            while (local <= TrainTrack.SEGMENT) {
                val y = TrainTrack.y(local, lane)
                assertTrue(abs(y - prev) < 5, "끊김 없이 이어진다 (lane $lane, x $local)")
                prev = y
                local += 1
            }
        }
    }

    @Test fun pointsBehindFollowPathLength() {
        val route = TrainRoute { 0 }
        val head = TrainTrack.restX(1)
        val xs = route.pointsBehind(head, listOf(0.0, 100.0, 300.0))
        assertNear(head, xs[0])
        // 위 갈래 곡선을 지나는 구간은 x 거리보다 실제 길이가 길어 x 차이가 거리보다 작다
        assertTrue(head - xs[2] < 300)
        assertTrue(head - xs[2] > 150)
        val flat = TrainRoute { null }
        assertNear(250.0, head - flat.pointsBehind(head, listOf(250.0))[0], "평지에서는 거리 = x 차이")
    }
}
