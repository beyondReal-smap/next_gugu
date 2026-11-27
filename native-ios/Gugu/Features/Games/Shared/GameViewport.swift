import SwiftUI

// 게임 화면 좌표 — Unity 시험판의 캔버스(CanvasScaler 1080×1920, match width)를 그대로 옮긴다.
// 설계 좌표 1px = 화면 폭 / 1080 pt(넓은 화면에서 높이에 맞춘 좌표는 fittingReferenceHeight). 위치는 Unity 처럼 기준점(안전 영역 위 가운데·가운데, 화면 가운데)에서의
// 오프셋(오른쪽 +x, 위 +y)으로 적고, 여기서 화면 좌표(왼쪽 위 원점, 아래 +y, pt)로 바꾼다.
// 모든 좌표는 안전 영역을 무시한 전체 화면 기준이다(배경·먹구름·결과 창 어두운 막은 시스템 영역까지 덮음).

struct GameViewport: Equatable {
    /// Unity 기준 해상도 폭·높이(설계 px)
    static let referenceWidth: CGFloat = 1080
    static let referenceHeight: CGFloat = 1920

    /// 전체 화면 크기(pt)
    let size: CGSize
    /// 안전 영역(pt) — 상태 표시줄·홈 표시줄을 뺀 곳
    let safeArea: EdgeInsets
    /// 설계 px 하나가 몇 pt 인지 — 기본은 폭 맞춤(화면 폭 / 1080)
    let unit: CGFloat

    init(size: CGSize, safeArea: EdgeInsets) {
        self.init(size: size, safeArea: safeArea, unit: size.width / Self.referenceWidth)
    }

    private init(size: CGSize, safeArea: EdgeInsets, unit: CGFloat) {
        self.size = size
        self.safeArea = safeArea
        self.unit = unit
    }

    /// 9:16 보다 넓은 화면(iPad)에서는 설계 1920 높이가 화면 높이에 들도록 줄인 좌표 — 가로는 가운데 기준이라 양옆이 빈다.
    /// 세로 16칸에 맞춰 작아지는 월드(MonsterCamera: 가로 9칸·세로 16칸 중 작은 쪽, 1유닛 = 설계 120px)와 같은 비율이라
    /// 그림과 카드·제목의 자리 관계가 9:16 휴대폰(SE)과 같다. 9:16 보다 길쭉한 화면(모든 휴대폰)은 그대로(폭 맞춤).
    /// 폭 맞춤 그대로 두면 iPad 13형(1032×1376)에서 카드·판이 폭 기준으로 커져 몬스터·구구 그림을 덮었다
    func fittingReferenceHeight() -> GameViewport {
        GameViewport(size: size, safeArea: safeArea, unit: min(unit, size.height / Self.referenceHeight))
    }

    var safeRect: CGRect {
        CGRect(x: safeArea.leading, y: safeArea.top,
               width: size.width - safeArea.leading - safeArea.trailing,
               height: size.height - safeArea.top - safeArea.bottom)
    }

    func px(_ value: CGFloat) -> CGFloat { value * unit }

    func px(_ size: CGSize) -> CGSize { CGSize(width: size.width * unit, height: size.height * unit) }

    /// 안전 영역 위 가운데 기준(Unity 앵커 (0.5, 1)) — 배지 줄·문제 판
    func safeTop(x: CGFloat, y: CGFloat) -> CGPoint {
        CGPoint(x: safeRect.midX + x * unit, y: safeRect.minY - y * unit)
    }

    /// 안전 영역 아래 가운데 기준(Unity 앵커 (0.5, 0)) — B 카드·안내 글자, 옷장 카드·버튼 (y 는 위로 +)
    func safeBottom(x: CGFloat, y: CGFloat) -> CGPoint {
        CGPoint(x: safeRect.midX + x * unit, y: safeRect.maxY - y * unit)
    }

