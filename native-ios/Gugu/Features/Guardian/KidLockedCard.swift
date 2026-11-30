import SwiftUI

// 잠김 카드 "어른이랑 같이 열어요" (계획서 redesign-v1 2-8, 3-9, V1 shots/08-locked-kid.png).
// 아이가 잠긴 모드(PremiumConfig.premiumModes)를 누르면 결제 화면 대신 뜬다. 가격·이용권 이름은 없다.
// [보호자 부르기] → callGuardian → 3초 문(목적지 결제 화면), [다음에 할래요]·카드 밖 누르기 → dismiss.

struct KidLockedCard: View {
    let mode: GameMode
    var onEvent: (GuardianEvent) -> Void

    /// "빈칸 추리는 잠겨 있어요." — 한국어는 모드 이름에 주제 조사(은/는)를 붙여 넣고, 다른 언어는 이름 그대로 넣는다(번역문이 자리를 정한다)
    static func lockedLine(_ mode: GameMode) -> String {
        let name = Modes.def(mode).name
        let subject = AppLanguage.current == .ko ? KoreanReading.topic(name) : name
        return String(localized: "\(subject) 잠겨 있어요.", comment: "잠김 카드 — %@ 는 모드 이름(한국어는 은/는까지 붙어 들어옴)")
    }

    var body: some View {
        KidWorldModal(onDismiss: { onEvent(.dismiss) }) {
            HStack(alignment: .bottom, spacing: -10) {
                GameArt.image("gugu_idle").resizable().scaledToFit().frame(width: 100, height: 100)
                GameArt.image("icon_lock").resizable().scaledToFit().frame(width: 54, height: 54).padding(.bottom, 8)
            }
            .accessibilityHidden(true)
            VStack(spacing: 6) {
                WordWrappedText(String(localized: "어른이랑 같이 열어요"))
                    .font(.suite(.heavy, 22)).foregroundStyle(Color.world.text)
                    .accessibilityAddTraits(.isHeader)
                WordWrappedText(Self.lockedLine(mode))
                    .font(.suite(.bold, 15)).foregroundStyle(Color.world.text2)
                WordWrappedText(String(localized: "보호자에게 이 화면을 보여 주세요."))
                    .font(.suite(.bold, 15)).foregroundStyle(Color.world.text2)
            }
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)

            WorldPrimaryButton(title: String(localized: "보호자 부르기")) {
                AppAnalytics.log(.paywallRequest(.lockedMode(mode)))
                onEvent(.callGuardian)
            } icon: {
                WorldArt.iconKey.image.frame(width: 28, height: 28)
            }
            .accessibilityIdentifier("locked.callGuardian")
            WorldSecondaryButton(title: String(localized: "다음에 할래요")) { onEvent(.dismiss) }
        }
    }
}

// MARK: - 아이 화면 월드 창 (잠김 카드·게임 시작 창·체험 끝 창·세션 그만하기 창이 같이 쓴다, V1 shots/08-locked-kid.png)

/// 어둡게 덮기 위 젤리 카드(최대 폭 360). 큰 글꼴에서 카드가 화면보다 길면 스크롤한다(글자를 줄이지 않는다).
/// onDismiss — 카드 밖 누르기·화면 읽기 닫기 동작. nil 이면 밖 누르기를 막기만 한다(체험 끝 창은 단추로만 나간다)
struct KidWorldModal<Content: View>: View {
    var onDismiss: (() -> Void)?
    @ViewBuilder var content: () -> Content

    var body: some View {
        ZStack {
            Color(red: 27 / 255, green: 29 / 255, blue: 70 / 255).opacity(0.55)
                .ignoresSafeArea()
                .contentShape(Rectangle())
                .onTapGesture { onDismiss?() }
                .accessibilityHidden(true)
            ViewThatFits(in: .vertical) {
                card
                ScrollView { card.padding(.vertical, 24) }.scrollIndicators(.hidden)
            }
            .frame(maxWidth: 360)
            .padding(.horizontal, 16)
        }
        // 덮개(overlay)라 뒤의 화면이 화면 읽기에 남는다 — 카드 안에서만 움직이게 막는다
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { onDismiss?() }
    }

    private var card: some View {
        VStack(spacing: 12) {
            content()
        }
        .padding(.horizontal, 18).padding(.top, 20).padding(.bottom, 20)
        .worldCard(radius: 30)
        .padding(.bottom, 5)
    }
}
