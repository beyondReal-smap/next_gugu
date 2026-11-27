import CoreGraphics

// 지도 탭 「모험 지도」의 순수 모델 — 좌표·배율·섬 상태·꼬리표와 먹구름 쫓기 자리 (명세 .claude/scratch/redesign/spec-u12-map.md, U16 spec-u16-map-sky-islands.md).
// 화면(MapView 의 IslandMapLayout)은 여기 계산을 그대로 그린다. 뷰 없이 단위 테스트로 숫자를 본다.
// 좌표는 390×1340 설계 캔버스 기준이고(V1 의 390×620 캔버스를 아래로 720 내리고 위에 10~19단 하늘 구간을 더했다), Android AdventureMap.kt 와 같은 숫자다.

/// 설계 캔버스 상수 — 바꿀 일이 생기면 여기 한 곳만 고친다
enum MapSpec {
    static let width: CGFloat = 390
    static let height: CGFloat = 1340
    /// 넓은 화면(iPad)은 이 배율에서 멈추고 캔버스를 가로 가운데에 둔다
    static let maxScale: CGFloat = 1.5
    /// 캔버스 위·아래에 더하는 여백 — 위는 꼬리표가 올라갈 수 있는 한계(minY)이기도 하다
    static let topInset: CGFloat = 14
    static let bottomInset: CGFloat = 8
    /// 숫자 원이 큰 글꼴을 따라 커지는 상한(지름 46 → 69). 이보다 크면 이웃 섬 숫자 원끼리 닿기 시작한다 — 줄이기가 아니라 상한
    static let numberTypeScaleCap: CGFloat = 1.5

    /// 지도에 섬으로 그리는 단 — 2~19단 전부. 길도 이 순서로 한 줄로 잇는다
    static let tables = Array(Problems.minTable...Problems.maxTable)

    /// 섬 중심 — 아래 땅(2단)에서 위 하늘(19단)으로 지그재그
    static let islands: [Int: CGPoint] = [
        2: CGPoint(x: 86, y: 1272), 3: CGPoint(x: 214, y: 1222), 4: CGPoint(x: 312, y: 1150), 5: CGPoint(x: 196, y: 1086),
        6: CGPoint(x: 84, y: 1024), 7: CGPoint(x: 188, y: 952), 8: CGPoint(x: 306, y: 888), 9: CGPoint(x: 196, y: 822),
        10: CGPoint(x: 306, y: 748), 11: CGPoint(x: 194, y: 684), 12: CGPoint(x: 84, y: 620), 13: CGPoint(x: 190, y: 556),
        14: CGPoint(x: 306, y: 492), 15: CGPoint(x: 200, y: 426), 16: CGPoint(x: 86, y: 362), 17: CGPoint(x: 190, y: 296),
        18: CGPoint(x: 306, y: 232), 19: CGPoint(x: 196, y: 166),
    ]
    static let pathStart = CGPoint(x: 30, y: 1330)
    /// 무지개(섞어서) 그림 중심과 9단에서 갈라지는 점선. 무지개 y 는 명세 748 에서 760 으로 내렸다(Android 와 같은 값) —
    /// 748 이면 10단 섬과 같은 줄로 읽혀 태블릿 넘침 검사가 row_height_mismatch 를 냈다. 갈림길 세 점은 그대로
    static let mixed = CGPoint(x: 76, y: 760)
    static let mixedFork = [CGPoint(x: 196, y: 822), CGPoint(x: 136, y: 790), CGPoint(x: 84, y: 770)]

    /// 섬 그림 폭과 중심 → 그림 바닥 거리(시제품 .land width 112, bottom -60)
    static let landWidth: CGFloat = 112
    static let landBottom: CGFloat = 60
    static let circle: CGFloat = 46
    static let todayCircle: CGFloat = 52
    static let numberFont: CGFloat = 26
    static let todayNumberFont: CGFloat = 29
    /// 숫자 원 아래 그림자 = 원과 별 줄 사이
    static let circleDrop: CGFloat = 3
    static let starStrip = CGSize(width: 60, height: 22)
    /// 섬 하나 누르는 영역 — 최소 64×64 보다 크고, 이웃 섬 영역과 겹치지 않는 크기(3단↔4단 가로 98, 7단↔9단 세로 130)
    static let hit = CGSize(width: 92, height: 94)
    /// 섬 중심 기준 왼쪽 위 + 크기. 그림 비율은 Assets 원본(flag 212×283, icon_cloud 281×206)
    static let flag = CGRect(x: 22, y: -58, width: 30, height: 40)
    static let cloudBadge = CGRect(x: 14, y: -62, width: 44, height: 32)
    static let gugu = CGRect(x: 16, y: -64, width: 66, height: 66)
    /// 무지개 92×60.2(sky_rainbow 292×191) — 중심 기준
    static let mixedArt = CGSize(width: 92, height: 60.2)
    /// 그림 중심 → 꼬리표 위 끝(시제품 .tag top 36)
    static let mixedTagTop: CGFloat = 36
    /// 먹구름 쫓기 V1 자리 — 캔버스 오른쪽 12, 위 1278(V1 558 + 720)
    static let cloudChaseRight: CGFloat = 12
    static let cloudChaseTop: CGFloat = 1278
    /// "오늘은 여기!" 아래 끝이 섬 중심보다 이만큼 위 — 구구 머리(-64) 바로 위(시제품 .here top -96 + 높이 약 27)
    static let hereTagBottom: CGFloat = 68
    /// 모자가 구구 그림 위로 삐져나오는 높이 — 모자를 쓰면 "오늘은 여기!" 를 이만큼 더 올린다(Android GUGU_HAT_LIFT_DESIGN)
    static let hatLift: CGFloat = 14
    /// "오늘은 여기!" 가 V1 자리에서 겹치면 틈보다 먼저 가로로 비키는 단위(× 배율) — 구구 가운데를 벗어나지 않는 데까지(U16d, Android 와 같은 값)
    static let hereSlideStep: CGFloat = 2
    /// 꼬리표가 캔버스 좌우 끝에서 띄우는 거리, 다른 표시와 띄우는 거리
    static let edge: CGFloat = 4
    static let gap: CGFloat = 4

    /// 맨 아래 땅 — 홈 마당 언덕(WorldHill)과 같은 모양·색. 꼭대기(가운데) y, 화면 끝으로 내려가는 깊이, 화면 밖으로 나가는 폭,
    /// 위 grass → grass2 로 바뀌는 깊이(설계 단위). 화면 끝 높이(x=0)는 꼭대기 + 약 21 = 1317 로 캔버스 아래 끝(1340)보다 위라 맨 아래 줄은 늘 땅이다.
    /// 큰 글꼴로 섬 사이를 세로로 벌리면 꼭대기는 2단 섬과 같이 내려간다(2단 섬 중심 + 24) — 2단 섬이 늘 땅 위에 선다
    static let groundTop: CGFloat = 1296
    static let groundDrop: CGFloat = 60
    static let groundOverhang: CGFloat = 60
    static let groundShade: CGFloat = 150

