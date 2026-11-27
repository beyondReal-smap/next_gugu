import SwiftUI

// 위쪽 아이콘 배지 (Unity 시험판 HudBadge.cs 이식): 크림 알약 + 왼쪽 아이콘 + 숫자(또는 막대).
// "계단 12" 같은 글자 대신 그림으로 읽히게 하고, 값이 바뀌면 통통 튀어 "방금 올랐다"를 보여 준다.
// 상태(HudBadgeState)는 엔진이 프레임마다 update 하고, 뷰(HudBadgeView)는 그 값을 그리기만 한다.

struct HudBadgeState: Equatable {
    /// 알약 높이(설계 px) — 배지 폭은 이 2배 이상이어야 아이콘 옆 숫자 칸이 남음
    static let height: CGFloat = 110
    static let popSec = 0.28

    private(set) var value: Int?
    /// 막대형(A 먹구름 거리): 0~1
    private(set) var fill: Double = 0
    /// 위험(빨강) 동안 계속 두근거림
    private(set) var danger = false
    private var pop: Double = 0
    private var pulse: Double = 0

    /// 새 판: 통통 없이 값만 맞춤
    mutating func reset(_ value: Int?) {
        self.value = value
        fill = 0
        danger = false
        pop = 0
        pulse = 0
    }

    mutating func setValue(_ newValue: Int) {
        guard value != newValue else { return }
        let first = value == nil
        value = newValue
        if !first { pop = 1 }
    }

    mutating func setBar(fill: Double, danger: Bool) {
        self.fill = min(1, max(0, fill))
        setDanger(danger)
    }

    /// 숫자형도 위험 표시(B 남은 10초): 숫자를 빨갛게 + 두근거림
    mutating func setDanger(_ on: Bool) {
        danger = on
        if !on { pulse = 0 }
    }

    mutating func update(_ dt: Double) {
        pop = max(0, pop - dt / Self.popSec)
        if danger { pulse += dt }
    }

    /// 아이콘·숫자 크기 배율(커졌다 제자리 + 위험 두근거림)
    var scale: CGFloat {
        var s = 1 + 0.18 * sin(pop * .pi)
        if danger { s *= 1 + 0.06 * abs(sin(pulse * 7)) }
        return CGFloat(s)
    }
}

struct HudBadgeView: View {
    enum Content: Equatable {
        case number
        case bar
    }

    let state: HudBadgeState
    /// 아이콘 그림 파일 이름(GameArt)
    let icon: String
    /// 배지 최소 폭(설계 px) — 숫자가 넓어지면 더 넓어진다
    let width: CGFloat
    var content: Content = .number
    /// 캐릭터 그림처럼 여백이 큰 정사각형 그림은 키워서 다른 아이콘과 크기를 맞춤
    var iconScale: CGFloat = 1
    /// 설계 px → pt
    let unit: CGFloat

    private static let iconSize: CGFloat = 124   // 알약보다 살짝 크게 — 아이콘이 테두리 밖으로 조금 나와 또렷함
    private static let barHeight: CGFloat = 38

