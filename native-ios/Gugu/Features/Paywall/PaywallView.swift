import SwiftUI

// 페이월 (Paywall.tsx 이식) — StoreKit 2 단일 비소모성 상품.
// 여는 길은 보호자 흐름(GuardianStep.open(.paywall), GuardianPresenter)과 보호자 설정 › 평생 이용권 쪽뿐이다 — 둘 다 3초 문 뒤.
// 돈이 나가기 바로 앞(구매 단추)에서 출생연도를 한 번 더 묻는다(GuardedAction.purchase, 계획서 redesign-v1 2-3, 3-9). 구매 복원은 묻지 않는다.
// 모양은 월드 스타일(spec-u15) — paper2 바탕, 혜택·가격은 paper 젤리 판, 그림 칸은 lav, [평생 이용권 시작하기]는 sun 주 단추.

struct PaywallView: View {
    @Environment(PremiumStore.self) private var premium
    @Environment(AuthStore.self) private var auth
    @Environment(SyncStore.self) private var sync
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    @State private var busy = false
    @State private var notice: String?
    /// 결제·복원은 됐지만 아직 이메일 로그인 전 — 닫기 전에 로그인을 권한다
    @State private var showLinkPrompt = false
    /// 구매 단추를 눌러 출생연도 확인 화면이 떠 있음 — 통과 값은 남기지 않아 구매 단추를 누를 때마다 다시 묻는다
    @State private var askBirthYear = false

    private struct Benefit: Identifiable {
        let id = UUID(); let icon: String; let title: String; let desc: String
    }
    private let benefits: [Benefit] = [
        Benefit(icon: "gamecontroller.fill", title: String(localized: "구구 계단 · 구구 몬스터 무제한"), desc: String(localized: "오르고, 물리치며 구구단 연습 (무료는 게임마다 \(PremiumConfig.minigameTrialQuestions)문제 체험)")),
        Benefit(icon: "bolt.fill", title: String(localized: "게임 모드 전부 해제"), desc: String(localized: "60초 챌린지 · 서바이벌 · 빈칸 추리 · OX 퀴즈")),
        Benefit(icon: "infinity", title: String(localized: "한 번 결제, 평생 소장"), desc: String(localized: "추가 결제 없음 · 업데이트 콘텐츠도 전부 포함")),
    ]

    var body: some View {
        if showLinkPrompt {
            linkPrompt
        } else {
            offer
        }
    }

