import XCTest
import CoreGraphics
import SwiftUI
@testable import Gugu

#if DEBUG   // 진행 상태는 캡처용 DebugSeed(디버그 빌드에만 있음)로 만든다
/// 지도 탭 2단계 「모험 지도」 (명세 .claude/scratch/redesign/spec-u12-map.md 6절, U16 spec-u16-map-sky-islands.md) —
/// 아이가 보는 섬 상태(2~19단 한 장), 배율·스크롤, 맨 아래 땅, 자리 겹침, 읽기 순서
final class AdventureMapTests: XCTestCase {

    private let tuesday = "2026-11-24"

    private func island(_ map: AdventureMap, _ table: Int) -> MapIsland {
        guard let found = map.islands.first(where: { $0.table == table }) else { preconditionFailure("지도에 없는 단 \(table)") }
        return found
    }

    // MARK: - 배율·캔버스 자리

    /// 폰(390·402·375)은 폭에 맞춘 배율, iPad 는 1.5 에서 멈추고 가로 가운데. 짧은 칸은 스크롤, 긴 칸은 캔버스를 아래(땅)에 붙인다
    func testScaleFitsPhonesAndCapsOnTablets() {
        for width in [390.0, 402.0, 375.0] {
            let f = MapFrame(viewport: CGSize(width: width, height: 900))
            XCTAssertEqual(f.scale, width / 390, accuracy: 0.0001, "\(width)")
            XCTAssertEqual(f.originX, 0, accuracy: 0.0001, "\(width) 폰은 캔버스가 화면 폭 그대로")
        }
        for width in [834.0, 1194.0, 1032.0] {
            let f = MapFrame(viewport: CGSize(width: width, height: 900))
            XCTAssertEqual(f.scale, 1.5, "\(width) 넓은 화면은 1.5 상한")
            XCTAssertEqual(f.canvasWidth, 585, accuracy: 0.0001)
            XCTAssertEqual(f.originX, (width - 585) / 2, accuracy: 0.0001, "\(width) 가로 가운데")
        }
        // 390 폭: 위 여백 14 + 캔버스 1340 + 아래 여백 8 = 1362
        let short = MapFrame(viewport: CGSize(width: 390, height: 600))
        XCTAssertTrue(short.needsScroll)
        XCTAssertEqual(short.contentHeight, 1362, accuracy: 0.0001)
        XCTAssertEqual(short.originY, 14, accuracy: 0.0001)
        let tall = MapFrame(viewport: CGSize(width: 390, height: 1500))
        XCTAssertFalse(tall.needsScroll)
        XCTAssertEqual(tall.contentHeight, 1500, accuracy: 0.0001, "남는 높이는 하늘")
        XCTAssertEqual(tall.originY, 14 + (1500 - 1362), accuracy: 0.0001, "캔버스는 아래에 붙는다 — 땅 아래가 비지 않게")
        XCTAssertEqual(tall.originY + (1340 + 8), tall.contentHeight, accuracy: 0.0001)
        // iPad 세로·가로 모두 1.5배 캔버스 2043 이 안 들어가 스크롤, 그보다 긴 칸이면 아래에 붙는다
        XCTAssertTrue(MapFrame(viewport: CGSize(width: 1194, height: 700)).needsScroll)
        XCTAssertTrue(MapFrame(viewport: CGSize(width: 834, height: 1000)).needsScroll)
        let tallPad = MapFrame(viewport: CGSize(width: 834, height: 2100))
        XCTAssertFalse(tallPad.needsScroll)
        XCTAssertEqual(tallPad.originY, 14 * 1.5 + (2100 - 1362 * 1.5), accuracy: 0.0001)
    }

    /// 처음 열면 맨 아래(2단·길 시작)가 보이고, 오늘의 섬이 그 화면 밖이면 오늘의 섬이 보이게 스크롤한다
    func testInitialScrollShowsBottomOrTodayIsland() {
        let viewport = CGSize(width: 375, height: 420)   // SE 큰 글꼴처럼 짧은 칸
        let s = 375.0 / 390
        let content = 1362 * s
        let bottom = content - viewport.height
        let y = { (table: Int) in (14 + MapSpec.center(table).y) * s }
        for table in [2, 3, 5] {
            XCTAssertEqual(MapFrame.initialOffset(viewport: viewport, contentHeight: content, focusY: y(table)), bottom,
                           accuracy: 0.0001, "\(table)단은 맨 아래 화면에 보이니 맨 아래")
        }
        for table in [7, 9, 10, 15, 19] {
            let offset = MapFrame.initialOffset(viewport: viewport, contentHeight: content, focusY: y(table))
            XCTAssertLessThan(offset, bottom, "\(table)단은 맨 아래 화면 밖")
            XCTAssertGreaterThanOrEqual(offset, 0)
            XCTAssertTrue((offset...(offset + viewport.height)).contains(y(table)), "\(table)단 섬이 보인다")
        }
        XCTAssertEqual(MapFrame.initialOffset(viewport: CGSize(width: 390, height: 1500), contentHeight: 1500, focusY: y(9)), 0,
                       "스크롤이 없으면 0")
        // 큰 글꼴로 캔버스가 아래로 늘어나도(잰 높이) 맨 아래 기준을 그 높이로 잡는다
        let grown = content + 120
        XCTAssertEqual(MapFrame.initialOffset(viewport: viewport, contentHeight: grown, focusY: y(2) + 60),
                       grown - viewport.height, accuracy: 0.0001)
    }

    // MARK: - 섬 상태

    /// 첫 실행: 2단이 오늘의 섬(깃발·구구), 3~19단 안개, 별 줄·먹구름 없음, 지나온 길은 2단까지, 먹구름 쫓기 없음
    func testEmptyStateTodayIsTable2AndRestAreFog() {
        let map = AdventureMap(state: DebugSeed.state("empty", today: tuesday), today: tuesday)
        XCTAssertEqual(map.today, .table(2, reason: .next))
        XCTAssertEqual(map.islands.map(\.table), Array(2...19), "10~19단도 지도 위 섬")
        XCTAssertTrue(island(map, 2).isToday)
        XCTAssertFalse(island(map, 2).isFog, "오늘의 섬은 안개가 아니다")
        XCTAssertTrue(island(map, 2).hasFlag)
        XCTAssertEqual(map.islands.filter(\.isFog).map(\.table), Array(3...19))
        XCTAssertTrue(map.islands.allSatisfy { $0.stars == 0 && !$0.hasCloud })
        XCTAssertEqual(map.trailEnd, 2)
        XCTAssertEqual(map.wrongCount, 0)
        XCTAssertFalse(map.stops.contains(.cloudChase), "헷갈린 문제가 없으면 먹구름 쫓기 숨김")
        XCTAssertEqual(map.earnedStars, 0)
        XCTAssertEqual(map.totalStars, 54, "2~19단 18개 × 3")
        // 깃발이 오른쪽에 있어 구구는 왼쪽에 선다
        XCTAssertEqual(island(map, 2).guguSide, .left)
    }

