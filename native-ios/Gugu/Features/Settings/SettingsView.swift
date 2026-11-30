import SwiftUI

// 보호자 설정·계정 쪽 — 보호자 화면(GuardianView)의 [설정·계정] 쪽 내용 (계획서 redesign-v1 3-8, V1 shots/07).
// 묶음: 학습 / 화면·소리·알림 / 계정·이용권(이용 통계 보내기 포함) / 되돌릴 수 없는 일. 알림·이용권·기록 지키기는 안쪽 쪽(SettingsSubpage)으로 들어간다.
// 켜기/끄기는 네이티브 스위치로, 여러 값 중 고르기는 칩으로 보여 준다.

/// 설정 안쪽 쪽 — 보호자 화면의 NavigationStack 경로 값
enum SettingsRoute: Hashable {
    case notifications, premium, account
}

struct SettingsPage: View {
    @Environment(GameStore.self) private var game
    @Environment(ThemeStore.self) private var theme
    @Environment(PrefsStore.self) private var prefs
    @Environment(ReminderStore.self) private var reminder
    @Environment(PremiumStore.self) private var premium
    @Environment(AuthStore.self) private var auth
    @Environment(\.openURL) private var openURL

    @State private var confirmReset = false
    /// 계정 삭제 결과 — 삭제하면 이메일 계정이 아니게 되어 줄이 사라지므로 결과는 이 쪽이 든다
    @State private var deleteNotice: String?

    static let dailyGoalOptions = [10, 20, 30, 50]
    /// V1 순서 — 낮·밤·기기 따라
    private static let themeOptions: [Theme] = [.light, .dark, .system]

    var body: some View {
        VStack(alignment: .leading, spacing: 24) {
            learningSection
            displaySection
            accountSection
            irreversibleSection
        }
    }

    // MARK: - 학습

    private var learningSection: some View {
        SettingsGroup(title: String(localized: "settings.group.learning", defaultValue: "학습", comment: "설정 화면 구역 제목 — 학습 관련 설정")) {
            VStack(alignment: .leading, spacing: 12) {
                SettingsLabel(icon: "target", title: String(localized: "하루 목표"),
                              subtitle: String(localized: "하루에 맞힐 정답 수예요. 목표를 채우면 그날 알림은 쉬어요."))
                WorldChoiceChips(
                    options: Self.dailyGoalOptions,
                    selected: game.state.dailyGoal,
                    label: { String(localized: "\($0)개") }
                ) { goal in
                    game.setDailyGoal(goal)
                    Task { await reminder.reschedule(state: game.state) }
                }
                .padding(.leading, 36)
            }
            .padding(.horizontal, 20).padding(.vertical, 16)

            SettingsDivider()
            VStack(alignment: .leading, spacing: 12) {
                SettingsLabel(icon: "multiply", title: String(localized: "곱하는 수", comment: "설정 — 각 단에서 몇까지 곱할지 고르는 항목 제목"),
                              subtitle: String(localized: "각 단을 몇까지 곱할지 골라요. 9를 고르면 19단도 19 × 9까지 나와요.", comment: "설정 — 곱하는 수 상한 설명"))
                WorldChoiceChips(
                    options: Problems.maxBOptions,
                    selected: prefs.maxMultiplier,
                    label: { String(localized: "\($0)까지", comment: "설정 — 곱하는 수 상한 선택지 (예: 9까지)") }
                ) { prefs.maxMultiplier = $0 }
                .padding(.leading, 36)
            }
            .padding(.horizontal, 20).padding(.vertical, 16)

            if AppLanguage.current.supportsReadAloud {
                SettingsDivider()
                ToggleRow(icon: "speaker.wave.2.bubble", title: String(localized: "문제 읽어주기"),
                          // 효과음과 같은 ambient 세션이라 무음 스위치를 따른다 — 켰는데 안 들리는 이유를 미리 알린다
                          subtitle: String(localized: "새 문제가 나오면 선생님 목소리로 읽어 줘요. 무음 모드에서는 들리지 않아요."),
                          isOn: Binding(get: { prefs.readAloud }, set: { prefs.readAloud = $0 }))
            }
        }
    }

    // MARK: - 화면·소리·알림

