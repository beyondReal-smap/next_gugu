import SwiftUI

// 섬 시트 — 단 하나(2~19단, 또는 섞어서)를 고른 뒤 ① 배우기 ② 풀기 ③ 놀기 (계획서 redesign-v1 3-4, V1 shots/03-island-sheet.png).
// 지도 섬·홈 말풍선·알림 이동이 Router.islandSheet 로 연다. 10~19단도 지도 위 섬이라 2~9단과 같은 시트다(U16).
// 풀기 타일은 이름 대신 실제 문제 모양(MethodTile). 잠긴 타일은 이 시트 위에 잠김 카드 → 보호자 문 → 결제 화면을 띄우고(시트의 지역 흐름 값),
// 결제 화면을 닫으면 시트로 돌아온다 — iOS 는 떠 있는 시트 위에 루트 겹침이 보이지 않는다(계획서 2-2).
// 시트 높이는 섬 페이지 내용(머리 + 본문)에 맞춘다 — 고정 .large 는 5단 섬처럼 짧은 내용 아래에 빈 공간을 1/4 남겼다.
// 내용이 화면보다 길면(큰 글꼴·SE) 가장 큰 높이에서 멈추고 안에서 스크롤한다.
// ① 배우기(표 보고 외우기)는 이 시트 안에서 바꾸지 않고, 풀기처럼 이 시트가 다 내려간 뒤 새 시트(TableSheet, .large)로 띄운다(U16c, Router.openTableStudy).
// 잠김 카드·보호자 문은 맞춘 높이 그대로 위에 뜬다(가장 짧은 섞어서 시트에도 들어간다 — 높이를 바꾸면 시트가 출렁인다).

/// 섬 시트에서 고른 다음 행동 — 시트가 완전히 닫힌 뒤 지도 탭이 실행한다
/// (닫히는 도중에 전체화면을 띄우면 표시가 무시될 수 있다)
enum PracticeStart: Equatable {
    case session(GameMode, table: Int?)
    case minigame(Minigame, table: Int?)
}

struct IslandSheet: View {
    let pick: IslandPick
    var onStart: (PracticeStart) -> Void

    @Environment(GameStore.self) private var game
    @Environment(PremiumStore.self) private var premium
    @Environment(Router.self) private var router
    @Environment(\.dismiss) private var dismiss
    /// 이 시트 위의 보호자 흐름(잠김 카드 → 문 → 결제 화면) — 목적지는 늘 결제 화면
    @State private var guardian: GuardianStep = .idle
    /// 게임 타일 최소 열 폭 — 글꼴을 키우면 같이 커져서 그림 옆 게임 이름이 한두 글자씩 쪼개지기 전에 1열로 바뀐다
    @ScaledMetric(relativeTo: .body) private var gameColumnWidth: CGFloat = 150
    /// 머리 ② 단계의 제목 칸 폭 — 글꼴과 같이 커져서, 칸이 화면에 안 들어가면 ③(제목 아래 줄)으로 바뀐다
    @ScaledMetric(relativeTo: .body) private var titleColumn: CGFloat = 160
    /// 섬 페이지의 잰 높이 — 머리, 스크롤 본문(여백 포함). 다 재기 전에는 nil(.large 로 연다)
    @State private var headerHeight: CGFloat?
    @State private var bodyHeight: CGFloat?

    private var skills: [Int: TableSkill] { TableSkills.build(game.state.dayLog, today: Commit.todayStr()) }
    private var today: TodayIsland { TodayIsland.pick(mastery: game.state.tableMastery, skills: skills) }
    private func stars(_ table: Int) -> Int { game.state.tableMastery[table]?.stars ?? 0 }

    var body: some View {
        page
            .background(Color.world.paper.ignoresSafeArea())
            .presentationDetents([detent])
            .presentationDragIndicator(.visible)
            .guardianPresenter(guardian) { guardian = GuardianFlow.reduce(guardian, $0) }
            #if DEBUG
            .onAppear {
                // 캡처용(GUGU_SCREEN=locked:<모드>) — 잠김 카드를 띄운 채 연다. 처음 한 번만
                if let step = router.debugIslandGuardian {
                    router.debugIslandGuardian = nil
                    guardian = step
                }
            }
            #endif
    }

