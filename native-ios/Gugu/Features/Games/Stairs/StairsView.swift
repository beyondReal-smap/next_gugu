import SwiftUI

// 구구 계단 화면 (Unity 시험판 A 계단 점프 — StairsGame.BuildHud·PrototypeShell 화면 구성 이식)
// 무대(Canvas) 위에 위 배지 줄 [⏸]·계단·먹구름 거리·보물·별, 문제 판, 왼쪽 고도계, 알림·불꽃·코인을 얹고,
// 시작 전 패널·쉬는 창·결과 창(체험이면 체험 종료 패널)을 맨 위에 띄운다.
// 화면 아무 곳이나 닿는 순간 그 칸(왼쪽·가운데·오른쪽) 발판으로 점프 — [⏸] 위는 빼고(엔진), 창이 열리면 창이 입력을 막는다.

struct StairsView: View {
    var onExit: () -> Void
    private let start: MinigameStart

    @State private var engine: StairsEngine?
    /// 이 게임 화면 위의 보호자 흐름(체험 끝 [보호자 부르기] → 3초 문 → 결제 화면) — 목적지는 늘 결제 화면.
    /// 게임은 루트의 fullScreenCover 라 루트 겹침이 위에 보이지 않아 값을 따로 든다(계획서 redesign-v1 2-2)
    @State private var guardian: GuardianStep = .idle
    @Environment(PremiumStore.self) private var premium
    @Environment(PlayRewardsStore.self) private var rewards
    @Environment(GameOrderStore.self) private var orders
    @Environment(GameStore.self) private var game
    @Environment(SyncStore.self) private var sync
    @Environment(AuthStore.self) private var auth
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// start: 홈·섞어서 = 2~9단 무작위, 단 시트에서 고른 단(.table(n)) = n단부터
    init(start: MinigameStart = .standard, onExit: @escaping () -> Void) {
        self.start = start
        self.onExit = onExit
    }

    var body: some View {
        // 바깥 GeometryReader 는 안전 영역을 지켜야 safeAreaInsets 가 0 이 아니다 —
        // 크기는 안전 영역 + 여백으로 전체 화면을 다시 만들고, 안쪽 화면만 안전 영역 밖까지 그린다
        GeometryReader { geo in
            let insets = geo.safeAreaInsets
            let full = CGSize(width: geo.size.width + insets.leading + insets.trailing,
                              height: geo.size.height + insets.top + insets.bottom)
            let viewport = GameViewport(size: full, safeArea: insets)
            ZStack {
                if let engine {
                    StairsPlayfield(engine: engine, viewport: viewport, isPremium: premium.isPremium,
                                    onOrder: { order in
                                        // 두 손가락으로 [시작]과 같이 눌러 판이 이미 시작됐으면 무시(엔진은 시작 뒤 순서 변경을 버그로 보고 멈춘다)
                                        guard engine.phase == .ready else { return }
                                        // 엔진이 뒤의 첫 문제를 새 순서로 다시 만들고, 선택은 다음에 열 때를 위해 기억한다
                                        engine.setOrder(order)
                                        orders.setOrder(order, for: .stairs)
                                    },
                                    onExit: exit, onCallGuardian: {
                                        // 문 카드가 이미 떠 있으면(연타) 흐름이 무시하므로 세지 않는다
                                        if guardian == .idle { AppAnalytics.log(.paywallRequest(.trialEnd(.stairs))) }
                                        send(.callGuardian)
                                    })
                } else {
                    StairsSky.skyTop[0].color
                }
            }
            .frame(width: full.width, height: full.height)
            .ignoresSafeArea()
            .onAppear {
                if let engine {
                    engine.setViewport(viewport)
                } else {
                    // 엔진은 환경의 저장소가 필요해 화면이 뜰 때 만든다
                    let created = StairsEngine(start: start, order: orders.startOrder(.stairs, start: start), rewards: rewards,
                                                commit: commitSession)
                    created.setReduceMotion(reduceMotion)
                    created.setViewport(viewport)
                    #if DEBUG
                    created.debugAutoStart(trial: MinigameTrial.limit(isPremium: premium.isPremium))
                    #endif
                    engine = created
                }
            }
            .onChange(of: viewport) { _, next in engine?.setViewport(next) }
            .onChange(of: reduceMotion) { _, on in engine?.setReduceMotion(on) }
        }
        .background(StairsSky.skyTop[0].color.ignoresSafeArea())
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                engine?.sceneBecameActive()
            } else {
                engine?.sceneBecameInactive()
            }
        }
        .onDisappear { engine?.teardown() }
        // 결제 화면을 닫으면 이 게임 화면(체험 끝 창)으로 돌아온다. 구매하면 isPremium 이 바뀌어 체험 끝 창이 결과 창으로 바뀐다
        .guardianPresenter(guardian) { send($0) }
    }

    private func send(_ event: GuardianEvent) {
        guardian = GuardianFlow.reduce(guardian, event)
    }

    /// 나가기 — 판 중간이면 푼 답을 부분 기록하고 닫는다(결과·체험 끝 뒤에는 이미 기록함)
    private func exit() {
        engine?.abandon()
        engine?.teardown()
        onExit()
    }

    /// 학습 기록 — 진행도(XP·오늘 목표·틀린 문제)에 반영하고, 학습 원장에 적재해 바로 올려 본다.
    /// 보호자 검증 전이면 flush 가 요청 없이 큐에 남긴다(세션과 같음)
    private func commitSession(_ result: SessionResult) -> CommitResult {
        let commit = game.commitSession(result)
        sync.record(result)
        sync.flush(auth: auth)
        return commit
    }
}