    /// 하늘 장식(그림 이름, 왼쪽 위, 폭, 불투명도) — 읽지 않고 누르지 않는다. 섬 그림·숫자 원·꼬리표 자리를 피해 놓았다
    static let decorations: [MapDecoration] = [
        // 2~9단 구간(V1 장식을 +720)
        MapDecoration(art: "sky_cloud_puff", origin: CGPoint(x: 226, y: 1008), width: 130, opacity: 0.85),
        MapDecoration(art: "sky_cloud_puff", origin: CGPoint(x: -36, y: 1148), width: 120, opacity: 0.85),
        MapDecoration(art: "sky_cloud_puff", origin: CGPoint(x: 10, y: 858), width: 96, opacity: 0.7),
        MapDecoration(art: "sky_bird", origin: CGPoint(x: 300, y: 1058), width: 36, opacity: 1),
        MapDecoration(art: "sparkle", origin: CGPoint(x: 120, y: 1248), width: 20, opacity: 1),
        // V1 의 grass_hill(-30, 1314)은 뺐다 — 화면 폭 땅(MapGround) 위에서 그림의 곧은 오른쪽 끝이 땅과 다른 연두 조각으로 보였다
        // 10~19단 하늘 구간 — Android AdventureMap.kt DECORATIONS 와 같은 좌표(두 플랫폼 모습 맞춤)
        MapDecoration(art: "sky_cloud_puff", origin: CGPoint(x: 276, y: 586), width: 112, opacity: 0.8),
        MapDecoration(art: "sky_cloud_puff", origin: CGPoint(x: -34, y: 452), width: 104, opacity: 0.8),
        MapDecoration(art: "sky_bird", origin: CGPoint(x: 318, y: 338), width: 34, opacity: 1),
        MapDecoration(art: "sparkle", origin: CGPoint(x: 40, y: 540), width: 18, opacity: 1),
        MapDecoration(art: "sparkle", origin: CGPoint(x: 110, y: 300), width: 20, opacity: 1),
        MapDecoration(art: "sparkle", origin: CGPoint(x: 356, y: 150), width: 18, opacity: 1),
        MapDecoration(art: "sky_moon", origin: CGPoint(x: 26, y: 196), width: 52, opacity: 1),
        // 맨 위 높은 하늘 — 열기구(중심 318, 96 · 폭 50 → 왼쪽 위 293, 62)는 누르지 않는 장식
        MapDecoration(art: "sky_planet", origin: CGPoint(x: 18, y: 40), width: 64, opacity: 1),
        MapDecoration(art: "sky_cloud_puff", origin: CGPoint(x: 150, y: 20), width: 90, opacity: 0.6),
        MapDecoration(art: balloonArt, origin: CGPoint(x: 293, y: 62), width: 50, opacity: 1),
    ]
    /// 열기구 그림(sky_balloon 169×227) — "오늘은 여기!" 꼬리표가 여유 여백으로 피한다(Android balloonRect 와 같다)
    static let balloonArt = "sky_balloon"
    static let balloonAspect: CGFloat = 227 / 169

    /// 틈(MapGap) — 꼬리표가 겹치면 지도 전체를 늘리지 않고 겹치는 자리 한 곳만 아래로 벌린다(Android MapGap 과 같은 값).
    /// 벌리는 자리: 오늘의 섬 중심 y − 32(구구·꼬리표 자리 바로 위), 무지개 위 716·아래 790. 틈은 8pt 씩 240pt 까지,
    /// 실제 겹침이 0 이 된 뒤 여유 여백 때문에 더 벌리는 것은 +24pt 까지(되돌이 배치만).
    /// "오늘은 여기!" 를 V1 자리에 두려고 오늘의 섬 위를 벌리는 것은 기본 글꼴에서도 한다(U16b) — 그 밖의 기본 글꼴 틈은 0
    static let todayGapCutOffset: CGFloat = 32
    static let mixedGapCuts: [CGFloat] = [716, 790]
    static let gapSteps: [CGFloat] = (1...30).map { CGFloat($0) * 8 }
    static let paddingOnlyExtraGap: CGFloat = 24

    static func center(_ table: Int) -> CGPoint {
        guard let p = islands[table] else { preconditionFailure("지도 섬이 없는 단: \(table)") }
        return p
    }
}

struct MapDecoration: Equatable {
    let art: String
    let origin: CGPoint
    let width: CGFloat
    let opacity: Double
}

// MARK: - 섬 상태

/// 화면 읽기에 들르는 곳 — 화면 위치와 상관없이 이 순서(계획서 3-3)
enum MapStop: Hashable {
    case island(Int)
    case mixed
    case cloudChase
}

/// 섬 위 오른쪽·왼쪽 윗자리 — 깃발·구구·먹구름 딱지가 나눠 쓴다
enum MapSide: Equatable {
    case left, right, top
}

struct MapIsland: Equatable {
    let table: Int
    let stars: Int
    let isToday: Bool
    /// 14일 기록이 없고 별 0개이며 오늘의 섬이 아닌 섬 — 흐린 그림 + 점선 숫자 원. 누를 수 있다(잠김이 아님)
    let isFog: Bool
    let hasCloud: Bool

    var center: CGPoint { MapSpec.center(table) }
    /// 출발 깃발 — 2단 섬에만
    var hasFlag: Bool { table == MapSpec.tables.first }

    /// 깃발은 늘 오른쪽. 구구는 오른쪽(오른쪽 끝 섬 4·8·10·14·18단은 화면 밖으로 나가지 않게 왼쪽), 자리가 차 있으면 반대쪽.
    /// 먹구름 딱지는 남은 오른쪽 → 왼쪽 → 숫자 원 위 순서
    var guguSide: MapSide? {
        guard isToday else { return nil }
        let preferred: MapSide = center.x > 260 ? .left : .right
        return hasFlag && preferred == .right ? .left : preferred
    }

    var cloudSide: MapSide? {
        guard hasCloud else { return nil }
        let taken = [hasFlag ? MapSide.right : nil, guguSide].compactMap { $0 }
        return [MapSide.right, .left].first { !taken.contains($0) } ?? .top
    }
}

/// 지도 화면 한 장의 데이터 — GameState 에서 바로 만든다
struct AdventureMap: Equatable {
    let islands: [MapIsland]
    let today: TodayIsland
    /// 먹구름 쫓기 숫자 — 오답 가중치가 남은 문제 수. 0 이면 단추를 숨긴다
    let wrongCount: Int
    /// 구구가 장신구(모자 등)를 쓰고 있는지 — 모자는 구구 그림 위로 삐져나와(DressedGugu) "오늘은 여기!" 를 그만큼 더 올린다.
    /// GameState 가 아니라 옷장(PlayRewardsStore)에 있어 화면이 넣는다(Android hasHat·GUGU_HAT_LIFT_DESIGN 14 와 같은 값)
    var guguWearsHat = false

