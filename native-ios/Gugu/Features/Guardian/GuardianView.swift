import SwiftUI

// 보호자 화면 — 3초 문을 지나면 열린다. 머리(열쇠 + "보호자", "✕ 아이 화면으로") + 쪽 고르기 [리포트 | 설정·계정]
// (계획서 redesign-v1 3-7·3-8, V1 shots/06·07). 보호자 구역도 아이 화면과 같은 월드 스타일(spec-u15, 대표님 결정 11-27) —
// 바탕은 글과 숫자가 많아 하늘 그림 대신 paper2 한 색, 묶음은 paper 젤리 판.

struct GuardianView: View {
    /// 처음 쪽과 설정 안에서 바로 열 곳 — 열린 채로 알림 이동이 오면 바뀐다
    let destination: GuardianDestination
    /// 기기 테마 — 테마가 '기기 따라'일 때 덮개에 명시적으로 건다. 떠 있는 덮개는 preferredColorScheme(nil)로
    /// 되돌려도 이전 테마를 유지하기 때문이다(iOS 동작 — 예전 설정 시트와 같은 처리)
    let deviceScheme: ColorScheme
    var onEvent: (GuardianEvent) -> Void

    @Environment(ThemeStore.self) private var theme
    @Environment(GameStore.self) private var game
    @Environment(\.dynamicTypeSize) private var typeSize

    enum Page: Hashable { case report, settings }

    @State private var page: Page
    @State private var path: [SettingsRoute]

    init(destination: GuardianDestination, deviceScheme: ColorScheme, onEvent: @escaping (GuardianEvent) -> Void) {
        self.destination = destination
        self.deviceScheme = deviceScheme
        self.onEvent = onEvent
        let start = Self.start(destination)
        _page = State(initialValue: start.page)
        _path = State(initialValue: start.path)
    }

    private static func start(_ destination: GuardianDestination) -> (page: Page, path: [SettingsRoute]) {
        switch destination {
        case .report, .paywall: return (.report, [])
        case .settings(let focus): return (.settings, focus == .notifications ? [.notifications] : [])
        }
    }

    var body: some View {
        NavigationStack(path: $path) {
            VStack(spacing: 0) {
                // 접근성 큰 글꼴에서는 머리·쪽 고르기가 화면 절반을 넘어 고정해 두면 눌려 글이 판 밖으로 겹쳤다(SE AX5 vi·hi) —
                // 그때는 내용과 같이 스크롤한다(3-0 ③ 배치 바꾸기)
                if !typeSize.isAccessibilitySize { top }
                ScrollView {
                    if typeSize.isAccessibilitySize { top }
                    Group {
                        switch page {
                        case .report:
                            ReportPage(report: GuardianReport.build(game.state, today: Commit.todayStr()),
                                       dailyGoal: game.state.dailyGoal,
                                       recentAccuracy: game.state.recentAccuracy)
                        case .settings:
                            SettingsPage()
                        }
                    }
                    .padding(.horizontal, 20).padding(.top, 4).padding(.bottom, 32)
                    .readableWidth()
                }
                .scrollIndicators(.hidden)
            }
            .background(Color.world.paper2.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: SettingsRoute.self) { route in
                SettingsSubpage(route: route)
            }
        }
        .tint(Color.world.text)
        .preferredColorScheme(theme.colorScheme ?? deviceScheme)
        // 열린 채로 알림 이동이 오면(설정 › 알림 등) 그 쪽으로 옮긴다
        .onChange(of: destination) { _, next in
            let start = Self.start(next)
            page = start.page
            path = start.path
        }
    }

