import SwiftUI

// 아래 탭 바 — 홈·지도·보물 (계획서 redesign-v1 3-0 탭 바, V1 shots/01·02·04 아래 줄).
// 세 칸은 같은 폭. 그림 위, 이름 아래. 켜진 탭은 sun 둥근 판 + line 테두리, 이름 굵게.
// 이름이 안 들어가면(긴 언어·큰 글꼴) 두 줄로 감기고, 세 칸은 그중 가장 큰 칸의 높이를 같이 쓴다(3-0 같은 줄 높이 맞춤).
// 글 크기는 xxxLarge 까지만 따라 커지고, 그보다 큰 접근성 크기에서는 길게 누르면 큰 글 보기(Large Content Viewer)로 보인다 —
// 시스템 탭 바와 같은 방식. 끝까지 키우면 한 칸(폭 약 118pt)에 "Treasures" 한 단어도 안 들어가 "Treasu/res" 처럼 낱말 중간이 끊겼다

struct WorldTabBar: View {
    let selection: AppTab
    let select: (AppTab) -> Void

    /// 이 크기까지는 글이 커지고 두 줄로 감긴다. 그 위는 큰 글 보기로
    static let largestTextSize = DynamicTypeSize.xxxLarge

    var body: some View {
        VStack(spacing: 0) {
            Rectangle().fill(Color.world.line).frame(height: 3)
            HStack(alignment: .top, spacing: 6) {
                ForEach(AppTab.allCases, id: \.self) { tab in
                    WorldTabButton(tab: tab, on: tab == selection) { select(tab) }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 12)
            .padding(.top, 8)
            .padding(.bottom, 4)
            .readableWidth()
        }
        .background(Color.world.paper.ignoresSafeArea(edges: .bottom))
        .dynamicTypeSize(...Self.largestTextSize)
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }
}

private struct WorldTabButton: View {
    let tab: AppTab
    let on: Bool
    let action: () -> Void

    /// 이름 글 크기 — 탭 바에 건 dynamicTypeSize 상한을 따른다
    @ScaledMetric(relativeTo: .footnote) private var labelSize: CGFloat = 13

    /// hi·vi·id 는 Font.suite 가 UIFontMetrics 로 키워 SwiftUI 의 크기 상한을 건너뛰므로(인니어 AX5 에서 "Beran/da" 로 끊김),
    /// 여기서는 상한을 따르는 크기로 시스템 글꼴을 직접 만든다. 나머지 언어는 .custom 글꼴이라 상한을 그대로 따른다
    private var labelFont: Font {
        let weight: SUITE = on ? .heavy : .bold
        guard [.hi, .vi, .id].contains(AppLanguage.current) else { return .suite(weight, 13) }
        return Font(UIFont.systemFont(ofSize: labelSize, weight: weight.systemWeight))
    }

    var body: some View {
        Button(action: action) {
            VStack(spacing: 3) {
                icon
                Text(tab.title)
                    .font(labelFont)
                    .foregroundStyle(on ? Color.world.text : Color.world.text3)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text(tab.title))
        .accessibilityAddTraits(on ? .isSelected : [])
        .accessibilityShowsLargeContentViewer()
        .accessibilityIdentifier("tab.\(tab.id)")
    }

    /// 그림 자리(64×42)는 그림이라 고정한다. 켜진 탭은 sun 판 위로 그림이 살짝 솟는다(V1)
    private var icon: some View {
        ZStack {
            if on {
                Capsule().fill(Color.world.line).offset(y: 3)
                Capsule().fill(Color.world.sun)
                Capsule().strokeBorder(Color.world.line, lineWidth: 2.5)
            }
            tab.art.image
                .frame(height: on ? 38 : 34)
                .offset(y: on ? -4 : 0)
                .opacity(on ? 1 : 0.62)
        }
        .frame(width: 64, height: 42)
    }
}

private extension AppTab {
    var id: String {
        switch self {
        case .home: "home"
        case .map: "map"
        case .treasure: "treasure"
        }
    }

    var title: String {
        switch self {
        case .home: String(localized: "홈")
        case .map: String(localized: "지도", comment: "아래 탭 이름 — 섬(단)을 고르는 모험 지도 탭")
        case .treasure: String(localized: "보물")
        }
    }

    var art: WorldArt {
        switch self {
        case .home: .tabHome
        case .map: .tabMap
        case .treasure: .tabTreasure
        }
    }
}