    /// [아이콘 칸 0.9h][숫자(또는 막대) 칸][오른쪽 반원 안쪽 0.2h]. 폭 width·높이 h 는 최소값이고, 숫자가 칸보다 넓으면(세 자리 이상)
    /// 알약이 숫자만큼 넓어진다. 숫자는 게임 판 글자라 글꼴 크기 설정을 따르지 않는다(Font.board, spec-u13 1) — 줄이거나 "…" 로 자르지 않는다(계획서 redesign-v1 3-0, spec-u11a 1).
    /// 배지 줄에서는 HudBadgeRow 가 자리를 잡아 커진 배지가 옆 배지와 겹치지 않게 다음 줄로 넘긴다
    var body: some View {
        let h = HudBadgeState.height
        // 숫자 칸 가운데는 예전 고정 칸([h+2 … width−0.3h])과 같은 자리다. 칸을 양쪽으로 조금 넓혀 기본 글꼴의 두 자리 수는
        // 예전처럼(그때는 살짝 줄여서) 기본 폭 안에 들어가고, 그보다 넓으면 알약이 커진다
        let slotWidth = (width - h * 1.1) * unit
        let scale = state.scale
        HStack(spacing: 0) {
            Color.clear.frame(width: h * 0.9 * unit, height: 0)
            switch content {
            case .number:
                Text(state.value.map(String.init) ?? "")
                    .font(.board(.extrabold, 66 * unit))
                    .foregroundStyle(state.danger ? GamePalette.wrong : GamePalette.ink)
                    .fixedSize()
                    .frame(minWidth: slotWidth)
                    .scaleEffect(scale)
                    .offset(y: -2 * unit)
            case .bar:
                // 막대 길이는 예전 칸 폭 그대로, 넓힌 칸 가운데에
                bar(width: (width - h * 1.3 - 2) * unit)
                    .frame(minWidth: slotWidth)
            }
            Color.clear.frame(width: h * 0.2 * unit, height: 0)
        }
        .frame(minWidth: width * unit, minHeight: h * unit)
        .background {
            PillBackground()
                .scaleEffect(content == .bar && state.danger ? scale : 1)
        }
        .overlay(alignment: .leading) {
            GameArt.image(icon)
                .resizable()
                .scaledToFit()
                .frame(width: Self.iconSize * iconScale * unit, height: Self.iconSize * iconScale * unit)
                .scaleEffect(scale)
                .frame(width: h * unit, height: h * unit)
        }
        .allowsHitTesting(false)
    }

    private func bar(width: CGFloat) -> some View {
        let height = Self.barHeight * unit
        return ZStack(alignment: .leading) {
            PillBackground(color: GamePalette.ink)
                .opacity(0.22)
            if state.fill > 0 {
                PillBackground(color: state.danger ? GamePalette.wrong : GamePalette.correct)
                    .frame(width: width * state.fill)
            }
        }
        .frame(width: width, height: height)
    }
}

/// 위 배지 줄 — [⏸] 오른쪽 left(설계 px)부터 오른쪽 끝까지 배지를 왼쪽부터 놓고, 숫자가 길어져 배지가 커져 한 줄에 안 들어가면
/// 다음 줄로 쌓는다(글자를 줄이거나 자르지 않는다, 계획서 3-0). 기본 글꼴에서는 예전 고정 자리와 같다.
/// extra 에는 한 줄(배지 높이)보다 늘어난 높이(pt)를 알린다 — 화면이 아래 문제 판을 그만큼 내려 배지가 판을 가리지 않게 한다
struct HudBadgeRow<Content: View>: View {
    let viewport: GameViewport
    /// 첫 배지 왼쪽 끝(설계 px, 안전 영역 가운데 기준)
    let left: CGFloat
    /// 배지 사이(설계 px)
    let spacing: CGFloat
    @Binding var extra: CGFloat
    @ViewBuilder var content: () -> Content

    /// 마지막 배지 오른쪽 끝(설계 px) — 두 게임 모두 별 배지가 여기서 끝난다
    static var right: CGFloat { 526 }

    var body: some View {
        let u = viewport.unit
        let origin = viewport.safeTop(x: left, y: PauseLayout.hudRowY + HudBadgeState.height / 2)
        FlowRow(spacing: spacing * u) { content() }
            .frame(width: (Self.right - left) * u, alignment: .leading)
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { max(0, $0.size.height - HudBadgeState.height * u) } action: { extra = $0 }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .offset(x: origin.x, y: origin.y)
    }
}

extension View {
    /// 별 배지 아이콘 가운데(게임 화면 좌표) — 코인이 날아가 닿는 곳. 배지가 커지거나 다음 줄로 가도 실제 자리를 알린다
    func reportsCoinIcon(space: String, unit: CGFloat, _ report: @escaping (CGPoint) -> Void) -> some View {
        onGeometryChange(for: CGPoint.self) { geo in
            let f = geo.frame(in: .named(space))
            return CGPoint(x: f.minX + HudBadgeState.height * unit / 2, y: f.midY)
        } action: { report($0) }
    }
}
