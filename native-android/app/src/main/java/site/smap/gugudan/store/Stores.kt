package site.smap.gugudan.store

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import site.smap.gugudan.BuildConfig
import site.smap.gugudan.R
import site.smap.gugudan.core.*
import site.smap.gugudan.core.games.BingoSession
import site.smap.gugudan.core.games.TrainSession
import site.smap.gugudan.core.games.MonsterSession
import site.smap.gugudan.core.games.StairsSession
import site.smap.gugudan.core.guardian.GuardianDestination
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianFlow
import site.smap.gugudan.core.guardian.GuardianStep
import site.smap.gugudan.core.guardian.NavTab
import site.smap.gugudan.core.guardian.NavTarget
import site.smap.gugudan.core.learning.LearningFactStats
import site.smap.gugudan.core.learning.LearningRestore
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.PaywallSource
import site.smap.gugudan.services.Persistence

// 상태 스토어 (iOS Store/ @Observable 이식) — Compose mutableStateOf 기반

class GameStore(
    private val persistence: Persistence,
    debugSeed: String? = null,
) {
    var state: GameState by mutableStateOf(
        Commit.applyVisit(
            if (BuildConfig.DEBUG && debugSeed != null) {
                DebugSeed.state(debugSeed, Commit.todayStr())
            } else {
                persistence.loadGameState() ?: Commit.defaultState
            }
        )
    )
        private set

    val levelInfo: LevelInfo get() = Level.info(state.totalXp)

    init { persist() }

    private fun persist() = persistence.saveGameState(state)

    fun commitSession(result: SessionResult): CommitResult {
        val (next, commit) = Commit.applySession(state, result)
        state = next
        persist()
        return commit
    }

    /** 로그인한 계정의 서버 기록으로 약한 문제를 채운다 (기기 값과 문제별 max 병합) */
    fun mergeRestoredWrongPool(facts: Map<String, LearningFactStats>) {
        state = state.copy(wrongPool = LearningRestore.merge(state.wrongPool, facts))
        persist()
    }

    fun setDailyGoal(goal: Int) { state = state.copy(dailyGoal = maxOf(5, goal)); persist() }
    fun setOnboarded(v: Boolean) { state = state.copy(onboarded = v); persist() }
    fun resetProgress() {
        state = Commit.applyVisit(Commit.defaultState.copy(onboarded = true))
        persist()
        // 사용자가 기록을 지웠다면 손상 저장본의 격리 사본도 남기지 않는다
        persistence.clearQuarantine(Persistence.PROGRESS_KEY)
    }
}

/** 활성 세션 (SessionStore.swift 이식). review = 취약 문제 복습 (오답 풀에서 가중치 큰 문제부터 출제) */
data class ActiveSession(val mode: GameMode, val table: Int?, val review: Boolean = false, val token: Int = 0)

class SessionStore {
    var active: ActiveSession? by mutableStateOf(null)
        private set

    fun start(mode: GameMode, table: Int?) { active = ActiveSession(mode, table) }
    /** 취약 문제 복습 — 학습(practice) 규칙으로 헷갈렸던 문제를 모아 푼다 */
    fun startReview() { active = ActiveSession(GameMode.PRACTICE, null, review = true) }
    fun end() { active = null }
}

/** 테마 (ThemeStore.swift 이식) — 낮/밤/기기 따라 선택. 저장값이 없는 첫 실행은 낮(LIGHT) */
class ThemeStore(private val persistence: Persistence) {
    var theme: Theme by mutableStateOf(
        Theme.initial(persistence.getString(Persistence.THEME_KEY)) { android.util.Log.w("ThemeStore", "알 수 없는 테마 저장값 '$it' — 낮으로 시작") }
    )
        private set

    fun set(t: Theme) {
        theme = t
        persistence.putString(
            Persistence.THEME_KEY,
            when (t) { Theme.SYSTEM -> "system"; Theme.LIGHT -> "light"; Theme.DARK -> "dark" },
        )
    }

    companion object {
        /** 테마 이름 — 화면에서 stringResource 로 읽는다 (낮·밤·기기 따라) */
        @StringRes
        fun labelRes(t: Theme): Int = when (t) {
            Theme.LIGHT -> R.string.day
            Theme.DARK -> R.string.night
            Theme.SYSTEM -> R.string.match_device
        }
    }
}

/** 탭 — 재디자인 V1 최종 이름(홈·지도·보물). 선언 순서 = 탭 바 순서. 저장하지 않는 값이라 이관이 없다 */
enum class AppTab { HOME, MAP, TREASURE }

