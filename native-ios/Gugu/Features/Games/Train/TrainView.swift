import SwiftUI

// 구구 기차 화면 (2.12.0) — 별 테두리 문제 판 + 옆에서 본 세 갈래 선로 장면(TrainSceneView) + 선로 띠 단추 3개.
// 구구 계단·몬스터·빙고와 같은 설계 px(1080×1920, GameViewport)·공통 시작/쉬는/결과/체험 종료 창을 쓴다.

struct TrainView: View {
    var onExit: () -> Void
    private let start: MinigameStart

    @State private var engine: TrainEngine?
    @State private var guardian: GuardianStep = .idle
    @Environment(PremiumStore.self) private var premium
    @Environment(PlayRewardsStore.self) private var rewards
    @Environment(GameOrderStore.self) private var orders
    @Environment(PrefsStore.self) private var prefs
    @Environment(GameStore.self) private var game
    @Environment(SyncStore.self) private var sync
    @Environment(AuthStore.self) private var auth
    @Environment(\.scenePhase) private var scenePhase

    static let backdrop = Color(hex: "#86CC63")

    init(start: MinigameStart = .standard, onExit: @escaping () -> Void) {
        self.start = start
        self.onExit = onExit
    }

    var body: some View {
        GeometryReader { geo in
            let insets = geo.safeAreaInsets
            let full = CGSize(width: geo.size.width + insets.leading + insets.trailing,
                              height: geo.size.height + insets.top + insets.bottom)
            let screen = GameViewport(size: full, safeArea: insets)
            let viewport = screen.fittingReferenceHeight()
            ZStack {
                Self.backdrop
                if let engine {
                    TrainPlayfield(
                        engine: engine,
                        viewport: viewport,
                        screen: screen,
                        isPremium: premium.isPremium,
                        wearing: rewards.equipped,
                        bodyItem: rewards.equippedBody,
                        onOrder: { order in
                            guard engine.phase == .ready else { return }
                            engine.setOrder(order)
                            orders.setOrder(order, for: .train)
                        },
                        onExit: exit,
                        onCallGuardian: {
                            if guardian == .idle { AppAnalytics.log(.paywallRequest(.trialEnd(.train))) }
                            send(.callGuardian)
                        }
                    )
                }
            }
            .frame(width: full.width, height: full.height)
            .ignoresSafeArea()
            .onAppear {
                if let engine {
                    engine.setViewport(viewport)
                } else {
                    let created = TrainEngine(
                        start: start,
                        order: orders.startOrder(.train, start: start),
                        topStep: prefs.maxMultiplier,
                        rewards: rewards,
                        commit: commitSession
                    )
                    created.setViewport(viewport)
                    #if DEBUG
                    created.debugAutoStart(trial: MinigameTrial.limit(isPremium: premium.isPremium))
                    #endif
                    engine = created
                }
            }
            .onChange(of: viewport) { _, next in engine?.setViewport(next) }
        }
        .background(Self.backdrop.ignoresSafeArea())
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { engine?.sceneBecameActive() } else { engine?.sceneBecameInactive() }
        }
        .onDisappear { engine?.teardown() }
        .guardianPresenter(guardian) { send($0) }
    }

    private func send(_ event: GuardianEvent) {
        guardian = GuardianFlow.reduce(guardian, event)
    }

    private func exit() {
        engine?.abandon()
        engine?.teardown()
        onExit()
    }

    private func commitSession(_ result: SessionResult) -> CommitResult {
        let commit = game.commitSession(result)
        sync.record(result)
        sync.flush(auth: auth)
        return commit
    }
}

private struct TrainPlayfield: View {
    let engine: TrainEngine
    let viewport: GameViewport
    let screen: GameViewport
    let isPremium: Bool
    let wearing: Accessory?
    var bodyItem: BodyAccessory? = nil
    let onOrder: (ProblemOrder) -> Void
    let onExit: () -> Void
    let onCallGuardian: () -> Void

    @State private var hudExtra: CGFloat = 0

    static let space = "train.playfield"

    var body: some View {
        let u = viewport.unit
        ZStack {
            TrainSceneView(engine: engine, viewport: viewport, wearing: wearing, bodyItem: bodyItem)
            laneButtons(u)
            problemSection(u)
                .offset(y: hudExtra)
            hud(u)
            if engine.pauseButtonVisible {
                PauseButton(unit: u) { engine.openPause() }
                    .position(viewport.safeTop(x: PauseLayout.buttonX, y: PauseLayout.hudRowY))
            }
            overlays(u)
            GameCommitFeedback(commit: engine.learning.commit, round: engine.round, viewport: screen)
        }
        .frame(width: viewport.size.width, height: viewport.size.height)
        .coordinateSpace(.named(Self.space))
    }