    init(state: GameState, today date: String) {
        let skills = TableSkills.build(state.dayLog, today: date)
        let today = TodayIsland.pick(mastery: state.tableMastery, skills: skills)
        let cloudTables = Problems.tablesWithWrong(state.wrongPool)
        islands = MapSpec.tables.map { table in
            let stars = state.tableMastery[table]?.stars ?? 0
            let isToday = today.isTable(table)
            return MapIsland(table: table, stars: stars, isToday: isToday,
                             isFog: !isToday && stars == 0 && (skills[table]?.attempts ?? 0) == 0,
                             hasCloud: cloudTables.contains(table))
        }
        self.today = today
        wrongCount = state.wrongPool.values.filter { $0 > 0 }.count
    }

    var mixedIsToday: Bool { today == .mixed }
    var todayIsland: MapIsland? { islands.first(where: \.isToday) }

    /// 지나온 노란 길이 끝나는 섬 — 오늘의 섬까지, 섞어서면 19단까지 전부
    var trailEnd: Int {
        guard let last = MapSpec.tables.last else { preconditionFailure("지도 섬이 없음") }
        return todayIsland?.table ?? last
    }

    /// 지도에 그린 섬(2~19단) 별 합 / 54
    var earnedStars: Int { islands.reduce(0) { $0 + $1.stars } }
    var totalStars: Int { islands.count * 3 }

    /// 화면 읽기 순서 2→19 → 섞어서 → 먹구름 쫓기(헷갈린 문제가 있을 때만)
    var stops: [MapStop] {
        islands.map { .island($0.table) } + [.mixed] + (wrongCount > 0 ? [.cloudChase] : [])
    }

    /// SwiftUI accessibilitySortPriority — 큰 값이 먼저 읽힌다
    func readingPriority(_ stop: MapStop) -> Double {
        guard let i = stops.firstIndex(of: stop) else { preconditionFailure("지도에 없는 곳: \(stop)") }
        return Double(stops.count - i)
    }

    /// 처음 열 때 보여 줄 곳 — 오늘의 섬, 섞어서면 무지개
    var focus: MapStop {
        todayIsland.map { .island($0.table) } ?? .mixed
    }

    /// "오늘은 여기!" 꼬리표를 누르면 여는 시트 — 오늘의 섬 단추와 같은 곳, 오늘이 섞어서면 무지개(섞어서 시트) (U16c)
    var todayPick: IslandPick {
        todayIsland.map { .table($0.table) } ?? .mixed
    }
}

// MARK: - 배율·캔버스 자리

/// 지도 한 곳을 위아래로 벌리는 틈 — 설계 y 가 cut 이상인 것(화면에서 그 아래)은 모두 amount(pt) 만큼 내려간다
struct MapGap: Equatable {
    let cut: CGFloat
    let amount: CGFloat
}

/// 캔버스 배율 — 크기는 size(= s), 세로 자리는 size × stretch + 그 자리 위에 있는 틈의 합.
/// 기본은 stretch 1·틈 없음(V1 그대로). 꼬리표가 섬 사이에 안 들어가면 MapPlan 이 먼저 겹치는 자리에만 틈을 끼우고
/// ("오늘은 여기!" V1 자리는 기본 글꼴에서도),
/// 그래도 안 되면 마지막 수단으로 섬 사이 전체를 세로로 벌린다(3-0 ③ 배치 바꾸기 — 그림·글은 줄이지 않고 섬 자리만 띄운다)
struct MapScale: Equatable {
    let size: CGFloat
    var stretch: CGFloat = 1
    var gaps: [MapGap] = []

    /// 설계 좌표 → 캔버스 안 pt
    func point(_ p: CGPoint) -> CGPoint { CGPoint(x: p.x * size, y: p.y * size * stretch + gapAbove(p.y)) }

    /// 설계 y 자리 위에 끼운 틈의 합(pt)
    func gapAbove(_ y: CGFloat) -> CGFloat { gaps.filter { y >= $0.cut }.reduce(0) { $0 + $1.amount } }

    var totalGap: CGFloat { gaps.reduce(0) { $0 + $1.amount } }

    /// 설계 캔버스(390×1340) 높이 — 세로 벌림과 틈까지 든 pt
    var canvasHeight: CGFloat { MapSpec.height * size * stretch + totalGap }

    /// 설계 중심 c 기준 사각형(왼쪽 위 + 크기, 설계 단위) → 캔버스 안 pt. 크기는 늘이지 않는다
    func rect(_ r: CGRect, around c: CGPoint) -> CGRect {
        let o = point(c)
        return CGRect(x: o.x + r.minX * size, y: o.y + r.minY * size, width: r.width * size, height: r.height * size)
    }
}

/// 보이는 칸(머리 아래 ~ 탭 바 위)에 캔버스를 놓는 법. 좌표는 스크롤 내용 기준 pt
struct MapFrame: Equatable {
    let scale: CGFloat
    /// 설계 (0, 0) 의 내용 안 자리 — 넓은 화면은 가로 가운데, 남는 높이가 있으면 캔버스를 아래(땅)에 붙이고 남는 높이는 위쪽 하늘로
    let originX: CGFloat
    let originY: CGFloat
    let contentHeight: CGFloat
    let viewportHeight: CGFloat

    static func scale(forWidth width: CGFloat) -> CGFloat { min(width / MapSpec.width, MapSpec.maxScale) }

    /// canvasHeight: 캔버스 안 내용의 아래 끝(pt, 설계 0 기준). 기본은 1340·s, 섬 사이를 벌리거나 먹구름 쫓기가 아래로 밀리면 더 크다
    init(viewport: CGSize, canvasHeight: CGFloat? = nil) {
        let s = Self.scale(forWidth: viewport.width)
        scale = s
        originX = (viewport.width - MapSpec.width * s) / 2
        let top = MapSpec.topInset * s
        let natural = top + max(canvasHeight ?? 0, MapSpec.height * s) + MapSpec.bottomInset * s
        viewportHeight = viewport.height
        if natural >= viewport.height {
            originY = top
            contentHeight = natural
        } else {
            originY = top + (viewport.height - natural)
            contentHeight = viewport.height
        }
    }

    var needsScroll: Bool { contentHeight > viewportHeight }
    var canvasWidth: CGFloat { MapSpec.width * scale }

