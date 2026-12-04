import SwiftUI

// 구구 빙고 화면 (2.11.0) — 3×3 젤리 빙고판 + 별 테두리 문제 판 + 옷 입은 구구 응원 + 빙고 줄 하이라이트.
// 구구 계단·구구 몬스터와 같은 설계 px(1080×1920, GameViewport)·공통 시작/쉬는/결과/체험 종료 창을 쓴다.

struct BingoView: View {
    var onExit: () -> Void
    private let start: MinigameStart

    @State private var engine: BingoEngine?
    @State private var guardian: GuardianStep = .idle
    @Environment(PremiumStore.self) private var premium
    @Environment(PlayRewardsStore.self) private var rewards
    @Environment(GameOrderStore.self) private var orders
    @Environment(PrefsStore.self) private var prefs
    @Environment(GameStore.self) private var game
    @Environment(SyncStore.self) private var sync
    @Environment(AuthStore.self) private var auth
    @Environment(\.scenePhase) private var scenePhase

    static let backdropTop = Color(hex: "#45307A")
    static let backdropBottom = Color(hex: "#23194A")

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
                LinearGradient(colors: [Self.backdropTop, Self.backdropBottom], startPoint: .top, endPoint: .bottom)
                if let engine {
                    BingoPlayfield(
                        engine: engine,
                        viewport: viewport,
                        screen: screen,
                        isPremium: premium.isPremium,
                        wearing: rewards.equipped,
                        bodyItem: rewards.equippedBody,
                        onOrder: { order in
                            guard engine.phase == .ready else { return }
                            engine.setOrder(order)
                            orders.setOrder(order, for: .bingo)
                        },
                        onExit: exit,
                        onCallGuardian: {
                            if guardian == .idle { AppAnalytics.log(.paywallRequest(.trialEnd(.bingo))) }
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
                    let created = BingoEngine(
                        start: start,
                        order: orders.startOrder(.bingo, start: start),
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
        .background(Self.backdropBottom.ignoresSafeArea())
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

private struct BingoPlayfield: View {
    let engine: BingoEngine
    let viewport: GameViewport
    let screen: GameViewport
    let isPremium: Bool
    let wearing: Accessory?
    var bodyItem: BodyAccessory? = nil
    let onOrder: (ProblemOrder) -> Void
    let onExit: () -> Void
    let onCallGuardian: () -> Void

    @State private var hudExtra: CGFloat = 0

    static let space = "bingo.playfield"
    private static let tileColors: [Color] = [
        "#FFD6E8", "#CDEBFF", "#D9F5C5",
        "#FFF0B3", "#E3D6FF", "#FFDDC4",
        "#C8F4EE", "#FFE1F0", "#D6E4FF",
    ].map { Color(hex: $0) }

    var body: some View {
        let u = viewport.unit
        ZStack {
            starsBackdrop(u)
            problemSection(u)
                .offset(y: hudExtra)
            bingoBoard(u)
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

    private func starsBackdrop(_ u: CGFloat) -> some View {
        ZStack {
            ForEach(0..<10, id: \.self) { i in
                let sx = CGFloat(((i * 197 + 80) % 960) - 480)
                let sy = CGFloat(((i * 313 + 120) % 1500) - 750)
                let s = CGFloat(24 + (i % 3) * 14) * u
                GameArt.image("sparkle")
                    .resizable().scaledToFit()
                    .frame(width: s, height: s)
                    .opacity(0.22 + 0.16 * abs(sin(engine.time * 1.4 + Double(i))))
                    .position(viewport.safeCenter(x: sx, y: sy))
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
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

            Text(verbatim: engine.subText)
                .font(.board(.extrabold, 48 * u))
                .foregroundStyle(engine.problemRevealing ? GamePalette.wrong : GamePalette.gold)
                .fixedSize()
                .position(viewport.safeTop(x: 0, y: -396))

            DressedGugu(pose: engine.guguPose, wearing: wearing, bodyItem: bodyItem, size: 170 * u)
                .cardBreathing(phase: 0)
                .position(viewport.safeTop(x: 390, y: -595))
                .accessibilityHidden(true)

            if engine.hintVisible {
                OutlinedText(text: String(localized: "정답 숫자를 눌러 도장을 찍어요!"), font: .board(.extrabold, 48 * u),
                             color: .white, width: 4 * u)
                    .opacity(0.55 + 0.45 * abs(sin(engine.time * 3)))
                    .position(viewport.safeTop(x: -50, y: -580))
            }
        }
        .allowsHitTesting(false)
    }

    private func bingoBoard(_ u: CGFloat) -> some View {
        let boardSide = 940 * u
        let cellSide = 276 * u
        let spacing = 22 * u
        let boardCenter = viewport.safeBottom(x: 0, y: 710)

        return ZStack {
            RoundedRectangle(cornerRadius: 48 * u, style: .continuous)
                .fill(Color.white.opacity(0.14))
                .overlay(
                    RoundedRectangle(cornerRadius: 48 * u, style: .continuous)
                        .strokeBorder(Color.white.opacity(0.28), lineWidth: 5 * u)
                )
                .frame(width: boardSide, height: boardSide)

            VStack(spacing: spacing) {
                ForEach(0..<BingoSession.gridSize, id: \.self) { row in
                    HStack(spacing: spacing) {
                        ForEach(0..<BingoSession.gridSize, id: \.self) { col in
                            let idx = row * BingoSession.gridSize + col
                            let cell = engine.session.cells[idx]
                            let look = engine.cellLook(idx)
                            bingoCellView(index: idx, cell: cell, look: look, side: cellSide, u: u)
                        }
                    }
                }
            }

            // 완성된 빙고 줄 황금빛 연결선
            winningLinesOverlay(boardSide: boardSide, cellSide: cellSide, spacing: spacing, u: u)
                .allowsHitTesting(false)
        }
        .position(boardCenter)
    }

    private func bingoCellView(index: Int, cell: BingoCell, look: BingoEngine.CellLook, side: CGFloat, u: CGFloat) -> some View {
        let tint: Color = switch look {
        case .normal: Self.tileColors[index]
        case .stamped: Color(hex: "#FFF4C2")
        case .winningLine: GamePalette.gold
        case .correctReveal: GamePalette.correct
        case .wrongReveal: GamePalette.wrong
        }
        let isPop = (engine.lastStampedIndex == index && engine.stampPop > 0)
        let popScale = isPop ? CGFloat(1 + 0.16 * sin(engine.stampPop * .pi)) : 1

        return Button {
            engine.tapCell(index)
        } label: {
            ZStack {
                GameArt.image("card_jelly")
                    .resizable()
                    .colorMultiply(tint)
                    .frame(width: side, height: side)

                if cell.stamped {
                    GameArt.image("bingo_stamp")
                        .resizable()
                        .scaledToFit()
                        .frame(width: side * 0.62, height: side * 0.62)
                        .offset(y: -side * 0.11)
                        .scaleEffect(popScale)
                    Text(verbatim: "\(cell.value)")
                        .font(.board(.extrabold, 48 * u))
                        .foregroundStyle(GamePalette.ink.opacity(0.78))
                        .offset(y: side * 0.30)
                } else {
                    Text(verbatim: "\(cell.value)")
                        .font(.board(.extrabold, cell.value >= 100 ? 96 * u : 114 * u))
                        .foregroundStyle(GamePalette.ink)
                        .offset(y: -side * 0.06)
                }
            }
            .frame(width: side, height: side)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .allowsHitTesting(!cell.stamped && !engine.roundOver && engine.phase == .playing)
        .accessibilityLabel(cell.stamped ? Text("\(cell.value), 도장 완료") : Text("빙고 칸 \(cell.value)"))
        .accessibilityIdentifier("bingo.cell.\(index)")
    }

    private func winningLinesOverlay(boardSide: CGFloat, cellSide: CGFloat, spacing: CGFloat, u: CGFloat) -> some View {
        Canvas { ctx, size in
            let step = cellSide + spacing
            let originX = (size.width - (cellSide * 3 + spacing * 2)) / 2 + cellSide / 2
            let originY = (size.height - (cellSide * 3 + spacing * 2)) / 2 + cellSide / 2
            func pt(_ idx: Int) -> CGPoint {
                CGPoint(x: originX + CGFloat(idx % 3) * step, y: originY + CGFloat(idx / 3) * step)
            }
            for lineIdx in engine.session.completedLines {
                let line = BingoSession.winningLines[lineIdx]
                var path = Path()
                path.move(to: pt(line[0]))
                path.addLine(to: pt(line[2]))
                ctx.stroke(path, with: .color(GamePalette.gold.opacity(0.75)),
                           style: StrokeStyle(lineWidth: 20 * u, lineCap: .round))
                ctx.stroke(path, with: .color(.white.opacity(0.85)),
                           style: StrokeStyle(lineWidth: 8 * u, lineCap: .round))
            }
        }
        .frame(width: boardSide, height: boardSide)
    }

    private func hud(_ u: CGFloat) -> some View {
        ZStack {
            BannerView(state: engine.banner, fontSize: 72, unit: u)
                .position(viewport.safeCenter(x: 0, y: 240))

            if engine.timeUpVisible {
                OutlinedText(text: String(localized: "타임업!"), font: .board(.extrabold, 170 * u),
                             color: GamePalette.gold, width: 7 * u)
                    .position(viewport.safeCenter(x: 0, y: 200))
            }

            if let left = engine.trialLeft, engine.phase == .playing, !engine.roundOver {
                TrialProgressPill(left: left)
                    .position(viewport.safeBottom(x: 0, y: 100))
            }

            HudBadgeRow(viewport: viewport, left: BingoEngine.Hud.lines.x - BingoEngine.Hud.lines.width / 2,
                        spacing: BingoEngine.Hud.gap, extra: $hudExtra) {
                HudBadgeView(state: engine.linesBadge, icon: "icon_bingo", width: BingoEngine.Hud.lines.width, unit: u)
                HudBadgeView(state: engine.timeBadge, icon: "icon_hourglass", width: BingoEngine.Hud.time.width, unit: u)
                HudBadgeView(state: engine.reward.coins, icon: "icon_coin", width: BingoEngine.Hud.coin.width, unit: u)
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
                summary: String(localized: "정답 숫자 칸에 도장을 찍어 가로·세로·대각선 빙고를 완성해요!"),
                art: "icon_bingo",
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
                    correct: engine.session.correctCount,
                    lead: String(localized: "빙고 \(engine.session.lines)줄을 완성했어요! "),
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
        guard let table = engine.playedTable else { return String(localized: "구구 빙고") }
        return String(localized: "구구 빙고 · \(table)단")
    }
}
