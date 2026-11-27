import SwiftUI

// 홈 미션 판 (계획서 redesign-v1 3-2, V1 shots/01-home.png) — "오늘의 미션" + "1 / 3", 미션 구슬 3개 + 보물상자, 점선, 이번 주 도장 7칸.
// 구슬 = 게임 그림 + ok 진행 고리 + 아래 "3 / 5", 다 하면 초록 ✓, 아니면 sun ▶. 누르면 그 미션의 게임을 시작한다(다 한 미션도).
// 보물상자는 준비됐을 때만 단추 — 기존 openChest + 꽃가루 + 소리 + 진동. 연 코인은 머리 줄 코인 칩에 바로 더해진다.
// 진행도·상자·도장 규칙은 PlayRewardsStore(DailyMissions) 가 정하고, 이 판은 HomeYard 값을 그린다.
// 같은 줄 높이(3-0): 구슬 줄은 가장 큰 칸의 높이를 같이 쓰고, 한 줄에 안 들어가면(큰 글꼴) 2칸씩 두 줄로 바꾼다.

struct DailyMissionsCard: View {
    let yard: HomeYard
    /// 구슬을 누름 — 그 게임 시작
    let onOrb: (Minigame) -> Void

    @Environment(PlayRewardsStore.self) private var playRewards
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var confetti = 0
    /// 준비된 상자가 통통 튀는 위상(0 ↔ 1 반복)
    @State private var bouncing = false
    /// 상자가 열리는 순간 커졌다 돌아오는 크기
    @State private var chestScale: CGFloat = 1