    private var top: some View {
        VStack(spacing: 14) {
            header
            pagePicker
        }
        .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, 12)
        .readableWidth()
    }

    /// 한 줄에 다 들어가면 [열쇠 보호자 … ✕ 아이 화면으로], 아니면(큰 글꼴·긴 언어) 닫기 단추를 제목 아래 줄로 내린다 —
    /// 한 줄에 우겨 넣으면 "보호자"가 글자 단위로 끊기고 단추가 세 줄 동그라미가 된다
    private var header: some View {
        ViewThatFits(in: .horizontal) {
            // 한 줄 판은 제목·단추 글이 모두 한 줄로 들어갈 때만(그냥 Text — 한 줄 폭으로 잰다)
            HStack(alignment: .center, spacing: 10) {
                HStack(alignment: .center, spacing: 10) {
                    headerKey
                    Text("보호자").font(.suite(.heavy, 26)).foregroundStyle(Color.world.text)
                        .accessibilityAddTraits(.isHeader)
                        .fixedSize()
                }
                Spacer(minLength: 8)
                closeButton(Text("아이 화면으로").font(.suite(.bold, 15)).fixedSize())
            }
            // 쌓은 판의 글은 낱말(일본어는 덩어리) 단위로 감는다 — 낱말 안에서 끊지 않는다(3-0)
            VStack(alignment: .leading, spacing: 10) {
                headerTitle
                closeButton(WordWrappedText(String(localized: "아이 화면으로"))
                    .font(.suite(.bold, 15))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    /// 열쇠 옆에 제목 낱말이 안 들어가면(hi "अभिभावक" AX5) 열쇠를 제목 위로 올린다 — 낱말 안에서 끊지 않는다(3-0)
    private var headerTitle: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .center, spacing: 10) {
                headerKey
                headerText
            }
            VStack(alignment: .leading, spacing: 6) {
                headerKey
                headerText
            }
        }
    }

    private var headerKey: some View {
        WorldArt.iconKey.image.frame(width: 36, height: 36)
    }

    private var headerText: some View {
        WordWrappedText(String(localized: "보호자"))
            .font(.suite(.heavy, 26)).foregroundStyle(Color.world.text)
            .accessibilityAddTraits(.isHeader)
            .fixedSize(horizontal: false, vertical: true)
    }

    private func closeButton(_ title: some View) -> some View {
        Button {
            Haptics.impact(.light)
            onEvent(.dismiss)
        } label: {
            HStack(spacing: 4) {
                Image(systemName: "xmark").font(.system(size: 13, weight: .bold)).accessibilityHidden(true)
                title
            }
            .foregroundStyle(Color.world.text)
            .padding(.horizontal, 14).padding(.vertical, 8)
            .frame(minHeight: 44)
            // paper2 바탕 위라 paper 알약 + line 테두리(탭 머리 열쇠 단추와 같은 알약 모양)
            .background(Color.world.paper, in: Capsule())
            .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2))
        }
        .buttonStyle(PressScaleStyle())
    }

    /// [리포트 | 설정·계정] — 시스템 분할 단추는 긴 언어에서 글을 자르므로 직접 그린다(두 줄로 감긴다)
    /// 반쪽 폭에 가장 긴 낱말(일본어는 덩어리)이 안 들어가면(ja AX5 "レポート") 두 칸을 위아래로 쌓는다 — 낱말 안에서 끊지 않는다(3-0)
    /// 고른 쪽은 lav 젤리 판, 안 고른 쪽은 paper2 + line 2(WorldPlate). 나란할 때는 두 칸 높이를 맞춘다
    private var pagePicker: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 10) { pageButtons }
                .fixedSize(horizontal: false, vertical: true)
            VStack(spacing: 12) { pageButtons }
        }
        // 고른 판의 그림자(아래 5)가 다음 줄에 닿지 않게
        .padding(.bottom, 5)
    }

    @ViewBuilder
    private var pageButtons: some View {
        pageButton(.report, String(localized: "리포트", comment: "보호자 화면 쪽 고르기 — 아이 학습 리포트"))
        pageButton(.settings, String(localized: "설정·계정", comment: "보호자 화면 쪽 고르기 — 설정과 계정·이용권"))
    }

    private func pageButton(_ target: Page, _ title: String) -> some View {
        let on = page == target
        return Button {
            guard !on else { return }
            Haptics.selection()
            page = target
            path = []
        } label: {
            WordWrappedText(title)
                .font(.suite(on ? .extrabold : .bold, 16))
                .foregroundStyle(on ? World.ink : Color.world.text2)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 8).padding(.vertical, 10)
                .frame(maxWidth: .infinity, minHeight: 48, maxHeight: .infinity)
                .background { WorldPlate(selected: on, radius: 16) }
                .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityAddTraits(on ? [.isSelected] : [])
    }
}