    /// V1 진행 상태: 별 2·3·4단, 오늘의 섬 7단(가장 약한 58%), 먹구름 7·8단, 9~19단 안개(기록 없음), 노란 길은 7단까지
    func testSeedV1IslandStates() {
        let map = AdventureMap(state: DebugSeed.state("v1", today: tuesday), today: tuesday)
        XCTAssertEqual(map.today, .table(7, reason: .weak))
        XCTAssertEqual(map.islands.map(\.stars), [3, 2, 1] + Array(repeating: 0, count: 15))
        XCTAssertEqual(map.islands.filter(\.hasCloud).map(\.table), [7, 8])
        XCTAssertEqual(map.islands.filter(\.isFog).map(\.table), Array(9...19), "5·6단은 별이 없어도 14일 기록이 있어 안개가 아니다")
        XCTAssertEqual(map.trailEnd, 7)
        XCTAssertEqual(map.wrongCount, 11)
        XCTAssertEqual(map.earnedStars, 6)
        // 오늘의 섬 7단: 구구 오른쪽, 먹구름 딱지는 구구 반대쪽(왼쪽)
        XCTAssertEqual(island(map, 7).guguSide, .right)
        XCTAssertEqual(island(map, 7).cloudSide, .left)
        XCTAssertEqual(island(map, 8).cloudSide, .right)
        XCTAssertNil(island(map, 8).guguSide)
    }

    /// 가장 긴 내용: 오늘의 섬은 19단 — 지도 맨 위 섬에 구구, 노란 길은 19단까지 전부, 처음 보이는 곳은 19단.
    /// 별 2~17단 3개·18·19단 1개, 먹구름 딱지 12·17·18·19단, 안개 없음
    func testSeedMaxTodayIsTopIslandWithTrailToTable19() {
        let map = AdventureMap(state: DebugSeed.state("max", today: tuesday), today: tuesday)
        XCTAssertEqual(map.today, .table(19, reason: .weak))
        XCTAssertFalse(map.mixedIsToday)
        XCTAssertEqual(map.todayIsland?.table, 19)
        XCTAssertEqual(map.trailEnd, 19)
        XCTAssertEqual(map.focus, .island(19))
        XCTAssertEqual(map.islands.map(\.stars), Array(repeating: 3, count: 16) + [1, 1])
        XCTAssertTrue(map.islands.allSatisfy { !$0.isFog })
        XCTAssertEqual(map.islands.filter(\.hasCloud).map(\.table), [12, 17, 18, 19])
        XCTAssertEqual(map.earnedStars, 50)
        XCTAssertEqual(map.totalStars, 54)
        XCTAssertEqual(map.wrongCount, 6)
        XCTAssertEqual(island(map, 19).guguSide, .right)
        XCTAssertEqual(island(map, 19).cloudSide, .left)
    }

    /// 모든 단 별 3개면 오늘은 섞어서(무지개) — 노란 길은 19단까지 전부, 처음 보이는 곳은 무지개
    func testAllMasteredGoesMixedWithTrailToTable9() {
        var state = GameState()
        for table in Problems.minTable...Problems.maxTable {
            state.tableMastery[table] = TableMastery(stars: 3, bestAccuracy: 1, bestAvgMs: 2000, plays: 3)
        }
        let map = AdventureMap(state: state, today: tuesday)
        XCTAssertEqual(map.today, .mixed)
        XCTAssertTrue(map.mixedIsToday)
        XCTAssertNil(map.todayIsland)
        XCTAssertEqual(map.trailEnd, 19)
        XCTAssertEqual(map.focus, .mixed)
    }

    /// 오른쪽 끝 섬(4·8·10·14·18단)은 구구가 왼쪽에 선다 — 화면 밖으로 나가지 않게
    func testGuguStaysOnScreenOnRightEdgeIslands() {
        for table in [4, 8, 10, 14, 18] {
            let i = MapIsland(table: table, stars: 0, isToday: true, isFog: false, hasCloud: true)
            XCTAssertEqual(i.guguSide, .left, "\(table)")
            XCTAssertEqual(i.cloudSide, .right, "\(table)")
            let gugu = MapPlacement.gugu(i, MapScale(size: 1))!
            XCTAssertGreaterThanOrEqual(gugu.minX, 0)
            XCTAssertLessThanOrEqual(gugu.maxX, 390)
        }
        // 깃발·구구가 양쪽을 쓰면 먹구름 딱지는 숫자 원 위
        let crowded = MapIsland(table: 2, stars: 0, isToday: true, isFog: false, hasCloud: true)
        XCTAssertEqual(crowded.cloudSide, .top)
    }

    // MARK: - 화면 읽기 순서

    /// 2→19단 → 섞어서 → 먹구름 쫓기 (화면 위치와 상관없이)
    func testReadingOrderFollowsTablesThenMixedAndCloudChase() {
        let map = AdventureMap(state: DebugSeed.state("v1", today: tuesday), today: tuesday)
        let all: [MapStop] = [.cloudChase, .mixed] + (2...19).reversed().map { .island($0) }
        let read = all.sorted { map.readingPriority($0) > map.readingPriority($1) }
        XCTAssertEqual(read, (2...19).map { MapStop.island($0) } + [.mixed, .cloudChase])
        XCTAssertEqual(map.stops, read)
    }

    // MARK: - 숫자 원 상한

