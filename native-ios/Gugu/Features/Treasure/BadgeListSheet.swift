import SwiftUI

// 모든 배지 — 보물 탭 배지 판 머리 줄을 누르면 뜬다(계획서 redesign-v1 3-5, 예전 프로필 업적 3열 격자를 옮김).
// 받은 것은 sun 메달, 못 받은 것은 점선 메달 + 얼마나 왔는지 가는 막대. 누르면 업적 상세(무엇을 하면 받는지).
// 이름은 잘리지 않고 감긴다. 큰 글꼴(접근성 크기)에서는 3열 대신 한 줄에 하나씩(메달 + 이름 + 막대) 놓는다.

struct BadgeListSheet: View {
    @Environment(GameStore.self) private var game
    @Environment(\.dynamicTypeSize) private var typeSize

    @State private var selected: AchievementDef?

    private static let columns = 3

    var body: some View {
        let unlocked = Set(game.state.unlockedAchievements)
        let earned = Achievements.all.filter { unlocked.contains($0.id) }.count
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text("배지")
                        .font(.suite(.heavy, 24))
                        .foregroundStyle(Color.world.text)
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityAddTraits(.isHeader)
                    Spacer(minLength: 8)
                    Text(verbatim: "\(earned) / \(Achievements.all.count)")
                        .font(.suite(.heavy, 18))
                        .foregroundStyle(Color.world.text2)
                        .monospacedDigit()
                        .accessibilityLabel(Text("배지, \(Achievements.all.count)개 중 \(earned)개"))
                }
                if typeSize.isAccessibilitySize {
                    VStack(spacing: 10) {
                        ForEach(Achievements.all) { a in badgeButton(a, on: unlocked.contains(a.id), wide: true) }
                    }
                } else {
                    let rows = TreasureView.chunked(Achievements.all, Self.columns)
                    Grid(horizontalSpacing: 10, verticalSpacing: 10) {
                        ForEach(rows.indices, id: \.self) { r in
                            GridRow {
                                ForEach(rows[r]) { a in badgeButton(a, on: unlocked.contains(a.id), wide: false) }
                                // 마지막 줄이 덜 차도 칸 폭은 같게
                                ForEach(0..<(Self.columns - rows[r].count), id: \.self) { _ in Color.clear.gridCellUnsizedAxes(.vertical) }
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 24)
            .padding(.bottom, 32)
            .readableWidth(560)
        }
        .scrollIndicators(.hidden)
        .background(Color.world.cream.ignoresSafeArea())
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(Color.world.cream)
        .sheet(item: $selected) { AchievementDetailSheet(def: $0) }
    }

    private func badgeButton(_ a: AchievementDef, on: Bool, wide: Bool) -> some View {
        let fraction = Achievements.progress(a, game.state).fraction
        return Button {
            Haptics.impact(.light)
            selected = a
        } label: {
            Group {
                if wide {
                    HStack(spacing: 14) {
                        BadgeMedal(icon: a.icon, earned: on, diameter: 52)
                        VStack(alignment: .leading, spacing: 8) {
                            name(a, alignment: .leading)
                            if !on { progressBar(fraction).frame(maxWidth: 160) }
                        }
                        Spacer(minLength: 0)
                    }
                } else {
                    VStack(spacing: 8) {
                        BadgeMedal(icon: a.icon, earned: on, diameter: 52)
                        name(a, alignment: .center)
                        // 못 받은 배지는 얼마나 왔는지 가는 막대로 — 받은 것은 같은 자리를 비워 칸 높이를 맞춘다
                        progressBar(fraction).frame(width: 44).opacity(on ? 0 : 1)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.vertical, 12).padding(.horizontal, 8)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: wide ? .leading : .top)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(Color.world.paper))
            .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.world.line.opacity(on ? 1 : 0.35), lineWidth: 2.5))
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(on ? Text("\(a.name), 달성") : Text("\(a.name), 진행 중"))
    }

    private func name(_ a: AchievementDef, alignment: TextAlignment) -> some View {
        Text(a.name)
            .font(.suite(.bold, 13))
            .foregroundStyle(Color.world.text)
            .multilineTextAlignment(alignment)
            .fixedSize(horizontal: false, vertical: true)
    }

    private func progressBar(_ fraction: Double) -> some View {
        Capsule().fill(Color.world.paper2)
            .overlay(alignment: .leading) {
                GeometryReader { geo in
                    Capsule().fill(Color.world.lav).frame(width: geo.size.width * min(max(fraction, 0), 1))
                }
            }
            .clipShape(Capsule())
            .frame(height: 5)
    }
}