    /// 처음 스크롤 자리 — 맨 아래(2단·길 시작)를 보이되, 그때 오늘의 섬이 화면 밖이면 그 섬이 가운데쯤 오게.
    /// 위 여백 96·s(꼬리표·구구), 아래 여백 60·s(별 줄)을 두고 보이는지 본다.
    /// contentHeight·focusY 는 화면에서 잰 값(스크롤 내용 기준) — 섬 사이를 벌리거나 캔버스가 늘어난 것까지 든다
    static func initialOffset(viewport: CGSize, contentHeight: CGFloat, focusY y: CGFloat) -> CGFloat {
        let maxOffset = max(0, contentHeight - viewport.height)
        guard maxOffset > 0 else { return 0 }
        let s = scale(forWidth: viewport.width)
        if y - 96 * s >= maxOffset, y + 60 * s <= maxOffset + viewport.height { return maxOffset }
        return min(max(0, y - viewport.height * 0.48), maxOffset)
    }
}

// MARK: - 자리 계산 (캔버스 안 pt, 설계 (0, 0) = (0, 0))

enum MapTagRole: Hashable {
    /// "오늘은 여기!"
    case today
    /// 무지개 아래 "섞어서"
    case mixed
}

private func mirrored(_ r: CGRect, _ side: MapSide) -> CGRect {
    switch side {
    case .right: return r
    case .left: return CGRect(x: -r.maxX, y: r.minY, width: r.width, height: r.height)
    case .top: return CGRect(x: -r.width / 2, y: r.minY, width: r.width, height: r.height)
    }
}

enum MapPlacement {
    /// 숫자 원 지름(설계) — 큰 글꼴을 따라 커지고 상한에서 멈춘다. 작아지지는 않는다
    static func circle(today: Bool, typeScale: CGFloat) -> CGFloat {
        (today ? MapSpec.todayCircle : MapSpec.circle) * min(max(typeScale, 1), MapSpec.numberTypeScaleCap)
    }

    static func numberFont(today: Bool, typeScale: CGFloat) -> CGFloat {
        (today ? MapSpec.todayNumberFont : MapSpec.numberFont) * min(max(typeScale, 1), MapSpec.numberTypeScaleCap)
    }

    static func hit(_ table: Int, _ m: MapScale) -> CGRect {
        let h = MapSpec.hit
        return m.rect(CGRect(x: -h.width / 2, y: -h.height / 2, width: h.width, height: h.height), around: MapSpec.center(table))
    }

    /// 무지개(섞어서) 그림
    static func mixedArt(_ m: MapScale) -> CGRect {
        let size = MapSpec.mixedArt
        return m.rect(CGRect(x: -size.width / 2, y: -size.height / 2, width: size.width, height: size.height), around: MapSpec.mixed)
    }

    /// 무지개 누르는 영역 — 그림 + 기본 자리 꼬리표(폭 80, 높이 26)
    static func mixedHit(_ m: MapScale) -> CGRect {
        mixedArt(m).union(m.rect(CGRect(x: -40, y: MapSpec.mixedTagTop, width: 80, height: 26), around: MapSpec.mixed))
    }

    static func gugu(_ island: MapIsland, _ m: MapScale) -> CGRect? {
        island.guguSide.map { m.rect(mirrored(MapSpec.gugu, $0), around: island.center) }
    }

    static func cloudBadge(_ island: MapIsland, _ m: MapScale) -> CGRect? {
        island.cloudSide.map { m.rect(mirrored(MapSpec.cloudBadge, $0), around: island.center) }
    }

    static func flag(_ island: MapIsland, _ m: MapScale) -> CGRect? {
        island.hasFlag ? m.rect(MapSpec.flag, around: island.center) : nil
    }

    static func numberCircle(_ island: MapIsland, _ m: MapScale, typeScale: CGFloat) -> CGRect {
        let d = circle(today: island.isToday, typeScale: typeScale)
        return m.rect(CGRect(x: -d / 2, y: -d / 2, width: d, height: d + MapSpec.circleDrop), around: island.center)
    }

    static func stars(_ island: MapIsland, _ m: MapScale, typeScale: CGFloat) -> CGRect? {
        guard island.stars > 0 else { return nil }
        let d = circle(today: island.isToday, typeScale: typeScale)
        let w = MapSpec.starStrip.width, h = MapSpec.starStrip.height
        return m.rect(CGRect(x: -w / 2, y: d / 2 + MapSpec.circleDrop, width: w, height: h), around: island.center)
    }

    /// 섬 하나의 눈에 띄는 표시(숫자 원·별 줄·딱지·깃발·구구) — 꼬리표가 덮으면 안 되는 것
    static func marks(_ island: MapIsland, _ m: MapScale, typeScale: CGFloat) -> [CGRect] {
        [numberCircle(island, m, typeScale: typeScale), stars(island, m, typeScale: typeScale),
         cloudBadge(island, m), flag(island, m), gugu(island, m)].compactMap { $0 }
    }

    /// 열기구 장식 그림 — 꼬리표가 여유 여백으로 피하는 장애물
    static func balloon(_ m: MapScale) -> CGRect {
        guard let deco = MapSpec.decorations.first(where: { $0.art == MapSpec.balloonArt }) else { preconditionFailure("지도 장식에 열기구가 없음") }
        let o = m.point(deco.origin), w = deco.width * m.size
        return CGRect(x: o.x, y: o.y, width: w, height: w * MapSpec.balloonAspect)
    }

    /// 이보다 작은 겹침 넓이(pt²)는 소수 계산 찌꺼기로 보고 0 으로 친다 — 맞닿은 것(V1 꼬리표 아래 + 여백 = 구구 위)도
    /// 배율을 곱하면 아주 작은 양수가 남아, 그대로 두면 V1 자리를 건너뛰었다(U16b). 후보 고르기·틈 찾기 둘 다 쓴다(Android 와 같은 0.5)
    static let negligibleArea: CGFloat = 0.5

    /// rect 가 장애물들과 겹친 넓이 합
    static func overlapArea(_ rect: CGRect, _ obstacles: [CGRect]) -> CGFloat {
        obstacles.reduce(CGFloat(0)) { sum, o in
            let i = rect.intersection(o)
            return sum + (i.isNull ? 0 : i.width * i.height)
        }
    }

    /// 후보 자리(왼쪽 위) 중 다른 표시와 안 겹치는 첫 자리(겹침 넓이 negligibleArea 미만은 0). 다 겹치면 가장 덜 겹치는 자리(겹친 넓이도 돌려준다).
    /// 좌우는 bounds 안으로 밀어 넣고(글을 줄이지 않는다), 아래로는 캔버스가 늘어난다
    static func pick(_ size: CGSize, candidates: [CGPoint], avoiding obstacles: [CGRect], within bounds: ClosedRange<CGFloat>,
                     minY: CGFloat, gap: CGFloat) -> (rect: CGRect, overlap: CGFloat) {
        precondition(!candidates.isEmpty, "꼬리표 후보 자리가 없음")
        var best: (rect: CGRect, overlap: CGFloat)?
        for p in candidates {
            let x = min(max(p.x, bounds.lowerBound), max(bounds.lowerBound, bounds.upperBound - size.width))
            let rect = CGRect(origin: CGPoint(x: x, y: max(p.y, minY)), size: size)
            let overlap = overlapArea(rect.insetBy(dx: -gap, dy: -gap), obstacles)
            if overlap < negligibleArea { return (rect, 0) }
            if best == nil || overlap < best!.overlap { best = (rect, overlap) }
        }
        return best!
    }

