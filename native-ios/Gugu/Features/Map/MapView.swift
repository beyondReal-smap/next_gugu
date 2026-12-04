import SwiftUI

// 지도 탭 「모험 지도」 2단계 — V1 섬 지도 (명세 .claude/scratch/redesign/spec-u12-map.md, 계획서 redesign-v1 5-6·9).
// 고정 머리("모험 지도" + 별 칩 + 보호자 열쇠) 아래 한 장의 세로 지도 — 맨 아래 땅(길 시작)에서 2~9단, 위 하늘로 10~19단까지
// 섬 18개가 점선 길 하나로 이어진다(U16). 구구가 서 있는 섬이 오늘의 섬, 무지개 = 섞어서, 열기구는 누르지 않는 장식.
// 섬(또는 그 위 "오늘은 여기!" 꼬리표)을 누르면 Router.openIsland → 섬 시트(IslandSheet).
// 시트에서 고른 시작은 시트가 다 닫힌 뒤 실행한다(닫히는 도중에 전체화면을 띄우면 표시가 무시될 수 있다).
// ① 배우기(표 보고 외우기)도 같은 방식 — 섬 시트가 다 내려간 뒤 표 시트가 새로 올라오고, 표 시트 [뒤로]는 다 내려간 뒤 섬 시트를 다시 올린다(U16c).
// 좌표·배율·자리 계산은 AdventureMap.swift(순수 모델), 여기서는 그 자리표대로 그린다(IslandMapLayout).
// 넘침 규칙(3-0): 꼬리표·먹구름 쫓기는 내용 폭이고, 겹치면 빈 자리로 옮기거나 캔버스를 아래로 늘린다(글을 줄이지 않는다).

struct MapView: View {
    @Environment(GameStore.self) private var game
    @Environment(SessionStore.self) private var session
    @Environment(Router.self) private var router

    /// 시트에서 고른 시작 — 시트가 완전히 닫힌 뒤 띄운다
    @State private var pendingStart: PracticeStart?

