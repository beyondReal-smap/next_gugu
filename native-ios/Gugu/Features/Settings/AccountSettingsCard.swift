import SwiftUI

// 계정 — 보호자 이메일로 로그인해 이용권과 학습 기록을 지킨다 (보호자 설정 › 기록 지키기, 결제 직후 권유).
// 처음 쓰는 주소는 지금 계정에 연결하고, 이미 있는 주소는 그 계정으로 로그인한다.
// 로그아웃도 여기서 제공한다. 계정 삭제(App Store 5.1.1(v))는 출생연도 확인을 거치도록 설정의 "되돌릴 수 없는 일"(DeleteAccountRow)로 옮겼다.
// 모양은 월드 스타일(spec-u15) — paper 젤리 판, 입력 칸·후보 줄은 paper2 + line 2, 진행 단추는 sun 주 단추.

struct AccountSettingsCard: View {
    @Environment(AuthStore.self) private var auth
    @Environment(SyncStore.self) private var sync
    @Environment(PremiumStore.self) private var premium
    @Environment(PushStore.self) private var push

    /// 로그아웃까지 보일지 — 결제 직후 로그인 권유(페이월)에서는 로그인만 보여 준다
    var showsAccountManagement = true

    @State private var email = ""
    @State private var code = ""
    @State private var confirmSignOut = false
    @State private var signingOut = false