    /// "오늘은 여기!" 후보 — 구구 쪽 위(V1, 첫째: 아래 끝 + 여백이 구구 위 끝) → 아래 가운데 → 아래 구구 쪽 → 가운데 위 → 반대쪽 위·아래.
    /// 보통은 첫째(V1)만 쓰고 가로로 비킨 뒤(hereSlides) 틈으로 자리를 만든다(MapPlan.arrange). 나머지는 틈 최대로도 안 될 때의 되돌이 순서다.
    /// 아래를 가운데 위보다 먼저 본다 — 가운데 위는 위 섬 바로 밑이라 그 섬 꼬리표로 읽혔다(v1 7단 → 9단 밑)
    static func hereCandidates(_ island: MapIsland, _ size: CGSize, _ m: MapScale, typeScale: CGFloat,
                               hatLift: CGFloat = 0) -> [CGPoint] {
        let s = m.size
        let c = m.point(island.center)
        let above = c.y - (MapSpec.hereTagBottom + hatLift) * s - size.height
        let below = (stars(island, m, typeScale: typeScale) ?? numberCircle(island, m, typeScale: typeScale)).maxY + MapSpec.gap * s
        let right = c.x + 8 * s, left = c.x - 8 * s - size.width, middle = c.x - size.width / 2
        let (near, far) = island.guguSide == .left ? (left, right) : (right, left)
        return [CGPoint(x: near, y: above), CGPoint(x: middle, y: below), CGPoint(x: near, y: below),
                CGPoint(x: middle, y: above), CGPoint(x: far, y: above), CGPoint(x: far, y: below)]
    }

    /// "오늘은 여기!" V1 자리에서 가로로만 비켜 보는 후보(U16d, 명세 8절 A) — 세로는 V1 그대로.
    /// V1 x(캔버스 끝 안으로 밀어 넣은 자리)에서 step(2·s) 씩, 꼬리표 가로 구간이 구구 그림 가로 가운데를 늘 포함하고 캔버스 끝 안인 데까지.
    /// 옮김이 작은 것부터, 같은 크기면 V1 자리에서 겹친 표시들(겹친 넓이 가중 가운데)에서 멀어지는 쪽 먼저. 첫 후보는 V1 그대로
    static func hereSlides(from v1: CGPoint, size: CGSize, guguMidX: CGFloat, within bounds: ClosedRange<CGFloat>,
                           step: CGFloat, avoiding obstacles: [CGRect], gap: CGFloat) -> [CGPoint] {
        precondition(step > 0, "옮김 단위가 0")
        let lo = bounds.lowerBound, hi = max(bounds.lowerBound, bounds.upperBound - size.width)
        let x0 = min(max(v1.x, lo), hi)
        // 구구 가운데를 포함하는 x 범위 ∩ 캔버스 끝 안
        let minX = max(lo, guguMidX - size.width), maxX = min(hi, guguMidX)
        let start = CGRect(origin: CGPoint(x: x0, y: v1.y), size: size).insetBy(dx: -gap, dy: -gap)
        // 옮김 0 자리에서 겹친 장애물 가운데를 겹친 넓이로 가중 — 그게 꼬리표 가운데보다 오른쪽이면 왼쪽(−)으로 먼저
        // (Android hereTagShiftCandidates 와 같은 순서). 안 겹쳤거나 같은 자리면 오른쪽 먼저
        var weight: CGFloat = 0, weightedX: CGFloat = 0
        for o in obstacles {
            let i = start.intersection(o)
            guard !i.isNull else { continue }
            weight += i.width * i.height
            weightedX += i.width * i.height * o.midX
        }
        let away: CGFloat = weight > 0 && weightedX / weight > start.midX ? -1 : 1
        func allowed(_ x: CGFloat) -> Bool { x >= minX - 0.001 && x <= maxX + 0.001 }
        // 옮김 0 도 구구 가운데를 덮을 때만(Android 와 같다)
        var points = allowed(x0) ? [CGPoint(x: x0, y: v1.y)] : []
        var k: CGFloat = 1
        while x0 + k * step <= maxX + 0.001 || x0 - k * step >= minX - 0.001 {
            points += [x0 + away * k * step, x0 - away * k * step].filter(allowed).map { CGPoint(x: $0, y: v1.y) }
            k += 1
        }
        // 덮는 자리가 하나도 없으면(꼬리표가 구구 가운데와 캔버스 끝 사이에 못 들어감 — 지금 크기로는 없다) V1 x 그대로
        return points.isEmpty ? [CGPoint(x: x0, y: v1.y)] : points
    }

    /// "섞어서" 꼬리표 후보 — 그림 아래 가운데(V1) → 아래 왼쪽 끝 맞춤 → 아래 오른쪽 끝 맞춤 → 그림 위
    static func mixedCandidates(_ size: CGSize, _ m: MapScale) -> [CGPoint] {
        let art = mixedArt(m)
        let top = m.point(MapSpec.mixed).y + MapSpec.mixedTagTop * m.size
        return [CGPoint(x: art.midX - size.width / 2, y: top), CGPoint(x: art.minX, y: top),
                CGPoint(x: art.maxX - size.width, y: top), CGPoint(x: art.midX - size.width / 2, y: art.minY - size.height - MapSpec.gap * m.size)]
    }

    /// 오늘이 섞어서일 때 "오늘은 여기!" 후보 — 무지개 옆(화면 안쪽) → "섞어서" 꼬리표 아래 → 그 꼬리표 아래 무지개 옆
    static func mixedHereCandidates(mixedTag: CGRect, _ size: CGSize, _ m: MapScale) -> [CGPoint] {
        let art = mixedArt(m), gap = MapSpec.gap * m.size
        let side = art.maxX + gap
        return [CGPoint(x: side, y: art.midY - size.height / 2), CGPoint(x: mixedTag.midX - size.width / 2, y: mixedTag.maxY + gap),
                CGPoint(x: side, y: mixedTag.maxY + gap)]
    }

    /// 먹구름 쫓기 — V1 자리(오른쪽 12, 위 1278)에서 시작해 섬·표시·꼬리표와 겹치면 겹친 것 아래로 내린다(캔버스가 늘어난다)
    static func cloudChase(_ size: CGSize, _ m: MapScale, avoiding obstacles: [CGRect]) -> CGRect {
        let s = m.size
        let x = max(MapSpec.edge * s, (MapSpec.width - MapSpec.cloudChaseRight) * s - size.width)
        var rect = CGRect(x: x, y: m.point(CGPoint(x: 0, y: MapSpec.cloudChaseTop)).y, width: size.width, height: size.height)
        while let lowest = obstacles.filter({ $0.intersects(rect.insetBy(dx: -MapSpec.gap * s, dy: -MapSpec.gap * s)) }).map(\.maxY).max() {
            rect.origin.y = lowest + MapSpec.gap * 2 * s
        }
        return rect
    }
}

