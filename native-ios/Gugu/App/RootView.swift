import SwiftUI

// 앱 셸 (AppShell.tsx 이식) — 온보딩 게이트 + 탭 틀(Features/Shell/MainTabView) + 보호자 흐름(결제 화면 포함)·세션/게임/옷장 오버레이

struct RootView: View {
    @State private var game = GameStore()
    @State private var session = SessionStore()
    @State private var premium = PremiumStore()
    @State private var theme = ThemeStore()
    @State private var router = Router()
    @State private var auth = AuthStore()
    @State private var sync = SyncStore()
    @State private var reminder = ReminderStore()
    @State private var prefs = PrefsStore()
    @State private var push = PushStore()
    @State private var playRewards = PlayRewardsStore()
    @State private var gameOrders = GameOrderStore()
    #if DEBUG
    /// DEBUG 전용 — SIMCTL_CHILD_GUGU_GAME=stairs|monster|wardrobe 이면 앱 시작 때 구구 계단·구구 몬스터·옷장을
    /// 전체 화면으로 바로 띄운다(온보딩 전이어도). stairs:N·monster:N 은 단 시트에서 N단을 고른 것처럼(넘침 캡처 — 19단 문제)
    @State private var debugGame: String? = RootView.debugGameFromEnvironment()

    private static func debugGameFromEnvironment() -> String? {
        guard let name = ProcessInfo.processInfo.environment["GUGU_GAME"] else { return nil }
        let parts = name.split(separator: ":").map(String.init)
        let valid = ["stairs", "monster", "bingo", "train", "wardrobe"].contains(parts[0])
            && (parts.count == 1 || (parts.count == 2 && parts[0] != "wardrobe" && Int(parts[1]) != nil))
        precondition(valid, "GUGU_GAME 은 stairs·monster·bingo·train·wardrobe·<game>:N 만 지원: \(name)")
        return name
    }