/// 엔진이 있는 동안의 화면 — 프레임마다 엔진 상태를 그린다
private struct StairsPlayfield: View {
    let engine: StairsEngine
    let viewport: GameViewport
    let isPremium: Bool
    /// 시작 전 패널의 [순서대로]·[무작위]
    let onOrder: (ProblemOrder) -> Void
    let onExit: () -> Void
    /// 체험 끝 [보호자 부르기]
    let onCallGuardian: () -> Void
    /// 큰 글꼴로 배지 줄이 한 줄보다 늘어난 높이(pt) — 문제 판을 그만큼 내린다(HudBadgeRow)
    @State private var hudExtra: CGFloat = 0
    /// 문제 판 윗줄이 감겨 판이 늘어난 높이(pt) — 판 아래 안내·체험 알약을 그만큼 내린다
    @State private var boardGrow: CGFloat = 0

    static let space = "stairs.playfield"

    var body: some View {
        let u = viewport.unit
        ZStack {
            StairsScene(stage: engine.stage, sparkles: engine.sparkles, cloudTop: engine.session.cloud.top, time: engine.time)
            TouchDownCatcher { engine.enqueueTap($0) }
            hud(u)
            if engine.pauseButtonVisible {
                PauseButton(unit: u) { engine.openPause() }
                    .position(viewport.safeTop(x: PauseLayout.buttonX, y: PauseLayout.hudRowY))
            }
            overlays(u)
            // 학습 기록 알림(새 업적·레벨 업) — 결과·체험 종료 창 위
            GameCommitFeedback(commit: engine.learning.commit, round: engine.round, viewport: viewport)
        }
        .frame(width: viewport.size.width, height: viewport.size.height)
        .coordinateSpace(.named(Self.space))
    }

    // MARK: - 배지 줄·문제 판·고도계·알림 (입력은 받지 않음 — 아래 TouchDownCatcher 로 통과)