/// 캔버스 한 장의 자리표 — 화면(IslandMapLayout)이 자식마다 이 사각형에 놓는다. 좌표는 스크롤 내용 기준 pt
struct MapPlan: Equatable {
    /// 섬 사이 전체를 벌리는 단계(마지막 수단) — 1(V1 그대로)부터 0.1씩. 각 단계에서 먼저 틈(MapGap)을 끼워 본다
    static let stretches: [CGFloat] = (0...20).map { 1 + CGFloat($0) / 10 }

    let frame: MapFrame
    let scale: MapScale
    let islands: [Int: CGRect]
    /// 무지개(섞어서) 누르는 영역
    let mixed: CGRect
    let gugu: CGRect?
    let tags: [MapTagRole: CGRect]
    let cloudChase: CGRect?
    /// 길 그림판(설계 캔버스 390×1340 을 배율·세로 벌림대로 늘인 칸)
    let backdrop: CGRect
    /// 맨 아래 땅 — 화면 폭 전체(넓은 화면은 캔버스 밖 좌우까지), 언덕 꼭대기부터 스크롤 내용 아래 끝을 지나
    /// 보이는 칸 높이 2배만큼 더(끌어 올리기 되튐으로 내용 아래가 드러나도 하늘이 아니라 땅이 보이게)
    let ground: CGRect
    /// 하늘 장식 왼쪽 위(MapSpec.decorations 순서) — 크기는 그림 폭·비율대로
    let decorations: [CGPoint]
    /// 고른 배치에서 꼬리표가 다른 표시와 겹친 넓이 합 — 여유 여백(gap)까지 넣은 것(0 이어야 정상 — 테스트가 본다)
    let tagOverlap: CGFloat
    /// 여유 여백 없이 꼬리표가 다른 표시와 실제로 겹친 넓이 합
    let tagRawOverlap: CGFloat
    /// 길 한 구간마다 화면 칸 — 구간 시작·끝 점(설계)을 화면에 옮긴 두 점을 잇는 사각형
    let routes: [MapRouteSpan.ID: CGRect]

    /// tagSizes: 꼬리표마다 잰 크기(이미 캔버스 폭 안으로 감긴 크기), cloudChaseSize: 먹구름 쫓기 단추 크기(숨김이면 nil)
    init(map: AdventureMap, viewport: CGSize, typeScale: CGFloat, tagSizes: [MapTagRole: CGSize], cloudChaseSize: CGSize?) {
        let s = MapFrame.scale(forWidth: viewport.width)
        let a = Self.arrange(map: map, size: s, typeScale: typeScale, tagSizes: tagSizes)
        let m = a.m
        let chase = cloudChaseSize.map {
            MapPlacement.cloudChase($0, m, avoiding: Array(a.islandHits.values) + a.marks + a.tags.values)
        }
        let gap = MapSpec.gap * s
        let bottom = ([chase].compactMap { $0 } + a.tags.values).map { $0.maxY + gap }.max() ?? 0
        let frame = MapFrame(viewport: viewport, canvasHeight: max(bottom, m.canvasHeight))
        let shift = { (r: CGRect) in r.offsetBy(dx: frame.originX, dy: frame.originY) }

        self.frame = frame
        scale = m
        islands = a.islandHits.mapValues(shift)
        mixed = shift(MapPlacement.mixedHit(m))
        gugu = map.todayIsland.flatMap { MapPlacement.gugu($0, m) }.map(shift)
        tags = a.tags.mapValues(shift)
        cloudChase = chase.map(shift)
        backdrop = shift(CGRect(x: 0, y: 0, width: MapSpec.width * s, height: m.canvasHeight))
        let first = MapSpec.center(MapSpec.tables[0])
        let groundTop = frame.originY + m.point(first).y + (MapSpec.groundTop - first.y) * s
        ground = CGRect(x: 0, y: groundTop, width: viewport.width, height: frame.contentHeight - groundTop + viewport.height * 2)
        decorations = MapSpec.decorations.map {
            let p = m.point($0.origin)
            return CGPoint(x: p.x + frame.originX, y: p.y + frame.originY)
        }
        tagOverlap = a.overlap
        tagRawOverlap = a.rawOverlap
        routes = Dictionary(uniqueKeysWithValues: MapRouteSpan.all.map { span in
            let p = m.point(span.start), q = m.point(span.curve.end)
            return (span.id, shift(CGRect(x: min(p.x, q.x), y: min(p.y, q.y), width: abs(q.x - p.x), height: abs(q.y - p.y))))
        })
    }

    /// 꼬리표 자리 고르기 — 오늘이 섬이면 "오늘은 여기!" 는 늘 V1 자리(구구 쪽 위)에 둔다(U16b, arrangeAtV1).
    /// 그게 틈 최대로도 안 되거나 오늘이 섞어서면 후보 순서대로 고르는 되돌이(arrangeByCandidates)
    private static func arrange(map: AdventureMap, size s: CGFloat, typeScale: CGFloat, tagSizes: [MapTagRole: CGSize]) -> Arrangement {
        if let today = map.todayIsland,
           let fixed = arrangeAtV1(map: map, today: today, size: s, typeScale: typeScale, tagSizes: tagSizes) {
            return fixed
        }
        return arrangeByCandidates(map: map, size: s, typeScale: typeScale, tagSizes: tagSizes)
    }