    /// 큰 글꼴을 따라 커지되 1.5배(46 → 69)에서 멈추고, 설계 크기보다 작아지지 않는다
    func testNumberCircleGrowsWithTypeUpToCap() {
        XCTAssertEqual(MapPlacement.circle(today: false, typeScale: 1), 46)
        XCTAssertEqual(MapPlacement.circle(today: false, typeScale: 0.82), 46, "작은 글꼴에서 줄지 않음")
        XCTAssertEqual(MapPlacement.circle(today: false, typeScale: 1.2), 46 * 1.2, accuracy: 0.0001)
        XCTAssertEqual(MapPlacement.circle(today: false, typeScale: 3.1), 69, accuracy: 0.0001)
        XCTAssertEqual(MapPlacement.circle(today: true, typeScale: 3.1), 78, accuracy: 0.0001)
        XCTAssertEqual(MapPlacement.numberFont(today: false, typeScale: 3.1), 39, accuracy: 0.0001)
        // 상한에서 이웃 섬 숫자 원끼리 닿지 않는다(가장 가까운 3단↔4단, 7단↔9단, 하늘 구간의 위아래 이웃)
        for (a, b) in [(3, 4), (7, 9), (5, 7), (6, 7), (9, 10), (9, 11), (10, 11), (11, 13), (13, 15), (15, 17), (17, 19), (18, 19)] {
            let ra = MapPlacement.numberCircle(MapIsland(table: a, stars: 3, isToday: true, isFog: false, hasCloud: false), MapScale(size: 1), typeScale: 9)
            let rb = MapPlacement.numberCircle(MapIsland(table: b, stars: 3, isToday: false, isFog: false, hasCloud: false), MapScale(size: 1), typeScale: 9)
            XCTAssertFalse(ra.intersects(rb), "\(a)↔\(b)")
        }
    }

    // MARK: - 자리 겹침

    /// 섬 18개·무지개 누르는 영역은 64×64 이상이고 서로 겹치지 않는다(폰·iPad 배율)
    func testIslandHitAreasAreLargeAndDisjoint() {
        for s in [375.0 / 390, 1, 1.5] {
            let m = MapScale(size: s)
            let rects = (2...19).map { MapPlacement.hit($0, m) } + [MapPlacement.mixedHit(m)]
            for (i, a) in rects.enumerated() {
                XCTAssertGreaterThanOrEqual(min(a.width, a.height), 64 * min(s, 1) - 0.001)
                for b in rects[(i + 1)...] { XCTAssertFalse(a.intersects(b), "\(a) ∩ \(b) at \(s)") }
            }
        }
    }

    /// 오늘의 섬이 today 단인 상태(나머지는 전부 마스터) — 하늘 구간 10~18단이 오늘일 때 꼬리표 자리를 본다
    private func todayAt(_ today: Int) -> AdventureMap {
        var state = GameState()
        for table in Problems.minTable...Problems.maxTable where table != today {
            state.tableMastery[table] = TableMastery(stars: 3, bestAccuracy: 1, bestAvgMs: 2000, plays: 3)
        }
        let map = AdventureMap(state: state, today: tuesday)
        precondition(map.todayIsland?.table == today, "오늘의 섬이 \(today)단이 아님: \(map.today)")
        return map
    }

    /// 꼬리표는 섬 표시(숫자 원·별 줄·딱지·깃발·구구)·그림·다른 꼬리표를 덮지 않고, 먹구름 쫓기는 섬 영역·표시·꼬리표와 겹치지 않는다.
    /// 기본 글꼴(V1 크기)과 큰 글꼴(꼬리표·단추가 커진 크기) 둘 다, 폰과 SE·iPad 폭에서.
    /// 큰 글꼴은 지도 전체를 늘리지 않고(stretch 1) 겹치는 자리에만 틈을 끼운다 — 기본 글꼴은 "오늘은 여기!" 자리를 비우는 오늘의 섬 위 틈만(U16b)
    func testTagsAndCloudChaseAvoidIslands() {
        var mastered = GameState()   // 오늘이 섞어서 — "오늘은 여기!"가 무지개 옆
        for table in Problems.minTable...Problems.maxTable {
            mastered.tableMastery[table] = TableMastery(stars: 3, bestAccuracy: 1, bestAvgMs: 2000, plays: 3)
        }
        let seeds = ["v1", "max", "empty"].map { AdventureMap(state: DebugSeed.state($0, today: tuesday), today: tuesday) }
            + [AdventureMap(state: mastered, today: tuesday)] + (10...18).map(todayAt)
        let sizes: [(type: CGFloat, today: CGSize, mixed: CGSize, chase: CGSize)] = [
            (1, CGSize(width: 96, height: 26), CGSize(width: 62, height: 26), CGSize(width: 152, height: 74)),
            // hi "आज यहाँ!" 처럼 짧은 꼬리표 — 구구 쪽 위(V1 자리)에 들어가 9단 누르는 영역에 얹혔다(U12 매트릭스 c2_hi)
            (1, CGSize(width: 74, height: 26), CGSize(width: 62, height: 26), CGSize(width: 152, height: 74)),
            (1.35, CGSize(width: 150, height: 32), CGSize(width: 96, height: 32), CGSize(width: 190, height: 84)),
            (3.1, CGSize(width: 270, height: 52), CGSize(width: 150, height: 52), CGSize(width: 300, height: 160)),
        ]
        for map in seeds {
            for size in sizes {
                for viewport in [CGSize(width: 390, height: 640), CGSize(width: 375, height: 420), CGSize(width: 834, height: 1000)] {
                    let s = MapFrame.scale(forWidth: viewport.width)
                    let scaled = { (c: CGSize) in CGSize(width: c.width * s, height: c.height * s) }
                    let plan = MapPlan(map: map, viewport: viewport, typeScale: size.type,
                                       tagSizes: [.today: scaled(size.today), .mixed: scaled(size.mixed)],
                                       cloudChaseSize: map.wrongCount > 0 ? size.chase : nil)
                    let shift = { (r: CGRect) in r.offsetBy(dx: plan.frame.originX, dy: plan.frame.originY) }
                    let m = plan.scale
                    let marks = map.islands.flatMap { MapPlacement.marks($0, m, typeScale: size.type) }.map(shift)
                        + [shift(MapPlacement.mixedArt(m))]
                    let tags = Array(plan.tags.values)
                    let where_ = "seed today \(map.today) type \(size.type) viewport \(viewport)"
                    XCTAssertEqual(plan.tags.count, 2, where_)
                    // 실제 겹침은 언제나 0. 여유 여백(4pt)까지 0 인 것은 기본 글꼴만 — 큰 글꼴은 Android 처럼 여백 때문에 더 벌리는 것을 +24pt 로 묶어
                    // 같은 높이 줄의 이웃 섬 누르는 영역(보이지 않는 칸)과 4pt 안으로 붙을 수 있다(14단 오늘·xxxLarge: 13단 영역 옆)
                    XCTAssertEqual(plan.tagRawOverlap, 0, accuracy: MapPlacement.negligibleArea, where_)
                    if size.type == 1 { XCTAssertEqual(plan.tagOverlap, 0, accuracy: MapPlacement.negligibleArea, where_) }
                    XCTAssertEqual(plan.scale.stretch, 1, "지도 전체는 늘리지 않는다 — \(where_)")
                    if size.type == 1 {
                        // 기본 글꼴 틈은 "오늘은 여기!" V1 자리를 비우는 오늘의 섬 바로 위 한 곳뿐(U16b) — 섞어서·무지개 쪽은 명세 좌표 그대로
                        let todayCut = map.todayIsland.map { $0.center.y - MapSpec.todayGapCutOffset }
                        XCTAssertTrue(plan.scale.gaps.allSatisfy { $0.cut == todayCut }, "기본 글꼴 틈은 오늘의 섬 위만 — \(where_)")
                    }
                    for gap in plan.scale.gaps { XCTAssertLessThanOrEqual(gap.amount, 240, where_) }
                    // 틈이 끼어도 무지개 누르는 영역은 섬 누르는 영역과 떨어져 있다
                    for (table, hit) in plan.islands { XCTAssertFalse(plan.mixed.intersects(hit), "무지개 ∩ \(table)단 — \(where_)") }
                    for (i, tag) in tags.enumerated() {
                        for m in marks { XCTAssertFalse(tag.intersects(m), "꼬리표 \(tag) ∩ 표시 \(m) — \(where_)") }
                        for other in tags[(i + 1)...] { XCTAssertFalse(tag.intersects(other), "꼬리표끼리 — \(where_)") }
                        XCTAssertGreaterThanOrEqual(tag.minX, plan.frame.originX, where_)
                        XCTAssertLessThanOrEqual(tag.maxX, plan.frame.originX + plan.frame.canvasWidth, where_)
                        XCTAssertGreaterThanOrEqual(tag.minY, 0, "꼬리표가 스크롤 내용 위로 잘리지 않음 — \(where_)")
                        XCTAssertLessThanOrEqual(tag.maxY, plan.frame.contentHeight, where_)
                    }
                    // "섞어서" 꼬리표는 탭을 통과시킨다 — 섬 누르는 영역 위에 있으면 꼬리표를 누른 아이가 그 섬으로 간다.
                    // "오늘은 여기!" 는 스스로 오늘의 섬을 여는 단추라 다른 섬 누르는 영역 위에 걸쳐도 된다(U16c)
                    if let mixedTag = plan.tags[.mixed] {
                        for (table, hit) in plan.islands {
                            XCTAssertFalse(mixedTag.intersects(hit), "섞어서 꼬리표 ∩ \(table)단 누르는 영역 — \(where_)")
                        }
                    }
                    guard let chase = plan.cloudChase else {
                        XCTAssertEqual(map.wrongCount, 0, where_)
                        continue
                    }
                    for r in Array(plan.islands.values) + marks + tags {
                        XCTAssertFalse(chase.intersects(r), "먹구름 쫓기 \(chase) ∩ \(r) — \(where_)")
                    }
                    XCTAssertLessThanOrEqual(chase.maxY, plan.frame.contentHeight, "캔버스가 단추까지 늘어난다 — \(where_)")
                    XCTAssertLessThanOrEqual(chase.maxX, plan.frame.originX + plan.frame.canvasWidth, where_)
                }
            }
        }
    }

