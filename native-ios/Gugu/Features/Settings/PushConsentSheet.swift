import SwiftUI

// 이벤트·혜택 알림(광고) 켜기 — ① 보호자 확인(출생연도 4자리, 저장 안 함 — BirthYearGateView) → ② 수신 동의 → 서버 기록.
// 처리 결과(수신 동의 완료 알림창·실패 문구)는 시트가 닫힌 뒤 설정 화면이 보여 준다.
// 문구는 명세 고정(Android 와 글자 단위로 같다) — PushCopy. 모양은 월드 스타일(spec-u15) — paper2 바탕, [동의]는 sun 주 단추.

struct PushConsentSheet: View {
    /// 서버에 동의를 기록한다 (PushStore.grantMarketing)
    var grant: () async -> PushStore.ConsentOutcome
    /// 끝 — nil 이면 사용자가 취소했다
    var onFinish: (PushStore.ConsentOutcome?) -> Void

    private enum Step { case gate, consent }

    @State private var step: Step = .gate
    @State private var working = false

    var body: some View {
        // 가장 큰 글꼴(AX5)에서는 동의 글·단추가 시트 높이보다 길다 — 고정 판이면 제목 위가 잘리고 [취소]·[동의하고 켜기]가
        // 화면 밖으로 나가 누를 수 없었다. 스크롤로 감싼다(3-0 넘침 금지). 기본 글꼴에서는 위에 붙은 모양 그대로다
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                switch step {
                case .gate: BirthYearGateView(onPass: { step = .consent }, onCancel: { onFinish(nil) })
                case .consent: consent
                }
            }
            .padding(24)
            .frame(maxWidth: 520, alignment: .leading)
            .frame(maxWidth: .infinity, alignment: .top)
        }
        .scrollBounceBehavior(.basedOnSize)
        .background(Color.world.paper2.ignoresSafeArea())
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        // 서버 기록 중에 끌어내려 닫으면 결과를 보여 줄 곳이 없다
        .interactiveDismissDisabled(working)
    }

    // MARK: - ② 수신 동의

    private var consent: some View {
        VStack(alignment: .leading, spacing: 14) {
            // lav 원(밝은 판) 위 기호는 낮·밤 모두 남색(World.ink)
            Image(systemName: "gift.fill")
                .font(.system(size: 24, weight: .bold)).foregroundStyle(World.ink)
                .frame(width: 52, height: 52)
                .background(Circle().fill(Color.world.lav))
                .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2.5))
                .accessibilityHidden(true)
            Text(PushCopy.consentTitle)
                .font(.suite(.extrabold, 20)).foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            Text(PushCopy.consentBody)
                .font(.suite(.medium, 14)).foregroundStyle(Color.world.text)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                // paper2 바탕 위 안쪽 상자는 paper + line 2
                .background(Color.world.paper, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2))
            // 나란한 두 단추는 높이를 맞추고, 가장 긴 낱말이 반 폭에 안 들면 위아래로 쌓는다(3-0)
            TileGrid(maxColumns: 2, spacing: 8) {
                WorldSecondaryButton(title: String(localized: "취소"), fillsHeight: true) { onFinish(nil) }
                    .disabled(working)
                WorldPrimaryButton(title: working ? String(localized: "처리 중…") : PushCopy.consentAgree, fillsHeight: true, action: agree)
                    .disabled(working)
            }
            .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func agree() {
        guard !working else { return }
        working = true
        Task {
            let outcome = await grant()
            working = false
            onFinish(outcome)
        }
    }
}