    private func hud(_ u: CGFloat) -> some View {
        ZStack {
            problemBoard(u)
                .offset(y: hudExtra)
            AltimeterView(state: engine.altimeter, cloudTop: engine.session.cloud.top, best: engine.bestAtStart,
                          accessory: engine.accessory, bodyAccessory: engine.bodyAccessory, viewport: viewport)
            BannerView(state: engine.banner, unit: u)
                .position(viewport.safeCenter(x: 0, y: 300))
            // 배지 줄(계단·먹구름·보물·별) — 보상(별 배지·불꽃·코인)은 판·글자 위에
            HudBadgeRow(viewport: viewport, left: StairsEngine.Hud.stairs.x - StairsEngine.Hud.stairs.width / 2,
                        spacing: StairsEngine.Hud.gap, extra: $hudExtra) {
                badge(engine.stairsBadge, icon: "icon_stairs", slot: StairsEngine.Hud.stairs)
                badge(engine.cloudBadge, icon: "icon_cloud", slot: StairsEngine.Hud.cloud, content: .bar)
                badge(engine.chestBadge, icon: "chest_closed", slot: StairsEngine.Hud.chest, iconScale: 1.2)
                badge(engine.reward.coins, icon: "icon_coin", slot: StairsEngine.Hud.coin)
                    .reportsCoinIcon(space: Self.space, unit: u) { engine.setCoinBadgeIcon($0) }
            }
            ComboBadgeView(state: engine.reward.combo, unit: u * StairsEngine.comboScale)
            CoinFlightView(state: engine.reward.flight, unit: u)
            if engine.caughtTextVisible {
                OutlinedText(text: String(localized: "잡혔어요!"), font: .board(.extrabold, 170 * u),
                             color: GamePalette.gold, width: 7 * u)
                    .position(viewport.safeCenter(x: 0, y: 200))
            }
        }
        .allowsHitTesting(false)
    }

    private func badge(_ state: HudBadgeState, icon: String, slot: (x: CGFloat, width: CGFloat),
                       content: HudBadgeView.Content = .number, iconScale: CGFloat = 1) -> some View {
        HudBadgeView(state: state, icon: icon, width: slot.width, content: content, iconScale: iconScale, unit: viewport.unit)
    }

    /// 문제 판(별 테두리 보드): 안쪽 남색 면에 단 안내와 문제를 함께 담는다. 판 아래에 첫 점프 안내.
    /// 윗줄(번역 글)이 칸보다 길면 낱말 경계에서 감기고 판이 아래로 길어진다. 문제·공개 식은 내용마다 고정 크기(StairsBoard)
    private func problemBoard(_ u: CGFloat) -> some View {
        let center = viewport.safeTop(x: 0, y: -320)
        return ZStack {
            DesignColumn(size: viewport.px(CGSize(width: StairsBoard.width, height: StairsBoard.height))) {
                WordWrappedText(engine.tableLabel)
                    .font(.board(.extrabold, StairsBoard.labelFontSize * u))
                    .foregroundStyle(GamePalette.textDim)
                    .multilineTextAlignment(.center)
                    .designSlot(y: 65 * u, width: StairsBoard.textWidth * u)
                Text(verbatim: engine.problemText)
                    .font(.board(.extrabold, (engine.problemRevealing ? StairsBoard.revealFontSize : StairsBoard.problemFontSize) * u))
                    .foregroundStyle(engine.problemRevealing ? GamePalette.correct : GamePalette.text)
                    .fixedSize()
                    .scaleEffect(1 + StairsBoard.pulse * engine.problemPulse)
                    .accessibilityLabel(Text(verbatim: engine.problemText))
                    .designSlot(y: -40 * u, width: StairsBoard.textWidth * u)
            }
            .background { StarBoardBackground(pointsPerPixel: StairsBoard.width * u / GameArt.boardPixels.width) }
            .onGeometryChange(for: CGFloat.self) { max(0, $0.size.height - StairsBoard.height * u) } action: { boardGrow = $0 }
            // 위 끝에 붙여 아래로 자란다
            .position(x: center.x, y: center.y + boardGrow / 2)
            if engine.hintVisible {
                OutlinedText(text: String(localized: "답이 적힌 발판을 눌러 점프!"), font: .board(.extrabold, 56 * u),
                             color: .white, width: 4 * u)
                    .opacity(0.55 + 0.45 * abs(sin(engine.time * 3)))
                    .position(viewport.safeTop(x: 0, y: -525))
                    .offset(y: boardGrow)
            }
            if let left = engine.trialLeft, engine.phase == .playing, !engine.roundOver {
                TrialProgressPill(left: left)
                    .position(viewport.safeTop(x: 0, y: -610))
                    .offset(y: boardGrow)
            }
        }
    }

