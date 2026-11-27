import SwiftUI

// 게임 시작 전 창 — 주인공 그림·이름·한 줄 설명·문제 순서 [순서대로]·[무작위]·무료 체험 안내·[▶ 시작]·[나가기].
// 모양은 체험 끝 창·잠김 카드와 같은 월드 창(KidWorldModal) — 홈에서 들어온 아이가 같은 세계의 창을 본다(계획서 redesign-v1 3-0).
// [▶ 시작]은 홈 게임 문의 sun 이름판과 같은 판(WorldPrimaryButton), [나가기]는 WorldSecondaryButton.

struct GameStartPanel: View {
    let title: String
    let summary: String
    /// GameArt 그림 파일 — 이름 위 주인공(구구 계단 = 점프하는 구구, 구구 몬스터 = 초록 몬스터)
    let art: String
    let isPremium: Bool
    /// 지금 고른 문제 순서 — 누르면 onOrder 로 알리고, 엔진이 뒤의 첫 문제를 새 순서로 다시 만든다
    let order: ProblemOrder
    let onOrder: (ProblemOrder) -> Void
    let onStart: () -> Void
    let onExit: () -> Void

    var body: some View {
        // 밖 누르기로 닫히지 않는다 — 나가는 길은 [나가기]뿐
        KidWorldModal(onDismiss: nil) {
            GameArt.image(art).resizable().scaledToFit()
                .frame(width: 96, height: 96)
                .accessibilityHidden(true)
            VStack(spacing: 6) {
                WordWrappedText(title)
                    .font(.suite(.heavy, 22)).foregroundStyle(Color.world.text)
                    .accessibilityAddTraits(.isHeader)
                WordWrappedText(summary)
                    .font(.suite(.bold, 15)).foregroundStyle(Color.world.text2)
            }
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)

            GameOrderPicker(order: order, onOrder: onOrder)
                .padding(.top, 4)
            if !isPremium { TrialNotice() }
            WorldPrimaryButton(title: String(localized: "시작"), large: true, action: onStart) {
                PlayTriangle()
                    .fill(World.ink)
                    .frame(width: 15, height: 20)
                    .accessibilityHidden(true)
            }
            WorldSecondaryButton(title: String(localized: "나가기"), action: onExit)
        }
    }
}

/// 문제 순서 두 단추 — 고른 쪽은 lav 젤리 판(테두리+그림자), 다른 쪽은 보조 단추와 같은 paper2 + line 테두리. 아이 손가락으로 누르기 쉽게 높이 52
struct GameOrderPicker: View {
    let order: ProblemOrder
    let onOrder: (ProblemOrder) -> Void

    var body: some View {
        // 나란히 두 칸에 가장 긴 낱말이 들어가면 가로(같은 높이), 안 들어가면(큰 글꼴) 위아래로 — 글자를 줄이지 않는다(계획서 3-0)
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 10) { options }
                .fixedSize(horizontal: false, vertical: true)
            VStack(spacing: 12) { options }
                .fixedSize(horizontal: false, vertical: true)
        }
        // 고른 판의 그림자(아래 5)가 다음 줄에 닿지 않게
        .padding(.bottom, 5)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(Text("문제 순서"))
    }

    @ViewBuilder private var options: some View {
        option(.sequential, title: String(localized: "순서대로"), symbol: "list.number", hint: "곱하는 수가 1부터 차례로 나와요")
        option(.random, title: String(localized: "무작위"), symbol: "shuffle", hint: "단과 곱하는 수가 섞여서 나와요")
    }

    private func option(_ value: ProblemOrder, title: String, symbol: String,
                        hint: LocalizedStringKey) -> some View {
        let selected = value == order
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        return Button {
            guard !selected else { return }   // 이미 고른 쪽을 다시 누르면 아무 일 없음(뒤 문제를 새로 만들지 않음)
            Haptics.selection()
            onOrder(value)
        } label: {
            HStack(spacing: 6) {
                Image(systemName: symbol)
                    .font(.system(size: 16, weight: .heavy))
                    .accessibilityHidden(true)
                WordWrappedText(title)
                    .font(.suite(.heavy, 17))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(selected ? World.ink : Color.world.text2)
            .padding(.horizontal, 8)
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity, minHeight: 52)
            .frame(maxHeight: .infinity)
            .background {
                if selected {
                    Color.clear.worldCard(Color.world.lav, radius: 18)
                } else {
                    shape.fill(Color.world.paper2)
                    shape.strokeBorder(Color.world.line, lineWidth: 2)
                }
            }
            .contentShape(shape)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityAddTraits(selected ? .isSelected : [])
        .accessibilityHint(Text(hint))
        .accessibilityIdentifier("game.order.\(value.rawValue)")
    }
}
