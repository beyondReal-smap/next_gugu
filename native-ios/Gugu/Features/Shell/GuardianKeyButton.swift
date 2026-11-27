import SwiftUI

// 보호자 열쇠 단추 — 탭 머리 오른쪽 위(계획서 redesign-v1 3-0). 한 번 누르면 3초 문 카드가 뜬다(GuardianEvent.tapKey).
// 열쇠 그림 + "보호자", paper2 알약, 최소 높이 44. 글이 길면(큰 글꼴·긴 언어) 두 줄로 감긴다.

struct GuardianKeyButton: View {
    @Environment(Router.self) private var router

    var body: some View {
        Button {
            Haptics.impact(.light)
            router.send(.tapKey)
        } label: {
            HStack(spacing: 6) {
                WorldArt.iconKey.image.frame(width: 24, height: 24)
                Text("보호자")
                    .font(.suite(.heavy, 15))
                    .foregroundStyle(Color.world.text)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.leading, 10).padding(.trailing, 14).padding(.vertical, 6)
            // 같은 줄 높이 맞춤 — 줄에 fixedSize(vertical) 가 걸리면 옆 칩과 키를 맞춘다(높이 제안이 없으면 내용 높이)
            .frame(minHeight: 44, maxHeight: .infinity)
            .background(Color.world.paper2, in: Capsule())
            .overlay(Capsule().strokeBorder(Color.world.text3, lineWidth: 2))
            .contentShape(Capsule())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text("보호자"))
        .accessibilityHint(Text("눌러서 보호자 문 열기"))
        .accessibilityIdentifier("guardian.key")
    }
}