    private var displaySection: some View {
        SettingsGroup(title: String(localized: "화면·소리·알림", comment: "보호자 설정 묶음 제목 — 테마·언어·효과음·진동·알림")) {
            VStack(alignment: .leading, spacing: 12) {
                SettingsLabel(icon: "circle.lefthalf.filled", title: String(localized: "테마"), subtitle: nil)
                WorldChoiceChips(
                    options: Self.themeOptions,
                    selected: theme.theme,
                    label: { ThemeStore.label($0) }
                ) { theme.theme = $0 }
                .padding(.leading, 36)
            }
            .padding(.horizontal, 20).padding(.vertical, 16)
            SettingsDivider()
            // 앱 언어는 iOS 설정 > 구구 어드벤처 > 언어에서 바꾼다 — 바꾸면 시스템이 앱을 다시 시작한다
            LinkRow(icon: "globe", title: String(localized: "언어"), value: AppLanguage.current.nativeName) {
                if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
            }
            SettingsDivider()
            ToggleRow(icon: "speaker.wave.2.fill", title: String(localized: "효과음"), subtitle: nil,
                      isOn: Binding(get: { prefs.soundOn }, set: { prefs.soundOn = $0 }))
            SettingsDivider()
            ToggleRow(icon: "iphone.radiowaves.left.and.right", title: String(localized: "진동"), subtitle: String(localized: "버튼을 누르거나 정답을 맞힐 때 톡 울려요."),
                      isOn: Binding(get: { prefs.hapticsOn }, set: { prefs.hapticsOn = $0 }))
            SettingsDivider()
            NavRow(icon: "bell.fill", title: String(localized: "알림"), value: nil, route: .notifications)
        }
    }

    // MARK: - 계정·이용권

    private var accountSection: some View {
        SettingsGroup(title: String(localized: "계정·이용권", comment: "보호자 설정 묶음 제목 — 평생 이용권·기록 지키기·버전")) {
            NavRow(icon: "sparkles",
                   title: premium.isPremium ? String(localized: "평생 이용권")
                        : (premium.isOneCoinPrice ? String(localized: "평생 이용권 · 500엔 동전 하나")
                                                  : String(localized: "평생 이용권 · 커피 한 잔 값")),
                   value: premium.isPremium ? String(localized: "이용 중") : premium.price,
                   route: .premium)
            // 빌드에 Supabase 설정이 없으면 계정 카드가 비므로 줄도 숨긴다
            if auth.state != .disabled {
                SettingsDivider()
                NavRow(icon: "person.badge.shield.checkmark", title: String(localized: "기록 지키기"),
                       value: auth.isPermanent ? auth.email : nil, route: .account)
            }
            SettingsDivider()
            ToggleRow(icon: "chart.bar", title: String(localized: "이용 통계 보내기", comment: "보호자 설정 — 앱 이용 통계(Firebase용 Google 애널리틱스) 전송 스위치"),
                      subtitle: String(localized: "앱을 고치는 데 쓰려고 어떤 화면과 놀이를 쓰는지 이름 없이 모아요. 끄면 보내지 않고, 이 기기에 모은 것도 지워요.",
                                       comment: "보호자 설정 — 이용 통계 스위치 설명"),
                      isOn: Binding(get: { prefs.analyticsOn }, set: { prefs.analyticsOn = $0 }))
            SettingsDivider()
            HStack(spacing: 12) {
                SettingsIcon("info.circle")
                // 한 줄에 안 들어가면(ja AX5 "バージ/ョン") 값을 제목 아래 줄로 내린다 — 낱말 안에서 끊지 않는다(3-0)
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 8) {
                        Text("버전").font(.suite(.bold, 15)).foregroundStyle(Color.world.text).fixedSize()
                        Spacer(minLength: 4)
                        Text(Self.versionLabel).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2).monospacedDigit().fixedSize()
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        WordWrappedText(String(localized: "버전")).font(.suite(.bold, 15)).foregroundStyle(Color.world.text)
                            .fixedSize(horizontal: false, vertical: true)
                        WordWrappedText(Self.versionLabel).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2).monospacedDigit()
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .padding(.horizontal, 20).padding(.vertical, 16)
            .accessibilityElement(children: .combine)
        }
    }

    static var versionLabel: String {
        let info = Bundle.main.infoDictionary
        guard let version = info?["CFBundleShortVersionString"] as? String,
              let build = info?["CFBundleVersion"] as? String else {
            // 버전 키가 없으면 빌드 설정 결함이다 — 디버그에서는 바로 멈춰 드러내고(음성 파일 누락과 같은 정책),
            // 출시 빌드에서는 정보 화면만 "?"로 둔다
            assertionFailure("Info.plist 에 버전 키가 없습니다 — project.yml 의 MARKETING_VERSION/CURRENT_PROJECT_VERSION 확인")
            return "?"
        }
        return "\(version) (\(build))"
    }

    // MARK: - 되돌릴 수 없는 일 — 출생연도(누가) → 확인 단계(무엇을) → 실행 (계획서 2-3)

    /// 계정 삭제 줄은 이메일 계정(다시 로그인이 필요한 상태 포함)일 때만 — 익명 계정은 지울 기록이 기기에만 있다
    private var showsDeleteAccount: Bool {
        auth.state != .disabled && (auth.isPermanent || auth.needsReauth)
    }

    private var irreversibleSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            WordWrappedText(String(localized: "되돌릴 수 없는 일", comment: "보호자 설정 묶음 제목 — 기록 초기화·계정 삭제(출생연도 확인 뒤 실행)"))
                .font(.suite(.bold, 14)).foregroundStyle(Color.gg.danger)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            VStack(alignment: .leading, spacing: 0) {
                GuardedActionRow(action: .resetProgress, confirming: $confirmReset) {
                    Text("레벨·별·업적·기록이 모두 처음으로 돌아가요. 되돌릴 수 없어요.")
                        .font(.suite(.bold, 13)).foregroundStyle(Color.world.text)
                        .fixedSize(horizontal: false, vertical: true)
                    // 나란한 두 단추는 높이를 맞추고, 가장 긴 낱말이 반 폭에 안 들면 위아래로 쌓는다(3-0)
                    TileGrid(maxColumns: 2, spacing: 8) {
                        WorldSecondaryButton(title: String(localized: "취소"), fillsHeight: true) { confirmReset = false }
                        WorldSecondaryButton(title: String(localized: "초기화 확인"), destructive: true, fillsHeight: true) {
                            game.resetProgress()
                            confirmReset = false
                        }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
                if showsDeleteAccount || deleteNotice != nil {
                    Rectangle().fill(Color.world.line.opacity(0.18)).frame(height: 1)
                    DeleteAccountRow(notice: $deleteNotice, showsAction: showsDeleteAccount)
                }
            }
            .padding(.horizontal, 20).padding(.vertical, 6)
            .worldCard()
        }
    }
}

