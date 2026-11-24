import SwiftUI

// 공통 UI 컴포넌트 (components/ui 이식)

// MARK: - Button

enum GGButtonVariant {
    case primary, surface, ghost, danger
}
enum GGButtonSize {
    case sm, md, lg
    var height: CGFloat { self == .sm ? 36 : self == .md ? 44 : 56 }
    var font: CGFloat { self == .sm ? 14 : self == .md ? 15 : 16 }
    var hPad: CGFloat { self == .sm ? 12 : self == .md ? 20 : 24 }
}

struct GGButton<Label: View>: View {
    var variant: GGButtonVariant = .primary
    var size: GGButtonSize = .md
    var action: () -> Void
    @ViewBuilder var label: () -> Label
    @Environment(\.isEnabled) private var isEnabled

    private var bg: Color {
        switch variant {
        case .primary: return .gg.accent
        case .surface: return .gg.surface2
        case .ghost: return .clear
        case .danger: return .gg.danger
        }
    }
    private var fg: Color {
        switch variant {
        case .primary: return .gg.accentFg
        case .surface: return .gg.text
        case .ghost: return .gg.textMuted
        case .danger: return .white
        }
    }

    var body: some View {
        Button(action: {
            Haptics.impact(.light)
            action()
        }) {
            HStack(spacing: 8) { label() }
                .font(.suite(.bold, size.font))
                .foregroundStyle(fg)
                .frame(maxWidth: .infinity)
                .frame(height: size.height)
                .padding(.horizontal, size.hPad)
                .background(bg, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        }
        .buttonStyle(PressScaleStyle())
        .opacity(isEnabled ? 1 : 0.4)
        .allowsHitTesting(isEnabled)
    }
}

/// whileTap scale 0.97 대응
struct PressScaleStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.6), value: configuration.isPressed)
    }
}

// MARK: - ProgressRing

struct ProgressRing<Content: View>: View {
    var value: Double            // 0~1
    var size: CGFloat = 120
    var stroke: CGFloat = 10
    var track: Color = .gg.surface2
    var bar: Color = .gg.accent
    @ViewBuilder var content: () -> Content

    var body: some View {
        ZStack {
            Circle()
                .stroke(track, lineWidth: stroke)
            Circle()
                .trim(from: 0, to: max(0, min(1, value)))
                .stroke(bar, style: StrokeStyle(lineWidth: stroke, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(.spring(response: 0.6, dampingFraction: 0.7), value: value)
            content()
        }
        .frame(width: size, height: size)
    }
}

// MARK: - Stars (마스터리 별점)

struct StarsView: View {
    var count: Int          // 0~3
    var max: Int = 3
    var size: CGFloat = 14
    var body: some View {
        HStack(spacing: 2) {
            ForEach(0..<max, id: \.self) { i in
                Image(systemName: i < count ? "star.fill" : "star")
                    .font(.system(size: size))
                    .foregroundStyle(i < count ? Color.gg.warning : Color.gg.border)
            }
        }
    }
}

// MARK: - Pill / Chip

struct Pill<Content: View>: View {
    var bg: Color
    var fg: Color
    @ViewBuilder var content: () -> Content
    var body: some View {
        HStack(spacing: 6) { content() }
            .font(.suite(.extrabold, 12))
            .foregroundStyle(fg)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(bg, in: Capsule())
    }
}

// MARK: - 모드 아이콘/틴트 (modeIcons.ts 이식)

enum ModeStyle {
    static func icon(_ mode: GameMode) -> String {
        switch mode {
        case .practice: return "book.fill"
        case .timeAttack: return "timer"
        case .challenge: return "bolt.fill"
        case .survival: return "heart.fill"
        case .missing: return "puzzlepiece.fill"
        case .truefalse: return "scalemass.fill"
        case .adventure: return "shield.lefthalf.filled"
        case .stairs: return "stairs"
        case .monster: return "pawprint.fill"
        }
    }
    static func tint(_ mode: GameMode) -> Color {
        switch mode {
        case .practice: return .gg.accent
        case .timeAttack: return .gg.sky
        case .challenge: return .gg.amber
        case .survival: return .gg.rose
        case .missing: return .gg.violet
        case .truefalse: return .gg.emerald
        case .adventure: return .gg.indigo
        case .stairs: return .gg.sky
        case .monster: return .gg.emerald
        }
    }
    /// 카드에 적는 규칙 요약 (문제 수 / 제한 시간 / 하트) — 홈 모드 카드·학습 탭 단 시트 공통
    static func meta(_ mode: GameMode) -> String {
        let m = Modes.def(mode)
        if m.kind == .timed, let limit = m.timeLimitMs { return String(localized: "\(limit / 1000)초 제한") }
        if m.kind == .lives, let lives = m.lives { return String(localized: "하트 \(lives)개") }
        return String(localized: "\(m.total)문제")
    }
}

// MARK: - ChoiceChips

/// 값 고르기 칩 — 선택된 칩만 강조한다
struct ChoiceChips<T: Hashable>: View {
    let options: [T]
    let selected: T
    let label: (T) -> String
    var onSelect: (T) -> Void
    var body: some View {
        // 한 줄에 다 놓되, 가장 긴 낱말이 칩에 안 들어가면 2열 → 1열로 바꾼다 — 낱말 중간에서 줄이 끊기지 않게(큰 글꼴 영어 "answers")
        ViewThatFits(in: .horizontal) {
            rows(columns: options.count)
            rows(columns: 2)
            rows(columns: 1)
        }
    }

    private func rows(columns: Int) -> some View {
        VStack(spacing: 0) {
            // ViewThatFits 가 열 수를 고르는 기준 — 칸마다 가장 긴 낱말 폭(보이지 않음)
            HStack(spacing: 8) {
                ForEach(0..<columns, id: \.self) { _ in longestWord }
            }
            .frame(height: 0)
            .hidden()
            VStack(spacing: 8) {
                ForEach(Array(stride(from: 0, to: options.count, by: columns)), id: \.self) { start in
                    HStack(spacing: 8) {
                        ForEach(start..<start + columns, id: \.self) { i in
                            if i < options.count {
                                chip(options[i])
                            } else {
                                Color.clear.frame(maxWidth: .infinity)
                            }
                        }
                    }
                    // 한 칩만 두 줄이 돼도 나란히 같은 높이로
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    private var longestWord: some View {
        ZStack {
            ForEach(Array(Set(options.flatMap { label($0).split(separator: " ").map(String.init) })), id: \.self) {
                Text($0).font(.suite(.extrabold, 14)).fixedSize()
            }
        }
        .padding(.horizontal, 4)
    }

    private func chip(_ option: T) -> some View {
        let on = option == selected
        return Button {
            Haptics.selection()
            onSelect(option)
        } label: {
            // 높이는 최소 44pt(터치 영역) — 영어 "20 answers" 처럼 두 줄이 되면 칩이 늘어나 글자가 잘리지 않는다.
            // 열 수는 낱말 폭으로 고르므로 칩 자체의 이상적 폭은 0(전체 문구 한 줄 폭이 판단에 끼지 않게)
            Text(label(option))
                .font(.suite(on ? .extrabold : .bold, 14))
                .foregroundStyle(on ? Color.gg.accentFg : Color.gg.text)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 4).padding(.vertical, 6)
                .frame(idealWidth: 0, maxWidth: .infinity, minHeight: 44, maxHeight: .infinity)
                .background(on ? Color.gg.accent : Color.gg.surface2,
                            in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