    /// "오늘은 여기!" 를 V1 자리에 고정하고 자리를 틈으로 만든다(지도 전체는 늘리지 않는다).
    /// ① "섞어서" 가 겹치면 무지개 위아래(716·790)에 틈 — 여유 여백까지 0 인 첫 틈, 실제 겹침만 0 이면 거기서 +24pt 까지만 더 본다.
    /// ② "오늘은 여기!" 가 보이는 것과 겹치면(위 이웃 섬 숫자 원·별 줄·딱지, 열기구 — 누르는 영역은 U16c 부터 아님) 오늘의 섬 중심 y − 32 에 틈을 8pt 씩 240pt 까지 — 기본 글꼴도.
    /// 틈마다 먼저 꼬리표를 가로로 비켜 본다(옮김 0부터, 구구 가운데를 벗어나지 않게 — U16d hereSlides). 다 겹칠 때만 틈을 키운다.
    /// 섬 위쪽 내용은 그대로 두고 오늘의 섬부터 아래를 내려 꼬리표 자리를 비운다. 끝까지 안 되면 nil(되돌이로)
    private static func arrangeAtV1(map: AdventureMap, today: MapIsland, size s: CGFloat, typeScale: CGFloat,
                                    tagSizes: [MapTagRole: CGSize]) -> Arrangement? {
        func make(_ gaps: [MapGap]) -> Arrangement {
            Arrangement(map: map, m: MapScale(size: s, gaps: gaps), typeScale: typeScale, tagSizes: tagSizes, hereAtV1: true)
        }
        let clean = MapPlacement.negligibleArea
        // ① 무지개 틈 후보 — 먼저 고른 틈, 그다음 그보다 큰 틈 중 "섞어서" 가 여백까지 0 인 것들(작은 순).
        // 큰 글꼴 10단 오늘처럼 "섞어서" 가 무지개 위로 가면 V1 꼬리표와 같이 내려가 틈으로 못 떼므로, 더 큰 무지개 틈으로 아래 자리에 돌려 본다
        var mixedOptions: [[MapGap]] = [[]]
        if make([]).mixedOverlap >= clean {
            var paddingClean: [(amount: CGFloat, gaps: [MapGap])] = []
            var rawClean: (amount: CGFloat, gaps: [MapGap])?
            for amount in MapSpec.gapSteps {
                let gaps = MapSpec.mixedGapCuts.map { MapGap(cut: $0, amount: amount) }
                let trial = make(gaps)
                if trial.mixedOverlap < clean {
                    paddingClean.append((amount, gaps))
                } else if rawClean == nil, trial.mixedRawOverlap < clean {
                    rawClean = (amount, gaps)
                }
            }
            // 실제 겹침만 0 인 첫 틈에서 +24pt 안에 여백까지 0 인 틈이 없으면 그 틈을 먼저 본다(되돌이 배치와 같은 묶음)
            if let r = rawClean, paddingClean.first.map({ $0.amount > r.amount + MapSpec.paddingOnlyExtraGap }) ?? true {
                mixedOptions = [r.gaps] + paddingClean.map(\.gaps)
            } else {
                mixedOptions = paddingClean.map(\.gaps)
            }
        }
        // ② 오늘의 섬 위 틈
        let cut = today.center.y - MapSpec.todayGapCutOffset
        for mixedGaps in mixedOptions {
            for amount in [0] + MapSpec.gapSteps {
                let trial = make(mixedGaps + (amount > 0 ? [MapGap(cut: cut, amount: amount)] : []))
                if trial.todayOverlap < clean, trial.mixedRawOverlap < clean { return trial }
            }
        }
        return nil
    }

    /// 되돌이 — 후보 순서대로 고른다. 기본은 V1 그대로(stretch 1·틈 없음). 겹치면 겹친 꼬리표 자리에만 틈을 8pt 씩 끼워 보고(Android 와 같은 방식),
    /// 그래도 안 되면 그때 섬 사이 전체를 0.1 씩 벌린 뒤 다시 틈을 찾는다. 실제 겹침과 여유 여백 겹침이 가장 적은 배치를 쓴다
    private static func arrangeByCandidates(map: AdventureMap, size s: CGFloat, typeScale: CGFloat, tagSizes: [MapTagRole: CGSize]) -> Arrangement {
        func make(_ m: MapScale) -> Arrangement { Arrangement(map: map, m: m, typeScale: typeScale, tagSizes: tagSizes, hereAtV1: false) }
        func better(_ a: Arrangement, than b: Arrangement?) -> Bool {
            guard let b else { return true }
            return a.rawOverlap < b.rawOverlap || (a.rawOverlap == b.rawOverlap && a.overlap < b.overlap)
        }
        let todayCut = map.todayIsland.map { $0.center.y - MapSpec.todayGapCutOffset }
        var best: Arrangement?
        for stretch in stretches {
            let plain = make(MapScale(size: s, stretch: stretch))
            if better(plain, than: best) { best = plain }
            if plain.overlap < MapPlacement.negligibleArea { break }
            // 틈을 끼울 자리 — "오늘은 여기!" 가 겹치면 오늘의 섬 바로 위(오늘이 섞어서면 무지개 위아래), "섞어서" 가 겹치면 무지개 위아래
            var cuts: [CGFloat] = []
            if plain.todayOverlap > 0 { cuts += todayCut.map { [$0] } ?? MapSpec.mixedGapCuts }
            if plain.mixedOverlap > 0 { cuts += MapSpec.mixedGapCuts }
            cuts = Array(Set(cuts)).sorted()
            var firstRawClean: CGFloat?
            for amount in MapSpec.gapSteps {
                let trial = make(MapScale(size: s, stretch: stretch, gaps: cuts.map { MapGap(cut: $0, amount: amount) }))
                if better(trial, than: best) { best = trial }
                if trial.overlap < MapPlacement.negligibleArea { return trial }
                guard trial.rawOverlap < MapPlacement.negligibleArea else { continue }
                // 실제 겹침은 0 이고 여유 여백만 모자라면 더 벌리지 않는다 — 여백 때문에 벌리는 건 +24pt 까지
                if let clean = firstRawClean {
                    if amount >= clean + MapSpec.paddingOnlyExtraGap { return best! }
                } else {
                    firstRawClean = amount
                }
            }
            if firstRawClean != nil || plain.rawOverlap < MapPlacement.negligibleArea { break }
        }
        return best!
    }

    /// 한 배율(세로 벌림·틈)에서 꼬리표 자리 — "섞어서" 꼬리표 먼저, 그다음 "오늘은 여기!"
    private struct Arrangement {
        let m: MapScale
        let islandHits: [Int: CGRect]
        let marks: [CGRect]
        var tags: [MapTagRole: CGRect] = [:]
        /// 꼬리표마다 여유 여백까지 넣은 겹침 넓이
        var mixedOverlap: CGFloat = 0
        var todayOverlap: CGFloat = 0
        /// 여유 여백 없이 "섞어서" 꼬리표가 실제로 겹친 넓이
        var mixedRawOverlap: CGFloat = 0
        /// 여유 여백 없이 실제로 겹친 넓이(두 꼬리표 합, 열기구 같은 여백 전용 장애물은 빼고)
        var rawOverlap: CGFloat = 0
        var overlap: CGFloat { mixedOverlap + todayOverlap }