    var body: some View {
        if auth.state != .disabled {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    Image(systemName: "person.badge.shield.checkmark")
                        .font(.system(size: 14, weight: .bold)).foregroundStyle(Color.world.text)
                    Text("기록 지키기").font(.suite(.extrabold, 15)).foregroundStyle(Color.world.text)
                }

                switch auth.promotion {
                case let .codeSent(email, purpose, _), let .verifying(email, purpose):
                    codeEntry(email: email, purpose: purpose)
                default:
                    if case let .needsReauth(rememberedEmail) = auth.state {
                        reauthSection(rememberedEmail: rememberedEmail)
                    } else if auth.isPermanent {
                        signedInSection
                    } else {
                        emailEntry(
                            intro: String(localized: "보호자 이메일로 이용권과 기록을 지켜요. 앱을 다시 설치하거나 기기를 바꿔도 같은 이메일로 로그인하면 이어서 쓸 수 있어요. 비밀번호는 필요 없어요."),
                            hint: String(localized: "이미 쓰던 이메일이 있으면 그 주소를 넣어 주세요.")
                        )
                    }
                }

                // 귀속 후보가 여럿이면 어느 기록에 이어 붙일지 고르게 한다
                if case let .needsLearnerChoice(candidates) = sync.state, !candidates.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("이어서 쓸 기록을 골라 주세요")
                            .font(.suite(.extrabold, 13)).foregroundStyle(Color.world.text)
                        ForEach(candidates) { candidate in
                            Button {
                                Haptics.impact(.light)
                                Task { await sync.chooseLearner(candidate, auth: auth) }
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: "clock.arrow.circlepath")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundStyle(Color.world.text)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(candidate.displayName)
                                            .font(.suite(.extrabold, 13)).foregroundStyle(Color.world.text)
                                        Text("마지막 학습 \(candidate.updatedAt.prefix(10))")
                                            .font(.suite(.medium, 11)).foregroundStyle(Color.world.text2)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundStyle(Color.world.text3)
                                }
                                .padding(.horizontal, 12).frame(minHeight: 48)
                                .background { WorldPlate(selected: false, radius: 12) }
                            }
                        }
                    }
                }

                // 보호자 검증 전이면 왜 보관이 꺼져 있는지 알려 준다
                if case let .waitingForGuardian(message) = sync.state {
                    Text(message)
                        .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                        .fixedSize(horizontal: false, vertical: true)
                }

                if case let .failed(message) = auth.promotion {
                    warningText(message)
                }

                if sync.restoreFailed {
                    warningText(String(localized: "학습 기록을 불러오지 못했어요. 다음에 다시 시도할게요."))
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(20)
            .worldCard()
        }
    }

    // MARK: - 상태별 화면

    /// 이메일 입력 — 익명 계정(연결 또는 로그인)과 재로그인에서 함께 쓴다
    private func emailEntry(intro: String, hint: String?) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(intro)
                .font(.suite(.medium, 13)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
            if let hint {
                Text(hint)
                    .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
            }
            TextField("", text: $email, prompt: Text("보호자 이메일").foregroundStyle(Color.world.text2))
                .textFieldStyle(.plain)
                .keyboardType(.emailAddress)
                .textContentType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .font(.suite(.medium, 15))
                .foregroundStyle(Color.world.text)
                .tint(Color.world.text)
                .padding(.horizontal, 14).frame(height: 48)
                .background { WorldPlate(selected: false, radius: 12) }
            WorldPrimaryButton(title: auth.promotion == .sending ? String(localized: "보내는 중…") : String(localized: "확인 코드 받기")) {
                Task { await auth.requestEmailCode(email: email) }
            }
        }
    }

    private func codeEntry(email: String, purpose: AuthStore.CodePurpose) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            switch purpose {
            case .link:
                Text("\(email) 로 6자리 확인 코드를 보냈어요.")
                    .font(.suite(.medium, 13)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
            case .signIn:
                Text("\(email) 은 이미 쓰던 계정이에요. 메일로 받은 6자리 코드를 넣으면 그 계정으로 로그인해요.")
                    .font(.suite(.medium, 13)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
                Text("이 기기의 별·레벨·코인은 그대로 두고, 계정의 이용권과 학습 기록을 불러와요.")
                    .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
                if sync.pendingCount > 0 {
                    warningText(String(localized: "다른 계정으로 로그인하면 아직 서버에 올리지 못한 학습 기록 \(sync.pendingCount)개는 서버에 남지 않아요."))
                }
            }
            TextField("", text: $code, prompt: Text("확인 코드").foregroundStyle(Color.world.text2))
                .textFieldStyle(.plain)
                .keyboardType(.numberPad)
                .textContentType(.oneTimeCode)
                .font(.suiteNum(.extrabold, 20))
                .foregroundStyle(Color.world.text)
                .tint(Color.world.text)
                .padding(.horizontal, 14).frame(height: 48)
                .background { WorldPlate(selected: false, radius: 12) }
            if case let .codeSent(_, _, error?) = auth.promotion {
                warningText(error)
            }
            WorldPrimaryButton(title: auth.promotion == .verifying(email: email, purpose: purpose)
                               ? String(localized: "확인 중…")
                               : (purpose == .signIn ? String(localized: "로그인") : String(localized: "연결 완료하기"))) {
                Task {
                    await auth.confirmEmailCode(code: code, onAccountSwitch: {
                        sync.resetForAccountChange()
                        premium.clearServerGrant()
                        // 광고 동의는 계정에 묶인다 — 새 계정으로 다시 등록하면서 끈다
                        push.resetForAccountSwitch()
                    })
                    if case .done = auth.promotion { code = "" }
                }
            }
            HStack(spacing: 16) {
                Button("주소 다시 입력") { Haptics.impact(.light); auth.resetPromotion(); code = "" }
                    .font(.suite(.bold, 12)).foregroundStyle(Color.world.text2)
                    .frame(minHeight: 44)
                resendButton
            }
        }
    }

    /// 코드 재발송 — 서버 제한(같은 주소 60초)에 맞춰 남은 시간을 보여 준다
    private var resendButton: some View {
        TimelineView(.periodic(from: .now, by: 1)) { context in
            let elapsed = auth.lastCodeSentAt.map { context.date.timeIntervalSince($0) } ?? .infinity
            let remaining = Int((AuthStore.resendInterval - elapsed).rounded(.up))
            Button(remaining > 0 ? "코드 다시 보내기 (\(remaining)초)" : "코드 다시 보내기") {
                Haptics.impact(.light)
                Task { await auth.resendCode() }
            }
            .font(.suite(.bold, 12)).foregroundStyle(remaining > 0 ? Color.world.text3 : Color.world.text2)
            .frame(minHeight: 44)
            .disabled(remaining > 0)
        }
    }

    private var signedInSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            accountRow(icon: "checkmark.seal.fill", tint: .gg.success,
                       title: auth.email.map { String(localized: "\($0) 로 로그인돼 있어요") } ?? String(localized: "계정이 연결돼 있어요"),
                       desc: premium.isPremium
                           ? String(localized: "다른 기기에서도 이 이메일로 로그인하면 이용권과 학습 기록을 이어서 쓸 수 있어요.")
                           : String(localized: "다른 기기에서도 이 이메일로 로그인할 수 있어요. 학습 기록 보관은 이용권 사용자에게 켜져요."))
            Text("별·레벨·코인은 이 기기에만 저장돼요.")
                .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
            if showsAccountManagement { signOutControl(label: String(localized: "로그아웃")) }
        }
    }

    private func reauthSection(rememberedEmail: String?) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            accountRow(icon: "exclamationmark.circle.fill", tint: .gg.warning,
                       title: String(localized: "다시 로그인해 주세요"),
                       desc: String(localized: "로그인이 만료됐어요. 그동안 공부한 기록은 기기에 쌓아 두었다가 다시 로그인하면 올려요."))
            emailEntry(intro: String(localized: "보호자 이메일로 받은 6자리 코드를 넣으면 다시 로그인돼요."), hint: nil)
                .onAppear {
                    if email.isEmpty, let rememberedEmail { email = rememberedEmail }
                }
            if showsAccountManagement { signOutControl(label: String(localized: "이 기기에서 로그아웃")) }
        }
    }

    /// 로그아웃 — 되돌리기 쉬운 동작이지만 서버 사본이 사라질 수 있어 한 번 확인한다
    @ViewBuilder
    private func signOutControl(label: String) -> some View {
        if confirmSignOut {
            VStack(alignment: .leading, spacing: 8) {
                Text("로그아웃할까요?")
                    .font(.suite(.bold, 13)).foregroundStyle(Color.world.text)
                Text("이 기기의 별·레벨·코인과 이 기기에서 산 이용권은 그대로예요. 계정으로 받은 이용권과 학습 기록 보관은 다시 로그인하면 돌아와요.")
                    .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
                if sync.pendingCount > 0 {
                    warningText(String(localized: "아직 서버에 올리지 못한 학습 기록 \(sync.pendingCount)개는 로그아웃하면 서버에 남지 않아요."))
                }
                // 나란한 두 단추는 높이를 맞추고, 가장 긴 낱말이 반 폭에 안 들면 위아래로 쌓는다(3-0)
                TileGrid(maxColumns: 2, spacing: 8) {
                    WorldSecondaryButton(title: String(localized: "취소"), fillsHeight: true) { confirmSignOut = false }
                    WorldSecondaryButton(title: signingOut ? String(localized: "로그아웃 중…") : String(localized: "로그아웃"),
                                         destructive: true, fillsHeight: true, action: signOut)
                }
                .fixedSize(horizontal: false, vertical: true)
            }
        } else {
            Button {
                Haptics.impact(.light)
                confirmSignOut = true
                // 확인하는 동안 남은 기록을 올려 본다 — 다 올라가면 경고가 사라진다
                Task { await sync.flushNow(auth: auth) }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "rectangle.portrait.and.arrow.right")
                        .font(.system(size: 14, weight: .bold))
                    Text(label).font(.suite(.bold, 13))
                    Spacer(minLength: 0)
                }
                .foregroundStyle(Color.world.text2)
                .frame(minHeight: 44)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }

    private func signOut() {
        guard !signingOut else { return }
        signingOut = true
        Task {
            // 세션을 지우기 전에 지금 계정 토큰으로 푸시 기기 등록을 해제한다 (최대 5초, 실패해도 로그아웃은 계속)
            await push.unregisterBeforeSignOut(accessToken: { await auth.accessToken() })
            await auth.signOut(onLocalSessionCleared: {
                sync.resetForAccountChange()
                premium.clearServerGrant()
                push.resetForAccountSwitch()
            })
            signingOut = false
            confirmSignOut = false
            email = ""
            code = ""
        }
    }

    private func warningText(_ message: String) -> some View {
        Text(message)
            .font(.suite(.bold, 12)).foregroundStyle(Color.gg.warning)
            .fixedSize(horizontal: false, vertical: true)
    }

    private func accountRow(icon: String, tint: Color, title: String, desc: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: icon).font(.system(size: 16, weight: .bold)).foregroundStyle(tint)
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.suite(.extrabold, 14)).foregroundStyle(Color.world.text)
                Text(desc).font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}