    /// 기본 글꼴 V1 진행 상태에서 먹구름 쫓기는 V1 자리(캔버스 오른쪽 12, 위 1278 = 558 + 720)에 그대로 있다 —
    /// 7단 위 틈(U16b)만큼 땅 쪽 내용과 같이 내려간다
    func testCloudChaseSitsAtV1SpotByDefault() throws {
        let map = AdventureMap(state: DebugSeed.state("v1", today: tuesday), today: tuesday)
        let plan = MapPlan(map: map, viewport: CGSize(width: 390, height: 640), typeScale: 1,
                           tagSizes: [.today: CGSize(width: 96, height: 26), .mixed: CGSize(width: 62, height: 26)],
                           cloudChaseSize: CGSize(width: 152, height: 74))
        let chase = try XCTUnwrap(plan.cloudChase)
        XCTAssertEqual(chase.maxX, 378, accuracy: 0.0001)
        XCTAssertEqual(chase.minY - plan.frame.originY, 1278 + plan.scale.gapAbove(1278), accuracy: 0.0001)
    }

    /// 모자를 쓴 구구 — "오늘은 여기!" 는 모자 높이(14)만큼 더 올라가 모자를 덮지 않는다(Android hasHat 과 같은 규칙)
    func testHereTagRisesAboveHatWhenGuguWearsOne() {
        for today in 2...19 {
            var map = todayAt(today)
            map.guguWearsHat = true
            let viewport = CGSize(width: 390, height: 640)
            let s = MapFrame.scale(forWidth: viewport.width)
            let plan = MapPlan(map: map, viewport: viewport, typeScale: 1,
                               tagSizes: [.today: CGSize(width: 96 * s, height: 26 * s), .mixed: CGSize(width: 62 * s, height: 26 * s)],
                               cloudChaseSize: nil)
            guard let tag = plan.tags[.today], let gugu = plan.gugu else { XCTFail("꼬리표·구구 자리 없음 — 오늘 \(today)단"); continue }
            XCTAssertEqual(tag.maxY + MapSpec.gap * s, gugu.minY - MapSpec.hatLift * s, accuracy: 0.01, "모자 위 — 오늘 \(today)단")
        }
    }

