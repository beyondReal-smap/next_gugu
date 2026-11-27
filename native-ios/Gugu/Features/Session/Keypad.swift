import SwiftUI

// 숫자 키패드 (Keypad.tsx 이식) — 키는 paper 젤리 판(테두리 2.5 + 아래 그림자 4), [확인]은 sun, [지우기]는 paper2 (spec-u14)

struct Keypad: View {
    var onInput: (Int) -> Void
    var onDelete: () -> Void
    var onSubmit: () -> Void
    var canSubmit: Bool
    /// 화면이 건 글꼴 크기 상한까지 반영된 크기 — hi/vi/id 글꼴도 상한을 지키게 suite(_:_:in:) 에 넘긴다
    @Environment(\.dynamicTypeSize) private var typeSize

    /// 키패드 폭·"확인" 의 가장 긴 낱말 폭(pt) — 낱말이 셋째 칸에 안 들면 "확인"을 아래 한 줄 전체로 내린다
    @State private var width: CGFloat = 0
    @State private var confirmWord: CGFloat = 0

    private var confirmBelow: Bool { confirmWord > (width - 2 * Self.spacing) / 3 }

    var body: some View {
        // 큰 글꼴·긴 번역("Xác nhận")이면 키가 64 보다 커진다 — 같은 줄 키는 높이를 맞추고(Grid + fixedSize·maxHeight),
        // 낱말 가운데서 끊지 않는다(계획서 3-0)
        Grid(horizontalSpacing: Self.spacing, verticalSpacing: Self.spacing) {
            ForEach(0..<3, id: \.self) { row in
                GridRow {
                    ForEach(1...3, id: \.self) { col in
                        let n = row * 3 + col
                        key { onInput(n) } content: {
                            Text("\(n)").font(.suite(.bold, 24, in: typeSize)).foregroundStyle(Color.world.text).monospacedDigit()
                        }
                    }
                }
            }
            GridRow {
                key(fill: Color.world.paper2, action: onDelete) {
                    Image(systemName: "delete.left").font(.system(size: 22, weight: .semibold)).foregroundStyle(Color.world.text)
                }
                .accessibilityLabel("지우기")
                key { onInput(0) } content: {
                    Text("0").font(.suite(.bold, 24, in: typeSize)).foregroundStyle(Color.world.text).monospacedDigit()
                }
                .gridCellColumns(confirmBelow ? 2 : 1)
                if !confirmBelow { confirmKey }
            }
            if confirmBelow {
                GridRow { confirmKey.gridCellColumns(3) }
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        // 가장 긴 낱말 폭을 재는 보이지 않는 자(WordWrappedText 는 폭 제안이 없으면 가장 긴 낱말 폭)
        .background {
            confirmLabel.fixedSize().hidden().accessibilityHidden(true)
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { confirmWord = $0 }
        }
    }

    private var confirmLabel: some View {
        WordWrappedText(String(localized: "확인")).font(.suite(.bold, 18, in: typeSize))
            .multilineTextAlignment(.center)
            .padding(.horizontal, 6)
    }

    private var confirmKey: some View {
        Button {
            Haptics.impact(.medium)
            onSubmit()
        } label: {
            // 누를 수 있으면 sun(낮·밤 같은 노랑이라 글은 늘 남색 World.ink), 숫자를 넣기 전에는 꺼진 paper2 + 흐린 글.
            // 반투명 sun 은 하늘 바탕과 섞여 탁한 황토색이 됐다
            confirmLabel.foregroundStyle(canSubmit ? World.ink : Color.world.text3)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.vertical, 8)
                .frame(maxWidth: .infinity, minHeight: Self.keyHeight).frame(maxHeight: .infinity)
                .worldCard(canSubmit ? Color.world.sun : Color.world.paper2, radius: Self.keyRadius, border: 2.5, drop: Self.keyDrop)
        }
        .buttonStyle(KeyStyle())
        .allowsHitTesting(canSubmit)
        .accessibilityHint(canSubmit ? "" : "숫자를 먼저 눌러 주세요")
    }

    private static let spacing: CGFloat = 10
    /// 키 한 줄 기본 높이(pt) — 글이 더 크면 키가 자란다
    private static let keyHeight: CGFloat = 64
    /// 젤리 키 모서리·아래 그림자(그림자는 자리를 차지하지 않는다 — 줄 간격 10 안에 든다)
    private static let keyRadius: CGFloat = 16
    private static let keyDrop: CGFloat = 4

    /// 숫자·지우기 키 — 제 높이는 예전처럼 64(숫자·기호 한 글자는 키 안에 든다). 같은 줄 "확인"이 감겨 줄이 커지면 그 높이까지 늘어난다
    @ViewBuilder
    private func key<C: View>(fill: Color = Color.world.paper, action: @escaping () -> Void, @ViewBuilder content: () -> C) -> some View {
        Button {
            // 키 하나하나 손끝으로 눌림을 느끼게 — 가벼운 탭 진동
            Haptics.impact(.light)
            action()
        } label: {
            content()
                .frame(height: Self.keyHeight)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .worldCard(fill, radius: Self.keyRadius, border: 2.5, drop: Self.keyDrop)
        }
        .buttonStyle(KeyStyle())
    }
}

private struct KeyStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.94 : 1)
            .animation(.spring(response: 0.2, dampingFraction: 0.6), value: configuration.isPressed)
    }
}