    /// 안전 영역 가운데 기준(Unity 앵커 (0.5, 0.5)) — 알림·"잡혔어요!"
    func safeCenter(x: CGFloat, y: CGFloat) -> CGPoint {
        CGPoint(x: safeRect.midX + x * unit, y: safeRect.midY - y * unit)
    }

    /// 전체 화면 가운데 기준 — 쉬는 창·결과 창(Unity 에서 안전 영역 밖 캔버스에 둔 것)
    func screenCenter(x: CGFloat, y: CGFloat) -> CGPoint {
        CGPoint(x: size.width / 2 + x * unit, y: size.height / 2 - y * unit)
    }

    /// 설계 px 로 적은 상자(가운데·크기)의 화면 사각형
    func rect(center: CGPoint, designSize: CGSize) -> CGRect {
        let s = px(designSize)
        return CGRect(x: center.x - s.width / 2, y: center.y - s.height / 2, width: s.width, height: s.height)
    }
}

extension View {
    /// 화면 좌표의 가운데·pt 크기로 놓는다 (전체 화면 ZStack 안에서)
    func placed(at center: CGPoint, size: CGSize) -> some View {
        frame(width: size.width, height: size.height).position(center)
    }

    /// DesignColumn 안 자리 — 판 가운데 기준 x·y(pt, y 는 위가 +)와 줄 폭(pt)
    func designSlot(x: CGFloat = 0, y: CGFloat, width: CGFloat) -> some View {
        layoutValue(key: DesignSlot.self, value: DesignSlot(x: x, y: y, width: width))
    }
}

struct DesignSlot: LayoutValueKey, Equatable {
    static let defaultValue = DesignSlot(x: 0, y: 0, width: 0)
    let x: CGFloat
    let y: CGFloat
    let width: CGFloat
}

/// 설계 좌표에 줄을 놓는 판(쉬는 창·결과 창·계단 문제 판) — 글이 감겨 한 줄일 때보다 커지면 그만큼 아래 줄을 밀고
/// 판이 길어진다(계획서 redesign-v1 3-0: 글자를 줄이거나 자르지 않고 상자를 키운다).
/// 자식마다 designSlot 으로 가운데 x·y 와 폭을 준다. 같은 y 의 자식은 한 줄이라 같이 밀린다.
/// 한 줄 높이는 폭 제한 없이 잰 높이, 실제 높이는 슬롯 폭에서 잰 높이 — 모두 한 줄이면 예전 고정 좌표와 같은 자리다
struct DesignColumn: Layout {
    /// 기본(아무것도 감기지 않을 때) 판 크기(pt)
    let size: CGSize

    private struct Row {
        var members: [(index: Int, single: CGFloat, actual: CGFloat)] = []
        var grow: CGFloat { members.map { max(0, $0.actual - $0.single) }.max() ?? 0 }
    }

    private func rows(_ subviews: Subviews) -> [Row] {
        var byY: [CGFloat: Row] = [:]
        for (i, sub) in subviews.enumerated() {
            let slot = sub[DesignSlot.self]
            let single = sub.sizeThatFits(ProposedViewSize(width: .infinity, height: nil)).height
            let actual = sub.sizeThatFits(ProposedViewSize(width: slot.width, height: nil)).height
            byY[slot.y, default: Row()].members.append((i, single, actual))
        }
        return byY.keys.sorted(by: >).map { byY[$0]! }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        CGSize(width: size.width, height: size.height + rows(subviews).map(\.grow).reduce(0, +))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var shift: CGFloat = 0
        for row in rows(subviews) {
            for m in row.members {
                let slot = subviews[m.index][DesignSlot.self]
                // 한 줄일 때의 위 끝에 붙여 아래로 자란다
                let top = bounds.minY + size.height / 2 - slot.y - m.single / 2 + shift
                subviews[m.index].place(at: CGPoint(x: bounds.midX + slot.x, y: top), anchor: .top,
                                        proposal: ProposedViewSize(width: slot.width, height: m.actual))
            }
            shift += row.grow
        }
    }
}
