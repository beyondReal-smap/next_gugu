import SwiftUI

// 공통 UI 컴포넌트 (components/ui 이식) — 단추·칩 모양은 WorldButtons.swift(월드 단추·WorldChoiceChips), 여기는 누름 효과만

// MARK: - Button

/// whileTap scale 0.97 대응
struct PressScaleStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.6), value: configuration.isPressed)
    }
}