    /// 섬 페이지 내용 높이(다 재기 전에는 가장 큰 높이).
    /// 화면보다 큰 높이는 시스템이 가장 큰 높이로 자르고 본문이 스크롤한다(AchievementDetailSheet 와 같은 방식).
    /// .height 는 아래 안전 영역을 뺀 높이라(시스템이 그만큼 더 올린다) 안전 영역은 더하지 않는다 — 더하면 34pt 가 남았다
    private var detent: PresentationDetent {
        guard let headerHeight, let bodyHeight else { return .large }
        return .height((headerHeight + bodyHeight).rounded(.up))
    }

    private var page: some View {
        VStack(spacing: 0) {
            header
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { headerHeight = $0 }
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    switch pick {
                    case .table(let table): tableBody(table)
                    case .mixed: mixedBody
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 4)
                .padding(.bottom, 28)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { bodyHeight = $0 }
            }
            .scrollIndicators(.hidden)
            .scrollBounceBehavior(.basedOnSize)
        }
        .readableWidth(560)
    }

    // MARK: - 머리

    /// 머리 — 세 단계로 접는다(글자를 줄이지 않는다, 3-0).
    /// ① 한 줄: 그림 + 제목 한 줄 + 닫기 ② 제목 칸 폭을 고정해 낱말 단위로 감기게 ③ 그림·단추 줄 아래에 제목 전체 폭.
    /// ②가 없던 때 큰 글꼴에서 제목이 그림과 단추 사이 좁은 칸에 끼어 "Đả/o/bả/ng" 처럼 낱말 중간이 잘려 감겼다
    private var header: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .center, spacing: 12) {
                headerArt
                titleBlock
                Spacer(minLength: 4)
                closeButton
            }
            HStack(alignment: .center, spacing: 12) {
                headerArt
                titleBlock.frame(width: titleColumn, alignment: .leading)
                Spacer(minLength: 4)
                closeButton
            }
            VStack(alignment: .leading, spacing: 8) {
                HStack(alignment: .center, spacing: 12) {
                    headerArt
                    Spacer(minLength: 4)
                    closeButton
                }
                titleBlock
            }
        }
        .padding(.leading, 16)
        .padding(.trailing, 12)
        .padding(.top, 24)
        .padding(.bottom, 8)
    }

    private var closeButton: some View {
        roundButton("xmark", label: "닫기") { dismiss() }
    }

    private var titleBlock: some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(title)
                .font(.suite(.heavy, 26))
                .foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
            if case .table(let table) = pick {
                HStack(spacing: 2) {
                    ForEach(0..<3, id: \.self) { i in
                        GameArt.image("star").resizable().scaledToFit()
                            .frame(width: 22, height: 22)
                            .opacity(i < stars(table) ? 1 : 0.2)
                    }
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(headerLabel)
        .accessibilityAddTraits(.isHeader)
    }

    private var title: String {
        switch pick {
        case .table(let table): return String(localized: "\(table)단 섬", comment: "섬 시트 머리 — %lld 는 단")
        case .mixed: return String(localized: "섞어서")
        }
    }

    private var headerLabel: String {
        switch pick {
        case .table(let table):
            return IslandCell.joined(String(localized: "\(table)단 섬, 별 \(stars(table))개"), today: today.isTable(table))
        case .mixed:
            return IslandCell.joined(String(localized: "섞어서, 모든 단 골고루"), today: today == .mixed)
        }
    }

    @ViewBuilder
    private var headerArt: some View {
        switch pick {
        case .table(let table):
            ZStack(alignment: .top) {
                IslandCell.art(table).image
                    .frame(width: 76)
                    .padding(.top, 18)
                CircleFit(minDiameter: 40, padding: 4) {
                    Text(verbatim: "\(table)")
                        .font(.suite(.heavy, 21)).foregroundStyle(World.ink).monospacedDigit()
                        .fixedSize()
                }
                .background {
                    Circle().fill(Color.world.sun)
                    Circle().strokeBorder(Color.world.line, lineWidth: 2.5)
                }
            }
            .accessibilityHidden(true)
        case .mixed:
            GameArt.image("sky_rainbow").resizable().scaledToFit().frame(width: 76).accessibilityHidden(true)
        }
    }

    private func roundButton(_ symbol: String, label: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            Image(systemName: symbol)
                .font(.system(size: 17, weight: .black))
                .foregroundStyle(Color.world.text)
                .frame(width: 42, height: 42)
                .background(Circle().fill(Color.world.paper2))
                .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2.5))
                .frame(width: 44, height: 44)
                .contentShape(Circle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text(label))
    }

    // MARK: - 본문

    @ViewBuilder
    private func tableBody(_ table: Int) -> some View {
        let recommended = IslandPlan.recommended(table: table, stars: stars(table), skill: skill(table))
        section(1, "배우기")
        StudyTile(table: table, recommended: recommended == .tableStudy) { router.openTableStudy(table) }
        section(2, "풀기")
        methodGrid(table: table, recommended: recommended)
        section(3, "놀기")
        gameGrid(table: table)
    }

    /// 섞어서 — 배우기 없음, 풀기 6개(60초 챌린지·서바이벌은 단을 못 골라 여기에만), 놀기
    @ViewBuilder
    private var mixedBody: some View {
        section(1, "풀기")
        methodGrid(table: nil, recommended: nil)
        section(2, "놀기")
        gameGrid(table: nil)
    }

    private func skill(_ table: Int) -> TableSkill {
        guard let skill = skills[table] else { preconditionFailure("TableSkills.build 는 2~19단을 모두 만든다: \(table)") }
        return skill
    }

    private func section(_ number: Int, _ title: LocalizedStringKey) -> some View {
        HStack(spacing: 6) {
            CircleFit(minDiameter: 22, padding: 2) {
                Text(verbatim: "\(number)")
                    .font(.suite(.heavy, 12)).foregroundStyle(Color.world.paper)
                    .fixedSize()
            }
            .background(Circle().fill(Color.world.text))
            Text(title)
                .font(.suite(.heavy, 14))
                .foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.top, 8)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(title))
        .accessibilityAddTraits(.isHeader)
    }

    /// 풀기 — Modes.options(table:) 그대로(단이면 4개, 섞어서면 6개). 2열, 식이 안 들어가면 1열(식을 두 줄로 쪼개지 않는다)
    private func methodGrid(table: Int?, recommended: IslandMethod?) -> some View {
        TileGrid(maxColumns: 2, spacing: 10) {
            ForEach(Modes.options(table: table).map(\.id), id: \.self) { mode in
                let locked = PremiumConfig.isPremiumMode(mode) && !premium.isPremium
                let def = Modes.def(mode)
                MethodTile(mode: mode, sample: IslandPlan.sample(table: table),
                           recommended: recommended == .mode(mode), locked: locked,
                           best: def.scored ? (game.state.bestScores[mode] ?? 0) : 0) {
                    if locked {
                        guardian = GuardianFlow.reduce(guardian, .tapLocked(mode))
                    } else {
                        onStart(.session(mode, table: table))
                    }
                }
            }
        }
    }

    /// 놀기 — 구구 계단·구구 몬스터(그 단으로 시작). 구구 몬스터는 10단 이상이면 회색 + "9단까지"
    private func gameGrid(table: Int?) -> some View {
        TileGrid(minColumnWidth: gameColumnWidth, maxColumns: 2, spacing: 10) {
            ForEach(Minigame.allCases) { g in
                GameTile(game: g, table: table, isPremium: premium.isPremium) {
                    onStart(.minigame(g, table: table))
                }
            }
        }
    }
}