    /// "오늘은 여기!" 는 늘 V1 세로 자리(U16b) — 구구 위, 아래 끝 + 여백 4 가 구구 위 끝. 가로는 구구 가운데를 덮는 데까지 비킬 수 있다(U16d). 오늘 2~19단 × 기본·짧은 말·큰 글꼴·가장 큰 글꼴 ×
    /// SE·폰·iPad 폭에서 보이는 것(다른 표시·무지개·"섞어서"·열기구)과 여백까지 겹침 0. 자리는 오늘의 섬 위 틈(8pt 씩, 240 까지)으로 만든다.
    /// 다른 섬의 보이지 않는 누르는 영역은 장애물이 아니다(U16c — 꼬리표가 탭을 받아 오늘의 섬을 연다)
    func testHereTagSitsRightAboveGuguForEveryTable() {
        let sizes: [(type: CGFloat, today: CGSize, mixed: CGSize)] = [
            (1, CGSize(width: 96, height: 26), CGSize(width: 62, height: 26)),
            (1, CGSize(width: 74, height: 26), CGSize(width: 62, height: 26)),
            (1.35, CGSize(width: 150, height: 32), CGSize(width: 96, height: 32)),
            (3.1, CGSize(width: 270, height: 52), CGSize(width: 150, height: 52)),
            // 17e 가장 큰 글꼴(AX5)에서 잰 "오늘은 여기!" 204.7×54.3
            (3.1, CGSize(width: 205, height: 55), CGSize(width: 150, height: 55)),
        ]
        for today in 2...19 {
            let map = todayAt(today)
            let island = map.todayIsland!
            for size in sizes {
                for viewport in [CGSize(width: 375, height: 420), CGSize(width: 390, height: 640), CGSize(width: 834, height: 1000)] {
                    let s = MapFrame.scale(forWidth: viewport.width)
                    let scaled = { (c: CGSize) in CGSize(width: c.width * s, height: c.height * s) }
                    let plan = MapPlan(map: map, viewport: viewport, typeScale: size.type,
                                       tagSizes: [.today: scaled(size.today), .mixed: scaled(size.mixed)], cloudChaseSize: nil)
                    let where_ = "오늘 \(today)단 type \(size.type) \(size.today) viewport \(viewport)"
                    guard let tag = plan.tags[.today], let mixedTag = plan.tags[.mixed], let gugu = plan.gugu else {
                        XCTFail("꼬리표·구구 자리 없음 — \(where_)"); continue
                    }
                    // 세로: 꼬리표 아래 끝 + 여백 4 = 구구 위 끝
                    XCTAssertEqual(tag.maxY + MapSpec.gap * s, gugu.minY, accuracy: 0.01, "구구 바로 위 — \(where_)")
                    // 가로: 꼬리표 가로 구간이 구구 그림 가로 가운데를 포함(구구 위를 벗어나지 않음, U16d 가로 비키기) + 캔버스 좌우 끝(4) 안
                    XCTAssertLessThanOrEqual(tag.minX, gugu.midX + 0.01, "구구 위 — \(where_)")
                    XCTAssertGreaterThanOrEqual(tag.maxX, gugu.midX - 0.01, "구구 위 — \(where_)")
                    XCTAssertGreaterThanOrEqual(tag.minX, plan.frame.originX + MapSpec.edge * s - 0.01, where_)
                    XCTAssertLessThanOrEqual(tag.maxX, plan.frame.originX + (MapSpec.width - MapSpec.edge) * s + 0.01, where_)
                    // 여백까지 겹침 0 — 다른 표시(구구 포함)·무지개·"섞어서" 꼬리표·열기구(보이는 것만)
                    let shift = { (r: CGRect) in r.offsetBy(dx: plan.frame.originX, dy: plan.frame.originY) }
                    let m = plan.scale
                    let obstacles = map.islands.flatMap { MapPlacement.marks($0, m, typeScale: size.type) }.map(shift)
                        + [shift(MapPlacement.mixedArt(m)), shift(MapPlacement.balloon(m)), mixedTag]
                    let padded = tag.insetBy(dx: -MapSpec.gap * s, dy: -MapSpec.gap * s)
                    XCTAssertLessThan(MapPlacement.overlapArea(padded, obstacles), MapPlacement.negligibleArea, where_)
                    XCTAssertEqual(plan.scale.stretch, 1, where_)
                    let cuts = Set([island.center.y - MapSpec.todayGapCutOffset] + MapSpec.mixedGapCuts)
                    for g in plan.scale.gaps {
                        XCTAssertTrue(cuts.contains(g.cut), "틈은 오늘의 섬 위·무지개 위아래만 — \(where_)")
                        XCTAssertLessThanOrEqual(g.amount, 240, where_)
                        XCTAssertEqual(g.amount.truncatingRemainder(dividingBy: 8), 0, "8pt 단위 — \(where_)")
                    }
                }
            }
        }
    }

    /// 겹침 넓이가 0.5 미만이면 0 으로 본다 — 맞닿은 V1 꼬리표의 소수 찌꺼기 때문에 다음 후보로 넘어가지 않는다
    func testPickTreatsTinyOverlapAsClear() {
        let obstacle = CGRect(x: 0, y: 30, width: 100, height: 20)
        // 첫 후보는 여백(4)까지 넣으면 아래로 0.004 × 100 = 0.4 pt² 겹친다
        let r = MapPlacement.pick(CGSize(width: 100, height: 26), candidates: [CGPoint(x: 0, y: 0.004), CGPoint(x: 0, y: 200)],
                                  avoiding: [obstacle], within: 0...390, minY: 0, gap: 4)
        XCTAssertEqual(r.rect.minY, 0.004, accuracy: 0.0001, "첫 후보(V1) 그대로")
        XCTAssertEqual(r.overlap, 0)
        let far = MapPlacement.pick(CGSize(width: 100, height: 26), candidates: [CGPoint(x: 0, y: 0.01), CGPoint(x: 0, y: 200)],
                                    avoiding: [obstacle], within: 0...390, minY: 0, gap: 4)
        XCTAssertEqual(far.rect.minY, 200, accuracy: 0.0001, "0.5 이상(1 pt²) 겹치면 다음 후보")
    }

    /// 틈은 자르는 자리(설계 y) 아래만 내린다 — 위쪽은 그대로, 아래는 그 자리 위 틈의 합만큼
    func testGapShiftsOnlyContentBelowCut() {
        let m = MapScale(size: 1.5, gaps: [MapGap(cut: 716, amount: 40), MapGap(cut: 790, amount: 40)])
        XCTAssertEqual(m.point(MapSpec.center(11)).y, 684 * 1.5, "11단(684)은 그대로")
        XCTAssertEqual(m.point(MapSpec.center(10)).y, 748 * 1.5 + 40, "10단(748)은 무지개 위 틈만큼")
        XCTAssertEqual(m.point(MapSpec.mixed).y, 760 * 1.5 + 40)
        XCTAssertEqual(m.point(MapSpec.center(9)).y, 822 * 1.5 + 80, "9단(822)은 두 틈만큼")
        XCTAssertEqual(m.point(MapSpec.center(2)).x, 86 * 1.5, "가로는 그대로")
        XCTAssertEqual(m.canvasHeight, 1340 * 1.5 + 80)
    }

