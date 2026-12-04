package site.smap.gugudan.features.games.bingo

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
import site.smap.gugudan.core.games.BingoSession
import site.smap.gugudan.core.games.BingoTapResult
import site.smap.gugudan.core.games.MissionText
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.games.RoundClock
import site.smap.gugudan.core.games.RoundPhase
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
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// 구구 빙고 진행 (2.11.0, iOS BingoEngine.swift 와 1:1)

class BingoEngine(
    start: MinigameStart,
    order: ProblemOrder,
    private val topStep: Int,
    private val rewards: PlayRewardsStore,
    private val strings: Strings,
    private val commitSession: GameCommit,
    private val random: () -> Double = { Random.nextDouble() },
) {
    enum class Phase { READY, PLAYING }
    enum class CellLook { NORMAL, STAMPED, WINNING_LINE, CORRECT_REVEAL, WRONG_REVEAL }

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
    var frame by mutableIntStateOf(0)
        private set
    var guguPose by mutableStateOf(GameArt.GuguPose.IDLE)
        private set

    var session: BingoSession
        private set
    var learning: RoundLearningLog
        private set

    val reward = RewardHudState()
    val linesBadge = HudBadgeState()
    val timeBadge = HudBadgeState()
    val banner = BannerState()

    var time = 0.0
        private set
    var problemPulse = 0.0
        private set
    var stampPop = 0.0
        private set
    var lastStampedIndex: Int? = null
        private set

    private var guguReactLeft = 0.0
    private var lastWrong: AttemptRecord? = null
    private var wrongCellIndex: Int? = null
    private var solvedText = ""
    private var solvedLeft = 0.0
    private var endedFor = 0.0
    private var resultShownFor = 0.0
    private var trial: Int? = null
    private var roundEndLogged = false
    private var viewport: GameViewport? = null
    private val chosenTable: Int? = (start as? MinigameStart.Table)?.table

    init {
        if (chosenTable != null) {
            require(chosenTable in BingoSession.TABLES) { "구구 빙고 단 지정은 ${BingoSession.TABLES} 만: $chosenTable" }
        }
        val played = playedTable(order, chosenTable)
        learning = RoundLearningLog(GameMode.BINGO, played)
        session = BingoSession(topStep = topStep, order = order, table = played, random = random)
        resetRound()
    }

    val playedTable: Int? get() = playedTable(order, chosenTable)
    val running: Boolean get() = phase == Phase.PLAYING && !paused
    val pauseButtonVisible: Boolean get() = phase == Phase.PLAYING && !roundOver
    val timeUpVisible: Boolean get() = session.clock.phase == RoundPhase.OVER && result == null
    val hintVisible: Boolean get() = phase == Phase.PLAYING && session.clock.phase == RoundPhase.WAITING
    val problemRevealing: Boolean get() = session.clock.isRevealing && lastWrong != null

    val problemText: String
        get() {
            val p = session.current.problem
            return if (problemRevealing) "${p.a} × ${p.b} = ${p.a * p.b}" else "${p.a} × ${p.b} = ?"
        }

    val subText: String
        get() {
            val w = lastWrong
            if (problemRevealing && w != null) return strings.get(R.string.game_result_picked, w.given)
            return if (solvedLeft > 0) solvedText else ""
        }

    fun cellLook(index: Int): CellLook {
        if (problemRevealing) {
            if (index == session.current.correctIndex) return CellLook.CORRECT_REVEAL
            if (index == wrongCellIndex) return CellLook.WRONG_REVEAL
        }
        if (session.cells[index].stamped) {
            val inLine = session.completedLines.any { index in BingoSession.WINNING_LINES[it] }
            return if (inLine) CellLook.WINNING_LINE else CellLook.STAMPED
        }
        return CellLook.NORMAL
    }

    val answerRecords: List<AnswerRecord> get() = session.answerRecords
    val roundDurationMs: Int get() = (session.clock.elapsed * 1000.0).roundToInt()

    fun setViewport(vp: GameViewport) {
        viewport = vp
    }

    fun start(trialLimit: Int?) {
        require(phase == Phase.READY) { "이미 시작한 판: $phase" }
        trial = trialLimit
        trialLeft = trialLimit
        phase = Phase.PLAYING
        AppAnalytics.log(AnalyticsEvent.GameStart(Minigame.BINGO, playedTable, trialLimit != null))
        Sound.tap()
    }

    fun setOrder(next: ProblemOrder) {
        require(phase == Phase.READY) { "문제 순서는 시작 전에만 바꿈: $phase" }
        if (next == _order) return
        _order = next
        learning = RoundLearningLog(GameMode.BINGO, playedTable)
        session = BingoSession(topStep = topStep, order = next, table = playedTable, random = random)
        resetRound()
    }

    fun restart(trialLimit: Int?) {
        if (!restartArmed) return
        session = BingoSession(topStep = topStep, order = order, table = playedTable, random = random)
        resetRound()
        trial = trialLimit
        trialLeft = trialLimit
        AppAnalytics.log(AnalyticsEvent.GameStart(Minigame.BINGO, playedTable, trialLimit != null))
        Sound.tap()
    }

    fun tapCell(index: Int) {
        if (phase != Phase.PLAYING || paused || roundOver || result != null) return
        val p = session.current.problem
        when (val res = session.tap(index)) {
            is BingoTapResult.Rejected -> {
                if (res.reason == ActionReject.REVEALING) Sound.deny()
            }
            is BingoTapResult.Judged -> {
                val out = res.outcome
                if (out.attempt.correct) {
                    lastWrong = null
                    wrongCellIndex = null
                    lastStampedIndex = if (out.boardCleared) null else index
                    stampPop = 1.0
                    problemPulse = 1.0
                    solvedText = "${p.a} × ${p.b} = ${p.a * p.b}"
                    solvedLeft = SOLVED_ECHO_SEC

                    viewport?.let { vp ->
                        reward.earn(
                            from = vp.safeCenter(0f, -120f),
                            to = coinBadgeIcon(vp),
                            earned = out.starsEarned,
                            total = session.stars,
                            unit = vp.unit,
                        )
                    }

                    when {
                        out.boardCleared -> {
                            banner.show(strings.get(R.string.bingo_board_cleared))
                            guguPose = GameArt.GuguPose.HAPPY
                            guguReactLeft = 0.9
                            Sound.complete()
                            Haptics.success()
                        }
                        out.newLines.isNotEmpty() -> {
                            val bonus = out.newLines.size * BingoSession.LINE_BONUS
                            banner.show(
                                if (out.newLines.size >= 2) strings.get(R.string.bingo_double_line, bonus)
                                else strings.get(R.string.bingo_single_line, bonus),
                            )
                            guguPose = GameArt.GuguPose.HAPPY
                            guguReactLeft = 0.8
                            Sound.complete()
                            Haptics.success()
                        }
                        else -> {
                            guguPose = GameArt.GuguPose.JUMP
                            guguReactLeft = 0.45
                            Sound.correct()
                            Haptics.impactLight()
                        }
                    }

                    val limit = trial
                    if (limit != null && session.correctCount >= limit) trialFinished = true
                    trialLeft = limit?.let { max(0, it - session.correctCount) }
                } else {
                    lastWrong = out.attempt
                    wrongCellIndex = index
                    guguPose = GameArt.GuguPose.OOPS
                    guguReactLeft = 0.65
                    Sound.wrong()
                    Haptics.error()
                }
                reward.setStreak(session.streak)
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

    fun advance(rawDt: Double) {
        val vp = viewport ?: return
        if (phase != Phase.PLAYING || paused) return
        val dt = min(rawDt, MAX_FRAME_SEC)
        time += dt

        if (!isRoundOver()) {
            val wasRevealing = session.clock.isRevealing
            session.tick(dt)
            if (wasRevealing && !session.clock.isRevealing) wrongCellIndex = null
        }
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

        if (session.clock.phase == RoundPhase.OVER) banner.clear()
        banner.update(dt)
        problemPulse = max(0.0, problemPulse - dt * 5.0)
        stampPop = max(0.0, stampPop - dt * 3.5)
        if (!problemRevealing) solvedLeft = max(0.0, solvedLeft - dt)
        if (guguReactLeft > 0.0) {
            guguReactLeft = max(0.0, guguReactLeft - dt)
            if (guguReactLeft <= 0.0) guguPose = GameArt.GuguPose.IDLE
        }

        linesBadge.setValue(session.lines)
        timeBadge.setValue(ceil(session.clock.remaining).toInt())
        timeBadge.setDanger(session.clock.remaining <= DANGER_SEC && session.clock.phase != RoundPhase.OVER)
        linesBadge.update(dt)
        timeBadge.update(dt)
        for (index in reward.update(dt, coinBadgeIcon(vp))) Sound.coin(index)
        reward.followCombo(vp.safeTop(-360f, -575f))
        frame += 1
    }

    private fun isRoundOver(): Boolean = session.clock.phase == RoundPhase.OVER || trialFinished

    private fun logRoundEnd(partial: Boolean) {
        if (roundEndLogged) return
        roundEndLogged = true
        AppAnalytics.log(
            AnalyticsEvent.GameEnd(Minigame.BINGO, session.lines, trial != null, trialFinished, partial),
        )
    }

    private fun resetRound() {
        roundEndLogged = false
        reward.reset()
        linesBadge.reset(0)
        timeBadge.reset(RoundClock.DURATION_SEC.toInt())
        banner.clear()
        lastWrong = null
        wrongCellIndex = null
        solvedText = ""
        solvedLeft = 0.0
        lastStampedIndex = null
        stampPop = 0.0
        problemPulse = 0.0
        guguPose = GameArt.GuguPose.IDLE
        guguReactLeft = 0.0
        endedFor = 0.0
        result = null
        resultShownFor = 0.0
        restartArmed = false
        trialFinished = false
        roundOver = false
        learning.reset()
        frame += 1
    }

    private fun showResult() {
        val record = rewards.recordRound(PlayGame.BINGO, session.lines, session.stars, session.bestStreak)
        val commit = closeLearning(partial = false)
        logRoundEnd(partial = false)
        val miss = session.missToShow
        result = GameResultContent(
            note = GameResultContent.note(record, strings),
            missionNote = MissionText.resultNote(strings, record.missionsCompleted, record.allMissionsDone),
            mainLabel = strings.get(R.string.bingo_completed_label),
            mainValue = session.lines,
            subLabel = strings.get(R.string.bingo_correct_label),
            subValue = session.correctCount,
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
        vp.safeTop(HUD_COIN_X - HUD_W / 2f + HudBadgeState.HEIGHT / 2f, PauseLayout.HUD_ROW_Y)

    companion object {
        const val RESULT_DELAY_SEC = 1.0
        const val MAX_FRAME_SEC = 0.1
        const val SOLVED_ECHO_SEC = 0.85
        const val DANGER_SEC = 10.0
        const val HUD_LINES_X = -250f
        const val HUD_TIME_X = 68f
        const val HUD_COIN_X = 386f
        const val HUD_W = 280f

        private fun playedTable(order: ProblemOrder, chosen: Int?): Int? =
            if (order == ProblemOrder.SEQUENTIAL) chosen else null
    }
}
