package site.smap.gugudan

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import site.smap.gugudan.designsystem.GuguTheme
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.features.home.HomeScreen
import site.smap.gugudan.features.map.MapScreen
import site.smap.gugudan.features.onboarding.OnboardingScreen
import site.smap.gugudan.features.paywall.PaywallScreen
import site.smap.gugudan.features.shell.WorldTabBar
import site.smap.gugudan.features.treasure.TreasureScreen
import site.smap.gugudan.features.games.bingo.BingoScreen
import site.smap.gugudan.features.games.train.TrainScreen
import site.smap.gugudan.features.games.monster.MonsterScreen
import site.smap.gugudan.features.games.shared.blockTouches
import site.smap.gugudan.features.games.stairs.StairsScreen
import site.smap.gugudan.features.games.wardrobe.WardrobeScreen
import site.smap.gugudan.features.session.SessionScreen
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AnalyticsScreen
import site.smap.gugudan.services.AndroidStrings
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.DevProps
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.LearningIdentityStore
import site.smap.gugudan.services.LearningOutboxStore
import site.smap.gugudan.services.LocalNotifications
import site.smap.gugudan.services.Persistence
import site.smap.gugudan.services.RemotePush
import site.smap.gugudan.core.PushRoute
import site.smap.gugudan.services.Sound
import site.smap.gugudan.store.*
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.LaunchedEffect
import android.graphics.Color as AndroidColor
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import site.smap.gugudan.core.guardian.GuardianDestination
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianStep
import site.smap.gugudan.designsystem.resolvedDark
import site.smap.gugudan.features.guardian.GuardianGateCard
import site.smap.gugudan.features.guardian.GuardianScreen
import site.smap.gugudan.services.Speech

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 앱 언어 — 앱별 언어를 바꾸면 Activity 가 다시 만들어지며 여기서 다시 정한다
        AndroidStrings.updateLanguage(this)

        // DEBUG 테스트 훅 — adb 인스트루먼트 없이 시스템 프로퍼티로 주입
        // 예) adb shell setprop debug.gugu.premium 1
        fun devFlag(name: String): Boolean =
            BuildConfig.DEBUG && getSystemProperty("debug.gugu.$name") == "1"

        val persistence = Persistence(applicationContext)
        persistence.purgeExpiredQuarantine()   // 보존 기한(30일)이 지난 손상 저장본 사본 정리
        Haptics.init(applicationContext, persistence)
        Sound.init(persistence)
        Speech.init(applicationContext)
        AppAnalytics.init(applicationContext, persistence)
        val game = GameStore(persistence, debugSeed = DevProps.get("debug.gugu.seed"))
        // 구구 계단·몬스터 보상(모은 별·옷장·도감·최고 기록) — 처음 한 번 옛 어드벤처 저장본(gugu.adventure.v1)의 별 조각을 옮긴다
        val gameStorage = PersistencePlayRewardsStorage(persistence)
        val playRewards = PlayRewardsStore(gameStorage, debug = PlayRewardsDebug.from(DevProps::get))
        // 구구 계단·몬스터 문제 순서(순서대로·무작위) 선택 기억 — DEBUG: setprop debug.gugu.stairs_order|monster_order sequential|random
        val gameOrders = GameOrderStore(gameStorage, overrides = GameOrderStore.debugOverrides(DevProps::get))
        // DEBUG: setprop debug.gugu.game stairs|monster|wardrobe → 앱 시작 때 구구 계단·구구 몬스터·옷장을 전체 화면으로(온보딩 전에도 — 화면 단독 확인용)
        val debugGame = DevProps.get("debug.gugu.game")?.also {
            require(it in DEBUG_GAMES) { "debug.gugu.game 은 $DEBUG_GAMES 중 하나: $it" }
        }
        val session = SessionStore()
        val premium = PremiumStore(this, persistence, devForcePremium = devFlag("premium"))
        val theme = ThemeStore(persistence)
        val prefs = PrefsStore(persistence)
        val router = Router(debugScreen = DevProps.get("debug.gugu.screen")).also { this.router = it }
        val auth = AuthStore(persistence, lifecycleScope, AndroidStrings(this))
        val sync = SyncStore(
            LearningIdentityStore(persistence), LearningOutboxStore(persistence), lifecycleScope,
        )

        // 로그인한 계정의 서버 기록(문제별 통계)은 약한 문제로 반영한다
        sync.onServerRestore = { facts -> game.mergeRestoredWrongPool(facts) }

        // 알림 채널 4종(학습·공지·보호자 소식·광고)을 앱 시작 때 한 번에 만든다
        reminder = ReminderStore(this, persistence).also { LocalNotifications.ensureChannel(this) }
        gameStore = game
        premiumStore = premium
        authStore = auth
        val push = PushStore(
            PersistencePushStorage(persistence), FirebasePushMessaging, ApiPushServer,
            SystemPushPermission(applicationContext), AuthPushAccount(auth), lifecycleScope,
            learningEligible = { auth.isPermanent && premium.isPremium },
            localReminderEnabled = { reminder.settings.enabled },
        )
        pushStore = push

        // 알림을 눌러 앱을 처음 연 경우 — 재생성(복원)일 때는 이미 처리했으므로 건너뛴다
        if (savedInstanceState == null) handlePushIntent(intent)

        setContent {
            CompositionLocalProvider(
                LocalGame provides game,
                LocalPlayRewards provides playRewards,
                LocalGameOrders provides gameOrders,
                LocalSession provides session,
                LocalPremium provides premium,
                LocalTheme provides theme,
                LocalPrefs provides prefs,
                LocalRouter provides router,
                LocalAuth provides auth,
                LocalSync provides sync,
                LocalReminder provides reminder,
                LocalPush provides push,
            ) {
                // 상태바·내비게이션바 아이콘 색을 앱 테마에 맞춘다.
                // 기본값(auto)은 기기 설정을 따라, 기기가 라이트인데 앱이 다크면 검은 아이콘이 검은 배경에 묻혔다.
                val dark = resolvedDark(theme.theme)
                DisposableEffect(dark) {
                    val style = if (dark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose {}
                }
                GuguTheme(theme.theme) {
                    // 첫 실행 시 조용히 익명 계정을 만든다 — 화면을 막지 않고 실패해도 앱은 그대로 동작
                    LaunchedEffect(Unit) {
                        auth.start()
                        syncAccount(auth, premium, sync)
                        push.sync()
                    }
                    // 구매/복원 직후에도 권한을 켠다
                    LaunchedEffect(premium.isPremium) {
                        if (premium.isPremium) sync.enableGuardianSync(auth, premium.lastPurchaseToken)
                    }
                    // 계정이 바뀌면(이메일 연결·로그인·로그아웃·계정 삭제 후 새 익명 계정) 그 계정 기준으로 다시 맞춘다.
                    // 구매가 이미 있던 사용자는 isPremium 이 처음부터 true 라 위 트리거가 발동하지 않으므로 여기서도 권한을 켠다.
                    // 첫 진입(저장된 계정 그대로)은 위 시작 흐름이 맡으므로 건너뛴다.
                    val accountKey = "${auth.userId ?: "-"}|${auth.isPermanent}"
                    var lastAccountKey by remember { mutableStateOf(accountKey) }
                    LaunchedEffect(accountKey) {
                        if (accountKey != lastAccountKey) {
                            lastAccountKey = accountKey
                            syncAccount(auth, premium, sync)
                            // 새 계정(새 JWT)으로 알림 기기를 다시 등록한다
                            push.sync()
                        }
                    }
                    // 보호자 학습 소식 자격(이용권)·로컬 학습 알림이 바뀌면 서버 등록 내용도 맞춘다 (켜진 원격 항목이 없으면 아무것도 안 함).
                    // 첫 진입은 시작 흐름(위)·onResume 이 이미 동기화하므로 건너뛴다.
                    val pushKey = premium.isPremium to reminder.settings.enabled
                    var lastPushKey by remember { mutableStateOf(pushKey) }
                    LaunchedEffect(pushKey) {
                        if (pushKey != lastPushKey) {
                            lastPushKey = pushKey
                            push.requestSync()
                        }
                    }
                    // 학습 알림 재예약 — 학습해서 오늘 진척이 바뀔 때.
                    // 오늘 목표를 채웠다면 이때 오늘 알림이 빠진다. (앱 복귀는 onResume 에서)
                    LaunchedEffect(game.state.dailyCorrect) { reminder.reschedule(game.state) }
                    RootScreen(debugGame = debugGame)
                }
            }
        }
    }

    // 앱으로 돌아올 때마다 다시 계획한다 — 날짜가 바뀌었거나 시스템 알림 설정이 바뀌었을 수 있다
    override fun onResume() {
        super.onResume()
        if (::reminder.isInitialized) reminder.reschedule(gameStore.state)
        // 원격 푸시 — 토큰·토픽·하루 1회 재등록·광고 거부 대기열 (시스템 알림 설정이 바뀌었을 수도 있다)
        if (::pushStore.isInitialized) pushStore.requestSync()
        // 앱으로 돌아올 때마다 서버 부여 프리미엄을 다시 확인한다 — DB 변경이 재설치 없이 반영된다
        if (::premiumStore.isInitialized) {
            lifecycleScope.launch { premiumStore.refreshServerEntitlement(authStore) }
        }
    }

    /**
     * 현재 계정 기준으로 이용권·기록 보관을 맞춘다. 순서가 중요하다 —
     * 서버 부여 이용권을 먼저 알아야 보호자 권한(구매 근거)을 켤 수 있고,
     * 권한이 켜진 뒤에야 귀속 → 서버 기록 복원 → 업로드가 통과한다.
     */
    private suspend fun syncAccount(auth: AuthStore, premium: PremiumStore, sync: SyncStore) {
        // 운영자가 서버 DB 에서 부여한 프리미엄을 반영한다 (실패하면 마지막 값 유지)
        premium.refreshServerEntitlement(auth)
        // 이용권을 가진 영구 계정이면 보호자 권한을 켜고 쌓인 기록을 올린다.
        // 검증 전이라면 요청을 보내지 않고 큐에 쌓아 둔다.
        if (premium.isPremium) sync.enableGuardianSync(auth, premium.lastPurchaseToken)
        else sync.flush(auth)
    }

    // 앱 화면이 보이는지 — 메시징 서비스가 광고를 조용히 둘지 정할 때 읽는다.
    // 백그라운드에서 5분 이상 떠났다 돌아오면 열려 있던 보호자 구역을 다시 잠근다(GuardianFlow.RELOCK_AFTER_AWAY_SECONDS).
    override fun onStart() {
        super.onStart()
        RemotePush.appInForeground = true
        backgroundedAtMs?.let { since ->
            backgroundedAtMs = null
            val awaySeconds = DevProps.get("debug.gugu.away_seconds")?.toIntOrNull()?.coerceAtLeast(0)
                ?: ((SystemClock.elapsedRealtime() - since) / 1000L).toInt().coerceAtLeast(0)
            if (::router.isInitialized) router.onAppResumed(awaySeconds)
        }
    }

    override fun onStop() {
        RemotePush.appInForeground = false
        backgroundedAtMs = SystemClock.elapsedRealtime()
        super.onStop()
    }

    // singleTop — 앱이 떠 있을 때 알림을 누르면 새 화면 대신 여기로 온다
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePushIntent(intent)
    }

    /** 알림 data `link` → 이동 대상. 허용 목록 밖이면 홈. 온보딩 전·진행 중이면 RootScreen 이 끝난 뒤 적용한다 */
    private fun handlePushIntent(intent: Intent?) {
        if (!RemotePush.isPushIntent(intent)) return
        val link = intent?.getStringExtra(RemotePush.EXTRA_LINK)
        if (!PushRoute.isKnown(link)) Log.w("Push", "허용 목록 밖 링크 — 홈으로 이동: ${link?.take(40)}")
        val route = PushRoute.parse(link)
        Log.i("Push", "알림 이동: ${route.link}")
        router.pendingRoute = route
        // 같은 인텐트가 다시 전달돼도 반복 이동하지 않게 표시를 지운다
        intent?.removeExtra(RemotePush.EXTRA_LINK)
        intent?.removeExtra(RemotePush.EXTRA_FROM_PUSH)
        intent?.removeExtra("google.message_id")
    }

    private lateinit var reminder: ReminderStore
    private lateinit var router: Router
    private lateinit var pushStore: PushStore
    private lateinit var gameStore: GameStore
    private lateinit var premiumStore: PremiumStore
    private lateinit var authStore: AuthStore
    private var backgroundedAtMs: Long? = null

    private fun getSystemProperty(key: String): String? = try {
        val cls = Class.forName("android.os.SystemProperties")
        cls.getMethod("get", String::class.java).invoke(null, key) as? String
    } catch (e: Exception) {
        null
    }
}