        /// hereAtV1: "오늘은 여기!" 를 V1 자리(구구 쪽 위) 하나에만 둔다 — 오늘이 섬일 때만 뜻이 있다
        init(map: AdventureMap, m: MapScale, typeScale: CGFloat, tagSizes: [MapTagRole: CGSize], hereAtV1: Bool) {
            self.m = m
            let s = m.size
            let bounds = (MapSpec.edge * s)...((MapSpec.width - MapSpec.edge) * s)
            let minY = -MapSpec.topInset * s
            let gap = MapSpec.gap * s
            islandHits = Dictionary(uniqueKeysWithValues: map.islands.map { ($0.table, MapPlacement.hit($0.table, m)) })
            marks = map.islands.flatMap { MapPlacement.marks($0, m, typeScale: typeScale) }
                + [MapPlacement.mixedArt(m)]
            // "섞어서" 꼬리표는 탭을 통과시킨다 — 섬 누르는 영역 위에 놓이면 꼬리표를 누른 아이가 그 섬으로 가서 영역도 피한다
            guard let mixedSize = tagSizes[.mixed] else { preconditionFailure("꼬리표 크기를 재지 않음: mixed") }
            let mixedObstacles = marks + Array(islandHits.values)
            let mixed = MapPlacement.pick(mixedSize, candidates: MapPlacement.mixedCandidates(mixedSize, m),
                                          avoiding: mixedObstacles, within: bounds, minY: minY, gap: gap)
            tags[.mixed] = mixed.rect
            mixedOverlap = mixed.overlap
            mixedRawOverlap = MapPlacement.overlapArea(mixed.rect, mixedObstacles)
            rawOverlap = mixedRawOverlap
            guard let size = tagSizes[.today] else { preconditionFailure("꼬리표 크기를 재지 않음: today") }
            // "오늘은 여기!" 는 스스로 오늘의 섬(섞어서면 무지개)을 여는 단추라 섬 단추들 위에서 탭을 받는다(U16c) —
            // 다른 섬의 보이지 않는 누르는 영역은 장애물이 아니고, 보이는 것(표시·무지개·"섞어서" 꼬리표·열기구)만 피한다.
            // 열기구 그림은 여유 여백 장애물 — 큰 글꼴에서 19단 꼬리표가 열기구를 덮지 않게(실제 겹침 합에는 넣지 않는다)
            let todayObstacles = marks + tags.values
            let padded = todayObstacles + [MapPlacement.balloon(m)]
            let candidates: [CGPoint]
            if let island = map.todayIsland {
                let all = MapPlacement.hereCandidates(island, size, m, typeScale: typeScale,
                                                      hatLift: map.guguWearsHat ? MapSpec.hatLift : 0)
                if hereAtV1 {
                    // V1 세로 그대로, 가로로 먼저 비켜 본다(U16d) — 다 겹치면 arrangeAtV1 이 틈을 키우고 옮김 0부터 다시
                    guard let gugu = MapPlacement.gugu(island, m) else { preconditionFailure("오늘의 섬에 구구 자리가 없음") }
                    candidates = MapPlacement.hereSlides(from: all[0], size: size, guguMidX: gugu.midX, within: bounds,
                                                         step: MapSpec.hereSlideStep * s, avoiding: padded, gap: gap)
                } else {
                    candidates = all
                }
            } else {
                candidates = MapPlacement.mixedHereCandidates(mixedTag: mixed.rect, size, m)
            }
            let r = MapPlacement.pick(size, candidates: candidates, avoiding: padded,
                                      within: bounds, minY: minY, gap: gap)
            tags[.today] = r.rect
            todayOverlap = r.overlap
            rawOverlap += MapPlacement.overlapArea(r.rect, todayObstacles)
        }
    }
}

// MARK: - 길 (시제품 smooth: Catmull-Rom → 3차 베지어, 1/6 계수)

struct MapCurve: Equatable {
    let control1: CGPoint
    let control2: CGPoint
    let end: CGPoint
}

enum MapPathMath {
    static func smooth(_ p: [CGPoint]) -> [MapCurve] {
        guard p.count >= 2 else { return [] }
        return (0..<(p.count - 1)).map { i in
            let a = p[max(i - 1, 0)], b = p[i], c = p[i + 1], e = p[min(i + 2, p.count - 1)]
            return MapCurve(control1: CGPoint(x: b.x + (c.x - a.x) / 6, y: b.y + (c.y - a.y) / 6),
                            control2: CGPoint(x: c.x - (e.x - b.x) / 6, y: c.y - (e.y - b.y) / 6), end: c)
        }
    }

    /// 길 시작 → 2단 → … → 19단 꼭짓점
    static var mainPoints: [CGPoint] { [MapSpec.pathStart] + MapSpec.tables.map(MapSpec.center) }

    /// 3차 곡선 길이(설계 단위) — 구간마다 따로 그리는 점선이 이어지게 점선 시작 자리(phase)를 맞출 때 쓴다
    static func length(from start: CGPoint, _ c: MapCurve) -> CGFloat {
        let steps = 256
        var last = start, total: CGFloat = 0
        for i in 1...steps {
            let t = CGFloat(i) / CGFloat(steps), u = 1 - t
            let a = u * u * u, b = 3 * u * u * t, d = 3 * u * t * t, e = t * t * t
            let p = CGPoint(x: a * start.x + b * c.control1.x + d * c.control2.x + e * c.end.x,
                            y: a * start.y + b * c.control1.y + d * c.control2.y + e * c.end.y)
            total += hypot(p.x - last.x, p.y - last.y)
            last = p
        }
        return total
    }

    /// 지나온 길 — 큰 길의 앞부분(시작 → trailEnd 단)을 같은 곡선으로 잘라 쓴다. 점선 점이 큰 길 점과 겹친다
    static func trail(to table: Int) -> [MapCurve] {
        guard let i = MapSpec.tables.firstIndex(of: table) else { preconditionFailure("지도 섬이 없는 단: \(table)") }
        return Array(smooth(mainPoints).prefix(i + 1))
    }
}

/// 길 한 구간(곡선 하나). 큰 길 i 번째 구간 = 길 시작(또는 i+1 번째 섬) → 다음 섬, 갈림길은 9단 → 무지개.
/// 큰 글꼴 틈(MapGap)으로 구간마다 세로로 늘어나는 정도가 달라서, 화면은 구간마다 따로 그린다(MapPlan.routes 의 칸에 맞춰)
struct MapRouteSpan: Equatable {
    enum ID: Hashable {
        case main(Int)
        case fork(Int)
    }

    let id: ID
    let start: CGPoint
    let curve: MapCurve
    /// 이 구간 앞까지 같은 길의 설계 길이 — 점선 시작 자리를 이어 붙인다
    let lengthBefore: CGFloat

    static let main = spans(MapPathMath.mainPoints, id: ID.main)
    static let fork = spans(MapSpec.mixedFork, id: ID.fork)
    static let all = main + fork

    private static func spans(_ points: [CGPoint], id: (Int) -> ID) -> [MapRouteSpan] {
        var before: CGFloat = 0
        return MapPathMath.smooth(points).enumerated().map { i, curve in
            let start = points[i]
            // 구간 칸에서 곡선을 되살리려면 시작·끝 x·y 가 달라야 한다(같으면 칸 폭·높이가 0)
            precondition(start.x != curve.end.x && start.y != curve.end.y, "길 구간 시작·끝이 같은 줄: \(start) → \(curve.end)")
            defer { before += MapPathMath.length(from: start, curve) }
            return MapRouteSpan(id: id(i), start: start, curve: curve, lengthBefore: before)
        }
    }
}