    // MARK: - 창

    @ViewBuilder
    private func overlays(_ u: CGFloat) -> some View {
        if engine.phase == .ready {
            GameStartPanel(title: String(localized: "구구 계단"),
                           summary: String(localized: "답이 적힌 발판으로 점프해 먹구름보다 높이 올라가요!"),
                           art: GameArt.GuguPose.jump.file, isPremium: isPremium,
                           order: engine.order, onOrder: onOrder,
                           onStart: {
                               // 여러 손가락·연타로 [시작]이 두 번 와도 한 번만(엔진은 두 번째 시작을 버그로 보고 멈춘다)
                               guard engine.phase == .ready else { return }
                               engine.start(trial: MinigameTrial.limit(isPremium: isPremium))
                           },
                           onExit: onExit)
        } else if let result = engine.result {
            if engine.trialFinished && !isPremium {
                // 체험 문제 수를 다 풀어 끝남 — 다시 하기 대신 [보호자 부르기](구매하면 바로 일반 결과 창으로 바뀜).
                // 그 전에 먹구름에 잡힌 판은 아래 일반 결과 창 → [다시 하기]도 같은 체험 수로 새 판
                TrialEndPanel(correct: result.mainValue, xpEarned: result.xpEarned, missionNote: result.missionNote,
                              onCallGuardian: onCallGuardian, onExit: onExit)
            } else {
                GameResultPanel(viewport: viewport, content: result, restartArmed: engine.restartArmed,
                                onRestart: { engine.restart(trial: MinigameTrial.limit(isPremium: isPremium)) },
                                onExit: onExit)
            }
        }
        if engine.paused {
            PausePanelView(viewport: viewport, starsThisRound: engine.session.stars,
                           onResume: { engine.resume() }, onQuit: onExit)
        }
    }
}

/// 계단 문제 판 설계 값(설계 px) — 판 그림 1000×300(원본 800×240), 안쪽 남색 면 945 폭에 양쪽 30 여백을 둔 글 칸 885.
/// 문제와 공개 식은 다른 내용이라 크기가 다르다: 문제 "19 × 19" 150, 공개 식 "19 × 19 = 361" 120(ja 가 가장 넓다).
/// 가장 긴 값이 글 칸에 드는지는 StairsEngineTests 가 6개 언어 글꼴로 잰다
enum StairsBoard {
    static let width: CGFloat = 1000
    static let height: CGFloat = 300
    static let textWidth: CGFloat = 885
    static let labelFontSize: CGFloat = 48
    static let problemFontSize: CGFloat = 150
    static let revealFontSize: CGFloat = 120
    /// 정답 뒤 새 문제가 통통 커지는 배율(1 + pulse)
    static let pulse: CGFloat = 0.12
}

/// 별 테두리 판(board_star 800×240, 네 귀 별) — 9분할로 세로만 늘어도 별·테두리가 찌그러지지 않게(JellyBackground 와 같은 방식)
private struct StarBoardBackground: View {
    /// 네 귀 별·금 테두리(원본 px)
    static let capInsets = EdgeInsets(top: 60, leading: 60, bottom: 60, trailing: 60)
    /// 원본 px 하나를 몇 pt 로 그릴지
    let pointsPerPixel: CGFloat

    var body: some View {
        GeometryReader { geo in
            let k = pointsPerPixel
            GameArt.image("board_star")
                .resizable(capInsets: Self.capInsets, resizingMode: .stretch)
                .frame(width: geo.size.width / k, height: geo.size.height / k)
                .scaleEffect(k, anchor: .topLeading)
        }
        .accessibilityHidden(true)
    }
}
