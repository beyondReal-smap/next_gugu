import SwiftUI

// 탭 틀 — 홈·지도·보물 세 화면 + 아래 WorldTabBar (계획서 redesign-v1 3-0 탭 바, 3-1).
// 시스템 TabView 대신 세 화면을 ZStack 에 모두 살려 둔다. 고르지 않은 화면은 숨기고 누르기·화면 읽기를 끈다.
// 그래서 탭을 오가도 스크롤 위치가 남고, iPadOS 18 의 위쪽 탭 바 변형이 끼어들지 않으며,
// 탭을 바꾸는 길이 탭 바 누르기와 Router.follow(알림 이동) 둘뿐이다(시스템이 선택을 바꾸지 않는다).

struct MainTabView: View {
    @Environment(Router.self) private var router

    var body: some View {
        ZStack {
            page(.home) { HomeView() }
            // 지도 탭 — V1 모험 지도(섬 8개·점선 길, 계획서 9절). 섬 시트는 Router.islandSheet 가 연다
            page(.map) { MapView() }
            page(.treasure) { TreasureView() }
        }
        // 탭 바 높이만큼 세 화면의 아래 안전 영역이 늘어나 스크롤 끝 내용이 탭 바에 가리지 않는다
        .safeAreaInset(edge: .bottom, spacing: 0) {
            WorldTabBar(selection: router.tab) { tab in
                // 이미 고른 탭을 다시 눌러도 울린다(예전 시스템 탭 바·Android 와 같음)
                Haptics.impact(.light)
                router.tab = tab
            }
        }
    }

    private func page<Content: View>(_ tab: AppTab, @ViewBuilder _ content: () -> Content) -> some View {
        let on = router.tab == tab
        return content()
            .opacity(on ? 1 : 0)
            .allowsHitTesting(on)
            .accessibilityHidden(!on)
    }
}
