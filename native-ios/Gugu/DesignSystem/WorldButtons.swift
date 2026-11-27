import SwiftUI

// 월드 단추 (계획서 redesign-v1 3-0, spec-u14 4절, spec-u15) — 아이 화면(게임 시작 창·잠김 카드·체험 끝 창·세션·결과·표 보기·온보딩)과
// 보호자 구역(리포트·설정·계정·출생연도 확인·결제·푸시 동의)이 같이 쓴다.
// 주 단추(누르면 진행: 시작·계속하기·한 판 더·확인·구매)는 sun 젤리 판 + 남색 글, 보조 단추(닫기·그만하기·나중에·취소)는 paper2 + line 테두리 2.
// 위험 동작(초기화·계정 삭제·로그아웃 확인)은 보조 단추에 빨강 글(destructive) — 빨강 판 토큰은 만들지 않는다.
// 꺼진 단추(.disabled)는 opacity 가 아니라 paper2 + 흐린 글(text3) — sun 에 opacity 를 걸면 바탕과 섞여 탁한 색이 된다(U14 키패드와 같은 규칙).
// 글은 낱말 단위로 감기고 단추가 자란다(글자를 줄이거나 자르지 않는다). 앞 그림(▶·열쇠 등)은 호출부가 넘긴다 —
// 디자인 시스템은 기능 폴더 그림(GameArt)을 모른다.
// 위 4pt 는 바로 위 젤리 판의 그림자(아래 5, 자리를 차지하지 않음)와 떨어뜨리는 몫이다.

/// 주 단추 — sun 젤리 판. large 는 게임 시작 창 [▶ 시작]·온보딩 [시작하기] 크기.
/// fillsHeight — 같은 줄 높이 맞춤(줄 HStack 에 `.fixedSize(horizontal: false, vertical: true)` 를 걸고 켠다, 계획서 3-0)
struct WorldPrimaryButton<Icon: View>: View {
    let title: String
    var large = false
    var fillsHeight = false
    let action: () -> Void
    @ViewBuilder var icon: () -> Icon
    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            HStack(spacing: large ? 10 : 8) {
                icon()
                WordWrappedText(title)
                    .font(.suite(.heavy, large ? 22 : 18))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            // sun 은 낮·밤 같은 노랑이라 글·그림은 늘 남색(World.ink). 꺼지면 paper2 판 위 흐린 글
            .foregroundStyle(isEnabled ? World.ink : Color.world.text3)
            .padding(.horizontal, 12).padding(.vertical, large ? 10 : 8)
            .frame(maxWidth: .infinity, minHeight: large ? 60 : 56, maxHeight: fillsHeight ? .infinity : nil)
            .background {
                if isEnabled {
                    Color.clear.worldCard(Color.world.sun, radius: large ? 22 : 20)
                } else {
                    WorldPlate(selected: false, radius: large ? 22 : 20)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .padding(.top, 4)
    }
}

extension WorldPrimaryButton where Icon == EmptyView {
    init(title: String, large: Bool = false, fillsHeight: Bool = false, action: @escaping () -> Void) {
        self.init(title: title, large: large, fillsHeight: fillsHeight, action: action) { EmptyView() }
    }
}

/// 보조 단추 — paper2 바탕 + line 테두리 2(다음에 할래요·나가기·그만하기·닫기·취소).
/// destructive — 되돌릴 수 없는 일의 확인 단추(초기화 확인·삭제 확인·로그아웃)는 글만 빨강(GG.danger, 상태색)
struct WorldSecondaryButton<Icon: View>: View {
    let title: String
    var destructive = false
    var fillsHeight = false
    let action: () -> Void
    @ViewBuilder var icon: () -> Icon
    @Environment(\.isEnabled) private var isEnabled

    private var foreground: Color {
        guard isEnabled else { return .world.text3 }
        return destructive ? .gg.danger : .world.text
    }

    var body: some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            HStack(spacing: 6) {
                icon()
                WordWrappedText(title)
                    .font(.suite(.heavy, 16))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(foreground)
            .padding(.horizontal, 16).padding(.vertical, 10)
            .frame(maxWidth: .infinity, minHeight: 48, maxHeight: fillsHeight ? .infinity : nil)
            .background { WorldPlate(selected: false, radius: 20) }
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .padding(.top, 4)
    }
}

extension WorldSecondaryButton where Icon == EmptyView {
    init(title: String, destructive: Bool = false, fillsHeight: Bool = false, action: @escaping () -> Void) {
        self.init(title: title, destructive: destructive, fillsHeight: fillsHeight, action: action) { EmptyView() }
    }
}

/// 고르는 판 — 고른 쪽은 lav 젤리 판(line 3 + 아래 그림자 5), 안 고른 쪽은 paper2 + line 테두리 2.
/// 보호자 화면 쪽 고르기·값 고르기 칩이 같이 쓴다(게임 시작 창 GameOrderPicker 와 같은 규칙, spec-u14 3절).
/// lav 는 낮·밤 같은 밝은 색이라 고른 쪽 글은 World.ink, 안 고른 쪽 글은 world.text2(밤 paper2 는 남색)
struct WorldPlate: View {
    let selected: Bool
    var radius: CGFloat = 18

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        if selected {
            Color.clear.worldCard(Color.world.lav, radius: radius)
        } else {
            ZStack {
                shape.fill(Color.world.paper2)
                shape.strokeBorder(Color.world.line, lineWidth: 2)
            }
        }
    }
}

/// 값 고르기 칩(하루 목표·곱하는 수·테마) — 고른 칩은 lav 젤리 판, 나머지는 paper2 + line 2
struct WorldChoiceChips<T: Hashable>: View {
    let options: [T]
    let selected: T
    let label: (T) -> String
    var onSelect: (T) -> Void
    var body: some View {
        // 한 줄에 칩 폭이 가장 긴 낱말(일본어는 덩어리)보다 좁아지면 열을 줄인다(4 → 2 → 1, 줄마다 같은 수) — 좁은 칸에 우겨 넣으면
        // ja AX5 에서 "10/も/ん"처럼 글자 단위로 끊겼다(3-0 ③ 배치 바꾸기). 같은 줄 칩은 같은 높이를 쓴다(TileGrid)
        TileGrid(maxColumns: options.count, spacing: 8, evenRows: true) {
            ForEach(options, id: \.self) { option in
                let on = option == selected
                Button {
                    Haptics.selection()
                    onSelect(option)
                } label: {
                    // 글이 길면(긴 언어·큰 글꼴) 칩 안에서 낱말 단위로 감기고 칩 키가 커진다 — 높이 고정은 글을 잘랐다
                    WordWrappedText(label(option))
                        .font(.suite(on ? .extrabold : .bold, 14))
                        .foregroundStyle(on ? World.ink : Color.world.text2)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.horizontal, 4).padding(.vertical, 8)
                        // 최소 터치 영역 44pt. 한 칩이 두 줄이 되면 같은 줄 칩도 그 높이를 같이 쓴다(3-0 같은 줄 높이)
                        .frame(maxWidth: .infinity, minHeight: 44, maxHeight: .infinity)
                        .background { WorldPlate(selected: on, radius: 14) }
                        .contentShape(Rectangle())
                }
                .buttonStyle(PressScaleStyle())
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        // 고른 칩의 그림자(아래 5)가 다음 줄에 닿지 않게
        .padding(.bottom, 5)
    }
}
