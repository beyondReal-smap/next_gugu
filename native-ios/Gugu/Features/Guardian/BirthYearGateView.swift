import SwiftUI

// 보호자 출생연도 확인 — 4자리를 넣어 어른인지 한 번 더 묻는다(GuardianGate.isValidBirthYear, 값은 남기지 않는다).
// 광고 알림 동의(PushConsentSheet ① 단계), 위험 동작(기록 초기화·계정 삭제), 문 카드의 화면 읽기 대안이 같이 쓴다(계획서 redesign-v1 2-3, 3-6).
// 문구는 명세 고정(PushCopy.gate*) — Android BirthYearGate.kt 와 글자 단위로 같다.
// 모양은 월드 스타일(spec-u15) — 보호자 열쇠 그림, paper 입력 칸 + line 2, [확인]은 sun 주 단추·[취소]는 paper2 보조 단추.

struct BirthYearGateView: View {
    var onPass: () -> Void
    var onCancel: () -> Void

    @State private var birthYear = ""
    @State private var gateError: String?
    @FocusState private var yearFocused: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            // 보호자 열쇠(탭 머리 열쇠 단추·문 카드와 같은 그림) — lav 원 위
            WorldArt.iconKey.image.frame(width: 30, height: 30)
                .frame(width: 52, height: 52)
                .background(Circle().fill(Color.world.lav))
                .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2.5))
            Text(PushCopy.gateTitle)
                .font(.suite(.extrabold, 22)).foregroundStyle(Color.world.text)
                .accessibilityAddTraits(.isHeader)
            Text(PushCopy.gateBody)
                .font(.suite(.medium, 14)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
            TextField("", text: $birthYear, prompt: Text("예: 1985").foregroundStyle(Color.world.text2))
                .textFieldStyle(.plain)
                .keyboardType(.numberPad)
                .focused($yearFocused)
                .font(.suiteNum(.extrabold, 22))
                .foregroundStyle(Color.world.text)
                .tint(Color.world.text)
                .padding(.horizontal, 14).frame(minHeight: 52)
                // paper2 바탕 위 입력 칸은 paper + line 2
                .background(Color.world.paper, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2))
                .onChange(of: birthYear) { _, value in
                    // 숫자 4자리까지만
                    let digits = String(value.filter { $0.isASCII && $0.isNumber }.prefix(4))
                    if digits != value { birthYear = digits }
                    gateError = nil
                }
                .accessibilityLabel("보호자 출생연도 4자리")
                .accessibilityIdentifier("birthYear.field")
            if let gateError {
                Text(gateError)
                    .font(.suite(.bold, 12)).foregroundStyle(Color.gg.warning)
                    .fixedSize(horizontal: false, vertical: true)
            }
            // 두 단추의 가장 긴 낱말이 반 폭씩에 다 들어가면 나란히(같은 높이, TileGrid 의 이상 폭 = 2 × 가장 넓은 단추),
            // 큰 글꼴·긴 언어로 안 들어가면 [확인]을 위로 쌓고 글자에 맞춰 키운다(계획서 3-0)
            ViewThatFits(in: .horizontal) {
                TileGrid(maxColumns: 2, spacing: 8) {
                    cancelButton(fillsHeight: true)
                    confirmButton(fillsHeight: true)
                }
                .fixedSize(horizontal: false, vertical: true)
                VStack(spacing: 8) {
                    confirmButton(fillsHeight: false)
                    cancelButton(fillsHeight: false)
                }
            }
        }
        .onAppear { yearFocused = true }
    }

    private func confirmButton(fillsHeight: Bool) -> some View {
        WorldPrimaryButton(title: String(localized: "확인"), fillsHeight: fillsHeight, action: confirm)
            .accessibilityIdentifier("birthYear.confirm")
    }

    private func cancelButton(fillsHeight: Bool) -> some View {
        WorldSecondaryButton(title: String(localized: "취소"), fillsHeight: fillsHeight, action: onCancel)
            .accessibilityIdentifier("birthYear.cancel")
    }

    private func confirm() {
        guard GuardianGate.isValidBirthYear(birthYear) else {
            gateError = PushCopy.gateInvalid
            Haptics.warning()
            return
        }
        // 확인에만 쓰고 남기지 않는다
        birthYear = ""
        yearFocused = false
        onPass()
    }
}

extension View {
    /// 출생연도 확인 시트 — 통과하면 시트가 다 내려간 뒤 onPass 를 부른다.
    /// 시트가 내려가는 중에 다음 화면(보호자 화면·확인 단계)을 띄우면 무시되기 때문이다
    func birthYearGate(isPresented: Binding<Bool>, onPass: @escaping () -> Void) -> some View {
        modifier(BirthYearGateSheet(isPresented: isPresented, onPass: onPass))
    }
}

private struct BirthYearGateSheet: ViewModifier {
    @Binding var isPresented: Bool
    var onPass: () -> Void
    @State private var passed = false

    func body(content: Content) -> some View {
        content.sheet(isPresented: $isPresented, onDismiss: {
            guard passed else { return }
            passed = false
            onPass()
        }) {
            // 가장 큰 글꼴(AX5)에서는 글·단추가 자판 위 남은 높이보다 길다 — 고정 판이면 위(열쇠)가 잘리고 단추가 자판 뒤로 숨었다.
            // 스크롤로 감싸 넘치는 만큼 끌어 볼 수 있게 한다(3-0 넘침 금지). 기본 글꼴에서는 내용이 짧아 모양이 그대로다
            ScrollView {
                BirthYearGateView(onPass: { passed = true; isPresented = false }, onCancel: { isPresented = false })
                    .padding(24)
                    .frame(maxWidth: 520, alignment: .leading)
                    .frame(maxWidth: .infinity, alignment: .top)
            }
            .scrollBounceBehavior(.basedOnSize)
            .background(Color.world.paper2.ignoresSafeArea())
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
    }
}
