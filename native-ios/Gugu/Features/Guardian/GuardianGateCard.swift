import SwiftUI

// 보호자 문 — 3초 꾹 누르기 카드 (계획서 redesign-v1 3-6, V1 shots/05-guardian-gate.png).
// 고리 진행률은 이 화면의 지역 값이고, 흐름(GuardianFlow)에는 끝났다는 사건(holdCompleted)만 보낸다.
// 화면 읽기 사용자는 두 번 탭 후 누르고 있기로 그대로 누를 수 있고, 사용자 지정 동작 "출생연도로 열기"로도 연다.

struct GuardianGateCard: View {
    let destination: GuardianDestination
    var onEvent: (GuardianEvent) -> Void

    @State private var progress: Double
    @State private var holdTask: Task<Void, Never>?
    @State private var askBirthYear = false

    /// initialProgress — 캡처용으로 누르는 중인 모습을 멈춰 둘 때만(GUGU_SCREEN=gate:62)
    init(destination: GuardianDestination, initialProgress: Double = 0, onEvent: @escaping (GuardianEvent) -> Void) {
        self.destination = destination
        self.onEvent = onEvent
        _progress = State(initialValue: initialProgress)
    }

    var body: some View {
        ZStack {
            Color(red: 20 / 255, green: 22 / 255, blue: 55 / 255).opacity(0.62)
                .ignoresSafeArea()
                .contentShape(Rectangle())
                .onTapGesture { onEvent(.dismiss) }
                .accessibilityHidden(true)
            // 큰 글꼴에서 카드가 화면보다 길면 스크롤한다(글자를 줄이지 않는다)
            ViewThatFits(in: .vertical) {
                card
                ScrollView { card.padding(.vertical, 24) }.scrollIndicators(.hidden)
            }
            .frame(maxWidth: 360)
            .padding(.horizontal, 16)
        }
        // 덮개(overlay)라 뒤의 아이 화면이 화면 읽기에 남는다 — 카드 안에서만 움직이게 막는다
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { onEvent(.dismiss) }
        .birthYearGate(isPresented: $askBirthYear) { onEvent(.birthYearPassed) }
        .onDisappear { holdTask?.cancel() }
    }

    private var card: some View {
        VStack(spacing: 14) {
            WorldArt.iconKey.image.frame(width: 64, height: 64)
            VStack(spacing: 6) {
                WordWrappedText(String(localized: "보호자 전용"))
                    .font(.suite(.heavy, 24)).foregroundStyle(Color.world.text)
                    .accessibilityAddTraits(.isHeader)
                WordWrappedText(String(localized: "아래 버튼을 3초 동안 꾹 눌러 주세요."))
                    .font(.suite(.semibold, 15)).foregroundStyle(Color.world.text2)
                WordWrappedText(destination == .paywall ? String(localized: "평생 이용권을 볼 수 있어요.") : String(localized: "리포트·설정·이용권이 열려요."))
                    .font(.suite(.semibold, 15)).foregroundStyle(Color.world.text2)
            }
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)

            holdButton.padding(.vertical, 4)

            WordWrappedText(String(localized: "결제·초기화·계정 삭제는 안에서 한 번 더 확인해요."))
                .font(.suite(.medium, 13)).foregroundStyle(Color.world.text2)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            Button {
                Haptics.impact(.light)
                onEvent(.dismiss)
            } label: {
                WordWrappedText(String(localized: "아이 화면으로 돌아가기"))
                    .font(.suite(.extrabold, 16)).foregroundStyle(Color.world.text)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 16).padding(.vertical, 12)
                    .frame(maxWidth: .infinity, minHeight: 52)
                    .background {
                        Capsule().fill(Color.world.paper2)
                        Capsule().strokeBorder(Color.world.text3.opacity(0.45), lineWidth: 2)
                    }
                    .contentShape(Capsule())
            }
            .buttonStyle(PressScaleStyle())
        }
        .padding(.horizontal, 20).padding(.top, 24).padding(.bottom, 20)
        .background(Color.world.paper, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
    }

    // MARK: - 누르기 원

    private var holdButton: some View {
        CircleFit(minDiameter: 132, padding: 18) {
            VStack(spacing: 6) {
                GameArt.image("icon_lock").resizable().scaledToFit().frame(width: 52, height: 52)
                WordWrappedText(progress > 0 ? String(localized: "꾹 누르는 중…") : String(localized: "꾹 누르기"))
                    .font(.suite(.extrabold, 15)).foregroundStyle(Color.world.text)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .background {
            ZStack {
                Circle().fill(Color.world.paper2)
                Circle().stroke(Color.world.track, lineWidth: 12).padding(6)
                Circle().trim(from: 0, to: progress)
                    .stroke(Color.world.line, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .padding(6)
            }
        }
        .contentShape(Circle())
        .gesture(
            DragGesture(minimumDistance: 0)
                .onChanged { _ in if holdTask == nil { startHold() } }
                .onEnded { _ in releaseHold() }
        )
        .accessibilityElement(children: .ignore)
        .accessibilityAddTraits(.isButton)
        .accessibilityLabel("보호자 문 열기")
        .accessibilityHint("3초 동안 길게 누르세요")
        .accessibilityAction(named: "출생연도로 열기") { askBirthYear = true }
        .accessibilityIdentifier("gate.hold")
    }

    /// 3.0초 동안 일정한 속도로 채운다. 1초·2초에 가벼운 진동, 다 차면 성공 진동 + holdCompleted
    private func startHold() {
        progress = 0
        holdTask = Task { @MainActor in
            let clock = ContinuousClock()
            let start = clock.now
            var ticks = 0
            while !Task.isCancelled {
                let elapsed = start.duration(to: clock.now)
                let seconds = Double(elapsed.components.seconds) + Double(elapsed.components.attoseconds) / 1e18
                progress = min(1, seconds / GuardianFlow.holdSeconds)
                if ticks < 2, seconds >= Double(ticks + 1) {
                    ticks += 1
                    Haptics.impact(.light)
                }
                if seconds >= GuardianFlow.holdSeconds {
                    Haptics.success()
                    holdTask = nil
                    onEvent(.holdCompleted)
                    return
                }
                try? await Task.sleep(for: .milliseconds(16))
            }
        }
    }

    /// 중간에 떼면 고리가 0.2초 동안 0으로 돌아간다
    private func releaseHold() {
        guard let task = holdTask else { return }
        task.cancel()
        holdTask = nil
        withAnimation(.linear(duration: 0.2)) { progress = 0 }
    }
}