    /// 구슬 고리 지름 — 그림이라 고정한다(글은 아래 줄이 받는다)
    static let ringSize: CGFloat = 64

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            header
            ViewThatFits(in: .horizontal) {
                trailRow
                trailGrid
            }
            DashedLine().stroke(Color.world.track, style: StrokeStyle(lineWidth: 2, dash: [5, 4]))
                .frame(height: 2)
                .accessibilityHidden(true)
            weekStamps
        }
        .padding(.horizontal, 14).padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .worldCard()
        .overlay(ConfettiView(trigger: confetti))
        .onChange(of: yard.chest == .ready && !reduceMotion, initial: true) { _, bounce in
            bouncing = bounce
        }
    }

    // MARK: - 머리

    private var header: some View {
        // 제목의 가장 긴 낱말이 "1 / 3" 옆에 안 들어가면(ja "ミッション" AX5) 숫자를 제목 아래 줄로 내린다 —
        // 낱말 안에서 끊지 않는다(3-0 ③ 배치 바꾸기)
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                headerTitle
                Spacer(minLength: 8)
                headerCount
            }
            VStack(alignment: .leading, spacing: 2) {
                headerTitle
                headerCount
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("오늘의 미션, \(yard.orbs.count)개 중 \(yard.doneCount)개 완료"))
        .accessibilityAddTraits(.isHeader)
    }

    private var headerTitle: some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            GameArt.image("flag").resizable().scaledToFit()
                .frame(width: 22, height: 22)
                .alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + 5 }
            WordWrappedText(String(localized: "오늘의 미션"))
                .font(.suite(.heavy, 16))
                .foregroundStyle(Color.world.text)
        }
    }

    private var headerCount: some View {
        Text(verbatim: "\(yard.doneCount) / \(yard.orbs.count)")
            .font(.suite(.heavy, 14))
            .foregroundStyle(Color.world.text2)
            .monospacedDigit()
            .fixedSize()
    }

    // MARK: - 구슬 줄

    /// 한 줄: 구슬 3개 + 상자, 고리 가운데 높이에 점선 길
    private var trailRow: some View {
        HStack(alignment: .top, spacing: 4) {
            ForEach(Array(yard.orbs.enumerated()), id: \.offset) { _, orb in
                orbButton(orb).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            }
            chest.frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        }
        .fixedSize(horizontal: false, vertical: true)
        .background(alignment: .top) {
            DashedLine().stroke(Color.world.track, style: StrokeStyle(lineWidth: 5, lineCap: .round, dash: [0.1, 9]))
                .frame(height: 5)
                .padding(.horizontal, 30)
                .offset(y: Self.ringSize / 2 - 2.5)
                .accessibilityHidden(true)
        }
    }

    /// 두 줄 이상: 2칸씩(그래도 안 들어가면 1칸씩), 마지막 칸이 상자 — 줄마다 높이를 맞춘다(TileGrid)
    private var trailGrid: some View {
        TileGrid(maxColumns: 2, spacing: 12) {
            ForEach(Array(yard.orbs.enumerated()), id: \.offset) { _, orb in
                orbButton(orb).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            }
            chest.frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        }
    }

    private func orbButton(_ orb: HomeYard.Orb) -> some View {
        Button {
            Haptics.impact(.light)
            onOrb(orb.game)
        } label: {
            VStack(spacing: 4) {
                ring(orb)
                Text(verbatim: "\(orb.progress) / \(orb.mission.target)")
                    .font(.suite(.heavy, 14))
                    .foregroundStyle(orb.done ? Color.world.ok : Color.world.text)
                    .monospacedDigit()
                    .fixedSize()
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text(orb.mission.title))
        .accessibilityValue(Text(verbatim: "\(orb.progress) / \(orb.mission.target)"))
        .accessibilityHint(Text("눌러서 \(orb.game.title) 시작", comment: "홈 미션 구슬 도움말 — %@ = 게임 이름"))
        .accessibilityIdentifier("home.orb.\(orb.mission.kind)")
    }

    /// 그림 원 + ok 진행 고리 + 오른쪽 아래 딱지(완료 ✓ / 아직 ▶)
    private func ring(_ orb: HomeYard.Orb) -> some View {
        let size = Self.ringSize
        let fraction = CGFloat(orb.progress) / CGFloat(orb.mission.target)
        return ZStack {
            Circle().fill(Color.world.track)
            Circle().trim(from: 0, to: fraction)
                .stroke(Color.world.ok, style: StrokeStyle(lineWidth: 6, lineCap: .butt))
                .rotationEffect(.degrees(-90))
                .padding(3)
            Circle().fill(orbBackground(orb.mission.kind)).padding(6)
            orbArt(orb.mission.kind)
                .frame(width: 38, height: 38)
            Circle().strokeBorder(Color.world.line, lineWidth: 2.5)
        }
        .frame(width: size, height: size)
        .overlay(alignment: .bottomTrailing) {
            Group {
                if orb.done {
                    ZStack {
                        Circle().fill(Color.world.ok)
                        Circle().strokeBorder(Color.world.line, lineWidth: 2)
                        Image(systemName: "checkmark").font(.system(size: 11, weight: .black)).foregroundStyle(.white)
                    }
                    .frame(width: 24, height: 24)
                } else {
                    GoCircle(size: 24)
                }
            }
            .offset(x: 4, y: 2)
        }
        .accessibilityHidden(true)
    }

    private func orbBackground(_ kind: MissionKind) -> Color {
        switch kind {
        case .stairsSteps: return Color(hex: "#DDF1FF")
        case .monstersDefeated: return Color(hex: "#DDF7E7")
        case .bestStreak: return Color(hex: "#FFE5DC")
        case .starsEarned: return Color(hex: "#FFF3C4")
        }
    }

    @ViewBuilder
    private func orbArt(_ kind: MissionKind) -> some View {
        switch kind {
        case .stairsSteps: GameArt.image("icon_stairs").resizable().scaledToFit()
        case .monstersDefeated: GameArt.image(GameArt.monsterFile(.green)).resizable().scaledToFit()
        case .bestStreak: GameArt.image("combo_flame").resizable().scaledToFit()
        case .starsEarned: GameArt.image("icon_coin").resizable().scaledToFit()
        }
    }

    // MARK: - 보물상자

    @ViewBuilder
    private var chest: some View {
        if yard.chest == .ready {
            Button(action: openChest) { chestLabel }
                .buttonStyle(PressScaleStyle())
                .accessibilityLabel(Text("보물상자 열기!"))
                .accessibilityIdentifier("home.chest")
        } else {
            chestLabel
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(yard.chest == .opened ? Text("내일 새 미션이 와요!") : Text("미션 3개를 다 하면 보물상자가 열려요"))
                .accessibilityIdentifier("home.chest")
        }
    }

    private var chestLabel: some View {
        VStack(spacing: 0) {
            GameArt.image(yard.chest == .opened ? "chest_open" : "chest_closed")
                .resizable().scaledToFit()
                .frame(width: 62, height: 58)
                .scaleEffect(chestScale)
                .offset(y: bouncing ? -6 : 0)
                .animation(bouncing ? .easeInOut(duration: 0.42).repeatForever(autoreverses: true) : .default, value: bouncing)
                .frame(height: Self.ringSize)
            HStack(spacing: 2) {
                Text(verbatim: "+\(DailyMissionPlan.chestStars)")
                    .font(.suite(.heavy, 13))
                    .foregroundStyle(Color.world.text)
                    .monospacedDigit()
                    .fixedSize()
                GameArt.image("icon_coin").resizable().scaledToFit().frame(width: 16, height: 16)
            }
            .opacity(yard.chest == .opened ? 0.45 : 1)
        }
        .contentShape(Rectangle())
    }

    /// 단추는 상자가 준비됐을 때만 보이지만, 연타로 두 번째 탭이 화면이 바뀌기 전에 오면 무시한다
    private func openChest() {
        guard playRewards.missionBoard(now: Date()).chestReady else { return }
        do {
            try playRewards.openChest()
        } catch {
            // 바로 위에서 준비된 상자만 통과시켰으므로 여기 오면 규칙 버그
            preconditionFailure("화면이 막았어야 하는 보물상자 열기: \(error)")
        }
        Sound.shared.complete()
        Haptics.success()
        confetti += 1
        if reduceMotion { return }
        chestScale = 1.35
        withAnimation(.spring(response: 0.45, dampingFraction: 0.45)) { chestScale = 1 }
    }

    // MARK: - 이번 주 도장 — 월~일, 상자를 연 날은 분홍 ✓, 오늘은 line 테두리

    private var weekStamps: some View {
        ViewThatFits(in: .horizontal) {
            // 판 안쪽 폭 330(390pt 기기)에 제목 84 + 도장 7칸(30 + 간격 4)이 들어간다 — 긴 제목(vi)은 84 안에서 두 줄로 감긴다(V1)
            HStack(spacing: 6) {
                weekTitle.frame(maxWidth: 84, alignment: .leading)
                Spacer(minLength: 0)
                HStack(spacing: 4) { dayCircles }
            }
            VStack(alignment: .leading, spacing: 8) {
                weekTitle
                FlowRow(spacing: 6) { dayCircles }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("이번 주 도장"))
        .accessibilityValue(Text(yard.week.filter(\.stamped).map { WeeklyReport.weekdayName($0.date) }.joined(separator: ", ")))
    }

    private var weekTitle: some View {
        Text("이번 주 도장")
            .font(.suite(.extrabold, 12))
            .foregroundStyle(Color.world.text2)
            .fixedSize(horizontal: false, vertical: true)
    }

    private var dayCircles: some View {
        ForEach(yard.week, id: \.date) { day in
            CircleFit(minDiameter: 30, padding: 3) {
                Group {
                    if day.stamped {
                        Image(systemName: "checkmark").font(.system(size: 14, weight: .black)).foregroundStyle(.white)
                    } else {
                        Text(WeeklyReport.weekdayLabel(day.date))
                            .font(.suite(day.isToday ? .heavy : .extrabold, 11.5))
                            .foregroundStyle(day.isToday ? Color.world.text : Color.world.text3)
                    }
                }
                .fixedSize()
            }
            .background {
                Circle().fill(day.stamped ? Color.world.pink : Color.world.paper2)
                Circle().strokeBorder(day.stamped || day.isToday ? Color.world.line : Color.world.track,
                                      lineWidth: day.isToday ? 2.5 : 2)
            }
        }
    }
}

/// 가로 한 줄(가운데) — 점선 길·구분선
private struct DashedLine: Shape {
    func path(in rect: CGRect) -> Path {
        Path { p in
            p.move(to: CGPoint(x: rect.minX, y: rect.midY))
            p.addLine(to: CGPoint(x: rect.maxX, y: rect.midY))
        }
    }
}
