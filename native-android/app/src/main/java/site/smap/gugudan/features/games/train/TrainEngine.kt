package site.smap.gugudan.features.games.train

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import site.smap.gugudan.R
import site.smap.gugudan.core.AnswerRecord
import site.smap.gugudan.core.CommitResult
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.Strings
import site.smap.gugudan.core.games.ActionReject
import site.smap.gugudan.core.games.AttemptRecord
import site.smap.gugudan.core.games.MissionText
import site.smap.gugudan.core.games.MonsterDex
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.games.RoundClock
import site.smap.gugudan.core.games.RoundPhase
import site.smap.gugudan.core.games.TrainQuestion
import site.smap.gugudan.core.games.TrainSession
import site.smap.gugudan.core.games.TrainTapResult
import site.smap.gugudan.features.games.shared.BannerState
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.shared.GameCommit
import site.smap.gugudan.features.games.shared.GameResultContent
import site.smap.gugudan.features.games.shared.GameResultLayout
import site.smap.gugudan.features.games.shared.GameViewport
import site.smap.gugudan.features.games.shared.HudBadgeState
import site.smap.gugudan.features.games.shared.PauseLayout
import site.smap.gugudan.features.games.shared.RewardHudState
import site.smap.gugudan.features.games.shared.RoundLearningLog
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.Sound
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.MinigameStart
import site.smap.gugudan.store.PlayRewardsStore
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// 구구 기차 진행 (2.12.0, iOS TrainEngine.swift 와 1:1)
// 규칙(TrainSession)·선로 탭·기차 움직임(달리기·엉뚱한 역 다녀오기)·승객 태우기·보상 저장·학습 기록을 잇는다.
// 채점은 탭한 순간 세션이 하고, 그림은 결과만 받아 움직인다 — 움직임 길이는 세션 잠금 시간(travelSec·DETOUR_SEC)과 같다.
// 2~19단 및 설정 「곱하는 수」(9/12/15/19) 지원, 60초 제한(RoundClock), 무료 체험은 맞힌 문제 수(MinigameTrial.QUESTIONS).
// 프레임은 화면(TrainScreen)이 withFrameNanos 로 advance 를 불러 흘린다(빙고와 같음).

/** 구간 하나의 갈림길 — 표지판 숫자와 기차가 탄 갈래 */
data class TrainJunction(
    val choices: List<Int>,
    val correctLane: Int,
    /** 정답으로 탄 갈래(아직 고르지 않았으면 null) */
    val taken: Int? = null,
)

/** 기차 머리의 움직임 */
sealed class TrainMotion {
    data object Idle : TrainMotion()
    /** 정답 뒤 다음 갈림길까지 */
    data class Travel(val from: Double, val to: Double, val duration: Double, val elapsed: Double) : TrainMotion()
    /** 오답 뒤 엉뚱한 역에 들어갔다 돌아 나오기(TrainSession.DETOUR_SEC 동안) */
    data class Detour(val lane: Int, val junction: Int, val elapsed: Double) : TrainMotion()
}

/** 굴뚝 연기 한 덩이 */
data class TrainPuff(val x: Double, val y: Double, val age: Double, val size: Double)