    /// 큰 글꼴 틈이 끼어도 길 구간은 섬 중심에서 섬 중심으로 이어지고(끊기지 않음), 점선 시작 자리는 앞 구간 길이만큼 밀린다
    func testRouteSpansConnectIslandCentersWithGaps() throws {
        let map = todayAt(12)
        let viewport = CGSize(width: 390, height: 640), type: CGFloat = 3.1
        let plan = MapPlan(map: map, viewport: viewport, typeScale: type,
                           tagSizes: [.today: CGSize(width: 270, height: 52), .mixed: CGSize(width: 150, height: 52)],
                           cloudChaseSize: nil)
        XCTAssertFalse(plan.scale.gaps.isEmpty, "12단 오늘 · 가장 큰 글꼴은 틈이 끼는 경우")
        let shift = { (p: CGPoint) in CGPoint(x: p.x + plan.frame.originX, y: p.y + plan.frame.originY) }
        XCTAssertEqual(MapRouteSpan.main.count, 18)
        XCTAssertEqual(MapRouteSpan.fork.count, 2)
        for span in MapRouteSpan.all {
            let rect = try XCTUnwrap(plan.routes[span.id])
            let a = shift(plan.scale.point(span.start)), b = shift(plan.scale.point(span.curve.end))
            XCTAssertEqual(rect.minY, min(a.y, b.y), accuracy: 0.0001, "\(span.id)")
            XCTAssertEqual(rect.maxY, max(a.y, b.y), accuracy: 0.0001, "\(span.id)")
            XCTAssertEqual(rect.minX, min(a.x, b.x), accuracy: 0.0001, "\(span.id)")
        }
        for (i, span) in MapRouteSpan.main.enumerated().dropFirst() {
            let hit = plan.islands[MapSpec.tables[i - 1]]!
            let end = plan.routes[MapRouteSpan.main[i - 1].id]!, start = plan.routes[span.id]!
            // 앞 구간 끝과 이 구간 시작이 같은 섬 중심(누르는 영역 가운데)
            XCTAssertTrue([end.minY, end.maxY].contains { abs($0 - hit.midY) < 0.0001 }, "\(span.id)")
            XCTAssertTrue([start.minY, start.maxY].contains { abs($0 - hit.midY) < 0.0001 }, "\(span.id)")
            let before = MapRouteSpan.main[i - 1]
            XCTAssertEqual(span.lengthBefore, before.lengthBefore + MapPathMath.length(from: before.start, before.curve), accuracy: 0.0001)
        }
    }

    // MARK: - 길

    /// 시제품 smooth() 와 같은 곡선 — 첫 구간 조절점, 지나온 길은 큰 길 앞부분과 같은 곡선
    func testPathCurvesMatchPrototypeSmooth() {
        let curves = MapPathMath.smooth(MapPathMath.mainPoints)
        XCTAssertEqual(curves.count, 18, "시작 → 2단 … → 9단 → 10단 … → 19단 한 줄")
        XCTAssertEqual(curves[0].control1.x, 30 + (86 - 30) / 6.0, accuracy: 0.0001)
        XCTAssertEqual(curves[0].control1.y, 1330 + (1272 - 1330) / 6.0, accuracy: 0.0001)
        XCTAssertEqual(curves[0].control2.x, 86 - (214 - 30) / 6.0, accuracy: 0.0001)
        XCTAssertEqual(curves[0].control2.y, 1272 - (1222 - 1330) / 6.0, accuracy: 0.0001)
        XCTAssertEqual(curves[8].end, MapSpec.center(10), "9단 다음은 10단")
        XCTAssertEqual(curves.last?.end, MapSpec.center(19))
        XCTAssertEqual(MapPathMath.trail(to: 7), Array(curves.prefix(6)))
        XCTAssertEqual(MapPathMath.trail(to: 2).map(\.end), [MapSpec.center(2)])
        XCTAssertEqual(MapPathMath.trail(to: 19), curves, "섞어서·19단이면 길 전부")
        XCTAssertEqual(MapPathMath.smooth(MapSpec.mixedFork).first?.end, CGPoint(x: 136, y: 790))
        XCTAssertEqual(MapPathMath.smooth(MapSpec.mixedFork).last?.end, CGPoint(x: 84, y: 770))
    }

    // MARK: - 맨 아래 땅

    /// 땅은 화면 폭 전체(넓은 화면은 캔버스 밖 좌우까지)를 덮고, 내용 아래 끝을 지나 보이는 칸 높이 이상 더 이어진다(되튐에도 땅).
    /// 언덕 모양에서 화면 왼쪽·가운데·오른쪽 끝의 내용 맨 아래 줄은 늘 땅 안이다 — 아래 빈 하늘이 없다
    func testGroundCoversWidthAndRunsPastContentBottom() {
        let map = AdventureMap(state: DebugSeed.state("v1", today: tuesday), today: tuesday)
        let viewports = [CGSize(width: 390, height: 640), CGSize(width: 375, height: 420), CGSize(width: 834, height: 1000),
                         CGSize(width: 1194, height: 700), CGSize(width: 834, height: 2100), CGSize(width: 390, height: 1500)]
        for viewport in viewports {
            for type: CGFloat in [1, 3.1] {
                let s = MapFrame.scale(forWidth: viewport.width)
                let plan = MapPlan(map: map, viewport: viewport, typeScale: type,
                                   tagSizes: [.today: CGSize(width: 96 * type * s, height: 26 * type * s), .mixed: CGSize(width: 62 * type * s, height: 26 * type * s)],
                                   cloudChaseSize: CGSize(width: 152, height: 74))
                let g = plan.ground, f = plan.frame
                let where_ = "viewport \(viewport) type \(type)"
                XCTAssertEqual(g.minX, 0, where_)
                XCTAssertEqual(g.width, viewport.width, accuracy: 0.0001, where_)
                XCTAssertGreaterThanOrEqual(g.maxY, f.contentHeight + viewport.height, "되튐에도 땅 — \(where_)")
                XCTAssertLessThanOrEqual(g.minY, plan.islands[2]!.maxY, "2단 섬은 땅 위 — \(where_)")
                XCTAssertGreaterThan(g.minY, plan.islands[3]!.minY, "땅은 지도 맨 아래 줄만 — \(where_)")
                let hill = WorldHill(drop: MapSpec.groundDrop * s, overhang: MapSpec.groundOverhang * s)
                    .path(in: CGRect(origin: .zero, size: g.size))
                for x in [1, viewport.width / 2, viewport.width - 1] {
                    XCTAssertTrue(hill.contains(CGPoint(x: x, y: f.contentHeight - 1 - g.minY)), "x \(x) 내용 맨 아래 줄이 땅 — \(where_)")
                }
                if !f.needsScroll {
                    XCTAssertEqual(f.contentHeight, viewport.height, accuracy: 0.0001, where_)
                    XCTAssertGreaterThan(f.originY, MapSpec.topInset * s, "남는 높이는 위쪽 하늘(캔버스가 아래로) — \(where_)")
                }
            }
        }
    }

