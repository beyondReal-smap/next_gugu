package site.smap.gugudan

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.After
import org.junit.Before
import org.junit.Test
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.SeededRandom
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.features.games.shared.GameInsets
import site.smap.gugudan.features.games.shared.GameViewport
import site.smap.gugudan.features.games.stairs.StairsCamera
import site.smap.gugudan.features.games.stairs.StairsEngine
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AnalyticsScreen
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.PaywallSource
import site.smap.gugudan.services.Sound
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.MinigameStart
import site.smap.gugudan.store.PlayRewardsStorage
import site.smap.gugudan.store.PlayRewardsStore
import site.smap.gugudan.store.PurchaseResult
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 이용 통계(AppAnalytics) — iOS AnalyticsTests.swift 와 같은 계약: 이벤트 이름·파라미터가 두 앱에서 같고,
 * 게임 엔진이 판마다 시작·끝을 한 번씩 남긴다. Firebase 대신 기록용 싱크를 끼워 확인한다
 */
class AnalyticsTests {
    private val logged = mutableListOf<AnalyticsEvent>()
    private lateinit var savedSink: (AnalyticsEvent) -> Unit

    @Before fun setUp() {
        Sound.setEnabled(false)   // JVM 테스트에는 AudioTrack 이 없다
        savedSink = AppAnalytics.sink
        AppAnalytics.sink = { logged += it }
    }

    @After fun tearDown() {
        AppAnalytics.sink = savedSink
    }

    // MARK: 계약

    /** 이름은 GA 규칙(40자 이하, 소문자·숫자·밑줄)을 지키고, iOS 와 같은 이름을 쓴다 */
    @Test fun eventNamesMatchContract() {
        val cases = listOf(
            AnalyticsEvent.Screen(AnalyticsScreen.HOME) to "screen_view",
            AnalyticsEvent.LearnStart(GameMode.PRACTICE, 2, review = false) to "learn_start",
            AnalyticsEvent.LearnEnd(GameMode.PRACTICE, 2, 8, 10, 41_900, partial = false) to "learn_end",
            AnalyticsEvent.GameStart(Minigame.STAIRS, null, trial = true) to "game_start",
            AnalyticsEvent.GameEnd(Minigame.MONSTER, 5, trial = false, trialDone = false, partial = true) to "game_end",
            AnalyticsEvent.PaywallRequest(PaywallSource.Push) to "paywall_request",
            AnalyticsEvent.PaywallView to "paywall_view",
            AnalyticsEvent.Purchase(PurchaseResult.CANCELLED) to "purchase_result",
            AnalyticsEvent.Restore(true) to "restore_result",
            AnalyticsEvent.OnboardingComplete to "onboarding_complete",
        )
        val pattern = Regex("^[a-z][a-z0-9_]*$")
        for ((event, name) in cases) {
            assertEquals(name, event.name)
            assertTrue(event.name.length <= 40)
            assertTrue(pattern.matches(event.name), event.name)
            event.params.keys.forEach { assertTrue(pattern.matches(it), it) }
        }
    }

    /** 섞어서(null) 단은 0, 참·거짓은 0/1, 시간은 초 단위, 모드 이름은 iOS rawValue(timeAttack)와 같다 */
    @Test fun parameters() {
        assertEquals(
            mapOf("mode" to "timeAttack", "table" to 0, "correct" to 7, "total" to 10, "duration_sec" to 41, "partial" to 1),
            AnalyticsEvent.LearnEnd(GameMode.TIME_ATTACK, null, 7, 10, 41_900, partial = true).params,
        )
        assertEquals(
            mapOf("screen_name" to "table_study", "screen_class" to "table_study"),
            AnalyticsEvent.Screen(AnalyticsScreen.TABLE_STUDY).params,
        )
        assertEquals(mapOf("paywall_source" to "locked_survival"), AnalyticsEvent.PaywallRequest(PaywallSource.LockedMode(GameMode.SURVIVAL)).params)
        assertEquals(mapOf("paywall_source" to "trial_monster"), AnalyticsEvent.PaywallRequest(PaywallSource.TrialEnd(Minigame.MONSTER)).params)
        assertEquals(mapOf("result" to "pending"), AnalyticsEvent.Purchase(PurchaseResult.PENDING).params)
        assertEquals(mapOf("game" to "stairs", "table" to 7, "trial" to 0), AnalyticsEvent.GameStart(Minigame.STAIRS, 7, trial = false).params)
    }

    // MARK: 게임 엔진

    private val viewport = GameViewport(Size(1280f, 2856f), GameInsets(top = 156f, bottom = 63f))

    private class MemoryRewardsStorage : PlayRewardsStorage {
        val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) {
            values[key] = value
        }
        override fun quarantine(key: String, raw: String, cause: Throwable) = error("격리될 저장본이 없어야 함: $key")
    }

    private fun makeStairs(trial: Int?): StairsEngine {
        val store = PlayRewardsStore(MemoryRewardsStorage(), key = "gugu.test.play", adventureKey = "gugu.test.adventure")
        val engine = StairsEngine(
            MinigameStart.Table(2), ProblemOrder.SEQUENTIAL, store, TestStrings(AppLanguage.KO), LearningSpy()::commit,
            topStep = 9, random = SeededRandom.mulberry32(7u),
        )
        engine.updateViewport(viewport)
        engine.start(trial)
        return engine
    }

    private fun gameEnds() = logged.filterIsInstance<AnalyticsEvent.GameEnd>()

    /** 체험 판: 시작 1번(trial=1), 결과 1번(trial_done=1) — 결과 뒤에 나가도 game_end 가 겹치지 않는다 */
    @Test fun stairsTrialRoundLogsStartAndEndOnce() {
        val engine = makeStairs(trial = 2)
        assertEquals(AnalyticsEvent.GameStart(Minigame.STAIRS, 2, trial = true), logged.first())
        repeat(2) {
            engine.enqueueTap(Offset(StairsCamera(viewport.size, 0.0).laneCenterX(engine.session.current.correctLane), 1500f))
            engine.advance(1.0 / 60)
        }
        var i = 0
        while (engine.result == null && i < 10_000) {
            engine.advance(0.05)
            i += 1
        }
        assertNotNull(engine.result)
        engine.abandon()
        assertEquals(
            listOf(AnalyticsEvent.GameEnd(Minigame.STAIRS, 2, trial = true, trialDone = true, partial = false)),
            gameEnds(),
        )
    }

    /** 판 중간에 나가면 partial=1 로 한 번 — [메뉴로 나가기]의 abandon 뒤 화면 정리(onDispose)가 한 번 더 불러도 한 번 */
    @Test fun stairsAbandonMidRoundLogsPartialEnd() {
        val engine = makeStairs(trial = null)
        engine.abandon()
        engine.abandon()
        assertEquals(
            listOf(AnalyticsEvent.GameEnd(Minigame.STAIRS, 0, trial = false, trialDone = false, partial = true)),
            gameEnds(),
        )
    }
}