    private static func debugStart(_ name: String) -> MinigameStart {
        name.split(separator: ":").dropFirst().first.map { .table(Int($0)!) } ?? .standard
    }
    #endif
    /// AppDelegate 가 남긴 알림 탭·토큰 갱신 (GuguApp 이 주입)
    @Environment(PushEvents.self) private var pushEvents
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        content
            .environment(game)
            .environment(session)
            .environment(premium)
            .environment(theme)
            .environment(router)
            .environment(auth)
            .environment(sync)
            .environment(reminder)
            .environment(prefs)
            .environment(push)
            .environment(playRewards)
            .environment(gameOrders)
            .preferredColorScheme(theme.colorScheme)
            // 시스템 부품(알림창 단추·입력 커서·탐색 막대 뒤로 단추)의 강조색 — 옛 보라 대신 월드 글색(낮 남색·밤 흰색)
            .tint(Color.world.text)
            // 첫 실행 시 조용히 익명 계정을 만든다 — 화면을 막지 않고 실패해도 앱은 그대로 동작
            .task {
                // 로그인한 계정의 서버 기록(문제별 통계)은 약한 문제로 반영한다
                sync.onServerRestore = { facts in game.mergeRestoredWrongPool(facts) }
                await auth.start()
                await syncAccount()
                // 원격 알림을 켜 둔 기기만 토큰·토픽·서버 등록을 맞춘다 (모두 꺼져 있으면 Firebase 를 건드리지 않는다)
                await push.sync(pushContext)
            }
            // 구매/복원 직후에도 권한을 켠다
            .onChange(of: premium.isPremium) { _, isPremium in
                guard isPremium else { return }
                Task { await sync.enableGuardianSync(auth: auth) }
            }
            // 계정이 바뀌면(이메일 연결·로그인·로그아웃·계정 삭제 후 새 익명 계정) 그 계정 기준으로 다시 맞춘다.
            // 구매가 이미 있던 사용자는 isPremium 이 처음부터 true 라 위 onChange 가 발동하지 않으므로 여기서도 권한을 켠다.
            .onChange(of: accountKey) { _, _ in
                Task { await syncAccount() }
            }
            // 학습 알림 재예약 — 앱 시작, 앱으로 돌아올 때(날짜가 바뀌었을 수 있다),
            // 학습해서 오늘 진척이 바뀔 때. 오늘 목표를 채웠다면 이때 오늘 알림이 빠진다.
            .task { await reminder.reschedule(state: game.state) }
            .onChange(of: scenePhase) { _, phase in
                // 보호자 흐름의 5분 재잠금은 흐름 값을 든 곳마다 GuardianPresenter 가 맡는다
                guard phase == .active else { return }
                Task { await reminder.reschedule(state: game.state) }
                // 앱으로 돌아올 때마다 서버 부여 프리미엄을 다시 확인한다 — DB 변경이 재설치 없이 반영된다
                Task { await premium.refreshServerEntitlement(auth: auth) }
                // 복귀 — 토픽 차이·하루 1회 재등록·대기 중인 광고 거부를 다시 맞춘다
                Task { await push.sync(pushContext) }
            }
            // 계정(로그인·로그아웃·삭제 후 새 익명)·기록 보관 자격·학습 알림·FCM 토큰이 바뀌면 새 값으로 다시 등록한다
            .onChange(of: pushSyncKey) { _, _ in
                Task { await push.sync(pushContext) }
            }
            // 알림 표시 정책용 — 진행 중이면 공지를 배너 없이 목록에만 둔다
            .onChange(of: isImmersive, initial: true) { _, immersive in
                pushEvents.isImmersive = immersive
            }
            // 알림 탭 → 보관 → 온보딩·진행 중 화면이 끝나면 적용
            .onChange(of: pushEvents.tappedRoute, initial: true) { _, route in
                guard let route else { return }
                router.pendingRoute = route
                pushEvents.tappedRoute = nil
            }
            .onChange(of: canApplyRoute, initial: true) { _, ready in
                if ready { applyPendingRoute() }
            }
            .onChange(of: game.state.dailyCorrect) { _, _ in
                Task { await reminder.reschedule(state: game.state) }
            }
            // 이용 통계 화면 이름 — 보이는 맨 위 화면이 바뀔 때마다 한 번 (자동 화면 수집은 껐다)
            .onChange(of: analyticsScreen, initial: true) { _, screen in
                AppAnalytics.log(.screen(screen))
            }
    }

    /// 지금 맨 위에 보이는 화면 — 전체화면(세션·게임·옷장)이 시트·탭보다 앞선다.
    /// 보호자 화면(리포트·설정·결제)은 여러 곳이 따로 띄워 여기서는 보지 않고, 결제는 paywall_view 로 따로 센다
    private var analyticsScreen: AnalyticsScreen {
        if !game.state.onboarded { return .onboarding }
        if session.active != nil { return .session }
        if let launch = router.minigame {
            switch launch.game {
            case .stairs: return .gameStairs
            case .monster: return .gameMonster
            case .bingo: return .gameBingo
            case .train: return .gameTrain
            }
        }
        if router.wardrobeOpen { return .wardrobe }
        switch router.mapSheet {
        case .table: return .tableStudy
        case .island: return .island
        case nil: break
        }
        switch router.tab {
        case .home: return .home
        case .map: return .map
        case .treasure: return .treasure
        }
    }

    /// 계정 식별 — 사용자가 바뀌거나 익명이 이메일 계정이 되면 달라진다
    private var accountKey: String {
        "\(auth.userId ?? "-")|\(auth.isPermanent)"
    }

    private var pushContext: PushStore.Context {
        .current(auth: auth, premium: premium, reminder: reminder)
    }

    private var pushSyncKey: String {
        "\(accountKey)|\(PushStore.guardianEligible(auth: auth, premium: premium))|\(reminder.settings.enabled)|\(pushEvents.tokenRevision)"
    }

    /// 세션·게임 진행 중 — 알림 이동을 미루고, 포그라운드 공지는 목록에만 둔다
    private var isImmersive: Bool {
        session.active != nil || router.minigame != nil
    }

    /// 보관한 알림 이동을 지금 적용해도 되는지 — 온보딩 전·진행 중·옷장이 떠 있으면 기다린다
    /// (옷장은 놀이 중이 아니라 알림 배너는 그대로 보이지만, 전체화면 뒤에서 탭이 바뀌거나 결제 시트가 무시되지 않게 닫힐 때까지 미룬다).
    /// 결제 화면은 보호자 흐름 안(open(.paywall))이라 기다리지 않는다 — 열린 채 알림이 오면 흐름 표대로 그 보호자 화면으로 바뀐다(GuardianFlow)
    private var canApplyRoute: Bool {
        router.pendingRoute != nil && game.state.onboarded && !isImmersive && !router.wardrobeOpen
    }

    /// 보관한 알림 이동을 적용한다 — 갈 곳은 Router.follow(NavTarget, 계획서 redesign-v1 2-9)가 정한다
    private func applyPendingRoute() {
        guard let route = router.pendingRoute else { return }
        router.pendingRoute = nil
        print("[Push] 알림 이동:", route.rawValue)
        router.follow(route, isPremium: premium.isPremium)
    }

    /// 현재 계정 기준으로 이용권·기록 보관을 맞춘다. 순서가 중요하다 —
    /// 서버 부여 이용권을 먼저 알아야 보호자 권한(구매 근거)을 켤 수 있고,
    /// 권한이 켜진 뒤에야 귀속 → 서버 기록 복원 → 업로드가 통과한다.
    private func syncAccount() async {
        // 운영자가 서버 DB 에서 부여한 프리미엄을 반영한다 (실패하면 마지막 값 유지)
        await premium.refreshServerEntitlement(auth: auth)
        // 이용권을 가진 영구 계정이면 보호자 권한을 켜고 쌓인 기록을 올린다.
        // 검증 전이라면 요청을 보내지 않고 큐에 쌓아 둔다.
        if premium.isPremium {
            await sync.enableGuardianSync(auth: auth)
        } else {
            sync.flush(auth: auth)
        }
    }

    @ViewBuilder
    private var content: some View {
        #if DEBUG
        if let name = debugGame {
            // 디버그 훅 게임 — 나가면 평소 화면(온보딩 또는 탭)으로
            switch name.split(separator: ":")[0] {
            case "monster": MonsterView(start: Self.debugStart(name)) { debugGame = nil }
            case "bingo": BingoView(start: Self.debugStart(name)) { debugGame = nil }
            case "train": TrainView(start: Self.debugStart(name)) { debugGame = nil }
            case "wardrobe": WardrobeView { debugGame = nil }
            default: StairsView(start: Self.debugStart(name)) { debugGame = nil }
            }
        } else {
            appContent
        }
        #else
        appContent
        #endif
    }

    @ViewBuilder
    private var appContent: some View {
        if !game.state.onboarded {
            OnboardingView()
                .transition(.opacity)
        } else {
            MainTabView()
                // 보호자 문 카드·보호자 화면·결제 화면(흐름 값 하나) — 세션·게임·옷장 전체 화면은 그 위
                .guardianPresenter(router.guardian, gateProgress: debugGateProgress) { router.send($0) }
                // 세션 오버레이
                .fullScreenCover(item: Binding(
                    get: { session.active },
                    set: { session.active = $0 }
                )) { active in
                    SessionView(mode: active.mode, table: active.table, review: active.review) {
                        session.end()
                    }
                    .id(active.id)
                }
                // 게임 오버레이 (구구 계단·구구 몬스터) — 고른 단을 엔진 시작 단으로 넘긴다
                .fullScreenCover(item: Binding(
                    get: { router.minigame },
                    set: { router.minigame = $0 }
                )) { launch in
                    minigameView(launch)
                }
                // 구구 꾸미기(옷장) 오버레이 — 홈 "게임" 묶음에서 연다
                .fullScreenCover(isPresented: Binding(
                    get: { router.wardrobeOpen },
                    set: { router.wardrobeOpen = $0 }
                )) {
                    WardrobeView { router.wardrobeOpen = false }
                }
        }
    }
}

extension RootView {
    /// 캡처용 문 카드 고리 진행률(GUGU_SCREEN=gate:62) — 출시 빌드는 늘 0
    fileprivate var debugGateProgress: Double {
        #if DEBUG
        router.debugGateProgress ?? 0
        #else
        0
        #endif
    }
}

// MARK: - 게임

extension RootView {
    @ViewBuilder
    fileprivate func minigameView(_ launch: MinigameLaunch) -> some View {
        let exit = { router.minigame = nil }
        switch launch.game {
        case .stairs: StairsView(start: launch.start, onExit: exit)
        case .monster: MonsterView(start: launch.start, onExit: exit)
        case .bingo: BingoView(start: launch.start, onExit: exit)
        case .train: TrainView(start: launch.start, onExit: exit)
        }
    }
}

#Preview {
    RootView()
        .environment(PushEvents())
}
