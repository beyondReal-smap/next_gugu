import SwiftUI

// 보호자 흐름 값(GuardianStep) 하나를 받아 그 자리에 잠김 카드·문 카드·보호자 화면·결제 화면을 띄운다 (계획서 redesign-v1 2-2, 5-1).
// iOS 는 떠 있는 시트 위에 루트 겹침이 보이지 않아, 흐름 값을 든 곳(탭 화면·섬 시트·구구 계단·구구 몬스터 화면)마다 이 모디파이어를 단다.
// 앱 복귀 신호(resumed)도 여기서 보낸다 — 흐름 값을 든 곳마다 같은 길로 5분 뒤 다시 잠긴다(GuardianFlow.relockAfterAwaySeconds).
// 겹침 순서(아래 → 위, 계획서 3-1): 화면 → 잠김 카드(kidLocked) → 문 카드(holding) → 보호자 화면·결제 화면(open).

extension View {
    /// gateProgress — 캡처용으로 문 카드 고리를 멈춰 둘 진행률(GUGU_SCREEN=gate:62)
    func guardianPresenter(_ step: GuardianStep, gateProgress: Double = 0,
                           send: @escaping (GuardianEvent) -> Void) -> some View {
        modifier(GuardianPresenter(step: step, gateProgress: gateProgress, send: send))
    }
}

private struct GuardianPresenter: ViewModifier {
    let step: GuardianStep
    let gateProgress: Double
    let send: (GuardianEvent) -> Void
    /// 창 전체의 테마 — 앱 테마가 '기기 따라'면 곧 기기 테마다(보호자 화면에 넘긴다)
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.scenePhase) private var scenePhase
    @State private var away = GuardianAwayClock()

    /// 열린 보호자 쪽 — id 가 하나라 리포트 ↔ 설정·결제로 바뀌어도 화면을 다시 띄우지 않고 내용만 바꾼다
    private struct OpenScreen: Identifiable {
        let destination: GuardianDestination
        var id: String { "guardian" }
    }

    private var openScreen: Binding<OpenScreen?> {
        Binding(
            get: {
                guard case .open(let destination) = step else { return nil }
                return OpenScreen(destination: destination)
            },
            set: { if $0 == nil, case .open = step { send(.dismiss) } }
        )
    }

    private var lockedMode: GameMode? {
        if case .kidLocked(let mode) = step { return mode }
        return nil
    }

    private var holding: GuardianDestination? {
        if case .holding(let destination) = step { return destination }
        return nil
    }

    func body(content: Content) -> some View {
        content
            .overlay {
                if let lockedMode {
                    KidLockedCard(mode: lockedMode, onEvent: send)
                        .transition(.opacity)
                }
            }
            .animation(.easeOut(duration: 0.2), value: lockedMode)
            .overlay {
                if let holding {
                    GuardianGateCard(destination: holding, initialProgress: gateProgress, onEvent: send)
                        .transition(.opacity)
                }
            }
            .animation(.easeOut(duration: 0.2), value: holding)
            // 보호자 화면과 결제 화면은 한 덮개 안에서 바뀐다 — 덮개가 내려가는 중에 다른 시트를 올리면 무시되기 때문
            .fullScreenCover(item: openScreen) { screen in
                switch screen.destination {
                case .paywall: PaywallView()
                case .report, .settings: GuardianView(destination: screen.destination, deviceScheme: colorScheme, onEvent: send)
                }
            }
            .onChange(of: scenePhase) { _, phase in
                if phase == .background { away.wentBackground(at: .now) }
                if phase == .active, let resumed = away.becameActive(at: .now) { send(resumed) }
            }
    }
}
