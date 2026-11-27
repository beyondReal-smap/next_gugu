import SwiftUI

// 업적 상세 — 무엇을 하면 얻는지, 지금 어디까지 왔는지 보여 준다.
// 잠긴 업적도 목표가 보여야 아이가 다음 목표로 삼을 수 있다.
// 보물 탭 메달·배지 목록에서 연다. 시트 높이는 내용 높이를 따른다 — 고정 330 은 큰 글꼴·긴 설명에서 아래가 잘렸다.
// 모양은 섬 시트와 같은 paper 바탕 + 보물 탭과 같은 메달(BadgeMedal), 진행 막대는 track 바탕 + ok 채움(계획서 redesign-v1 3-0, spec-u14).

struct AchievementDetailSheet: View {
    let def: AchievementDef
    @Environment(GameStore.self) private var game
    /// 내용 높이(처음 값은 예전 고정 높이) — 화면보다 크면 시트가 가장 크게 열리고 안에서 스크롤한다
    @State private var contentHeight: CGFloat = 330

    var body: some View {
        let unlocked = game.state.unlockedAchievements.contains(def.id)
        let progress = Achievements.progress(def, game.state)
        ScrollView {
            VStack(spacing: 18) {
                BadgeMedal(icon: def.icon, earned: unlocked, diameter: 72)
                VStack(spacing: 6) {
                    Text(def.name).font(.suite(.extrabold, 22)).foregroundStyle(Color.world.text)
                    Text(def.description).font(.suite(.medium, 15)).foregroundStyle(Color.world.text2)
                        .multilineTextAlignment(.center)
                }
                if unlocked {
                    // 완료 표시 — 젤리 알약 + ok 기호(기호와 글을 같이 둔다)
                    WorldChip(text: String(localized: "달성했어요!")) {
                        Image(systemName: "checkmark.seal.fill")
                            .font(.system(size: 18, weight: .heavy))
                            .foregroundStyle(Color.world.ok)
                            .accessibilityHidden(true)
                    }
                    .fixedSize(horizontal: false, vertical: true)
                } else {
                    VStack(spacing: 8) {
                        GeometryReader { geo in
                            ZStack(alignment: .leading) {
                                Capsule().fill(Color.world.track)
                                Capsule().fill(Color.world.ok)
                                    .frame(width: geo.size.width * CGFloat(progress.fraction))
                            }
                        }
                        .frame(height: 10)
                        Text("\(progress.current) / \(progress.target)")
                            .font(.suite(.bold, 14)).foregroundStyle(Color.world.text2).monospacedDigit()
                    }
                    .padding(.horizontal, 12)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("진행도 \(progress.target) 중 \(progress.current)")
                }
            }
            .padding(.horizontal, 28)
            .padding(.vertical, 32)
            .frame(maxWidth: .infinity)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { contentHeight = $0 }
        }
        .scrollBounceBehavior(.basedOnSize)
        .presentationDetents([.height(contentHeight)])
        .presentationDragIndicator(.visible)
        .presentationBackground(Color.world.paper)
    }
}