// MARK: - 안쪽 쪽

struct SettingsSubpage: View {
    let route: SettingsRoute

    var body: some View {
        ScrollView {
            Group {
                switch route {
                case .notifications: NotificationSettingsPage()
                case .premium: PremiumSettingsPage()
                case .account: AccountSettingsCard()
                }
            }
            .padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 32)
            .readableWidth()
        }
        .scrollIndicators(.hidden)
        .background(Color.world.paper2.ignoresSafeArea())
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.visible, for: .navigationBar)
        .toolbarBackground(Color.world.paper2, for: .navigationBar)
    }

    private var title: String {
        switch route {
        case .notifications: return String(localized: "알림")
        case .premium: return String(localized: "평생 이용권")
        case .account: return String(localized: "기록 지키기")
        }
    }
}

// MARK: - 설정 행 구성 요소

/// 섹션 제목 + 카드
struct SettingsGroup<Content: View>: View {
    let title: String
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            WordWrappedText(title).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            VStack(spacing: 0) { content() }
                .worldCard()
        }
    }
}

struct SettingsDivider: View {
    var body: some View { Rectangle().fill(Color.world.line.opacity(0.18)).frame(height: 1).padding(.leading, 56) }
}

/// 설정 줄 앞 아이콘 칸 — 기본 글꼴에서 24pt, 글꼴이 커지면 칸도 같이 커진다(본문 글꼴 기준 비율).
/// 칸을 24pt 로 못 박으면 가장 큰 글꼴(AX5)에서 커진 아이콘이 칸 밖으로 넘쳐 제목 글자를 덮었다(3-0 넘침 금지)
struct SettingsIcon: View {
    let systemName: String
    var color: Color = Color.world.text2
    @ScaledMetric(relativeTo: .body) private var width: CGFloat = 24

    init(_ systemName: String, color: Color = Color.world.text2) {
        self.systemName = systemName
        self.color = color
    }

    var body: some View {
        Image(systemName: systemName).foregroundStyle(color).frame(width: width)
    }
}