    /// 선로마다 가로 띠 단추 — 선로와 그 위 표지판을 덮는다. 표지판을 정확히 누르지 않아도 그 갈래로 간다
    private func laneButtons(_ u: CGFloat) -> some View {
        let camera = TrainCamera(viewport: viewport, cameraX: engine.cameraX)
        let current = engine.junctions[engine.junction]
        return ZStack {
            ForEach(0..<TrainSession.lanes, id: \.self) { lane in
                let band = camera.point(0, TrainTrack.laneY(lane) + TrainTrack.laneGap * 0.42)
                let sign = camera.point(TrainTrack.stationX(engine.junction), TrainTrack.laneY(lane) + 140)
                Button {
                    engine.tapLane(lane, from: sign)
                } label: {
                    Color.clear
                        .frame(width: viewport.size.width, height: CGFloat(TrainTrack.laneGap) * u)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .position(x: viewport.size.width / 2, y: band.y)
                .allowsHitTesting(engine.phase == .playing && !engine.roundOver)
                .accessibilityLabel(current.map { Text("\($0.choices[lane]) 역으로 가기") } ?? Text(verbatim: ""))
                .accessibilityIdentifier("train.lane.\(lane)")
            }
        }
    }

    private func problemSection(_ u: CGFloat) -> some View {
        ZStack {
            GameArt.image("board_star")
                .resizable()
                .scaledToFit()
                .placed(at: viewport.safeTop(x: 0, y: -320), size: viewport.px(CGSize(width: 980, height: 256)))

            Text(verbatim: engine.problemText)
                .font(.board(.extrabold, 120 * u))
                .foregroundStyle(engine.problemRevealing ? GamePalette.correct : GamePalette.text)
                .fixedSize()
                .scaleEffect(1 + 0.12 * engine.problemPulse)
                .position(viewport.safeTop(x: 0, y: -298))

            OutlinedText(text: engine.subText, font: .board(.extrabold, 52 * u),
                         color: engine.problemRevealing ? GamePalette.wrong : GamePalette.gold, width: 4 * u)
                .fixedSize()
                .position(viewport.safeTop(x: 0, y: -500))

            if engine.hintVisible {
                OutlinedText(text: String(localized: "정답 숫자 역을 눌러요!"), font: .board(.extrabold, 52 * u),
                             color: .white, width: 4 * u)
                    .opacity(0.55 + 0.45 * abs(sin(engine.time * 3)))
                    .position(viewport.safeTop(x: 0, y: -500))
            }
        }
        .allowsHitTesting(false)
    }

    private func hud(_ u: CGFloat) -> some View {
        ZStack {
            // 푼 식 줄(문제 판 아래)과 같은 자리 — 선로·표지판을 가리지 않는다
            BannerView(state: engine.banner, fontSize: 64, unit: u)
                .position(viewport.safeTop(x: 0, y: -500))
                .offset(y: hudExtra)

            if engine.timeUpVisible {
                OutlinedText(text: String(localized: "타임업!"), font: .board(.extrabold, 170 * u),
                             color: GamePalette.gold, width: 7 * u)
                    .position(viewport.safeCenter(x: 0, y: 200))
            }

            if let left = engine.trialLeft, engine.phase == .playing, !engine.roundOver {
                TrialProgressPill(left: left)
                    .position(viewport.safeBottom(x: 0, y: 100))
            }

            HudBadgeRow(viewport: viewport, left: TrainEngine.Hud.cars.x - TrainEngine.Hud.cars.width / 2,
                        spacing: TrainEngine.Hud.gap, extra: $hudExtra) {
                HudBadgeView(state: engine.carsBadge, icon: "icon_train", width: TrainEngine.Hud.cars.width, unit: u)
                HudBadgeView(state: engine.timeBadge, icon: "icon_hourglass", width: TrainEngine.Hud.time.width, unit: u)
                HudBadgeView(state: engine.reward.coins, icon: "icon_coin", width: TrainEngine.Hud.coin.width, unit: u)
                    .reportsCoinIcon(space: Self.space, unit: u) { engine.setCoinBadgeIcon($0) }
            }

            ComboBadgeView(state: engine.reward.combo, unit: u)
                .offset(y: hudExtra)
            CoinFlightView(state: engine.reward.flight, unit: u)
        }
        .allowsHitTesting(false)
    }

    @ViewBuilder
    private func overlays(_ u: CGFloat) -> some View {
        if engine.phase == .ready {
            GameStartPanel(
                title: title,
                summary: String(localized: "정답 숫자 역으로 기차를 보내 몬스터 승객을 태워요. 칸이 늘수록 기차가 빨라져요!"),
                art: "icon_train",
                isPremium: isPremium,
                order: engine.order,
                onOrder: onOrder,
                onStart: {
                    guard engine.phase == .ready else { return }
                    engine.start(trial: MinigameTrial.limit(isPremium: isPremium))
                },
                onExit: onExit
            )
        } else if let result = engine.result {
            if engine.trialFinished && !isPremium {
                TrialEndPanel(
                    correct: engine.session.cars,
                    lead: String(localized: "기차 \(engine.session.cars)칸을 이었어요! "),
                    xpEarned: result.xpEarned,
                    missionNote: result.missionNote,
                    onCallGuardian: onCallGuardian,
                    onExit: onExit
                )
            } else {
                GameResultPanel(
                    viewport: screen,
                    content: result,
                    restartArmed: engine.restartArmed,
                    onRestart: { engine.restart(trial: MinigameTrial.limit(isPremium: isPremium)) },
                    onExit: onExit
                )
            }
        }
        if engine.paused {
            PausePanelView(viewport: screen, starsThisRound: engine.session.stars,
                           onResume: { engine.resume() }, onQuit: onExit)
        }
    }

    private var title: String {
        guard let table = engine.playedTable else { return String(localized: "구구 기차") }
        return String(localized: "구구 기차 · \(table)단")
    }
}