/**
 * 지도 탭에서 열 섬 시트 (계획서 2-1, iOS IslandPick 대응) — 홈 말풍선·지도 칸·알림 이동이 Router 를 거쳐 연다.
 * 10~19단도 지도 위 섬이라 Table(10~19) 로 바로 연다(U16 — 하늘 섬 고르기 단계 없음).
 */
sealed interface IslandPick {
    data class Table(val table: Int) : IslandPick
    data object Mixed : IslandPick
}

/** 게임(구구 계단·구구 몬스터·구구 빙고·구구 기차) — 선언 순서가 홈·단 시트·'섞어서' 시트의 표시 순서다 */
enum class Minigame {
    STAIRS, MONSTER, BINGO, TRAIN;

    /**
     * 단 시트에서 고른 단으로 시작할 수 있는지 (null = 섞어서는 모두 가능).
     * 구구 계단·구구 빙고는 2~19단 어디서나 시작한다. 구구 몬스터는 카드가 1~9 라 2~9단만 만들 수 있다(대표님 결정)
     */
    fun supports(table: Int?): Boolean {
        if (table == null) return true
        return when (this) {
            STAIRS -> table in StairsSession.FIRST_TABLES
            MONSTER -> table in MonsterSession.TABLES
            BINGO -> table in BingoSession.TABLES
            TRAIN -> table in TrainSession.TABLES
        }
    }
}

/**
 * 미니게임 시작 단. "단을 안 정함(게임 기본값)"과 "섞어서(null)"를 구분해야 해서 Int? 하나로 두지 않는다.
 * Table(null) = 섞어서, Table(7) = 7단.
 */
sealed class MinigameStart {
    data object Default : MinigameStart()
    data class Table(val table: Int?) : MinigameStart()
}

/**
 * 게임을 한 번 연 것 — 같은 게임을 다시 열어도 id 가 달라 새 판(새 엔진)이 된다 (iOS MinigameLaunch).
 * 홈 진입은 Default(게임 기본값), 단 시트·'섞어서' 시트 진입은 고른 단(Table)
 */
data class MinigameLaunch(val game: Minigame, val start: MinigameStart, val id: Long)

/** 앱이 백그라운드에서 돌아온 신호 — 같은 awaySeconds 가 연달아 와도 seq 로 구별해 지역 보호자 흐름(IslandSheet)까지 전달한다 */
data class AppResumeSignal(val awaySeconds: Int, val seq: Long)

class Router(debugScreen: String? = null) {
    var tab: AppTab by mutableStateOf(AppTab.HOME)

    /**
     * 지도 탭 섬 시트 — 예전 학습 탭 지역 상태를 올렸다.
     * 홈 말풍선이 다른 탭의 시트를 열고, 알림 이동이 떠 있는 시트를 먼저 닫아야 하기 때문이다.
     */
    var islandSheet: IslandPick? by mutableStateOf(null)

    /**
     * 표 보고 외우기 시트(단) — 섬 시트 ① 배우기에서, 섬 시트가 내려가 닫힌 뒤 새 시트로 띄운다(U16c, 대표님 11-27
     * "배우기도 다른 풀기처럼"). 섬 시트와 동시에 열리지 않는다. null = 닫힘
     */
    var tableSheet: Int? by mutableStateOf(null)
        private set

    /** 게임(구구 계단·구구 몬스터) 전체화면 오버레이 — 홈·지도 탭 섬 시트에서 진입. null = 닫힘 */
    var minigame: MinigameLaunch? by mutableStateOf(null)
        private set

    /** 구구 꾸미기(옷장) 전체화면 오버레이 — 홈 "게임" 묶음에서 진입 */
    var wardrobeOpen: Boolean by mutableStateOf(false)
        private set

    /** 탭·게임 화면 위의 보호자 흐름(문 카드 → 보호자 화면·결제 화면) — 바꾸는 길은 send 하나(GuardianFlow.reduce) */
    var guardian: GuardianStep by mutableStateOf(GuardianStep.Idle)
        private set

    /** 최근 앱 복귀 신호 — 루트 흐름(탭·구구 계단·구구 몬스터)과 섬 시트 지역 흐름이 같은 300초 재잠금을 공유한다 */
    var lastAppResume: AppResumeSignal? by mutableStateOf(null)
        private set

    /** DEBUG 캡처용 문 카드 고리 진행률(0~1) — debug.gugu.screen=gate:62 처럼 숫자를 붙이면 누르는 중인 모습으로 멈춰 둔다 */
    var debugGateProgress: Float? = null
        private set

    /** DEBUG 캡처용 섬 시트 안 보호자 흐름 — debug.gugu.screen=locked:<모드> 면 5단 섬 시트가 잠김 카드를 띄운 채 열린다 */
    var debugIslandGuardian: GuardianStep? = null