    /// 열기구는 누르지 않는 장식(맨 위 높은 하늘) — 읽기·누르기 자리가 아니고 장식 목록에 있다
    func testBalloonIsDecorationAtTopSky() {
        let balloons = MapSpec.decorations.filter { $0.art == "sky_balloon" }
        XCTAssertEqual(balloons.count, 1)
        XCTAssertLessThan(balloons[0].origin.y, MapSpec.center(19).y, "19단보다 위")
        let map = AdventureMap(state: DebugSeed.state("max", today: tuesday), today: tuesday)
        XCTAssertEqual(map.stops.count, 18 + 2, "섬 18개 + 섞어서 + 먹구름 쫓기")
    }

    // MARK: - "오늘은 여기!" 누르기·시트 흐름 (U16c)

    /// "오늘은 여기!" 를 누르면 오늘의 섬 단추와 같은 시트 — 오늘 2~19단이면 그 단 섬, 오늘이 섞어서면 섞어서 시트
    func testHereTagOpensTodayIsland() {
        for today in 2...19 {
            let map = todayAt(today)
            XCTAssertEqual(map.todayPick, .table(today))
            let router = Router()
            router.openIsland(map.todayPick)
            XCTAssertEqual(router.tab, .map)
            XCTAssertEqual(router.mapSheet, .island(.table(today)))
        }
        var mastered = GameState()
        for table in Problems.minTable...Problems.maxTable {
            mastered.tableMastery[table] = TableMastery(stars: 3, bestAccuracy: 1, bestAvgMs: 2000, plays: 3)
        }
        XCTAssertEqual(AdventureMap(state: mastered, today: tuesday).todayPick, .mixed)
    }

    /// 배우기 → 섬 시트가 다 내려간 뒤 표 시트 → [뒤로] → 표 시트가 다 내려간 뒤 그 단 섬 시트.
    /// 시트는 늘 하나씩(내려가는 동안은 아무것도 안 뜬 상태), 아래로 끌어 닫기는 섬 시트로 돌아가지 않는다
    func testStudyOpensTableSheetAfterIslandSheetCloses() {
        let r = Router()
        r.openIsland(.table(7))
        XCTAssertEqual(r.mapSheet, .island(.table(7)))

        r.openTableStudy(7)
        XCTAssertNil(r.mapSheet, "섬 시트가 먼저 내려간다")
        r.sheetDismissed()
        XCTAssertEqual(r.mapSheet, .table(7), "다 내려간 뒤 표 시트가 올라온다")
        XCTAssertNil(r.islandSheet)

        r.backToIsland()
        XCTAssertNil(r.mapSheet, "표 시트가 먼저 내려간다")
        r.sheetDismissed()
        XCTAssertEqual(r.mapSheet, .island(.table(7)), "다 내려간 뒤 그 단 섬 시트가 다시 올라온다")

        // 아래로 끌어 닫기 — 그냥 닫힘
        r.openTableStudy(7)
        r.sheetDismissed()
        r.closeMapSheet()
        r.sheetDismissed()
        XCTAssertNil(r.mapSheet, "끌어 닫으면 섬 시트로 돌아가지 않는다")

        // [7단 연습] — 표 시트를 닫으면 다음 시트 없이 끝(세션은 지도 탭이 닫힌 뒤 띄운다)
        r.openIsland(.table(7))
        r.openTableStudy(7)
        r.sheetDismissed()
        r.closeMapSheet()
        r.sheetDismissed()
        XCTAssertNil(r.mapSheet)
    }

    /// 홈 말풍선·알림으로 연 섬 시트도 같은 흐름. 표 시트가 떠 있을 때 다른 섬을 열면 표 시트가 내려간 뒤 그 섬,
    /// 알림 이동은 떠 있는 표 시트와 미뤄 둔 다음 시트를 모두 버린다
    func testTableSheetYieldsToOtherIslandAndPushRoute() {
        let r = Router()
        r.tab = .home
        r.openIsland(.table(12))   // 홈 말풍선
        XCTAssertEqual(r.tab, .map)
        r.openTableStudy(12)
        r.sheetDismissed()
        XCTAssertEqual(r.mapSheet, .table(12))

        r.openIsland(.mixed)
        XCTAssertNil(r.mapSheet, "표 시트가 먼저 내려간다 — 시트는 하나씩")
        r.sheetDismissed()
        XCTAssertEqual(r.mapSheet, .island(.mixed))

        r.closeMapSheet()
        r.sheetDismissed()
        r.openIsland(.table(5))
        r.openTableStudy(5)
        r.follow(.home, isPremium: true)
        r.sheetDismissed()
        XCTAssertNil(r.mapSheet, "알림 이동 뒤에는 표 시트를 올리지 않는다")
        XCTAssertEqual(r.tab, .home)
    }

    /// 오늘의 섬 위 틈은 "오늘은 여기!" 가 보이는 것과 겹칠 때만 — 틈을 8pt 줄이면 V1 세로 자리의 어느 가로 옮김(2·s 씩, 구구 가운데를
    /// 덮는 범위)에서도 보이는 것(다른 섬 표시·무지개·"섞어서" 꼬리표·열기구)과 여백까지 겹친다. 다른 섬의 보이지 않는 누르는 영역 때문에
    /// 벌리지 않고(U16c), 옆으로 비켜서 되면 벌리지 않는다(U16d). 기본 글꼴 × 폭 5가지
    func testTodayGapOnlyForVisibleThings() throws {
        let sizes = [CGSize(width: 96, height: 26), CGSize(width: 85, height: 24), CGSize(width: 74, height: 26)]
        for today in 2...19 {
            let map = todayAt(today)
            let island = map.todayIsland!
            let cut = island.center.y - MapSpec.todayGapCutOffset
            for size in sizes {
                for viewport in [360, 375, 390, 411, 834].map({ CGSize(width: $0, height: 640) }) {
                    let s = MapFrame.scale(forWidth: viewport.width)
                    let tagSize = CGSize(width: size.width * s, height: size.height * s)
                    let plan = MapPlan(map: map, viewport: viewport, typeScale: 1,
                                       tagSizes: [.today: tagSize, .mixed: CGSize(width: 62 * s, height: 26 * s)], cloudChaseSize: nil)
                    guard let gap = plan.scale.gaps.first(where: { $0.cut == cut }), let mixedTag = plan.tags[.mixed] else { continue }
                    let where_ = "오늘 \(today)단 \(size) viewport \(viewport) 틈 \(gap.amount)"
                    // 틈을 8pt 줄인 배율 — 그 자리 위 내용("섞어서" 꼬리표 포함)도 8pt 덜 내려간다
                    let less = MapScale(size: s, gaps: plan.scale.gaps.map { $0.cut == cut ? MapGap(cut: cut, amount: $0.amount - 8) : $0 })
                    let p = MapPlacement.hereCandidates(island, tagSize, less, typeScale: 1)[0]
                    let lo = MapSpec.edge * s, hi = (MapSpec.width - MapSpec.edge) * s - tagSize.width
                    let x0 = min(max(p.x, lo), hi)
                    let guguMid = try XCTUnwrap(MapPlacement.gugu(island, less)).midX
                    // V1 x 에서 2·s 씩 양쪽, 구구 가운데를 덮고 캔버스 끝 안인 자리 전부
                    let minX: CGFloat = max(lo, guguMid - tagSize.width) - 0.001
                    let maxX: CGFloat = min(hi, guguMid) + 0.001
                    var xs: [CGFloat] = x0 >= minX && x0 <= maxX ? [x0] : []
                    for k in 1...200 {
                        let d = CGFloat(k) * 2 * s
                        xs += [x0 + d, x0 - d].filter { $0 >= minX && $0 <= maxX }
                    }
                    let mixedMoved = MapSpec.mixed.y + MapSpec.mixedTagTop >= cut
                    let mixedAt = mixedTag.offsetBy(dx: -plan.frame.originX, dy: -plan.frame.originY - (mixedMoved ? 8 : 0))
                    let visible = map.islands.flatMap { MapPlacement.marks($0, less, typeScale: 1) }
                        + [MapPlacement.mixedArt(less), MapPlacement.balloon(less), mixedAt]
                    for x in xs {
                        let tag = CGRect(origin: CGPoint(x: x, y: p.y), size: tagSize)
                        XCTAssertGreaterThanOrEqual(MapPlacement.overlapArea(tag.insetBy(dx: -MapSpec.gap * s, dy: -MapSpec.gap * s), visible),
                                                    MapPlacement.negligibleArea, "8pt 덜 벌려도 x \(x) 에서 보이는 것과 안 겹침 — \(where_)")
                    }
                }
            }
        }
    }

