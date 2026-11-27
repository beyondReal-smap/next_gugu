import SwiftUI

// OX 퀴즈 입력 패드 (OxPad.tsx 이식) — O 는 ok, ✕ 는 섬 시트 OX 칸과 같은 빨강(#F0506E) 젤리 판 + 흰 기호·글 (spec-u14)

struct OxPad: View {
    var onAnswer: (Bool) -> Void
    /// 화면이 건 글꼴 크기 상한까지 반영된 크기 — hi/vi/id 글꼴도 상한을 지키게 suite(_:_:in:) 에 넘긴다
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        // 큰 글꼴·긴 번역이면 버튼이 128 보다 커진다 — 두 버튼은 높이를 맞춘다(계획서 3-0)
        HStack(spacing: 12) {
            // 영어권은 O/X 관습이 없어 ✓/✗ 로 보인다
            choice(isTrue: true, color: .world.ok, icon: ![AppLanguage.ko, .ja].contains(AppLanguage.current) ? "checkmark" : "circle",
                   label: String(localized: "맞아요", comment: "OX 퀴즈 버튼 — 식이 맞다"))
            choice(isTrue: false, color: Color(hex: "#F0506E"), icon: "xmark",
                   label: String(localized: "아니에요", comment: "OX 퀴즈 버튼 — 식이 틀리다"))
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    /// 고른 쪽 기호 — 한국어 O/X, 일본어 ○/×, 영어 ✓/✗
    static func mark(_ isTrue: Bool) -> String {
        switch AppLanguage.current {
        case .ko: return isTrue ? "O" : "X"
        case .ja: return isTrue ? "○" : "×"
        case .en, .hi, .vi, .id: return isTrue ? "✓" : "✗"
        }
    }

    private func choice(isTrue: Bool, color: Color, icon: String, label: String) -> some View {
        Button {
            Haptics.impact(.light)
            onAnswer(isTrue)
        } label: {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 44, weight: .heavy))
                WordWrappedText(label).font(.suite(.extrabold, 14, in: typeSize))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 8).padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 128).frame(maxHeight: .infinity)
            .worldCard(color, radius: 20)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(isTrue ? String(localized: "맞아요, 맞는 식") : String(localized: "아니에요, 틀린 식"))
        .accessibilityAddTraits(.isButton)
    }
}