private const val DEBUG_GAME_STAIRS = "stairs"
private const val DEBUG_GAME_MONSTER = "monster"
private const val DEBUG_GAME_BINGO = "bingo"
private const val DEBUG_GAME_TRAIN = "train"
private const val DEBUG_GAME_WARDROBE = "wardrobe"
private val DEBUG_GAMES = listOf(DEBUG_GAME_STAIRS, DEBUG_GAME_MONSTER, DEBUG_GAME_BINGO, DEBUG_GAME_TRAIN, DEBUG_GAME_WARDROBE)

/**
 * 지금 맨 위에 보이는 화면 — 전체화면(세션·게임·옷장)이 시트·탭보다 앞선다.
 * 보호자 화면(리포트·설정·결제)은 여러 곳이 따로 띄워 여기서는 보지 않고, 결제는 paywall_view 로 따로 센다
 */
private fun analyticsScreen(onboarded: Boolean, inSession: Boolean, router: Router): AnalyticsScreen {
    if (!onboarded) return AnalyticsScreen.ONBOARDING
    if (inSession) return AnalyticsScreen.SESSION
    router.minigame?.let {
        return when (it.game) {
            Minigame.STAIRS -> AnalyticsScreen.GAME_STAIRS
            Minigame.MONSTER -> AnalyticsScreen.GAME_MONSTER
            Minigame.BINGO -> AnalyticsScreen.GAME_BINGO
            Minigame.TRAIN -> AnalyticsScreen.GAME_TRAIN
        }
    }
    if (router.wardrobeOpen) return AnalyticsScreen.WARDROBE
    if (router.tableSheet != null) return AnalyticsScreen.TABLE_STUDY
    if (router.islandSheet != null) return AnalyticsScreen.ISLAND
    return when (router.tab) {
        AppTab.HOME -> AnalyticsScreen.HOME
        AppTab.MAP -> AnalyticsScreen.MAP
        AppTab.TREASURE -> AnalyticsScreen.TREASURE
    }
}