    /// 다른 섬의 누르는 영역 위에 걸쳐도 틈을 만들지 않는다 — 4단 오늘·짧은 꼬리표(hi 74×26)는 5단 누르는 영역에 걸친 V1 자리 그대로(U16b 는 틈 80)
    func testHereTagMayCoverOtherIslandHitArea() throws {
        let map = todayAt(4)
        let plan = MapPlan(map: map, viewport: CGSize(width: 390, height: 640), typeScale: 1,
                           tagSizes: [.today: CGSize(width: 74, height: 26), .mixed: CGSize(width: 62, height: 26)], cloudChaseSize: nil)
        let tag = try XCTUnwrap(plan.tags[.today])
        XCTAssertEqual(plan.scale.gaps, [], "틈 없음")
        XCTAssertTrue(tag.intersects(try XCTUnwrap(plan.islands[5])), "5단 누르는 영역 위 — 꼬리표가 탭을 받는다")
        XCTAssertEqual(tag.maxY + MapSpec.gap, try XCTUnwrap(plan.gugu).minY, accuracy: 0.01, "구구 바로 위")
    }
    /// 가로 비키기 후보 — V1 x 부터 2·s 씩, 같은 크기면 겹친 표시에서 멀어지는 쪽 먼저, 구구 가운데를 덮고 캔버스 끝 안까지만
    func testHereSlidesOrderAndLimits() {
        let size = CGSize(width: 80, height: 24)
        // 오른쪽에 장애물 → 왼쪽(멀어지는 쪽) 먼저
        let right = MapPlacement.hereSlides(from: CGPoint(x: 100, y: 0), size: size, guguMidX: 150, within: 0...390, step: 2,
                                            avoiding: [CGRect(x: 178, y: 0, width: 40, height: 24)], gap: 4)
        XCTAssertEqual(right.prefix(5).map(\.x), [100, 98, 102, 96, 104])
        // 구구 가운데(150)를 덮는 x 범위 = 70...150
        XCTAssertEqual(right.map(\.x).min(), 70)
        XCTAssertEqual(right.map(\.x).max(), 150)
        XCTAssertEqual(right.count, 41)
        XCTAssertTrue(right.allSatisfy { $0.y == 0 }, "세로는 V1 그대로")
        // 왼쪽에 장애물 → 오른쪽 먼저, 캔버스 끝(386 - 80 = 306)에서 멈춘다
        let left = MapPlacement.hereSlides(from: CGPoint(x: 300, y: 0), size: size, guguMidX: 340, within: 4...386, step: 2,
                                           avoiding: [CGRect(x: 280, y: 0, width: 18, height: 24)], gap: 4)
        XCTAssertEqual(left.prefix(3).map(\.x), [300, 302, 298])
        XCTAssertEqual(left.map(\.x).max(), 306)
    }

    /// 휴대폰 기본 글꼴(17e 에서 잰 한국어 꼬리표 85×24)에서는 옆으로 비켜 틈이 거의 없다(U16d) — 오늘 2~19단 모두 16pt 이하.
    /// 캡처 v1(오늘 7단, 8·9단 별 없음)은 틈 0. 이웃이 모두 별 3개면 7단은 왼쪽 9단 별 줄·오른쪽 8단 숫자 원 사이에 끼어 16 이 남는다
    func testHereTagSlidesBeforeGapOnPhones() throws {
        for width in [360.0, 375, 390, 411] {
            let s = MapFrame.scale(forWidth: width)
            let sizes: [MapTagRole: CGSize] = [.today: CGSize(width: 85 * s, height: 24 * s), .mixed: CGSize(width: 56 * s, height: 24 * s)]
            for today in 2...19 {
                let map = todayAt(today)
                let plan = MapPlan(map: map, viewport: CGSize(width: width, height: 640), typeScale: 1, tagSizes: sizes, cloudChaseSize: nil)
                XCTAssertLessThanOrEqual(plan.scale.totalGap, 16, "오늘 \(today)단 폭 \(width)")
            }
            let v1 = AdventureMap(state: DebugSeed.state("v1", today: tuesday), today: tuesday)
            let plan = MapPlan(map: v1, viewport: CGSize(width: width, height: 640), typeScale: 1, tagSizes: sizes, cloudChaseSize: nil)
            XCTAssertEqual(plan.scale.gaps, [], "캡처 v1 7단 폭 \(width) — 틈 없이 옆으로 비킨다")
            let tag = try XCTUnwrap(plan.tags[.today]), gugu = try XCTUnwrap(plan.gugu)
            XCTAssertTrue(tag.minX <= gugu.midX && gugu.midX <= tag.maxX, "구구 위")
        }
    }
}
#endif
