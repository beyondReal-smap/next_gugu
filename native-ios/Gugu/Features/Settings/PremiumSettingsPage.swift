import SwiftUI

// 보호자 설정 › 평생 이용권 — 결제 화면 열기(무료), 구매 복원, 이용약관, 개인정보처리방침 (계획서 redesign-v1 3-8).
// 결제 화면은 보호자 화면 위 시트로 뜨고, 닫으면 이 쪽으로 돌아온다.

struct PremiumSettingsPage: View {
    @Environment(PremiumStore.self) private var premium
    @Environment(AuthStore.self) private var auth
    @Environment(SyncStore.self) private var sync
    @Environment(\.openURL) private var openURL

    @State private var restoring = false
    @State private var restoreNotice: String?
    @State private var showPaywall = false

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SettingsGroup(title: String(localized: "평생 이용권")) {
                if premium.isPremium {
                    HStack(spacing: 12) {
                        SettingsIcon("sparkles")
                        Text("평생 이용권").font(.suite(.bold, 15)).foregroundStyle(Color.world.text)
                            .fixedSize(horizontal: false, vertical: true)
                        Spacer()
                        // 이용 중 딱지 — lav 알약(밝은 판이라 글은 World.ink)
                        Text("이용 중").font(.suite(.extrabold, 12)).foregroundStyle(World.ink)
                            .fixedSize(horizontal: false, vertical: true)
                            .padding(.horizontal, 10).padding(.vertical, 4)
                            .background(Color.world.lav, in: Capsule())
                            .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2))
                    }
                    .padding(.horizontal, 20).padding(.vertical, 16)
                } else {
                    LinkRow(icon: "sparkles",
                            title: premium.isOneCoinPrice ? String(localized: "평생 이용권 · 500엔 동전 하나")
                                                          : String(localized: "평생 이용권 · 커피 한 잔 값"),
                            value: premium.price) {
                        showPaywall = true
                    }
                }
                SettingsDivider()
                LinkRow(icon: "arrow.clockwise", title: String(localized: "구매 복원"), value: restoring ? String(localized: "확인 중…") : nil,
                        action: restorePurchase)
                SettingsDivider()
                LinkRow(icon: "doc.text", title: String(localized: "이용약관"), value: nil) { open(PremiumConfig.Legal.terms) }
                SettingsDivider()
                LinkRow(icon: "checkmark.shield", title: String(localized: "개인정보처리방침"), value: nil) { open(PremiumConfig.Legal.privacy) }
            }
            if let restoreNotice {
                Text(restoreNotice)
                    .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .sheet(isPresented: $showPaywall) { PaywallView() }
    }

    /// 이미 보유한 상품은 새 구매 플로우가 뜨지 않으므로, 복원 경로에서도
    /// 서버 구매 등록과 보호자 권한을 함께 시도한다 (PaywallView.onRestore 와 동일).
    private func restorePurchase() {
        guard !restoring else { return }
        restoring = true
        restoreNotice = nil
        Task {
            let ok = await premium.restore()
            restoring = false
            restoreNotice = ok ? String(localized: "구매를 확인했어요. 기록 보관을 켜는 중이에요.") : String(localized: "복원할 구매 내역이 없어요.")
            if ok { await sync.enableGuardianSync(auth: auth) }
        }
    }

    private func open(_ url: String) {
        if let u = URL(string: url) { openURL(u) }
    }
}