    /// 결제 직후 로그인 권유.
    /// 스토어 구매는 Apple 계정에 묶이고 앱 계정은 그 이메일을 알 수 없다 — 익명인 채로 두면
    /// 구매가 서버 계정에 등록되지 않아 기기를 바꿀 때 「구매 복원」 말고는 되살릴 길이 없다.
    /// 강제하지 않는다(App Store 5.1.1) — 언제든 "나중에 할게요"로 닫을 수 있다.
    private var linkPrompt: some View {
        ScrollView {
            VStack(spacing: 16) {
                VStack(spacing: 10) {
                    Image(systemName: "checkmark.seal.fill")
                        .font(.system(size: 40, weight: .bold)).foregroundStyle(Color.world.ok)
                    WordWrappedText(String(localized: "평생 이용권이 열렸어요 🎉"))
                        .font(.suite(.extrabold, 22)).foregroundStyle(Color.world.text)
                        .multilineTextAlignment(.center)
                    WordWrappedText(String(localized: "보호자 이메일로 로그인해 두면 앱을 다시 설치하거나 기기를 바꿔도 이용권이 따라와요."))
                        .font(.suite(.medium, 14)).foregroundStyle(Color.world.text2)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                    WordWrappedText(String(localized: "로그인하지 않아도 같은 Apple 계정에서는 「구매 복원」으로 되살릴 수 있어요."))
                        .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.top, 24)

                AccountSettingsCard(showsAccountManagement: false)

                if auth.isPermanent {
                    WorldPrimaryButton(title: String(localized: "시작하기"), large: true) { dismiss() }
                } else {
                    WorldSecondaryButton(title: String(localized: "나중에 할게요")) { dismiss() }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
        .background(Color.world.paper2.ignoresSafeArea())
    }

    private var offer: some View {
        ScrollView {
            VStack(spacing: 0) {
                HStack {
                    Spacer()
                    Button {
                        Haptics.impact(.light)
                        dismiss()
                    } label: {
                        // 섬 시트 머리와 같은 둥근 단추 — paper2 바탕 위라 paper 원 + line 2.5
                        Image(systemName: "xmark").font(.system(size: 17, weight: .black)).foregroundStyle(Color.world.text)
                            .frame(width: 42, height: 42)
                            .background(Circle().fill(Color.world.paper))
                            .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2.5))
                            .frame(width: 44, height: 44)
                            .contentShape(Circle())
                    }
                    .buttonStyle(PressScaleStyle())
                    .accessibilityLabel("닫기")
                    .accessibilityIdentifier("paywall.close")
                }
                .padding(.bottom, 8)

                hero
                benefitList
                priceCard
                purchaseButton

                if !premium.storeReady {
                    WordWrappedText(String(localized: "스토어 연결 준비 중 — 가격은 결제 화면에서 최종 확인돼요."))
                        .font(.suite(.bold, 11)).foregroundStyle(Color.gg.warning)
                        .multilineTextAlignment(.center).padding(.top, 8)
                }
                if let notice {
                    WordWrappedText(notice).font(.suite(.bold, 12)).foregroundStyle(Color.world.text)
                        .multilineTextAlignment(.center).padding(.top, 8)
                }

                footerLinks
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 24)
        }
        .background(Color.world.paper2.ignoresSafeArea())
        // 오프라인으로 시작했거나 조회가 실패했어도, 페이월을 열 때 다시 스토어에 묻는다 (이미 받았으면 건너뜀)
        .task { await premium.loadProducts() }
        // 보호자 확인을 거쳐 실제로 결제 화면을 본 횟수 — paywall_request 와 비교하면 보호자 단계 이탈이 보인다
        .onAppear { AppAnalytics.log(.paywallView) }
        .onChange(of: premium.storeReady) { _, ready in
            // 재조회가 성공하면 "준비 중" 안내는 더 이상 맞지 않는다
            if ready && notice == Self.storeNotReadyNotice { notice = nil }
        }
        .onChange(of: premium.isPremium) { _, isPrem in
            guard isPrem else { return }
            // 이미 이메일 계정이거나 인증이 꺼진 빌드면 권할 것이 없다 — 바로 닫는다
            if auth.isPermanent || auth.state == .disabled {
                dismiss()
            } else {
                showLinkPrompt = true
            }
        }
    }

    private var hero: some View {
        VStack(spacing: 12) {
            // 일본 ¥500 이면 "ワンコイン"(500엔 동전 하나) 비유로 바꾼다 — 일본에서 커피 비유보다 바로 와닿는 가격 표현
            // lav 젤리 판(밝은 판이라 기호는 낮·밤 모두 World.ink)
            Image(systemName: premium.isOneCoinPrice ? "yensign.circle.fill" : "cup.and.saucer.fill")
                .font(.system(size: 32, weight: .semibold)).foregroundStyle(World.ink)
                .frame(width: 64, height: 64)
                .worldCard(Color.world.lav, radius: 22)
                .padding(.bottom, 5)
            Group {
                if premium.isOneCoinPrice {
                    WordWrappedText(String(localized: "500엔 동전 하나로,\n아이의 구구단 실력을"))
                } else {
                    WordWrappedText(String(localized: "커피 한 잔 값으로,\n아이의 구구단 실력을"))
                }
            }
                .font(.suite(.extrabold, 24)).foregroundStyle(Color.world.text)
                .multilineTextAlignment(.center)
            Group {
                if let price = premium.price {
                    WordWrappedText(String(localized: "딱 한 번 \(price) — 모든 기능을 평생 이용해요"))
                } else {
                    WordWrappedText(String(localized: "딱 한 번 결제로 모든 기능을 평생 이용해요"))
                }
            }
                .font(.suite(.bold, 14)).foregroundStyle(Color.world.text2)
                .multilineTextAlignment(.center)
        }
        .padding(.bottom, 20)
    }

    private var benefitList: some View {
        VStack(spacing: 10) {
            ForEach(benefits) { b in
                HStack(spacing: 12) {
                    // lav 상자(밝은 판) 위 기호는 낮·밤 모두 World.ink
                    Image(systemName: b.icon).font(.system(size: 18, weight: .bold)).foregroundStyle(World.ink)
                        .frame(width: 40, height: 40)
                        .background(Color.world.lav, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2))
                    VStack(alignment: .leading, spacing: 2) {
                        WordWrappedText(b.title).font(.suite(.extrabold, 14)).foregroundStyle(Color.world.text)
                        WordWrappedText(b.desc).font(.suite(.regular, 12)).foregroundStyle(Color.world.text2)
                    }
                    Spacer()
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
                .worldCard(radius: 20)
            }
        }
        .padding(.bottom, 20)
    }

    /// 가격 판. 큰 글꼴·긴 언어에서(spec-u11a 1): 위 칩은 판에 겹쳐 띄우지 않고 배치 안에 둬 두 줄이 돼도 가격을 가리지 않는다.
    /// 가격은 한 덩어리로 줄을 바꾸지 않고("$2./99" 막기), 가격과 "· 딱 한 번"이 한 줄에 안 들어가면 위아래로 쌓는다
    private var priceCard: some View {
        VStack(spacing: -12) {
            Group {
                if premium.isOneCoinPrice {
                    WordWrappedText(String(localized: "🪙 500엔 동전 하나"))
                } else {
                    WordWrappedText(String(localized: "☕ 커피 한 잔 값"))
                }
            }
                .font(.suite(.extrabold, 11)).foregroundStyle(World.ink)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 12).padding(.vertical, 5)
                // lav 알약 + line 2(밝은 판이라 글은 World.ink)
                .background(Color.world.lav, in: Capsule())
                .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2))
                .padding(.horizontal, 20)
                .zIndex(1)
            VStack(spacing: 4) {
                ViewThatFits(in: .horizontal) {
                    HStack(alignment: .lastTextBaseline, spacing: 6) {
                        priceText
                        onceText
                    }
                    VStack(spacing: 2) {
                        priceText
                        onceText
                    }
                }
                WordWrappedText(String(localized: "정기 결제 아니에요 — 한 번 사면 끝!")).font(.suite(.bold, 12)).foregroundStyle(Color.world.text2)
            }
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 20).padding(.bottom, 20).padding(.top, 32)
            .worldCard()
        }
        // 가격 판 그림자(아래 5) 몫까지
        .padding(.bottom, 21)
    }

    /// 가격 — 한 덩어리(공백·마침표에서도 줄을 바꾸지 않는다). 받기 전에는 같은 높이로 비워 둔다
    @ViewBuilder
    private var priceText: some View {
        if let price = premium.price {
            Text(verbatim: LineBreakRule.unbreakableRuns(price.replacingOccurrences(of: " ", with: "\u{00A0}")))
                .font(.suite(.extrabold, 36)).foregroundStyle(Color.world.text).monospacedDigit()
        } else {
            ProgressView().frame(height: 44)
        }
    }

    private var onceText: some View {
        WordWrappedText(String(localized: "· 딱 한 번")).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2)
    }

    private var purchaseButton: some View {
        // 큰 글꼴에서 글이 잘리지 않게 단추가 글 높이만큼 커진다(spec-u11a 1). 처리 중에는 꺼진 모양(paper2 + 흐린 글)
        WorldPrimaryButton(title: busy ? String(localized: "처리 중…") : String(localized: "평생 이용권 시작하기"), large: true,
                           action: onPurchase) {
            Image(systemName: "sparkles").font(.system(size: 20, weight: .bold))
        }
        .disabled(busy)
        .accessibilityIdentifier("paywall.purchase")
        // 취소하면 이 결제 화면에 그대로 남는다(시트만 내려감)
        .birthYearGate(isPresented: $askBirthYear) { startPurchase() }
    }

    private var footerLinks: some View {
        HStack(spacing: 16) {
            Button { Haptics.impact(.light); onRestore() } label: { WordWrappedText(String(localized: "구매 복원")) }.disabled(busy)
            Button { Haptics.impact(.light); open(PremiumConfig.Legal.terms) } label: { WordWrappedText(String(localized: "이용약관")) }
            Button { Haptics.impact(.light); open(PremiumConfig.Legal.privacy) } label: { WordWrappedText(String(localized: "개인정보처리방침")) }
        }
        .font(.suite(.bold, 11))
        .foregroundStyle(Color.world.text2)
        .multilineTextAlignment(.center)
        .underline()
        .padding(.top, 16)
    }

    private static let storeNotReadyNotice = String(localized: "스토어 연결 준비 중이에요. 잠시 후 다시 시도해주세요.")

    /// 구매 단추 — 스토어가 준비됐으면 출생연도부터 묻는다(준비 전이면 통과해도 결제를 열 수 없어 묻지 않는다)
    private func onPurchase() {
        guard premium.storeReady else {
            notice = Self.storeNotReadyNotice
            Task { await premium.loadProducts() }   // 안내한 대로 실제로 다시 시도한다
            return
        }
        notice = nil
        askBirthYear = true
    }

    /// 출생연도 확인을 통과한 뒤에만 부른다 — 스토어 결제 창을 연다
    private func startPurchase() {
        busy = true; notice = nil
        Task {
            let result = await premium.purchase()
            busy = false
            AppAnalytics.log(.purchaseResult(result))
            switch result {
            case .ok: break // isPremium 변경 → onChange가 닫음
            case .cancelled: break
            case .pending: notice = String(localized: "구매가 대기 중이에요 (승인 필요).")
            case .error: notice = String(localized: "구매에 실패했어요. 잠시 후 다시 시도해주세요.")
            }
        }
    }

    private func onRestore() {
        busy = true; notice = nil
        Task {
            let ok = await premium.restore()
            busy = false
            notice = ok ? String(localized: "구매가 복원되었어요! 🎉") : String(localized: "복원할 구매 내역이 없어요.")
            // 이미 보유한 상품은 새 구매 플로우가 뜨지 않으므로, 복원 경로에서도
            // 서버 구매 등록과 보호자 권한을 시도한다.
            if ok { await sync.enableGuardianSync(auth: auth) }
        }
    }

    private func open(_ url: String) {
        if let u = URL(string: url) { openURL(u) }
    }
}