class TrainEngine(
    start: MinigameStart,
    order: ProblemOrder,
    private val topStep: Int,
    private val rewards: PlayRewardsStore,
    private val strings: Strings,
    private val commitSession: GameCommit,
    private val random: () -> Double = { Random.nextDouble() },
    /** DEBUG debug.gugu.train_autoplay — 이 수만큼 자동으로 누른다(4번째마다 일부러 틀림). 0 이면 끔 */
    private var autoplayLeft: Int = 0,
) {
    enum class Phase { READY, PLAYING }

    var phase by mutableStateOf(Phase.READY)
        private set
    private var _order by mutableStateOf(order)
    val order: ProblemOrder get() = _order
    var paused by mutableStateOf(false)
        private set
    var roundOver by mutableStateOf(false)
        private set
    var trialFinished by mutableStateOf(false)
        private set
    var trialLeft by mutableStateOf<Int?>(null)
        private set
    var result by mutableStateOf<GameResultContent?>(null)
        private set
    var restartArmed by mutableStateOf(false)
        private set
    /** 매 프레임 늘어나는 수 — Canvas 가 이 값을 읽어 다시 그린다 */
    var frame by mutableIntStateOf(0)
        private set

    var session: TrainSession
        private set
    var learning: RoundLearningLog
        private set

    val reward = RewardHudState()
    val carsBadge = HudBadgeState()
    val timeBadge = HudBadgeState()
    val banner = BannerState()

    var time = 0.0
        private set
    var problemPulse = 0.0
        private set
    var guguPose = GameArt.GuguPose.IDLE
        private set

    // 기차 그림
    /** 기차가 기다리는(다음에 고를) 갈림길 번호 */
    var junction = 0
        private set
    private val junctionMap = mutableMapOf<Int, TrainJunction>()
    val junctions: Map<Int, TrainJunction> get() = junctionMap
    var motion: TrainMotion = TrainMotion.Idle
        private set
    /** 기차 머리 x(세계 설계 px) */
    var headX = TrainTrack.restX(0)
        private set
    /** 카메라가 보는 x — 머리를 부드럽게 따라간다 */
    var cameraX = TrainTrack.restX(0)
        private set
    /** 화면에 붙어 있는 칸 수 — 정답 칸은 역을 지나는 순간 붙는다(세션 cars 보다 잠깐 늦다) */
    var shownCars = 0
        private set
    var boardPop = 0.0
        private set
    /** 표지판 숫자가 바뀐 순간(다시 낸 보기) 뒤집기 연출 0~1 */
    var signFlip = 0.0
        private set
    var puffs: List<TrainPuff> = emptyList()
        private set
    /** 도감에서 해금된 종 수 — 승객은 이 안에서 차례로 탄다(판 시작 때 읽음) */
    var unlockedKinds = MonsterDex.unlockedCount(rewards.dexTotal)
        private set

    private var guguReactLeft = 0.0
    private var lastWrong: AttemptRecord? = null
    private var solvedText = ""
    private var solvedLeft = 0.0
    private var endedFor = 0.0
    private var resultShownFor = 0.0
    private var trial: Int? = null
    private var roundEndLogged = false
    private var viewport: GameViewport? = null
    private var pendingBoardX: Double? = null
    private var puffClock = 0.0
    private var shownQuestionId = 0
    private var autoplayWait = 0.6
    private var measuredCoinIcon: Offset? = null
    private val chosenTable: Int? = (start as? MinigameStart.Table)?.table

    init {
        if (chosenTable != null) {
            require(chosenTable in TrainSession.TABLES) { "구구 기차 단 지정은 ${TrainSession.TABLES} 만: $chosenTable" }
        }
        val played = playedTable(order, chosenTable)
        learning = RoundLearningLog(GameMode.TRAIN, played)
        session = TrainSession(topStep = topStep, order = order, table = played, random = random)
        resetRound()
    }

    // MARK: 읽기

    val playedTable: Int? get() = playedTable(order, chosenTable)
    val running: Boolean get() = phase == Phase.PLAYING && !paused
    val pauseButtonVisible: Boolean get() = phase == Phase.PLAYING && !roundOver
    val timeUpVisible: Boolean get() = session.clock.phase == RoundPhase.OVER && result == null
    val hintVisible: Boolean get() = phase == Phase.PLAYING && session.clock.phase == RoundPhase.WAITING
    val problemRevealing: Boolean get() = session.clock.isRevealing && lastWrong != null
    /** 신호등 — 고를 수 있으면 초록 */
    val signalGreen: Boolean get() = phase == Phase.PLAYING && !roundOver && session.lock == null

    val problemText: String
        get() {
            val p = session.current.problem
            return if (problemRevealing) "${p.a} × ${p.b} = ${p.a * p.b}" else "${p.a} × ${p.b} = ?"
        }

    val subText: String
        get() {
            val w = lastWrong
            if (problemRevealing && w != null) return strings.get(R.string.game_result_picked, w.given)
            // 알림(빨라졌어요)은 같은 줄에 뜬다 — 겹치지 않게 그동안 푼 식은 숨긴다
            if (banner.text != null) return ""
            return if (solvedLeft > 0) solvedText else ""
        }

    /** 오답 공개 중 표지판 색 — 정답 갈래·고른 갈래 */
    val revealLanes: Pair<Int, Int>?
        get() {
            val m = motion
            if (!problemRevealing || m !is TrainMotion.Detour || m.junction != junction) return null
            return session.current.correctLane to m.lane
        }

    /** 지금 기차가 지나가는 길 */
    val route: TrainRoute
        get() {
            val snapshot = junctionMap.toMap()
            val detour = motion as? TrainMotion.Detour
            return TrainRoute { index ->
                if (detour != null && detour.junction == index) detour.lane else snapshot[index]?.taken
            }
        }

    /** 칸 position(0 = 기관차 바로 뒤)에 탄 승객 */
    fun passenger(position: Int): MonsterKind =
        TrainSession.passenger(carIndex = shownCars - 1 - position, unlocked = unlockedKinds)

    val answerRecords: List<AnswerRecord> get() = session.answerRecords
    val roundDurationMs: Int get() = (session.clock.elapsed * 1000.0).roundToInt()

    // MARK: 조작

    fun setViewport(vp: GameViewport) {
        viewport = vp
    }

    fun setCoinBadgeIcon(point: Offset) {
        measuredCoinIcon = point
    }

    fun start(trialLimit: Int?) {
        require(phase == Phase.READY) { "이미 시작한 판: $phase" }
        trial = trialLimit
        trialLeft = trialLimit
        phase = Phase.PLAYING
        AppAnalytics.log(AnalyticsEvent.GameStart(Minigame.TRAIN, playedTable, trialLimit != null))
        Sound.tap()
    }

    fun setOrder(next: ProblemOrder) {
        require(phase == Phase.READY) { "문제 순서는 시작 전에만 바꿈: $phase" }
        if (next == _order) return
        _order = next
        learning = RoundLearningLog(GameMode.TRAIN, playedTable)
        session = TrainSession(topStep = topStep, order = next, table = playedTable, random = random)
        resetRound()
    }

    fun restart(trialLimit: Int?) {
        if (!restartArmed) return
        unlockedKinds = MonsterDex.unlockedCount(rewards.dexTotal)
        session = TrainSession(topStep = topStep, order = order, table = playedTable, random = random)
        resetRound()
        trial = trialLimit
        trialLeft = trialLimit
        AppAnalytics.log(AnalyticsEvent.GameStart(Minigame.TRAIN, playedTable, trialLimit != null))
        Sound.tap()
    }

    /** lane 선로(표지판)를 누름. from 은 코인이 날아갈 출발점(화면 px) */
    fun tapLane(lane: Int, from: Offset? = null) {
        if (phase != Phase.PLAYING || paused || roundOver || result != null) return
        val p = session.current.problem
        val at = junction
        val starsBefore = session.stars
        when (val res = session.tap(lane)) {
            is TrainTapResult.Rejected -> {
                if (res.reason == ActionReject.MOVING || res.reason == ActionReject.REVEALING) Sound.deny()
            }
            is TrainTapResult.Judged -> {
                if (res.outcome.attempt.correct) {
                    lastWrong = null
                    junctionMap[at]?.let { junctionMap[at] = it.copy(taken = lane) }
                    junction = at + 1
                    junctionMap[junction] = junctionOf(session.current)
                    shownQuestionId = session.current.id
                    junctionMap.keys.removeAll { it < junction - 2 }   // 화면 밖으로 지난 구간은 버린다
                    motion = TrainMotion.Travel(
                        from = headX, to = TrainTrack.restX(junction),
                        duration = TrainSession.travelSec(afterCorrect = session.cars), elapsed = 0.0,
                    )
                    pendingBoardX = TrainTrack.stationX(at)
                    problemPulse = 1.0
                    solvedText = "${p.a} × ${p.b} = ${p.a * p.b}"
                    solvedLeft = 1.0

                    viewport?.let { vp ->
                        reward.earn(
                            from = from ?: vp.safeCenter(0f, 0f),
                            to = coinBadgeIcon(vp),
                            earned = session.stars - starsBefore,
                            total = session.stars,
                            unit = vp.unit,
                        )
                    }

                    if (session.cars == TOP_SPEED_CARS) {
                        banner.show(strings.get(R.string.train_top_speed))
                    } else if (session.cars in SPEED_BANNERS) {
                        banner.show(strings.get(R.string.train_faster))
                    }
                    guguPose = GameArt.GuguPose.HAPPY
                    guguReactLeft = 0.6
                    Sound.correct()
                    Haptics.impactLight()
                    val limit = trial
                    if (limit != null && session.cars >= limit) trialFinished = true
                    trialLeft = limit?.let { max(0, it - session.cars) }
                } else {
                    lastWrong = res.outcome.attempt
                    motion = TrainMotion.Detour(lane = lane, junction = at, elapsed = 0.0)
                    guguPose = GameArt.GuguPose.OOPS
                    guguReactLeft = TrainSession.DETOUR_SEC - 0.2
                    Sound.wrong()
                    Haptics.error()
                }
                reward.setStreak(session.streak)
                roundOver = isRoundOver()
                frame += 1
            }
        }
    }

    fun openPause() {
        if (!pauseButtonVisible || paused) return
        paused = true
    }

    fun resume() {
        if (!paused) return
        paused = false
    }

    fun pressBack(): Boolean {
        if (phase == Phase.READY || result != null) return false
        if (paused) return true
        if (pauseButtonVisible) {
            openPause()
            return true
        }
        return true
    }

    fun abandon() {
        if (phase != Phase.PLAYING) return
        val over = isRoundOver()
        closeLearning(partial = !over)
        logRoundEnd(partial = !over)
    }

    // MARK: 프레임

    fun advance(rawDt: Double) {
        val vp = viewport ?: return
        if (phase != Phase.PLAYING || paused) return
        val dt = min(rawDt, MAX_FRAME_SEC)
        time += dt

        autoplay(dt)

        if (!isRoundOver()) {
            session.tick(dt)
            // 엉뚱한 역에서 돌아오면 세션이 같은 식을 보기만 섞어 다시 낸다 → 표지판 숫자를 바꾼다
            if (session.current.id != shownQuestionId) {
                shownQuestionId = session.current.id
                junctionMap[junction] = junctionOf(session.current)
                signFlip = 1.0
                lastWrong = null
            }
        }
        moveTrain(dt)
        roundOver = isRoundOver()
        if (roundOver) {
            if (result == null) {
                endedFor += dt
                if (endedFor >= RESULT_DELAY_SEC) showResult()
            } else {
                resultShownFor += dt
                restartArmed = resultShownFor >= GameResultLayout.ARM_DELAY_SEC
            }
        }

        render(dt, vp)
        frame += 1
    }

    /** 머리 위치·카메라·승객 태우기·연기 */
    private fun moveTrain(dt: Double) {
        when (val m = motion) {
            TrainMotion.Idle -> Unit
            is TrainMotion.Travel -> {
                val e = min(m.duration, m.elapsed + dt)
                headX = m.from + (m.to - m.from) * easeInOut(e / m.duration)
                motion = if (e >= m.duration) TrainMotion.Idle else m.copy(elapsed = e)
            }
            is TrainMotion.Detour -> {
                val e = min(TrainSession.DETOUR_SEC, m.elapsed + dt)
                headX = detourX(m.junction, e)
                motion = if (e >= TrainSession.DETOUR_SEC) TrainMotion.Idle else m.copy(elapsed = e)
            }
        }

        val board = pendingBoardX
        if (board != null && headX >= board) {
            pendingBoardX = null
            shownCars += 1
            boardPop = 1.0
            Sound.coin(0)
        }

        cameraX += (headX - cameraX) * (1 - exp(-dt * 4.5))

        // 연기 — 달릴 때 자주, 서 있을 때 가끔
        val moving = motion != TrainMotion.Idle
        puffClock += dt
        val every = if (moving) PUFF_EVERY_SEC / TrainSession.speedFactor(session.cars) else PUFF_EVERY_SEC * 4
        val next = ArrayList<TrainPuff>(puffs.size + 1)
        for (puff in puffs) {
            val aged = puff.copy(age = puff.age + dt, y = puff.y + dt * 120, x = puff.x - dt * 40)
            if (aged.age < PUFF_LIFE_SEC) next.add(aged)
        }
        if (puffClock >= every) {
            puffClock = 0.0
            val chimney = TrainArtGeometry.chimney(headX, route)
            next.add(TrainPuff(chimney.x, chimney.y, 0.0, if (moving) 1.0 else 0.7))
        }
        puffs = next
    }

    private fun render(dt: Double, vp: GameViewport) {
        val clock = session.clock
        if (clock.phase == RoundPhase.OVER) banner.clear()
        banner.update(dt)
        problemPulse = max(0.0, problemPulse - dt * 5)
        boardPop = max(0.0, boardPop - dt * 3)
        signFlip = max(0.0, signFlip - dt * 3)
        if (!problemRevealing) solvedLeft = max(0.0, solvedLeft - dt)
        if (guguReactLeft > 0.0) {
            guguReactLeft = max(0.0, guguReactLeft - dt)
            if (guguReactLeft <= 0.0) guguPose = GameArt.GuguPose.IDLE
        }

        carsBadge.setValue(session.cars)
        timeBadge.setValue(ceil(clock.remaining).toInt())
        timeBadge.setDanger(clock.remaining <= DANGER_SEC && clock.phase != RoundPhase.OVER)
        carsBadge.update(dt)
        timeBadge.update(dt)
        for (index in reward.update(dt, coinBadgeIcon(vp))) Sound.coin(index)
        reward.followCombo(vp.safeTop(-360f, -575f))
    }

    private fun isRoundOver(): Boolean = session.clock.phase == RoundPhase.OVER || trialFinished

    private fun logRoundEnd(partial: Boolean) {
        if (roundEndLogged) return
        roundEndLogged = true
        AppAnalytics.log(
            AnalyticsEvent.GameEnd(Minigame.TRAIN, session.cars, trial != null, trialFinished, partial),
        )
    }

    private fun resetRound() {
        roundEndLogged = false
        reward.reset()
        carsBadge.reset(0)
        timeBadge.reset(RoundClock.DURATION_SEC.toInt())
        banner.clear()
        lastWrong = null
        solvedText = ""
        solvedLeft = 0.0
        problemPulse = 0.0
        guguPose = GameArt.GuguPose.IDLE
        guguReactLeft = 0.0
        endedFor = 0.0
        result = null
        resultShownFor = 0.0
        restartArmed = false
        trialFinished = false
        roundOver = false
        junction = 0
        junctionMap.clear()
        junctionMap[0] = junctionOf(session.current)
        shownQuestionId = session.current.id
        motion = TrainMotion.Idle
        headX = TrainTrack.restX(0)
        cameraX = headX
        shownCars = 0
        boardPop = 0.0
        signFlip = 0.0
        puffs = emptyList()
        pendingBoardX = null
        learning.reset()
        frame += 1
    }

    private fun showResult() {
        val record = rewards.recordRound(PlayGame.TRAIN, session.cars, session.stars, session.bestStreak)
        val commit = closeLearning(partial = false)
        logRoundEnd(partial = false)
        val miss = session.missToShow
        result = GameResultContent(
            note = GameResultContent.note(record, strings),
            missionNote = MissionText.resultNote(strings, record.missionsCompleted, record.allMissionsDone),
            mainLabel = strings.get(R.string.train_cars_label),
            mainValue = session.cars,
            subLabel = strings.get(R.string.game_result_best_streak),
            subValue = session.bestStreak,
            miss = miss?.problem,
            missGiven = miss?.let { strings.get(R.string.game_result_picked, it.given) },
            stars = session.stars,
            starTotal = record.starTotal,
            xpEarned = commit?.xpEarned,
        )
        resultShownFor = 0.0
        restartArmed = false
        Sound.complete()
    }

    private fun closeLearning(partial: Boolean): CommitResult? =
        learning.close(session.answerRecords, session.bestStreak, roundDurationMs, partial, commitSession)

    private fun coinBadgeIcon(vp: GameViewport): Offset =
        measuredCoinIcon ?: vp.safeTop(HUD_COIN_X - HUD_W / 2f + HudBadgeState.HEIGHT / 2f, PauseLayout.HUD_ROW_Y)

    /** DEBUG 자동 진행 — 4번째마다 일부러 틀려 엉뚱한 역 연출도 본다 */
    private fun autoplay(dt: Double) {
        if (autoplayLeft <= 0 || isRoundOver() || session.lock != null) return
        autoplayWait -= dt
        if (autoplayWait > 0) return
        val correct = session.current.correctLane
        val lane = if (autoplayLeft % 4 == 0) (correct + 1) % TrainSession.LANES else correct
        tapLane(lane)
        autoplayWait = 0.35
        autoplayLeft -= 1
    }

    companion object {
        const val RESULT_DELAY_SEC = 1.0
        const val MAX_FRAME_SEC = 0.1
        const val DANGER_SEC = 10.0
        /** 엉뚱한 역 다녀오기 나눔: 들어가기 → 멈춤 → 돌아 나오기 (합 = TrainSession.DETOUR_SEC) */
        const val DETOUR_IN_SEC = 0.75
        const val DETOUR_HOLD_SEC = 0.45
        /** 빨라졌다고 알려 주는 맞힌 수(마지막은 최고 속도) */
        val SPEED_BANNERS = listOf(5, 10)
        val TOP_SPEED_CARS: Int =
            ((TrainSession.TRAVEL_START_SEC - TrainSession.TRAVEL_MIN_SEC) / TrainSession.TRAVEL_STEP_SEC).roundToInt() + 1
        /** 화면에 그리는 칸 수 상한 — 그 뒤는 화면 왼쪽 밖이라 그리지 않는다(점수는 칸 배지로) */
        const val MAX_DRAWN_CARS = 12
        const val PUFF_EVERY_SEC = 0.16
        const val PUFF_LIFE_SEC = 1.1

        const val HUD_CARS_X = -250f
        const val HUD_TIME_X = 68f
        const val HUD_COIN_X = 386f
        const val HUD_W = 280f

        private fun playedTable(order: ProblemOrder, chosen: Int?): Int? =
            if (order == ProblemOrder.SEQUENTIAL) chosen else null

        private fun junctionOf(q: TrainQuestion): TrainJunction = TrainJunction(q.choices, q.correctLane)

        /** 엉뚱한 역 다녀오기 중 머리 x — 들어가며 느려지고(감속), 잠깐 멈췄다, 천천히 출발해 돌아 나온다 */
        fun detourX(junction: Int, elapsed: Double): Double {
            val rest = TrainTrack.restX(junction)
            val stop = junction * TrainTrack.SEGMENT + TrainTrack.DETOUR_STOP
            val backSec = TrainSession.DETOUR_SEC - DETOUR_IN_SEC - DETOUR_HOLD_SEC
            if (elapsed < DETOUR_IN_SEC) {
                val t = elapsed / DETOUR_IN_SEC
                return rest + (stop - rest) * (1 - (1 - t) * (1 - t))
            }
            if (elapsed < DETOUR_IN_SEC + DETOUR_HOLD_SEC) return stop
            val t = min(1.0, (elapsed - DETOUR_IN_SEC - DETOUR_HOLD_SEC) / backSec)
            return stop + (rest - stop) * easeInOut(t)
        }

        fun easeInOut(t: Double): Double = 0.5 - 0.5 * cos(t.coerceIn(0.0, 1.0) * PI)
    }
}