// 앱 셸 (iOS RootView 이식) — 온보딩 게이트 + 탭 + 오버레이(세션/게임/옷장/설정/페이월).
// 시스템 뒤로가기는 가장 위에 떠 있는 화면이 먼저 받는다 (각 화면이 자기 BackHandler 를 가진다).
// debugGame: DEBUG 훅(debug.gugu.game stairs|monster|wardrobe) — 구구 계단·구구 몬스터·옷장을 온보딩 여부와 상관없이 맨 위 전체 화면으로 띄운다
@Composable
fun RootScreen(debugGame: String? = null) {
    val world = LocalWorld.current
    val game = LocalGame.current
    val session = LocalSession.current
    val premium = LocalPremium.current
    val router = LocalRouter.current
    var debugOpen by remember { mutableStateOf(debugGame) }

    // 세션·게임 진행 중에는 원격 알림을 소리·배너 없이 목록에만 둔다
    val playing = session.active != null || router.minigame != null || debugOpen != null
    LaunchedEffect(playing) { RemotePush.playing = playing }
    // 알림으로 들어온 이동 — 온보딩을 마치고 진행 중인 세션·게임·옷장이 끝난 뒤에 적용한다 (그 전에는 보관).
    // 결제·보호자 화면은 Router.guardian 흐름 안이라 알림 이동이 그대로 처리한다 (iOS RootView 대응).
    val pendingRoute = router.pendingRoute
    val routeBlocked = playing || router.wardrobeOpen
    LaunchedEffect(pendingRoute, game.state.onboarded, routeBlocked) {
        router.applyPendingRoute(
            onboarded = game.state.onboarded, playing = routeBlocked, isPremium = premium.isPremium,
        )
    }

    // 이용 통계 화면 이름 — 보이는 맨 위 화면이 바뀔 때마다 한 번 (자동 화면 수집은 껐다, iOS RootView.analyticsScreen)
    val analyticsScreen = analyticsScreen(game.state.onboarded, session.active != null, router)
    LaunchedEffect(analyticsScreen) { AppAnalytics.log(AnalyticsEvent.Screen(analyticsScreen)) }

    // 보호자 덮개(문 카드·보호자 화면·결제 화면)가 떠 있는 동안 뒤의 아이 화면·게임은 TalkBack 초점에서 숨긴다
    val guardianHolding = router.guardian as? GuardianStep.Holding
    val guardianOpen = router.guardian as? GuardianStep.Open
    val guardianOverlayActive = guardianHolding != null || guardianOpen != null
    var lastHolding by remember { mutableStateOf<GuardianDestination?>(null) }
    var lastOpen by remember { mutableStateOf<GuardianDestination?>(null) }
    if (guardianHolding != null) lastHolding = guardianHolding.destination
    if (guardianOpen != null) lastOpen = guardianOpen.destination

    Box(Modifier.fillMaxSize().background(world.paper2)) {
        if (!game.state.onboarded) {
            OnboardingScreen()
        } else {
            Box(Modifier.fillMaxSize().semantics { if (guardianOverlayActive) hideFromAccessibility() }) {
                // 세션·게임·옷장이 위에 덮인 동안 뒤의 홈·지도·보물 탭은 TalkBack·접근성 트리에서 숨긴다
                Box(Modifier.fillMaxSize().semantics { if (playing || router.wardrobeOpen) hideFromAccessibility() }) {
                    MainTabs()
                }

                // 세션 오버레이 (fullScreenCover 대응) — 게임·옷장과 같이 맨 아래 형제 층이 빈 곳 탭을 삼킨다.
                // 없으면 식 위 빈 곳을 누른 탭이 뒤의 지도로 새어 섬 시트가 열렸다
                AnimatedVisibility(
                    visible = session.active != null,
                    enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
                ) {
                    session.active?.let { active ->
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().blockTouches())
                            SessionScreen(
                                mode = active.mode, table = active.table, review = active.review,
                                onExit = { session.end() },
                            )
                        }
                    }
                }

                // 게임 오버레이 (구구 계단·구구 몬스터) — 홈 "게임" 묶음·지도 섬 시트에서. 열 때마다 id 가 달라 새 판(새 엔진)이 된다.
                // 맨 아래 형제 층이 빈 곳 탭을 삼켜 아래 메인 탭으로 새지 않게 한다(부모에 걸면 게임 버튼 클릭까지 취소된다)
                AnimatedVisibility(
                    visible = router.minigame != null,
                    enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
                ) {
                    router.minigame?.let { open ->
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().blockTouches())
                            key(open.id) {
                                when (open.game) {
                                    Minigame.STAIRS -> StairsScreen(start = open.start, onExit = router::closeMinigame)
                                    Minigame.MONSTER -> MonsterScreen(start = open.start, onExit = router::closeMinigame)
                                    Minigame.BINGO -> BingoScreen(start = open.start, onExit = router::closeMinigame)
                                    Minigame.TRAIN -> TrainScreen(start = open.start, onExit = router::closeMinigame)
                                }
                            }
                        }
                    }
                }

                // 옷장 오버레이 (구구 꾸미기) — 홈 "게임" 묶음에서. 뒤로가기는 옷장 화면이 받아 닫는다
                AnimatedVisibility(
                    visible = router.wardrobeOpen,
                    enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().blockTouches())
                        WardrobeScreen(onClose = router::closeWardrobe)
                    }
                }
            }
        }

        // DEBUG 훅(debug.gugu.game)으로 연 구구 계단·구구 몬스터·옷장 — 온보딩 전에도 뜨도록 게이트 밖, 보호자 문·결제 화면은 그 위에 뜬다
        val openGame = debugOpen
        if (openGame != null) {
            Box(Modifier.fillMaxSize().semantics { if (guardianOverlayActive) hideFromAccessibility() }) {
                when (openGame) {
                    DEBUG_GAME_STAIRS -> StairsScreen(start = MinigameStart.Default, onExit = { debugOpen = null })
                    DEBUG_GAME_MONSTER -> MonsterScreen(start = MinigameStart.Default, onExit = { debugOpen = null })
                    DEBUG_GAME_BINGO -> BingoScreen(start = MinigameStart.Default, onExit = { debugOpen = null })
                    DEBUG_GAME_TRAIN -> TrainScreen(start = MinigameStart.Default, onExit = { debugOpen = null })
                    DEBUG_GAME_WARDROBE -> WardrobeScreen(onClose = { debugOpen = null })
                    else -> error("모르는 debug.gugu.game: $openGame")
                }
            }
        }

        // 보호자 3초 문 카드 (GuardianStep.Holding) — 메인·게임·DEBUG 게임 모두 같은 루트 흐름을 쓴다
        AnimatedVisibility(
            visible = guardianHolding != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            val dest = guardianHolding?.destination ?: lastHolding
            if (dest != null) {
                GuardianGateCard(
                    destination = dest,
                    initialProgress = router.debugGateProgress ?: 0f,
                    onEvent = router::send,
                )
            }
        }

        // 보호자 화면 / 결제 화면 (GuardianStep.Open) — 닫으면 아래 게임(체험 끝 창)이나 탭으로 그대로 돌아온다
        AnimatedVisibility(
            visible = guardianOpen != null,
            enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
        ) {
            val dest = guardianOpen?.destination ?: lastOpen
            if (dest != null) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().blockTouches())
                    when (dest) {
                        GuardianDestination.Paywall -> PaywallScreen(onDismiss = { router.send(GuardianEvent.Dismiss) })
                        GuardianDestination.Report,
                        is GuardianDestination.Settings,
                        -> GuardianScreen(destination = dest, onEvent = router::send)
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabs() {
    val router = LocalRouter.current
    // 탭별 저장 상태(스크롤 위치 등)를 탭을 오가도 보존한다 — 예전에는 탭을 바꿀 때마다 맨 위로 돌아갔다
    val tabState = rememberSaveableStateHolder()

    // 홈이 아닌 탭에서 뒤로가기 → 홈으로 (안드로이드 관례). 홈에서는 앱을 나간다.
    BackHandler(enabled = router.tab != AppTab.HOME) { router.tab = AppTab.HOME }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            tabState.SaveableStateProvider(router.tab) {
                when (router.tab) {
                    AppTab.HOME -> HomeScreen()
                    AppTab.MAP -> MapScreen()
                    AppTab.TREASURE -> TreasureScreen()
                }
            }
        }
        WorldTabBar(selection = router.tab) { router.tab = it }
    }
}