    private var launches = 0L
    private var resumeSeq = 0L

    init {
        if (BuildConfig.DEBUG && debugScreen != null) {
            applyDebugScreen(debugScreen)
        }
    }

    private fun applyDebugScreen(screen: String) {
        val supported = "home|map|treasure|gate|gate:<0~100>|report|settings|island:<2~19>|island:mixed|locked:<mode>" // i18n:skip
        val parts = screen.split(":", limit = 2)
        val head = parts.firstOrNull().orEmpty()
        val arg = if (parts.size == 2) parts[1] else null
        when {
            head == "home" && arg == null -> tab = AppTab.HOME
            head == "map" && arg == null -> tab = AppTab.MAP
            head == "treasure" && arg == null -> tab = AppTab.TREASURE
            head == "gate" && arg == null -> guardian = GuardianStep.Holding(GuardianDestination.Report)
            head == "report" && arg == null -> guardian = GuardianStep.Open(GuardianDestination.Report)
            head == "settings" && arg == null -> guardian = GuardianStep.Open(GuardianDestination.Settings(null))
            head == "island" && arg == "mixed" -> openIsland(IslandPick.Mixed)
            head == "island" && arg != null -> {
                val table = arg.toIntOrNull()
                require(table != null && table in Problems.MIN_TABLE..Problems.MAX_TABLE) {
                    "debug.gugu.screen island 은 2~19 또는 mixed: $screen" // i18n:skip
                }
                openIsland(IslandPick.Table(table))
            }
            head == "locked" && arg != null -> {
                val mode = GameMode.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }
                require(mode != null && PremiumConfig.isPremiumMode(mode)) {
                    val allowed = GameMode.entries.filter(PremiumConfig::isPremiumMode).map { it.name.lowercase() }.sorted()
                    "debug.gugu.screen locked 은 잠긴 모드($allowed): $screen" // i18n:skip
                }
                openIsland(IslandPick.Table(5))
                debugIslandGuardian = GuardianStep.KidLocked(mode)
            }
            head == "gate" && arg != null -> {
                val pct = arg.toIntOrNull()
                require(pct != null && pct in 0..100) {
                    "debug.gugu.screen 은 $supported 만 지원: $screen" // i18n:skip
                }
                guardian = GuardianStep.Holding(GuardianDestination.Report)
                debugGateProgress = pct / 100f
            }
            else -> throw IllegalArgumentException("debug.gugu.screen 은 $supported 만 지원: $screen") // i18n:skip
        }
    }

    /** 지도 탭으로 가서 섬 시트를 연다 */
    fun openIsland(pick: IslandPick) {
        if (pick is IslandPick.Table) {
            require(pick.table in Problems.MIN_TABLE..Problems.MAX_TABLE) { "섬이 없는 단: ${pick.table}" }
        }
        tab = AppTab.MAP
        tableSheet = null
        islandSheet = pick
    }

    /** 섬 시트가 다 닫힌 뒤 부른다 — 섬 시트 자리를 비우고 그 단의 표 보고 외우기 시트를 연다 */
    fun openTableSheet(table: Int) {
        require(table in Problems.MIN_TABLE..Problems.MAX_TABLE) { "표가 없는 단: $table" }
        islandSheet = null
        tableSheet = table
    }

    /** 표 시트 [뒤로] — 표 시트가 다 닫힌 뒤 부른다. 그 단 섬 시트를 다시 연다 */
    fun backToIsland(table: Int) {
        tableSheet = null
        openIsland(IslandPick.Table(table))
    }

    /** 표 시트를 그냥 닫는다(아래로 끌기·[N단 연습]) — 섬 시트로 돌아가지 않는다 */
    fun closeTableSheet() { tableSheet = null }

    fun send(event: GuardianEvent) {
        guardian = GuardianFlow.reduce(guardian, event)
        debugGateProgress = null   // 캡처용 멈춘 고리는 처음 한 번만
    }

    /**
     * 앱이 백그라운드에서 돌아왔을 때(MainActivity.onStart) 호출한다.
     * 루트 보호자 흐름(탭·구구 계단·구구 몬스터)에 Resumed 를 보내고, 섬 시트 지역 흐름도 같은 신호를 받도록 게시한다.
     */
    fun onAppResumed(awaySeconds: Int) {
        val clamped = awaySeconds.coerceAtLeast(0)
        send(GuardianEvent.Resumed(clamped))
        resumeSeq += 1
        lastAppResume = AppResumeSignal(clamped, resumeSeq)
    }

    /**
     * 게임 오버레이를 연다. 시작 단을 함께 넘겨 이전 진입의 단이 남지 않게 한다.
     * 단 시트가 막아야 하는 조합(구구 몬스터 10단 이상)이 들어오면 화면 쪽 버그 — 엔진의 require 보다 먼저 알린다
     */
    fun openMinigame(game: Minigame, start: MinigameStart = MinigameStart.Default) {
        if (start is MinigameStart.Table) {
            require(game.supports(start.table)) { "$game 은 ${start.table ?: "섞어서"}단으로 시작할 수 없음" }
        }
        launches += 1
        minigame = MinigameLaunch(game, start, launches)
    }

    fun closeMinigame() { minigame = null }

    fun openWardrobe() { wardrobeOpen = true }

    fun closeWardrobe() { wardrobeOpen = false }

    /** 알림을 눌러 들어온 이동 대상 — 온보딩 전·세션·게임 진행 중·옷장·페이월이 떠 있으면 보관했다가 끝난 뒤 적용한다 */
    var pendingRoute: PushRoute? by mutableStateOf(null)

    /**
     * 보관한 이동 대상을 지금 적용할 수 있으면 적용하고 비운다. 온보딩 전이거나 진행 중(playing)이면 그대로 둔다 —
     * 아이의 진행을 끊지 않고, 끝나면(playing 이 false 로 바뀌면) 다시 불려 적용된다. 적용했으면 true.
     */
    fun applyPendingRoute(onboarded: Boolean, playing: Boolean, isPremium: Boolean): Boolean {
        val route = pendingRoute ?: return false
        if (!onboarded || playing) return false
        pendingRoute = null
        follow(route, isPremium)
        return true
    }

    /**
     * 허용 목록 알림 이동을 화면 이동으로 바꾼다(NavTarget, 계획서 redesign-v1 2-9, iOS Router.follow 대응).
     * 떠 있는 섬 시트·표 시트는 먼저 닫는다 — 시트가 닫힌 자리에 루트의 문 카드나 대상 탭이 보이게 한다.
     * 탭 대상은 떠 있는 보호자 문·화면을 닫고 그 탭으로, 보호자 대상(리포트·설정 알림·결제)은 탭을 바꾸지 않고 3초 문부터 시작한다.
     * 탭을 코드로 바꾸는 길은 이것과 탭 바 누르기(및 뒤로 가기)뿐이다.
     */
    fun follow(route: PushRoute, isPremium: Boolean) {
        islandSheet = null
        tableSheet = null
        when (val target = NavTarget.from(route, isPremium)) {
            is NavTarget.Tab -> {
                // 보호자 화면·문 카드가 떠 있으면 닫고 탭으로 간다
                send(GuardianEvent.Dismiss)
                tab = when (target.tab) {
                    NavTab.HOME -> AppTab.HOME
                    NavTab.MAP -> AppTab.MAP
                    NavTab.TREASURE -> AppTab.TREASURE
                }
            }
            is NavTarget.Guardian -> {
                // 보호자 흐름이 이미 떠 있으면 흐름이 무시하거나 목적지만 바꾸므로 새 요청으로 세지 않는다
                if (target.destination == GuardianDestination.Paywall && guardian == GuardianStep.Idle) {
                    AppAnalytics.log(AnalyticsEvent.PaywallRequest(PaywallSource.Push))
                }
                send(GuardianEvent.Route(target.destination))
            }
        }
    }
}