    var body: some View {
        let map = AdventureMap(state: game.state, today: Commit.todayStr())
        VStack(spacing: 0) {
            header(map)
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 4)
                .readableWidth()
                .accessibilityElement(children: .contain)
                .accessibilitySortPriority(2)
            GeometryReader { geo in
                IslandMapScroll(map: map, viewport: geo.size) {
                    Haptics.impact(.light)
                    session.startReview()
                }
            }
            .accessibilitySortPriority(1)
        }
        .background(World.skyGradient.ignoresSafeArea())
        .accessibilityElement(children: .contain)
        .sheet(item: sheetItem, onDismiss: sheetDismissed) { item in
            switch item.sheet {
            case .island(let pick):
                IslandSheet(pick: pick,
                            onStart: { start in
                                pendingStart = start
                                router.closeMapSheet()
                            })
            case .table(let table):
                // 높이는 예전 섬 시트 안쪽 단계와 같은 가장 큰 높이
                TableSheet(table: table,
                           onPractice: {
                               pendingStart = .session(.practice, table: table)
                               router.closeMapSheet()
                           },
                           onBack: { router.backToIsland() })
                    .presentationDetents([.large])
                    .presentationDragIndicator(.visible)
            }
        }
    }

    /// 시트 하나 — 섬 시트는 id 가 같아서 떠 있는 동안 고른 섬이 바뀌어도 다시 띄우지 않고 내용만 바꾼다.
    /// 섬 시트 ↔ 표 시트는 늘 앞 시트가 다 내려간 뒤(nil 을 거쳐) 바뀐다(Router.nextSheet)
    private struct SheetItem: Identifiable {
        let sheet: MapSheet
        var id: String {
            switch sheet {
            case .island: return "island"
            case .table: return "table"
            }
        }
    }

    /// 시스템이 시트를 닫을 때(아래로 끌기)만 nil 을 쓴다 — 그냥 닫힘(다음 시트 없음)
    private var sheetItem: Binding<SheetItem?> {
        Binding(get: { router.mapSheet.map(SheetItem.init) },
                set: { if $0 == nil { router.closeMapSheet() } })
    }

    /// 시트가 다 내려간 뒤 — 미뤄 둔 다음 시트(표 시트·섬 시트)를 올리거나, 고른 시작을 띄운다
    private func sheetDismissed() {
        router.sheetDismissed()
        runPendingStart()
    }

    private func runPendingStart() {
        guard let start = pendingStart else { return }
        pendingStart = nil
        switch start {
        case .session(let mode, let table):
            session.start(mode, table: table)
        case .minigame(let minigame, let table):
            router.open(minigame, start: .table(table))
        }
    }

    // MARK: - 머리

    /// 한 줄에 다 들어가면 [제목 별 … 열쇠], 아니면(큰 글꼴·긴 언어) 제목 아래 줄로 [별 … 열쇠], 그래도 넘치면 한 줄씩.
    /// 별 칩과 열쇠는 같은 줄이면 키를 맞춘다(3-0)
    private func header(_ map: AdventureMap) -> some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) {
                headerTitle
                starChip(map)
                Spacer(minLength: 8)
                GuardianKeyButton()
            }
            .fixedSize(horizontal: false, vertical: true)
            VStack(alignment: .leading, spacing: 10) {
                headerTitle
                HStack(spacing: 8) {
                    starChip(map)
                    Spacer(minLength: 8)
                    GuardianKeyButton()
                }
                .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            VStack(alignment: .leading, spacing: 10) {
                headerTitle
                starChip(map)
                GuardianKeyButton()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var headerTitle: some View {
        Text("모험 지도", comment: "지도 탭 머리 제목")
            .font(.suite(.heavy, 28))
            .foregroundStyle(Color.world.text)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }

    /// 지도의 섬(2~19단) 별 합 / 54
    private func starChip(_ map: AdventureMap) -> some View {
        let earned = map.earnedStars, total = map.totalStars
        return WorldChip(text: "\(earned) / \(total)") {
            GameArt.image("star").resizable().scaledToFit().frame(width: 22, height: 22)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("단 별 \(earned)개, 모두 \(total)개"))
    }
}

// MARK: - 섬 지도 (스크롤 + 캔버스)

/// 보이는 칸(머리 아래 ~ 탭 바 위)에 캔버스를 그리고 세로로 스크롤한다. 맨 아래는 땅(MapGround)으로 끝난다.
/// 처음에는 맨 아래(2단·길 시작)를 보이고, 오늘의 섬이 그 화면 밖이면 오늘의 섬을 보인다(MapFrame.initialOffset)
private struct IslandMapScroll: View {
    let map: AdventureMap
    let viewport: CGSize
    let onCloudChase: () -> Void

    @Environment(Router.self) private var router
    @Environment(PlayRewardsStore.self) private var playRewards
    /// 큰 글꼴 배율(기본 1) — 숫자 원이 이만큼 커지되 MapSpec.numberTypeScaleCap 에서 멈춘다
    @ScaledMetric(relativeTo: .body) private var typeScale: CGFloat = 1

    @State private var position = ScrollPosition(edge: .bottom)
    /// 처음 스크롤을 맞춘 보이는 칸 크기 — 돌리기 등으로 칸이 바뀌면 다시 맞춘다
    @State private var settledViewport: CGSize?
    /// 잰 스크롤 내용 높이와 오늘의 섬(또는 무지개) 가운데 y — 섬 사이를 벌린 자리까지 그대로 든다
    @State private var contentHeight: CGFloat = 0
    @State private var focusY: CGFloat?

    private var s: CGFloat { MapFrame.scale(forWidth: viewport.width) }
    /// 모자를 쓴 구구면 "오늘은 여기!" 를 모자 위로 — 옷장 상태를 지도 자리 계산에 넣는다
    private var mapWithHat: AdventureMap {
        var m = map
        m.guguWearsHat = playRewards.equipped != nil
        return m
    }
    /// 섬 그림 안 상대 자리용 배율 — 섬 사이 세로 벌림과 상관없다
    private var m: MapScale { MapScale(size: s) }

    var body: some View {
        ScrollView(.vertical) {
            IslandMapLayout(map: mapWithHat, viewport: viewport, typeScale: typeScale) {
                MapGround(scale: s)
                    .layoutValue(key: MapSlotKey.self, value: .ground)
                ForEach(MapSpec.decorations.indices, id: \.self) { i in
                    let deco = MapSpec.decorations[i]
                    GameArt.image(deco.art).resizable().scaledToFit()
                        .opacity(deco.opacity)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                        .layoutValue(key: MapSlotKey.self, value: .decoration(i))
                }
                ForEach(MapRouteSpan.all, id: \.id) { span in
                    MapRouteSegment(span: span, trailEnd: map.trailEnd, scale: s)
                        .layoutValue(key: MapSlotKey.self, value: .route(span.id))
                }
                mixedButton
                ForEach(map.islands, id: \.table) { island in
                    MapIslandButton(island: island, scale: s, typeScale: typeScale) {
                        router.openIsland(.table(island.table))
                    }
                    .modifier(FocusReader(on: map.focus == .island(island.table), focusY: $focusY))
                    .accessibilitySortPriority(map.readingPriority(.island(island.table)))
                    .layoutValue(key: MapSlotKey.self, value: .island(island.table))
                }
                if map.todayIsland != nil {
                    MapGugu(wearing: playRewards.equipped, bodyItem: playRewards.equippedBody, size: MapSpec.gugu.width * s)
                        .layoutValue(key: MapSlotKey.self, value: .gugu)
                }
                MapTag(text: Text("섞어서"), scale: s)
                    .allowsHitTesting(false)
                    .layoutValue(key: MapSlotKey.self, value: .tag(.mixed))
                todayTag
                if map.wrongCount > 0 {
                    CloudChaseButton(count: map.wrongCount, action: onCloudChase)
                        .accessibilitySortPriority(map.readingPriority(.cloudChase))
                        .layoutValue(key: MapSlotKey.self, value: .cloudChase)
                }
            }
            .accessibilityElement(children: .contain)
            .coordinateSpace(.named(FocusReader.space))
        }
        .scrollIndicators(.hidden)
        .scrollPosition($position)
        .onScrollGeometryChange(for: CGFloat.self, of: { $0.contentSize.height }) { _, height in
            contentHeight = height
            settle()
        }
        .onChange(of: focusY) { settle() }
        .onChange(of: viewport) { settledViewport = nil }
    }

    /// 처음(또는 칸 크기가 바뀐 뒤) 한 번만 맞춘다 — 그 뒤 아이가 옮긴 스크롤은 그대로 둔다
    private func settle() {
        guard contentHeight > 0, let focusY, settledViewport != viewport else { return }
        settledViewport = viewport
        position.scrollTo(y: MapFrame.initialOffset(viewport: viewport, contentHeight: contentHeight, focusY: focusY))
    }

    /// "오늘은 여기!" — 오늘의 섬 단추와 같은 동작(햅틱·누름 효과·섬 시트, 오늘이 섞어서면 섞어서 시트) (U16c).
    /// 섬 단추들 뒤에 놓아(자식 순서 = 그리는 층) 다른 섬 누르는 영역 위에 걸쳐도 꼬리표가 탭을 받는다.
    /// 섬 단추 이름에 이미 "오늘의 섬" 이 들어 있어 화면 읽기에서는 숨긴다(같은 곳을 두 번 읽지 않게)
    private var todayTag: some View {
        Button {
            Haptics.impact(.light)
            router.openIsland(map.todayPick)
        } label: {
            MapTag(text: Text("오늘은 여기!"), scale: s)
                .contentShape(Capsule())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityHidden(true)
        .layoutValue(key: MapSlotKey.self, value: .tag(.today))
    }

    /// 무지개(섞어서) — 그림 + 기본 자리 꼬리표 영역을 누른다
    private var mixedButton: some View {
        let hit = MapPlacement.mixedHit(m), picture = MapPlacement.mixedArt(m)
        return Button {
            Haptics.impact(.light)
            router.openIsland(.mixed)
        } label: {
            Color.clear
                .frame(width: hit.width, height: hit.height)
                .overlay(alignment: .topLeading) {
                    GameArt.image("sky_rainbow").resizable().scaledToFit()
                        .frame(width: picture.width, height: picture.height)
                        .offset(x: picture.minX - hit.minX, y: picture.minY - hit.minY)
                        .accessibilityHidden(true)
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(IslandCell.joined(String(localized: "섞어서, 모든 단 골고루"), today: map.mixedIsToday))
        .accessibilityHint(Text("눌러서 연습 방법 고르기"))
        .modifier(FocusReader(on: map.focus == .mixed, focusY: $focusY))
        .accessibilitySortPriority(map.readingPriority(.mixed))
        .layoutValue(key: MapSlotKey.self, value: .mixed)
    }
}

/// 처음 보여 줄 곳(오늘의 섬·무지개)의 스크롤 내용 안 가운데 y 를 잰다
private struct FocusReader: ViewModifier {
    static let space = "map.content"
    let on: Bool
    @Binding var focusY: CGFloat?

    func body(content: Content) -> some View {
        if on {
            content.onGeometryChange(for: CGFloat.self, of: { $0.frame(in: .named(Self.space)).midY }) { focusY = $0 }
        } else {
            content
        }
    }
}

/// 캔버스 자식의 자리 이름 — IslandMapLayout 이 MapPlan 의 사각형에 놓는다
enum MapSlot {
    /// 맨 아래 땅(화면 폭 전체, 내용 아래로 더 이어진다)
    case ground
    /// 설계 캔버스 칸(배율·세로 벌림·틈대로 늘인 칸) — 자리 이름이 없는 자식의 기본 자리
    case backdrop
    /// 점선 길 한 구간
    case route(MapRouteSpan.ID)
    /// 하늘 장식(MapSpec.decorations 순서)
    case decoration(Int)
    /// 무지개(섞어서)
    case mixed
    case island(Int)
    case gugu
    case tag(MapTagRole)
    case cloudChase
}

private struct MapSlotKey: LayoutValueKey {
    static let defaultValue = MapSlot.backdrop
}

/// 캔버스 배치 — 꼬리표·먹구름 쫓기 크기를 재서 MapPlan 으로 자리를 정하고, 자식마다 그 사각형에 놓는다.
/// 높이는 보이는 칸 높이 이상(남으면 캔버스가 아래 땅에 붙고 위가 하늘), 넘치면 스크롤 내용이 된다.
/// 땅만 내용 아래 끝 밖으로 더 그린다(되튐 때 보이게) — 내용 높이(sizeThatFits)에는 들지 않는다
private struct IslandMapLayout: Layout {
    let map: AdventureMap
    let viewport: CGSize
    let typeScale: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        CGSize(width: viewport.width, height: plan(subviews).frame.contentHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let plan = plan(subviews)
        for subview in subviews {
            let rect: CGRect
            if case .decoration(let i) = subview[MapSlotKey.self] {
                // 장식은 폭만 정하고 높이는 그림 비율대로
                let width = MapSpec.decorations[i].width * plan.scale.size
                let size = subview.sizeThatFits(ProposedViewSize(width: width, height: nil))
                rect = CGRect(origin: plan.decorations[i], size: size)
            } else {
                rect = Self.rect(subview[MapSlotKey.self], in: plan)
            }
            subview.place(at: CGPoint(x: bounds.minX + rect.minX, y: bounds.minY + rect.minY), anchor: .topLeading,
                          proposal: ProposedViewSize(rect.size))
        }
    }

    private static func rect(_ slot: MapSlot, in plan: MapPlan) -> CGRect {
        let found: CGRect?
        switch slot {
        case .ground: found = plan.ground
        case .backdrop: found = plan.backdrop
        case .route(let id): found = plan.routes[id]
        case .decoration: preconditionFailure("장식은 placeSubviews 가 그림 비율로 놓는다")
        case .mixed: found = plan.mixed
        case .island(let table): found = plan.islands[table]
        case .gugu: found = plan.gugu
        case .tag(let role): found = plan.tags[role]
        case .cloudChase: found = plan.cloudChase
        }
        guard let found else { preconditionFailure("지도 자리표에 없는 자식: \(slot)") }
        return found
    }

    private func plan(_ subviews: Subviews) -> MapPlan {
        let s = MapFrame.scale(forWidth: viewport.width)
        var tags: [MapTagRole: CGSize] = [:]
        var chase: CGSize?
        for subview in subviews {
            switch subview[MapSlotKey.self] {
            case .tag(let role): tags[role] = Self.fitted(subview, maxWidth: (MapSpec.width - 2 * MapSpec.edge) * s)
            case .cloudChase: chase = Self.fitted(subview, maxWidth: (MapSpec.width - MapSpec.cloudChaseRight - MapSpec.edge) * s)
            default: break
            }
        }
        return MapPlan(map: map, viewport: viewport, typeScale: typeScale, tagSizes: tags, cloudChaseSize: chase)
    }

    /// 한 줄 폭이 캔버스에 들어가면 한 줄, 아니면 캔버스 폭으로 감은 크기(낱말 단위로 감긴다)
    private static func fitted(_ subview: LayoutSubview, maxWidth: CGFloat) -> CGSize {
        let ideal = subview.sizeThatFits(.unspecified)
        return ideal.width <= maxWidth ? ideal : subview.sizeThatFits(ProposedViewSize(width: maxWidth, height: nil))
    }
}

// MARK: - 캔버스 그림

/// 맨 아래 땅 — 홈 마당 언덕과 같은 모양(WorldHill)·색(grass → grass2, 위 테두리 line). 자리표가 준 칸(화면 폭 전체,
/// 언덕 꼭대기부터 내용 아래 끝을 지나 더)에 그린다. 아래로 갈수록 grass2 한 색이라 되튐으로 드러난 곳도 땅이다. 읽지 않고 누르지 않는다
private struct MapGround: View {
    let scale: CGFloat

    var body: some View {
        let hill = WorldHill(drop: MapSpec.groundDrop * scale, overhang: MapSpec.groundOverhang * scale)
        GeometryReader { geo in
            // grass → grass2 는 꼭대기에서 groundShade 깊이까지(홈 언덕의 위 0.35 와 같은 느낌), 그 아래는 grass2
            let shade = min(1, MapSpec.groundShade * scale / max(geo.size.height, 1))
            hill
                .fill(LinearGradient(stops: [.init(color: Color.world.grass, location: 0), .init(color: Color.world.grass2, location: shade)],
                                     startPoint: .top, endPoint: .bottom))
                .overlay(WorldHill(drop: hill.drop, overhang: hill.overhang, edgeOnly: true)
                    .stroke(Color.world.line, lineWidth: 3 * scale))
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// 점선 길 한 구간(큰 길 2→19단, 지나온 노란 길, 9단에서 무지개로 갈라지는 길). 읽지 않고 누르지 않는다.
/// 자리표가 준 칸(구간 시작·끝 점을 화면에 옮긴 두 점을 잇는 사각형)에 맞춰 그린다 — 큰 글꼴 틈이 끼면 그 구간만 세로로 늘어난다.
/// 구간마다 따로 그려도 점선 시작 자리(phase)를 앞 구간 길이만큼 밀어 한 줄처럼 이어진다
private struct MapRouteSegment: View {
    let span: MapRouteSpan
    let trailEnd: Int
    let scale: CGFloat

    var body: some View {
        let s = scale
        let shape = SpanShape(span: span, scale: s)
        ZStack {
            switch span.id {
            case .main(let i):
                shape.stroke(Color.world.line, style: dots(13, gap: 21))
                shape.stroke(Color.white, style: dots(8, gap: 21))
                // 지나온 길 — 길 시작 → trailEnd 단(큰 길 앞 i+1 구간)
                if let end = MapSpec.tables.firstIndex(of: trailEnd), i <= end {
                    shape.stroke(Color.world.sun, style: dots(8, gap: 21))
                }
            case .fork:
                shape.stroke(Color.world.line, style: dots(9, gap: 16)).opacity(0.55)
                shape.stroke(Color.white, style: dots(5, gap: 16))
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// 둥근 점 점선 — 아주 짧은 선 + 둥근 끝(시제품 stroke-dasharray 0.1 간격). 앞 구간 길이만큼 점선 시작 자리를 민다
    private func dots(_ width: CGFloat, gap: CGFloat) -> StrokeStyle {
        StrokeStyle(lineWidth: width * scale, lineCap: .round, dash: [0.1 * scale, gap * scale], dashPhase: span.lengthBefore * scale)
    }

    /// 설계 곡선 → 받은 칸. 가로는 배율 그대로, 세로는 칸 높이 ÷ 설계 높이(틈이 끼면 그만큼 늘어난다) —
    /// 3차 곡선은 꼭짓점·조절점을 옮기면 그대로라 시작·끝 점은 화면의 섬 중심에 정확히 닿는다
    private struct SpanShape: Shape {
        let span: MapRouteSpan
        let scale: CGFloat

        func path(in rect: CGRect) -> Path {
            let a = span.start, b = span.curve.end
            let sy = rect.height / abs(b.y - a.y)
            let x0 = min(a.x, b.x), y0 = min(a.y, b.y)
            func p(_ q: CGPoint) -> CGPoint { CGPoint(x: rect.minX + (q.x - x0) * scale, y: rect.minY + (q.y - y0) * sy) }
            var path = Path()
            path.move(to: p(a))
            path.addCurve(to: p(b), control1: p(span.curve.control1), control2: p(span.curve.control2))
            return path
        }
    }
}

/// 섬 하나 — 누르는 영역(MapSpec.hit) 안에 섬 그림·깃발·숫자 원·별 줄·먹구름 딱지를 섬 중심 기준으로 겹쳐 그린다.
/// 그림은 영역 밖으로 나가도 된다(누르는 곳은 영역만). 안개 섬은 흐린 그림 + 점선 회색 숫자 원이고 누를 수 있다
private struct MapIslandButton: View {
    let island: MapIsland
    let scale: CGFloat
    let typeScale: CGFloat
    var action: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var pulse = false

    var body: some View {
        let s = scale, hit = MapSpec.hit
        let d = MapPlacement.circle(today: island.isToday, typeScale: typeScale)
        let center = CGPoint(x: island.center.x * s, y: island.center.y * s)
        Button(action: {
            Haptics.impact(.light)
            action()
        }) {
            Color.clear
                .frame(width: hit.width * s, height: hit.height * s)
                .overlay(alignment: .bottom) {
                    IslandCell.art(island.table).image
                        .frame(width: MapSpec.landWidth * s)
                        .opacity(island.isFog ? 0.5 : 1)
                        .offset(y: (MapSpec.landBottom - hit.height / 2) * s)
                }
                .overlay {
                    if let flag = MapPlacement.flag(island, MapScale(size: s)) {
                        GameArt.image("flag").resizable().scaledToFit()
                            .frame(width: flag.width, height: flag.height)
                            .offset(x: flag.midX - center.x, y: flag.midY - center.y)
                    }
                }
                .overlay(alignment: .top) {
                    VStack(spacing: MapSpec.circleDrop * s) {
                        MapNumberCircle(island: island, diameter: d * s, scale: s,
                                        fontSize: MapPlacement.numberFont(today: island.isToday, typeScale: typeScale) * s)
                            .scaleEffect(pulse ? 1.06 : 1)
                            .animation(pulse ? .easeInOut(duration: 1.1).repeatForever(autoreverses: true) : .default, value: pulse)
                        if island.stars > 0 { StarStrip(count: island.stars, size: 13 * s) }
                    }
                    .offset(y: (hit.height - d) / 2 * s)
                }
                .overlay {
                    if let cloud = MapPlacement.cloudBadge(island, MapScale(size: s)) {
                        GameArt.image("icon_cloud").resizable().scaledToFit()
                            .frame(width: cloud.width, height: cloud.height)
                            .offset(x: cloud.midX - center.x, y: cloud.midY - center.y)
                    }
                }
                .accessibilityHidden(true)
                .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(IslandCell.joined(String(localized: "\(island.table)단 섬, 별 \(island.stars)개"),
                                              today: island.isToday, cloud: island.hasCloud))
        .accessibilityHint(Text("눌러서 연습 방법 고르기"))
        .onChange(of: island.isToday && !reduceMotion, initial: true) { _, on in pulse = on }
    }
}

/// 숫자 원 — 흰 바탕 + line 테두리 + 아래 그림자, 오늘의 섬은 sun. 안개 섬은 옅은 바탕·점선 테두리·회색 숫자, 그림자 없음.
/// 숫자는 원 지름과 같은 배율로 정한 크기로 그린다(MapPlacement.numberFont — 큰 글꼴을 따르되 상한에서 멈춤)
private struct MapNumberCircle: View {
    let island: MapIsland
    let diameter: CGFloat
    let scale: CGFloat
    let fontSize: CGFloat

    private static let fogFill = Color(hex: "#F4F7FC")
    private static let fogInk = Color(hex: "#8990B8")

    var body: some View {
        ZStack {
            if !island.isFog { Circle().fill(Color.world.line).offset(y: MapSpec.circleDrop * scale) }
            Circle().fill(island.isFog ? Self.fogFill : island.isToday ? Color.world.sun : Color.white)
            Circle().strokeBorder(Color.world.line,
                                  style: StrokeStyle(lineWidth: 3 * scale, dash: island.isFog ? [7 * scale, 5 * scale] : []))
            Text(verbatim: "\(island.table)")
                .font(.board(.heavy, fontSize))
                .foregroundStyle(island.isFog ? Self.fogInk : World.ink)
                .monospacedDigit()
                .fixedSize()
        }
        .frame(width: diameter, height: diameter)
    }
}

/// 오늘의 섬 위 구구 — 입은 장신구 그대로, 둥실(동작 줄이기면 멈춤). 누르기는 아래 섬이 받는다
private struct MapGugu: View {
    let wearing: Accessory?
    var bodyItem: BodyAccessory? = nil
    let size: CGFloat

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var bob = false

    var body: some View {
        DressedGugu(pose: .idle, wearing: wearing, bodyItem: bodyItem, size: size)
            .offset(y: bob ? -5 * size / MapSpec.gugu.width : 0)
            .animation(bob ? .easeInOut(duration: 1.3).repeatForever(autoreverses: true) : .default, value: bob)
            .onChange(of: reduceMotion, initial: true) { _, reduce in bob = !reduce }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

/// 지도 꼬리표("오늘은 여기!", "섞어서") — 내용 폭 알약. 캔버스보다 길면 낱말 단위로 감긴다.
/// 글은 그 섬 단추 이름에 이미 들어 있어 화면 읽기에서 숨긴다. "오늘은 여기!" 는 단추(todayTag)로 감싸 누르면 오늘의 섬을 열고,
/// "섞어서" 는 누르기를 통과시켜 아래 무지개 단추가 받는다
private struct MapTag: View {
    let text: Text
    var scale: CGFloat = 1

    var body: some View {
        text
            .font(.suite(.heavy, 13 * scale))
            .foregroundStyle(Color.world.text)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 10 * scale).padding(.vertical, 4 * scale)
            .background(Capsule().fill(Color.world.paper))
            .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2.5 * scale))
            .accessibilityHidden(true)
    }
}

// MARK: - 먹구름 쫓기

/// 헷갈린 문제 복습 단추 — 그림 + 글 + 빨간 숫자. 지도 캔버스 안 V1 자리(오른쪽 아래)에 놓여 지도와 함께 스크롤한다
private struct CloudChaseButton: View {
    let count: Int
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            // 숫자 딱지는 단추 위에 따로 세우고 14pt 겹친다 — 겹쳐 그리기(overlay)는 큰 글꼴에서 커진 딱지가 글을 덮었다.
            // 오른쪽 끝에서 3pt 안쪽, 단추 오른쪽 위 어깨에 얹는다(대표님 11-27 — 곡선 바깥에 걸치면 떨어져 보이고, 더 안쪽이면 단추 가운데로 파고든다)
            VStack(alignment: .trailing, spacing: -14) {
                Text(verbatim: "\(count)")
                    .font(.suite(.heavy, 13)).foregroundStyle(.white).monospacedDigit()
                    .padding(.horizontal, 7).padding(.vertical, 3)
                    .frame(minWidth: 26, minHeight: 26)
                    .background(Capsule().fill(Color(hex: "#F0506E")))
                    .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2.5))
                    .offset(x: -3)
                    .zIndex(1)
                HStack(spacing: 6) {
                    GameArt.image("icon_cloud").resizable().scaledToFit().frame(width: 42, height: 42)
                    Text("먹구름 쫓기")
                        .font(.suite(.heavy, 16))
                        .foregroundStyle(Color.world.text)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.leading, 8).padding(.trailing, 16).padding(.vertical, 10)
                .frame(minHeight: 56)
                .worldCard(radius: 28)
            }
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text("먹구름 쫓기, 헷갈린 문제 \(count)개 복습"))
    }
}

extension TodayIsland {
    /// 오늘의 섬이 이 단인지
    func isTable(_ table: Int) -> Bool {
        if case .table(let t, _) = self { return t == table }
        return false
    }
}

// MARK: - 섬 그림·낭독 (지도 섬·섬 시트 머리·홈 말풍선이 같이 쓴다)

enum IslandCell {
    /// 단 → 섬 그림. 지도에서 길로 이웃한 섬(2→3→…→19)과 위아래로 가까운 섬이 같은 그림이 되지 않게 골랐다(5단 분홍 섬은 V1 섬 시트 머리와 같음).
    /// 10~19단은 isle_2 부터 6가지를 돌려 쓴다
    static func art(_ table: Int) -> WorldArt {
        let land: [Int: WorldArt] = [2: .isle1, 3: .isle6, 4: .isle2, 5: .isle3, 6: .isle4, 7: .isle5, 8: .isle6, 9: .isle1]
        if let art = land[table] { return art }
        precondition((10...Problems.maxTable).contains(table), "섬이 없는 단: \(table)")
        let sky: [WorldArt] = [.isle2, .isle3, .isle4, .isle5, .isle6, .isle1]
        return sky[(table - 10) % sky.count]
    }

    /// 낭독 이름 뒤에 붙는 말 — 쉼표로 잇는 구(계획서 3-0 화면 읽기 공통)
    static func joined(_ base: String, today: Bool, cloud: Bool = false) -> String {
        var parts = [base]
        if today { parts.append(String(localized: "오늘의 섬", comment: "지도 칸 낭독 뒤에 붙는 말")) }
        if cloud { parts.append(String(localized: "헷갈린 문제가 있어요", comment: "지도 칸 낭독 뒤에 붙는 말 — 먹구름")) }
        return parts.joined(separator: ", ")
    }
}

/// 별 줄 — 받은 별만 채운 3칸 알약
struct StarStrip: View {
    let count: Int
    var size: CGFloat = 16

    var body: some View {
        HStack(spacing: 1) {
            ForEach(0..<3, id: \.self) { i in
                GameArt.image("star").resizable().scaledToFit()
                    .frame(width: size, height: size)
                    .opacity(i < count ? 1 : 0.18)
            }
        }
        .padding(.horizontal, 8).padding(.vertical, 3)
        .background(Capsule().fill(Color.white))
        .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2))
        .accessibilityHidden(true)
    }
}