struct SettingsLabel: View {
    let icon: String
    let title: String
    let subtitle: String?
    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            SettingsIcon(icon)
            VStack(alignment: .leading, spacing: 3) {
                // 낱말(일본어는 덩어리) 단위로 감는다 — ja AX5 "1日の もくひ/ょう"처럼 덩어리 안에서 끊지 않는다(3-0)
                WordWrappedText(title).font(.suite(.bold, 15)).foregroundStyle(Color.world.text)
                    .fixedSize(horizontal: false, vertical: true)
                if let subtitle {
                    WordWrappedText(subtitle).font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }
}

struct ToggleRow: View {
    let icon: String
    let title: String
    let subtitle: String?
    @Binding var isOn: Bool
    var body: some View {
        // 제목 옆에 스위치 자리가 모자라면(ja AX5 "バイブレ/ーション") 스위치를 제목 아래 줄로 내린다 — 낱말 안에서 끊지 않는다(3-0 ③).
        // 보이는 제목은 읽기에서 빼고, 스위치가 같은 제목·설명을 이름으로 갖는다(VoiceOver 는 스위치 하나로 읽는다)
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 12) {
                // 제목이 먼저 폭을 받는다 — 우선순위가 같으면 Spacer 와 폭을 반씩 나눠 "効果/音"처럼 덩어리 안에서 끊겼다
                label.layoutPriority(1)
                Spacer(minLength: 8)
                toggle
            }
            VStack(alignment: .leading, spacing: 10) {
                label
                toggle.padding(.leading, 36)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 20).padding(.vertical, 14)
        .onChange(of: isOn) { _, _ in Haptics.selection() }
    }

    private var label: some View {
        SettingsLabel(icon: icon, title: title, subtitle: subtitle).accessibilityHidden(true)
    }

    private var toggle: some View {
        Toggle(isOn: $isOn) {
            SettingsLabel(icon: icon, title: title, subtitle: subtitle)
        }
        .labelsHidden()
        .tint(Color.world.ok)
    }
}

/// 제목 + 오른쪽 값 + › — 값이 길면 제목 아래 줄로 내려간다(자르지 않는다)
private struct RowLabel: View {
    let icon: String
    let title: String
    let value: String?
    var body: some View {
        HStack(spacing: 12) {
            SettingsIcon(icon)
            ViewThatFits(in: .horizontal) {
                // 한 줄 판은 제목·값이 모두 한 줄로 들어갈 때만(그냥 Text — 한 줄 폭으로 잰다)
                HStack(spacing: 8) {
                    Text(title).font(.suite(.bold, 15)).foregroundStyle(Color.world.text).fixedSize()
                    Spacer(minLength: 4)
                    if let value { Text(value).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2).fixedSize() }
                }
                // 내린 판의 글은 낱말(일본어는 덩어리) 단위로 감는다 — ja AX5 "バージ/ョン"처럼 덩어리 안에서 끊지 않는다(3-0)
                VStack(alignment: .leading, spacing: 3) {
                    titleText
                    if let value { valueText(value) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            Image(systemName: "chevron.right").font(.system(size: 12, weight: .bold))
                .foregroundStyle(Color.world.text3)
        }
        .padding(.horizontal, 20).padding(.vertical, 16)
        .contentShape(Rectangle())
    }

    private var titleText: some View {
        WordWrappedText(title).font(.suite(.bold, 15)).foregroundStyle(Color.world.text)
            .fixedSize(horizontal: false, vertical: true)
    }

    private func valueText(_ value: String) -> some View {
        WordWrappedText(value).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2)
            .fixedSize(horizontal: false, vertical: true)
    }
}

struct LinkRow: View {
    let icon: String
    let title: String
    let value: String?
    var action: () -> Void
    var body: some View {
        Button { Haptics.impact(.light); action() } label: {
            RowLabel(icon: icon, title: title, value: value)
        }
        .buttonStyle(.plain)
    }
}

/// 안쪽 쪽으로 들어가는 줄
private struct NavRow: View {
    let icon: String
    let title: String
    let value: String?
    let route: SettingsRoute
    var body: some View {
        NavigationLink(value: route) {
            RowLabel(icon: icon, title: title, value: value)
        }
        .buttonStyle(.plain)
        .simultaneousGesture(TapGesture().onEnded { Haptics.impact(.light) })
    }
}