// CompositionLocal 제공 (루트에서 주입)
val LocalGame = staticCompositionLocalOf<GameStore> { error("GameStore 미제공") }
val LocalSession = staticCompositionLocalOf<SessionStore> { error("SessionStore 미제공") }
val LocalPremium = staticCompositionLocalOf<PremiumStore> { error("PremiumStore 미제공") }
val LocalTheme = staticCompositionLocalOf<ThemeStore> { error("ThemeStore 미제공") }
val LocalRouter = staticCompositionLocalOf<Router> { error("Router 미제공") }
val LocalAuth = staticCompositionLocalOf<AuthStore> { error("AuthStore 미제공") }
val LocalSync = staticCompositionLocalOf<SyncStore> { error("SyncStore 미제공") }
val LocalReminder = staticCompositionLocalOf<ReminderStore> { error("ReminderStore 미제공") }
val LocalPrefs = staticCompositionLocalOf<PrefsStore> { error("PrefsStore 미제공") }
val LocalPush = staticCompositionLocalOf<PushStore> { error("PushStore 미제공") }
val LocalPlayRewards = staticCompositionLocalOf<PlayRewardsStore> { error("PlayRewardsStore 미제공") }
val LocalGameOrders = staticCompositionLocalOf<GameOrderStore> { error("GameOrderStore 미제공") }
