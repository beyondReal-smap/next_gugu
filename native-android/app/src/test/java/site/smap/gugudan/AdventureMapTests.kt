package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.GameState
import site.smap.gugudan.core.Hints
import site.smap.gugudan.core.TableMastery
import site.smap.gugudan.core.TodayIsland
import site.smap.gugudan.features.map.AdventureMapLayout
import site.smap.gugudan.features.map.AdventureMapPlan
import site.smap.gugudan.features.map.AdventureMapSpec
import site.smap.gugudan.features.map.AdventureMapState
import site.smap.gugudan.features.map.MapA11yItem
import site.smap.gugudan.features.map.MapDecoKind
import site.smap.gugudan.features.map.MapGap
import site.smap.gugudan.features.map.MapPoint
import site.smap.gugudan.features.map.MapRect
import site.smap.gugudan.features.map.MapSize
import site.smap.gugudan.features.map.chooseNonOverlappingRect
import site.smap.gugudan.features.map.hereTagShiftCandidates
import site.smap.gugudan.features.map.placeCloudChaseRect
import site.smap.gugudan.store.DebugSeed
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * U12 지도 탭 2단계(V1 섬 지도) 순수 모델 단위 테스트 (spec-u12-map.md 6절).
 * 좌표·배율·가운데 정렬·스크롤 판정, 섬 상태(오늘·안개·별·먹구름·지나온 길), 화면 읽기 순서, 꼬리표 겹침 회피를 검증한다.
 */
class AdventureMapTests {

    private val today = "2026-11-24"

    private fun assertNear(expected: Float, actual: Float, tol: Float = 0.05f, msg: String = "") {
        assertTrue(abs(expected - actual) <= tol, "$msg expected=$expected actual=$actual")
    }

    // MARK: 좌표 · 배율 · 스크롤 계산

    /** 폰 폭(390·402·375)에서는 화면 폭/390 배율, 태블릿(800·1280)은 상한 1.5 + 가로 가운데, 지도(1340·s)보다 짧으면 스크롤 */
    @Test fun layoutScaleCenteringAndScrollAcrossScreenSizes() {
        // 1. V1 기준 390 폭: 지도 높이 1340 이라 보통 폰 높이(700dp)에서는 세로 스크롤
        val ref = AdventureMapLayout.compute(viewportWidthDp = 390f, viewportHeightDp = 700f)
        assertNear(1.0f, ref.scale)
        assertNear(390f, ref.canvasWidthDp)
        assertNear(1340f, ref.canvasHeightDp)
        assertNear(0f, ref.originX)
        assertTrue(ref.needsScroll)
        assertNear(AdventureMapSpec.TOP_INSET_DESIGN, ref.originY)
        assertNear(14f + 1340f + 4f, ref.contentHeightDp)

        // 2. 402 폭 (최신 폰) · 375 폭 (소형 폰 SE)
        val phone402 = AdventureMapLayout.compute(viewportWidthDp = 402f, viewportHeightDp = 720f)
        assertNear(402f / 390f, phone402.scale)
        assertNear(0f, phone402.originX)
        assertTrue(phone402.needsScroll)

        val se375 = AdventureMapLayout.compute(viewportWidthDp = 375f, viewportHeightDp = 500f)
        assertNear(375f / 390f, se375.scale)
        assertNear(0f, se375.originX)
        assertTrue(se375.needsScroll, "높이 500dp 에서는 1340*s 보다 작아 세로 스크롤")
        assertTrue(se375.contentHeightDp > 500f)

        // 3. 세로 태블릿(800×1060dp) → 배율 상한 1.5, 캔버스 폭 585dp 가로 가운데(originX = 107.5dp), 높이 2010dp 라 스크롤
        val tabletPortrait = AdventureMapLayout.compute(viewportWidthDp = 800f, viewportHeightDp = 1060f)
        assertNear(1.5f, tabletPortrait.scale)
        assertNear(585f, tabletPortrait.canvasWidthDp)
        assertNear(2010f, tabletPortrait.canvasHeightDp)
        assertNear(107.5f, tabletPortrait.originX)
        assertTrue(tabletPortrait.needsScroll)

        // 4. 가로 태블릿(1280×600dp) → 배율 상한 1.5, 가로 가운데(originX = 347.5dp), 세로 스크롤
        val tabletLandscape = AdventureMapLayout.compute(viewportWidthDp = 1280f, viewportHeightDp = 600f)
        assertNear(1.5f, tabletLandscape.scale)
        assertNear(347.5f, tabletLandscape.originX)
        assertTrue(tabletLandscape.needsScroll)
        assertTrue(tabletLandscape.contentHeightDp > 2010f)
    }

    /** 보이는 칸이 지도보다 크면 세로 가운데가 아니라 아래(땅)에 붙이고 남는 높이는 위쪽 하늘로 간다(U16 2절) */
    @Test fun tallViewportAnchorsMapToBottomGround() {
        for ((w, h) in listOf(390f to 1500f, 800f to 2300f)) {
            val layout = AdventureMapLayout.compute(viewportWidthDp = w, viewportHeightDp = h)
            assertFalse(layout.needsScroll, "$w×$h 는 스크롤 없음")
            assertNear(h, layout.contentHeightDp)
            val canvasBottom = layout.originY + layout.canvasHeightDp
            assertNear(h - AdventureMapSpec.BOTTOM_INSET_DESIGN * layout.scale, canvasBottom, tol = 0.01f, msg = "$w×$h 캔버스 바닥이 콘텐츠 바닥에 붙음")
            assertTrue(layout.originY > AdventureMapSpec.TOP_INSET_DESIGN * layout.scale, "남는 높이는 위쪽 하늘")
            // 땅(언덕 꼭대기~양 끝)은 콘텐츠 안, 길 시작점은 땅 위
            val groundTop = layout.toScreen(0f, AdventureMapSpec.GROUND_TOP_DESIGN).y
            val groundEdge = layout.toScreen(0f, AdventureMapSpec.GROUND_TOP_DESIGN + AdventureMapSpec.GROUND_EDGE_DROP_DESIGN).y
            assertTrue(groundEdge < layout.contentHeightDp, "언덕 양 끝이 콘텐츠 바닥보다 위 — 아래 모서리에 하늘이 안 보임")
            assertTrue(layout.toScreen(AdventureMapSpec.PATH_START).y > groundTop, "길 시작은 땅 위")
        }
    }

    /** 틈(MapGap): 자른 자리 아래(설계 y ≥ cut)만 그만큼 내려가고 콘텐츠 높이도 그만큼 늘어난다 */
    @Test fun mapGapShiftsOnlyContentBelowCut() {
        val plain = AdventureMapLayout.compute(viewportWidthDp = 390f, viewportHeightDp = 700f)
        val gapped = AdventureMapLayout.compute(
            viewportWidthDp = 390f,
            viewportHeightDp = 700f,
            gaps = listOf(MapGap(cutDesignY = 716f, gapDp = 40f), MapGap(cutDesignY = 790f, gapDp = 40f)),
        )
        assertNear(plain.contentHeightDp + 80f, gapped.contentHeightDp)
        for (table in listOf(11, 12, 19)) {
            assertNear(plain.toScreen(AdventureMapSpec.islandPosition(table)).y, gapped.toScreen(AdventureMapSpec.islandPosition(table)).y, msg = "${table}단은 그대로")
        }
        assertNear(plain.toScreen(AdventureMapSpec.RAINBOW_POS).y + 40f, gapped.toScreen(AdventureMapSpec.RAINBOW_POS).y, msg = "무지개는 한 틈만큼")
        assertNear(plain.toScreen(AdventureMapSpec.islandPosition(10)).y + 40f, gapped.toScreen(AdventureMapSpec.islandPosition(10)).y)
        for (table in listOf(2, 9)) {
            assertNear(plain.toScreen(AdventureMapSpec.islandPosition(table)).y + 80f, gapped.toScreen(AdventureMapSpec.islandPosition(table)).y, msg = "${table}단은 두 틈만큼")
        }
    }

    /** 처음 열 때 맨 아래(2단)가 기본이고, 오늘의 섬(2~19)·섞어서가 그 화면 밖이면 그 자리가 보이게 스크롤한다 */
    @Test fun initialScrollStartsAtBottomOrMovesToOffscreenTodayIsland() {
        for ((w, h) in listOf(360f to 460f, 360f to 600f, 412f to 760f, 800f to 1060f)) {
            val layout = AdventureMapLayout.compute(viewportWidthDp = w, viewportHeightDp = h)
            assertTrue(layout.needsScroll)
            val maxScroll = layout.contentHeightDp - layout.viewportHeightDp

            // 2단이 오늘의 섬이면 맨 아래(maxScroll) 그대로
            assertNear(maxScroll, layout.initialScrollDp(TodayIsland.Table(2, TodayIsland.Reason.NEXT)), msg = "$w×$h")
            // 2~19단 어디든 오늘의 섬이 보이는 영역 안에 들어온다
            for (table in 2..19) {
                val scroll = layout.initialScrollDp(TodayIsland.Table(table, TodayIsland.Reason.WEAK))
                val y = layout.toScreen(AdventureMapSpec.islandPosition(table)).y
                assertTrue(y in scroll..(scroll + layout.viewportHeightDp), "$w×$h ${table}단이 보여야 함: y=$y scroll=$scroll")
            }
            // 10~19단은 맨 아래 화면 밖이라 그 섬이 가운데쯤 오도록 위로 스크롤
            val scroll19 = layout.initialScrollDp(TodayIsland.Table(19, TodayIsland.Reason.WEAK))
            assertTrue(scroll19 < maxScroll, "$w×$h 19단은 위로 스크롤")
            val y19 = layout.toScreen(AdventureMapSpec.islandPosition(19)).y - scroll19
            assertTrue(y19 > 0f && y19 < layout.viewportHeightDp * 0.6f, "$w×$h 19단이 화면 위·가운데쯤: $y19")
            // 섞어서는 무지개가 보이게
            val scrollMixed = layout.initialScrollDp(TodayIsland.Mixed)
            val yMixed = layout.toScreen(AdventureMapSpec.RAINBOW_POS).y
            assertTrue(yMixed in scrollMixed..(scrollMixed + layout.viewportHeightDp), "$w×$h 무지개가 보여야 함")
        }
    }

    /** 명세(U16 1절) 고정 좌표 · Catmull-Rom smooth 곡선 구간 수와 끝점 · 장식 */
    @Test fun specCoordinatesAndCatmullRomCurveMatchU16() {
        val expected = mapOf(
            2 to MapPoint(86f, 1272f), 3 to MapPoint(214f, 1222f), 4 to MapPoint(312f, 1150f),
            5 to MapPoint(196f, 1086f), 6 to MapPoint(84f, 1024f), 7 to MapPoint(188f, 952f),
            8 to MapPoint(306f, 888f), 9 to MapPoint(196f, 822f),
            10 to MapPoint(306f, 748f), 11 to MapPoint(194f, 684f), 12 to MapPoint(84f, 620f),
            13 to MapPoint(190f, 556f), 14 to MapPoint(306f, 492f), 15 to MapPoint(200f, 426f),
            16 to MapPoint(86f, 362f), 17 to MapPoint(190f, 296f), 18 to MapPoint(306f, 232f),
            19 to MapPoint(196f, 166f),
        )
        for ((table, point) in expected) assertEquals(point, AdventureMapSpec.islandPosition(table), "${table}단")
        assertEquals(MapPoint(30f, 1330f), AdventureMapSpec.PATH_START)
        assertEquals(MapPoint(76f, 760f), AdventureMapSpec.RAINBOW_POS)
        assertEquals(1340f, AdventureMapSpec.DESIGN_HEIGHT)
        assertEquals(MapPoint(196f, 822f), AdventureMapSpec.FORK_MIXED_POINTS.first(), "무지개 갈림길은 9단에서")

        val segs = AdventureMapSpec.catmullRomSegments(AdventureMapSpec.MAIN_PATH_POINTS)
        assertEquals(18, segs.size, "시작점 + 18개 섬 = 18개 3차 베지어 구간")
        assertEquals(MapPoint(86f, 1272f), segs.first().end)
        assertEquals(MapPoint(196f, 822f), segs[7].end, "9단 다음 길이 10단으로 이어짐")
        assertEquals(MapPoint(306f, 748f), segs[8].end)
        assertEquals(MapPoint(196f, 166f), segs.last().end)
        // 첫 구간 cp1 = b + (c - a)/6, a=b=(30,1330), c=(86,1272) → (30 + 56/6, 1330 - 58/6)
        assertNear(30f + 56f / 6f, segs.first().cp1.x, tol = 0.01f)
        assertNear(1330f - 58f / 6f, segs.first().cp1.y, tol = 0.01f)

        // 열기구는 맨 위 높은 하늘의 장식(중심 318,96 · 폭 50) — 누르는 영역 없음
        val balloon = AdventureMapSpec.DECORATIONS.single { it.kind == MapDecoKind.BALLOON }
        assertNear(318f, balloon.x + balloon.width / 2f)
        assertNear(50f, balloon.width)
        assertTrue(balloon.y < 100f)
        // 장식은 캔버스 위쪽 하늘 구간(y 0~800)에도 놓인다
        assertTrue(AdventureMapSpec.DECORATIONS.count { it.y < 800f } >= 6)

        // 숫자 원 큰 글꼴 상한(1.5배)
        assertNear(1.0f, AdventureMapSpec.cappedNumberFontScale(1.0f))
        assertNear(1.3f, AdventureMapSpec.cappedNumberFontScale(1.3f))
        assertNear(1.5f, AdventureMapSpec.cappedNumberFontScale(2.0f))
    }

    // MARK: 섬 상태 모델 (빈 상태 · seed v1 · seed max · 전원 마스터)

    /** 첫 실행 빈 상태: 2단만 오늘의 섬(안개 아님·깃발 있음), 3~19단 전부 안개, 별 0/54, 먹구름 없음, 지나온 길 2단까지 */
    @Test fun emptyStateShowsTable2TodayAndTables3To19InFog() {
        val map = AdventureMapState.from(DebugSeed.state("empty", today), today)
        assertEquals(TodayIsland.Table(2, TodayIsland.Reason.NEXT), map.today)
        assertFalse(map.mixedToday)
        assertEquals((2..19).toList(), map.islands.map { it.table }, "지도 섬은 2~19단 18개")
        assertEquals(0, map.earnedStars)
        assertEquals(54, map.totalStars)
        assertEquals(0, map.wrongCount)
        assertEquals(2, map.traveledEndTable)
        assertEquals(2, map.traveledPoints.size, "시작점 → 2단")

        val byTable = map.islands.associateBy { it.table }
        assertTrue(byTable.getValue(2).isToday)
        assertTrue(byTable.getValue(2).hasFlag)
        assertFalse(byTable.getValue(2).isFog)
        assertFalse(byTable.getValue(2).showStars)
        for (t in 3..19) {
            val n = byTable.getValue(t)
            assertFalse(n.isToday, "$t 단은 오늘의 섬이 아님")
            assertFalse(n.hasFlag, "깃발은 2단에만")
            assertTrue(n.isFog, "빈 상태 $t 단은 안개")
            assertFalse(n.showStars)
            assertFalse(n.hasCloud)
        }
    }

    /** seed v1: 2(3★)·3(2★)·4(1★) 별 줄, 7단 오늘의 섬(약한 단), 7·8단 먹구름, 9~19단 안개, 지나온 길 7단까지 */
    @Test fun seedV1MatchesStarsCloudsFogAndTraveledPath() {
        val map = AdventureMapState.from(DebugSeed.state("v1", today), today)
        assertEquals(6, map.earnedStars)
        assertEquals(54, map.totalStars)
        assertEquals(11, map.wrongCount)
        assertEquals(TodayIsland.Table(7, TodayIsland.Reason.WEAK), map.today)
        assertEquals(7, map.traveledEndTable)
        assertEquals(7, map.traveledPoints.size, "시작점 + 2..7단 = 7점")

        val byTable = map.islands.associateBy { it.table }
        assertEquals(listOf(3, 2, 1, 0, 0, 0, 0, 0), (2..9).map { byTable.getValue(it).stars })
        assertEquals(listOf(true, true, true, false, false, false, false, false), (2..9).map { byTable.getValue(it).showStars })
        assertEquals(setOf(7, 8), map.islands.filter { it.hasCloud }.map { it.table }.toSet())
        assertEquals((9..19).toList(), map.islands.filter { it.isFog }.map { it.table })
        assertTrue(byTable.getValue(7).isToday)
    }

    /** seed max(19단 약함): 19단이 지도 위 오늘의 섬이고 지나온 길은 19단까지. 모든 단 별 3개(섞어서)면 19단까지 전부 */
    @Test fun seedMaxTodayIs19AndAllMasteredTravelPathThroughTable19() {
        val maxMap = AdventureMapState.from(DebugSeed.state("max", today), today)
        assertEquals(TodayIsland.Table(19, TodayIsland.Reason.WEAK), maxMap.today, "seed max 의 오늘의 섬은 19단")
        assertTrue(maxMap.islands.single { it.isToday }.table == 19, "19단 섬이 지도 위 오늘의 섬")
        assertFalse(maxMap.mixedToday)
        assertEquals(19, maxMap.traveledEndTable)
        assertEquals(19, maxMap.traveledPoints.size, "시작점 + 2..19단 = 19점")
        assertEquals(maxMap.islands.sumOf { it.stars }, maxMap.earnedStars)
        assertEquals(54, maxMap.totalStars)
        assertTrue(maxMap.wrongCount > 0)

        // 모든 단 별 3개 → 오늘의 섬 = 섞어서, 지나온 길 19단까지 전부, 별 54/54
        val allMastered = GameState(
            tableMastery = Hints.ROADMAP_TABLES.associateWith {
                TableMastery(stars = 3, bestAccuracy = 1.0, bestAvgMs = 1800, plays = 3)
            },
        )
        val mixedMap = AdventureMapState.from(allMastered, today)
        assertEquals(TodayIsland.Mixed, mixedMap.today)
        assertTrue(mixedMap.mixedToday)
        assertEquals(19, mixedMap.traveledEndTable)
        assertEquals(19, mixedMap.traveledPoints.size, "시작점 + 2..19단 = 19점")
        assertEquals(54, mixedMap.earnedStars)
        assertTrue(mixedMap.islands.none { it.isFog })
        assertTrue(mixedMap.islands.none { it.isToday })
    }

    // MARK: 화면 읽기 순서 · 겹침 회피

    /** 화면 읽기 순서: 2→19단 섬 → 섞어서 → 먹구름 쫓기(있을 때만). 열기구(장식)는 읽지 않는다 */
    @Test fun a11yOrderIsStrictly2To19ThenMixedThenCloudChase() {
        val withClouds = AdventureMapState.from(DebugSeed.state("v1", today), today)
        assertEquals(
            (2..19).map { MapA11yItem.Land(it) } + listOf(MapA11yItem.Mixed, MapA11yItem.CloudChase(11)),
            withClouds.a11yOrder,
        )

        val noClouds = AdventureMapState.from(DebugSeed.state("empty", today), today)
        assertEquals(19, noClouds.a11yOrder.size)
        assertEquals(MapA11yItem.Mixed, noClouds.a11yOrder.last())
    }

    /** 꼬리표 자리 선택과 지도 캔버스 안 먹구름 쫓기 단추 자리(V1 558+720 기본 · 큰 글꼴 시 섬 아래로 이동) */
    @Test fun tagPlacementAvoidsObstaclesAndCloudChaseMovesClearOfIslands() {
        val bounds = MapRect(8f, 4f, 382f, 640f)
        val obstacle = MapRect(170f, 120f, 260f, 170f)
        val picked = chooseNonOverlappingRect(
            candidates = listOf(
                MapPoint(180f, 130f), // 장애물과 겹침
                MapPoint(180f, 210f), // 빈 공간
            ),
            width = 110f,
            height = 30f,
            obstacles = listOf(obstacle),
            bounds = bounds,
        )
        assertEquals(0f, picked.overlapArea(obstacle))
        assertNear(210f, picked.top)
        assertTrue(picked.left >= bounds.left && picked.right <= bounds.right)

        // 먹구름 쫓기 단추 V1 자리(right:12, top:1278): 2·3·4단 섬과 안 겹치면 기본 자리 유지
        assertNear(12f, AdventureMapSpec.CLOUD_CHASE_RIGHT_INSET_DESIGN)
        assertNear(1278f, AdventureMapSpec.CLOUD_CHASE_TOP_DESIGN)
        val island2 = MapRect(40f, 1247f, 132f, 1317f)
        val island3 = MapRect(168f, 1197f, 260f, 1267f)
        val island4 = MapRect(266f, 1125f, 358f, 1195f)
        val obstacles = listOf(island2, island3, island4).map { it.expanded(6f) }

        val normalBtn = placeCloudChaseRect(
            width = 155f,
            height = 68f,
            preferredRight = 378f,
            preferredTop = 1278f,
            island3Bottom = island3.bottom,
            lowestIslandBottom = island2.bottom,
            obstacles = obstacles,
            horizontalMin = 12f,
            horizontalMax = 378f,
            gap = 8f,
        )
        assertNear(1278f, normalBtn.top)
        assertNear(378f, normalBtn.right)
        assertTrue(obstacles.all { normalBtn.overlapArea(it) == 0f })

        // 큰 글꼴(폭 320, 높이 96): V1 자리에서는 2단과 겹치므로 모든 섬 아래(lowestIslandBottom + gap)로 이동
        val largeBtn = placeCloudChaseRect(
            width = 320f,
            height = 96f,
            preferredRight = 378f,
            preferredTop = 1278f,
            island3Bottom = island3.bottom,
            lowestIslandBottom = island2.bottom,
            obstacles = obstacles,
            horizontalMin = 12f,
            horizontalMax = 378f,
            gap = 8f,
        )
        assertTrue(largeBtn.top >= island2.bottom + 8f, "큰 글꼴 단추는 2단 아래로 내려가야 함: $largeBtn")
        assertTrue(obstacles.all { largeBtn.overlapArea(it) == 0f }, "어떤 섬과도 겹치면 안 됨: $largeBtn")
    }

    /** 2단 출발 깃발(오른쪽)·오른쪽 끝 섬(4·8단) 구구 왼쪽 배치 및 먹구름 딱지 겹침 방지 */
    @Test fun guguAndCloudSidesAvoidFlagAndScreenEdges() {
        assertTrue(AdventureMapSpec.guguOnLeft(2), "2단은 오른쪽 출발 깃발을 가리지 않게 구구가 왼쪽")
        assertTrue(AdventureMapSpec.guguOnLeft(4), "4단은 오른쪽 끝이라 구구가 왼쪽")
        assertTrue(AdventureMapSpec.guguOnLeft(8), "8단은 오른쪽 끝이라 구구가 왼쪽")
        for (t in listOf(10, 14, 18)) assertTrue(AdventureMapSpec.guguOnLeft(t), "${t}단은 오른쪽 끝이라 구구가 왼쪽")
        for (t in listOf(11, 13, 15, 17, 19)) assertFalse(AdventureMapSpec.guguOnLeft(t), "${t}단은 가운데라 구구가 오른쪽")
        assertFalse(AdventureMapSpec.guguOnLeft(7), "7단은 가운데라 구구가 오른쪽")

        val v1 = AdventureMapState.from(DebugSeed.state("v1", today), today)
        val byTable = v1.islands.associateBy { it.table }
        assertEquals(AdventureMapSpec.Side.LEFT, AdventureMapSpec.cloudSide(byTable.getValue(7)))
        assertEquals(AdventureMapSpec.Side.RIGHT, AdventureMapSpec.cloudSide(byTable.getValue(8)))
        assertEquals(null, AdventureMapSpec.cloudSide(byTable.getValue(5)))

        // 2단이 오늘의 섬이면서 깃발(오른쪽) + 구구(왼쪽) + 먹구름 모두 있을 때는 위쪽
        val crowded2 = byTable.getValue(2).copy(isToday = true, hasCloud = true)
        assertEquals(AdventureMapSpec.Side.TOP, AdventureMapSpec.cloudSide(crowded2))
    }


    // MARK: 지도 배치 계산 도우미 (전체 겹침 검사 · U16b V1 꼬리표 검사가 같이 쓴다)

    /** 언어별 대표 꼬리표·무지개·먹구름 단추 크기 (dp) — 짧은 hi("आज यहाँ!")부터 긴 id("Hari ini di sini!")·2줄 2.0x까지 */
    private data class LocaleFontPreset(
        val label: String,
        val fontScale: Float,
        val hereTag: MapSize,
        val mixedW: Float,
        val portalH: Float,
        val cloudChase: MapSize,
    )

    private val presets = listOf(
        LocaleFontPreset("hi_1.0", 1.0f, MapSize(74f, 26f), 96f, 92f, MapSize(172f, 74f)),
        LocaleFontPreset("ko_1.0", 1.0f, MapSize(86f, 26f), 96f, 92f, MapSize(152f, 74f)),
        LocaleFontPreset("vi_1.0", 1.0f, MapSize(112f, 26f), 108f, 92f, MapSize(166f, 74f)),
        LocaleFontPreset("id_1.0", 1.0f, MapSize(114f, 26f), 108f, 92f, MapSize(180f, 74f)),
        LocaleFontPreset("ja_1.0", 1.0f, MapSize(112f, 26f), 102f, 92f, MapSize(218f, 74f)),
        LocaleFontPreset("hi_1.3", 1.3f, MapSize(102f, 32f), 116f, 102f, MapSize(210f, 84f)),
        LocaleFontPreset("vi_1.3", 1.3f, MapSize(148f, 32f), 132f, 102f, MapSize(206f, 84f)),
        LocaleFontPreset("id_1.3", 1.3f, MapSize(152f, 32f), 132f, 102f, MapSize(224f, 84f)),
        LocaleFontPreset("hi_2.0", 2.0f, MapSize(154f, 44f), 144f, 122f, MapSize(288f, 106f)),
        LocaleFontPreset("ko_2.0", 2.0f, MapSize(162f, 44f), 132f, 122f, MapSize(244f, 100f)),
        LocaleFontPreset("vi_2.0", 2.0f, MapSize(198f, 46f), 152f, 124f, MapSize(268f, 100f)),
        LocaleFontPreset("id_2.0_wrap", 2.0f, MapSize(202f, 76f), 156f, 132f, MapSize(296f, 114f)),
        LocaleFontPreset("ja_2.0_wrap", 2.0f, MapSize(204f, 78f), 148f, 130f, MapSize(310f, 118f)),
    )

    /** max 시드를 바탕으로 오늘의 섬만 [table] 로 바꾼 상태(먹구름 딱지 포함) */
    private fun stateWithToday(table: Int): AdventureMapState {
        val base = AdventureMapState.from(DebugSeed.state("max", today), today)
        return base.copy(
            today = TodayIsland.Table(table, TodayIsland.Reason.WEAK),
            islands = base.islands.map { it.copy(isToday = it.table == table) },
        )
    }

    /** 화면(MapScreen)이 재는 크기를 언어·글꼴 대표값으로 흉내 내 배치표를 계산한다 */
    private fun planFor(mapState: AdventureMapState, preset: LocaleFontPreset, vp: MapSize, hasHat: Boolean): AdventureMapPlan {
        val numScale = AdventureMapSpec.cappedNumberFontScale(preset.fontScale)
        val s = (vp.width / AdventureMapSpec.DESIGN_WIDTH).coerceAtMost(AdventureMapSpec.MAX_SCALE)
        val islandSizes = mapState.islands.associate { node ->
            val circleD = (if (node.isToday) AdventureMapSpec.NUMBER_CIRCLE_TODAY_DP else AdventureMapSpec.NUMBER_CIRCLE_BASE_DP) * s * numScale
            val hitW = circleD.coerceIn(AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s, AdventureMapSpec.MAX_HIT_WIDTH_DESIGN * s)
            val hitH = (circleD + if (node.showStars) 24f * s else 0f)
                .coerceIn(AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s, AdventureMapSpec.MAX_HIT_HEIGHT_DESIGN * s)
            node.table to MapSize(hitW, hitH)
        }
        val tagW = preset.hereTag.width.coerceAtMost(minOf(vp.width - 16f, 220f * s))
        val portalMaxW = (vp.width / 2f - 16f).coerceAtLeast(AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s)
        val mixedW = preset.mixedW.coerceAtMost(portalMaxW)
        val chaseSize = if (mapState.wrongCount > 0) {
            MapSize(preset.cloudChase.width.coerceAtMost(vp.width - 24f), preset.cloudChase.height)
        } else {
            null
        }
        return AdventureMapPlan.compute(
            state = mapState,
            viewportWidthDp = vp.width,
            viewportHeightDp = vp.height,
            islandButtonSizes = islandSizes,
            mixedSize = MapSize(mixedW, preset.portalH * s.coerceAtMost(1.25f)),
            hereTagSize = MapSize(tagW, preset.hereTag.height),
            cloudChaseSize = chaseSize,
            numberFontScale = numScale,
            hasHat = hasHat,
        )
    }


    /**
     * U16b(대표님 11-27 "오늘은 여기! 꼬리표도 구구 바로 위로"): 오늘 2~19단 × 모든 언어·글꼴 × 화면 폭 × 모자 유무에서
     * "오늘은 여기!" 는 늘 V1 자리(구구 쪽 위 — 아래 끝이 구구 위 끝(모자 포함)과 4·s 간격, 가로는 섬 중심 ± 8·s)에 놓이고
     * 보이는 표시(숫자 원·별 줄·먹구름 딱지·깃발)·무지개·열기구와 겹침 0. 그 자리를 만들려고 끼운 틈은 오늘의 섬 바로 위(섬 y−32) 한 곳이다.
     * U16c: 꼬리표가 섬 단추보다 위 층에서 탭을 받으므로 다른 섬 누르는 영역의 빈 여백은 장애물이 아니다.
     * U16d: 세로는 V1 그대로, 가로만 2·s 단위로 옮길 수 있다(가로 구간 ∋ 구구 가운데, 캔버스 좌우 끝 안). 옮김 최대값도 찍는다.
     * 틈이 생긴 조합은 표로 찍는다(보고용 — 테스트 결과 XML 의 system-out).
     */
    @Test fun hereTagAlwaysSitsRightAboveGuguAtV1AcrossTodayTablesFontsAndWidths() {
        val viewports = listOf(
            "w360" to MapSize(360f, 640f),
            "w375" to MapSize(375f, 667f),
            "w390" to MapSize(390f, 640f),
            "w411" to MapSize(411f, 760f),
            "w412" to MapSize(412f, 700f),
            "w800" to MapSize(800f, 1060f),
            "w834" to MapSize(834f, 1112f),
            "w800_tall" to MapSize(800f, 2300f),
            "w1280_land" to MapSize(1280f, 600f),
        )
        val eps = AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA
        val failures = mutableListOf<String>()
        var maxShift = 0f
        val table = StringBuilder("U16B_TABLE today|preset|vp|hat|todayGapDp|mixedGapDp|tagLeft|tagTop|tagBottom|guguTop|clampedX|shiftDp\n")
        for (t in 2..19) {
            val state = stateWithToday(t)
            val pos = AdventureMapSpec.islandPosition(t)
            val cut = pos.y - AdventureMapPlan.TODAY_GAP_CUT_OFFSET_DESIGN
            for (preset in presets) for ((vpName, vp) in viewports) for (hasHat in listOf(false, true)) {
                val plan = planFor(state, preset, vp, hasHat)
                val ctx = "today=$t preset=${preset.label} vp=$vpName hat=$hasHat gaps=${plan.layout.gaps}"
                val layout = plan.layout
                val sc = layout.scale
                val c = layout.toScreen(pos)
                val gugu = plan.guguRect
                if (gugu == null) {
                    failures += "$ctx 구구 없음"
                    continue
                }
                val tag = plan.hereTagRect
                val onLeft = AdventureMapSpec.guguOnLeft(t)
                // V1 자리를 명세 숫자로 따로 계산한다(구현의 hereTagV1TopLeft 를 쓰지 않는다)
                val expectedBottom = c.y - 64f * sc - (if (hasHat) 14f * sc else 0f) - 4f * sc
                val rawLeft = if (onLeft) c.x - 8f * sc - tag.width else c.x + 8f * sc
                val minX = maxOf(8f, layout.originX + 4f * sc)
                val maxX = minOf(layout.viewportWidthDp - 8f, layout.originX + layout.canvasWidthDp - 4f * sc)
                val expectedLeft = rawLeft.coerceIn(minX, (maxX - tag.width).coerceAtLeast(minX))
                // U16d: 가로는 V1(캔버스 안으로 민 자리)에서 2·s 단위로만 옮긴다
                val shift = tag.left - expectedLeft
                val todayGap = layout.gaps.filter { it.cutDesignY == cut }.sumOf { it.gapDp.toDouble() }.toFloat()
                val mixedGap = layout.gaps.filter { it.cutDesignY != cut }.maxOfOrNull { it.gapDp } ?: 0f
                table.append(
                    "U16B_TABLE $t|${preset.label}|$vpName|$hasHat|${"%.0f".format(todayGap)}|${"%.0f".format(mixedGap)}|" +
                        "${"%.1f".format(tag.left)}|${"%.1f".format(tag.top)}|${"%.1f".format(tag.bottom)}|${"%.1f".format(gugu.top)}|" +
                        "${abs(rawLeft - expectedLeft) > 0.01f}|${"%.1f".format(shift)}\n",
                )

                if (!plan.hereAtV1) failures += "$ctx V1 자리로 못 감 tag=$tag"
                if (abs(tag.bottom - expectedBottom) > 0.01f) failures += "$ctx 아래 끝 ${tag.bottom} ≠ V1 $expectedBottom"
                val steps = shift / (2f * sc)
                if (abs(steps - Math.round(steps)) > 0.01f) failures += "$ctx 가로 옮김 $shift 이 2·s 단위가 아님"
                if (abs(plan.hereShiftDp - shift) > 0.01f) failures += "$ctx 배치 옮김 ${plan.hereShiftDp} ≠ $shift"
                if (tag.left < minX - 0.01f || tag.right > maxX + 0.01f) failures += "$ctx 캔버스 좌우 끝 밖 $tag"
                maxShift = maxOf(maxShift, abs(shift))
                if (abs(gugu.top - (c.y - 64f * sc)) > 0.01f) failures += "$ctx 구구 위 끝 ${gugu.top} ≠ 중심−64"
                // 구구 위 끝(모자 포함)과 간격 4·s
                val headTop = gugu.top - (if (hasHat) 14f * sc else 0f)
                if (abs(headTop - tag.bottom - 4f * sc) > 0.01f) failures += "$ctx 구구와 간격 ${headTop - tag.bottom} ≠ 4·s"
                // 구구 바로 위 — 꼬리표 가로 구간이 구구 그림 가로 가운데를 포함한다(U16d)
                if (tag.left > gugu.centerX + 0.01f || tag.right < gugu.centerX - 0.01f) failures += "$ctx 구구 가운데를 벗어남 $tag"
                // 겹침 0 — 보이는 표시(숫자 원·별 줄)·먹구름 딱지·깃발·무지개·열기구
                val obstacles = buildList {
                    plan.islandMarkRects.values.forEach { addAll(it) }
                    addAll(plan.cloudRects.values)
                    plan.flagRect?.let { add(it) }
                    add(plan.mixedRect)
                    add(AdventureMapSpec.balloonRect(layout))
                }
                val overlap = obstacles.sumOf { tag.overlapArea(it).toDouble() }.toFloat()
                if (overlap >= eps) failures += "$ctx 겹침 $overlap"
                if (plan.tagOverlap >= eps) failures += "$ctx 배치 겹침 ${plan.tagOverlap}"
                // 틈은 오늘의 섬 바로 위 한 곳(+ 큰 글꼴 무지개 위아래)뿐, 지도 전체 벌림 없음
                if (abs(layout.stretch - 1f) > 0.001f) failures += "$ctx stretch=${layout.stretch}"
                val allowedCuts = setOf(cut) + AdventureMapPlan.MIXED_GAP_CUTS_DESIGN
                if (!layout.gaps.all { it.cutDesignY in allowedCuts }) failures += "$ctx 다른 자리 틈"
                if (preset.fontScale == 1.0f && layout.gaps.any { it.cutDesignY != cut }) failures += "$ctx 기본 글꼴 무지개 틈"
                if (todayGap > AdventureMapPlan.GAP_STEPS_DP.last()) failures += "$ctx 틈 $todayGap > 240"
                if (tag.top < 0f) failures += "$ctx 꼬리표 위 끝 밖"
            }
        }
        println(table)
        println("U16D_MAX_SHIFT $maxShift")
        assertTrue(failures.isEmpty(), "V1 꼬리표 실패 ${failures.size}건:\n" + failures.take(60).joinToString("\n"))
    }

    /**
     * U16d(대표님 11-27 "추천안대로"): 옆으로 비키기 후보 순서 — 작은 옮김부터, 같은 크기면 겹친 것에서 멀어지는 쪽 먼저,
     * 구구 가운데를 벗어나거나 캔버스 끝 밖인 자리는 없다.
     */
    @Test fun hereTagShiftCandidatesGoSmallestFirstAwayFromOverlap() {
        val v1 = MapPoint(100f, 50f)
        // 오른쪽에 겹치는 표시 → 왼쪽(−2) 먼저
        val rightObstacle = MapRect(180f, 40f, 230f, 90f)
        val c = hereTagShiftCandidates(v1, 86f, 26f, guguCenterX = 140f, minLeft = 8f, maxLeft = 300f, step = 2f, obstacles = listOf(rightObstacle))
        assertEquals(listOf(100f, 98f, 102f, 96f, 104f), c.take(5).map { it.x })
        assertTrue(c.all { it.y == 50f }, "세로는 V1 그대로")
        assertTrue(c.all { it.x <= 140f && it.x + 86f >= 140f }, "구구 가운데를 늘 포함")
        assertEquals(54f, c.minOf { it.x })
        assertEquals(140f, c.maxOf { it.x })
        // 왼쪽에 겹치는 표시 → 오른쪽(+2) 먼저, 캔버스 왼쪽 끝(96) 밖은 뺀다
        val leftObstacle = MapRect(40f, 40f, 101f, 90f)
        val d = hereTagShiftCandidates(v1, 86f, 26f, guguCenterX = 140f, minLeft = 96f, maxLeft = 300f, step = 2f, obstacles = listOf(leftObstacle))
        assertEquals(listOf(100f, 102f, 98f, 104f, 96f, 106f, 108f), d.take(7).map { it.x })
        assertTrue(d.all { it.x >= 96f })
        // 구구 가운데를 덮을 수 있는 자리가 없으면 비어 있다(→ V1 막힘)
        assertTrue(hereTagShiftCandidates(v1, 86f, 26f, guguCenterX = 400f, minLeft = 8f, maxLeft = 300f, step = 2f, obstacles = emptyList()).isEmpty())
    }

    /**
     * U16d: 휴대폰 기본 글꼴 ko 390 폭, 오늘 7·8단 — 위 이웃 섬에 별이 없으면(v1 시드처럼) 옆으로 비켜 틈 0.
     * 위 이웃 둘 다 별 줄이 있으면(max 시드 바탕) 한쪽 이웃의 별 줄과 다른 쪽 이웃의 숫자 원 사이가 꼬리표 폭보다 좁아
     * 옆으로만은 안 되고 작은 틈(16 이하)이 남는다 — 전에는 72~88.
     */
    @Test fun phoneDefaultFontToday7And8NeedNoOrSmallGapAt390() {
        val ko = presets.single { it.label == "ko_1.0" }
        val v1Base = AdventureMapState.from(DebugSeed.state("v1", today), today)
        for (t in listOf(7, 8)) {
            val plain = v1Base.copy(
                today = TodayIsland.Table(t, TodayIsland.Reason.WEAK),
                islands = v1Base.islands.map { it.copy(isToday = it.table == t, stars = if (it.table == t) it.stars else 0) },
            )
            val plan = planFor(plain, ko, MapSize(390f, 640f), hasHat = false)
            assertTrue(plan.hereAtV1, "${t}단 V1")
            assertEquals(emptyList(), plan.layout.gaps, "${t}단 ko 390(이웃 별 없음)은 틈 없이 옆으로 비킴 (옮김 ${plan.hereShiftDp})")
            assertTrue(plan.tagOverlap < AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA, "${t}단 겹침 0")
            println("U16D_SAMPLE plain today=$t shift=${plan.hereShiftDp} gaps=${plan.layout.gaps}")

            val starred = planFor(stateWithToday(t), ko, MapSize(390f, 640f), hasHat = false)
            val gap = starred.layout.gaps.sumOf { it.gapDp.toDouble() }
            assertTrue(gap <= 16.0, "${t}단 ko 390(이웃 별 있음) 틈 $gap ≤ 16")
            println("U16D_SAMPLE starred today=$t shift=${starred.hereShiftDp} gaps=${starred.layout.gaps}")
        }
    }

    // MARK: 지도 배치 전체 검사

    /**
     * 모든 언어(ko·en·vi·hi·id·ja)·글꼴 배율(1.0·1.3·2.0)·시드(empty·v1·max·allMastered)·화면 크기에서:
     * 1) 꼬리표("오늘은 여기!" 등) ∩ 모든 섬의 보이는 표시(숫자 원·별 줄) = 0 (U16c — 누르는 영역의 빈 여백은 덮어도 됨)
     * 2) 꼬리표 ∩ 먹구름 딱지·깃발·구구·무지개 누르는 영역 = 0
     * 3) 무지개 ∩ 2~19단 섬 누르는 영역 = 0, 18개 섬 누르는 영역끼리 = 0
     * 4) 먹구름 쫓기 ∩ 모든 섬 누르는 영역·무지개·꼬리표·표시 = 0
     * 5) 기본 글꼴(1.0×)은 stretch=1.0(명세 좌표 그대로), 먹구름 쫓기는 V1 자리(right 12, top 1278) 유지
     */
    @Test fun fullPlanGuaranteesZeroTagAndHitAreaOverlapAcrossAllLanguagesFontsAndScreens() {
        val allMastered = GameState(
            tableMastery = Hints.ROADMAP_TABLES.associateWith {
                TableMastery(stars = 3, bestAccuracy = 1.0, bestAvgMs = 1800, plays = 3)
            },
        )
        val seeds = listOf(
            "empty" to AdventureMapState.from(DebugSeed.state("empty", today), today),
            "v1" to AdventureMapState.from(DebugSeed.state("v1", today), today),
            "max" to AdventureMapState.from(DebugSeed.state("max", today), today),
            "allMastered" to AdventureMapState.from(allMastered, today),
        )

        // 오늘의 섬이 2~18단 각각인 상태(먹구름 딱지 포함, 19단은 max 시드) — 땅·하늘 구간 꼬리표 배치 확인
        val seedsWithSkyToday = seeds + (2..18).map { t -> "today$t" to stateWithToday(t) }

        val viewports = listOf(
            "compact_360x480" to MapSize(360f, 480f),
            "v1_390x640" to MapSize(390f, 640f),
            "phone_412x700" to MapSize(412f, 700f),
            "tablet_p_800x1060" to MapSize(800f, 1060f),
            "tablet_tall_800x2300" to MapSize(800f, 2300f),
            "tablet_l_1280x600" to MapSize(1280f, 600f),
        )

        val overlapFailures = mutableListOf<String>()
        for ((seedName, mapState) in seedsWithSkyToday) {
            val todayTable = mapState.islands.firstOrNull { it.isToday }?.table
            for (preset in presets) {
                for ((vpName, vp) in viewports) {
                    val plan = planFor(mapState, preset, vp, hasHat = seedName == "v1")

                    val ctx = "seed=$seedName preset=${preset.label} vp=$vpName stretch=${plan.layout.stretch}"
                    if (plan.tagOverlap >= AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA) {
                        overlapFailures += "$ctx overlap=${plan.tagOverlap}"
                        continue
                    }

                    // 1) 꼬리표 ∩ 모든 섬의 보이는 표시(숫자 원·별 줄) = 0 — 오늘의 섬 표시도 안 가림
                    for ((table, marks) in plan.islandMarkRects) {
                        for (mark in marks) {
                            assertTrue(
                                plan.hereTagRect.overlapArea(mark) < AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA,
                                "꼬리표 ${plan.hereTagRect} ∩ ${table}단 표시 $mark ($ctx)",
                            )
                        }
                    }

                    // 2) 꼬리표 ∩ 무지개 · 구구 · 먹구름 딱지 · 깃발 = 0
                    assertEquals(0f, plan.hereTagRect.overlapArea(plan.mixedRect), "꼬리표 ∩ 무지개 ($ctx)")
                    plan.guguRect?.let { assertEquals(0f, plan.hereTagRect.overlapArea(it), "꼬리표 ∩ 구구 ($ctx)") }
                    assertEquals(0f, plan.hereTagRect.overlapArea(AdventureMapSpec.balloonRect(plan.layout)), "꼬리표 ∩ 열기구 장식 ($ctx)")
                    plan.flagRect?.let { assertEquals(0f, plan.hereTagRect.overlapArea(it), "꼬리표 ∩ 깃발 ($ctx)") }
                    plan.cloudRects.forEach { (t, r) ->
                        assertEquals(0f, plan.hereTagRect.overlapArea(r), "꼬리표 ∩ ${t}단 먹구름 ($ctx)")
                    }

                    // 3) 무지개 ∩ 2~19단 섬 누르는 영역 = 0, 18개 섬 누르는 영역끼리 = 0
                    assertEquals((2..19).toSet(), plan.islandHitRects.keys, "누르는 섬 18개 ($ctx)")
                    for ((table, hitRect) in plan.islandHitRects) {
                        assertEquals(0f, plan.mixedRect.overlapArea(hitRect), "무지개 ∩ ${table}단 ($ctx)")
                    }
                    val hits = plan.islandHitRects.entries.toList()
                    for (i in hits.indices) for (j in i + 1 until hits.size) {
                        assertEquals(
                            0f,
                            hits[i].value.overlapArea(hits[j].value),
                            "${hits[i].key}단 ∩ ${hits[j].key}단 누르는 영역 ($ctx)",
                        )
                    }

                    // 4) 화면·콘텐츠 경계 안쪽
                    assertTrue(plan.hereTagRect.left >= 0f && plan.hereTagRect.right <= vp.width, "꼬리표 좌우 경계 ($ctx)")
                    assertTrue(plan.hereTagRect.top >= 0f && plan.hereTagRect.bottom <= plan.totalHeightDp, "꼬리표 상하 경계 ($ctx)")

                    // 5) 먹구름 쫓기 단추 ∩ 모든 섬 누르는 영역·무지개·꼬리표·구구 = 0
                    val chase = plan.cloudChaseRect
                    if (mapState.wrongCount == 0) {
                        assertEquals(null, chase, "오답 0이면 먹구름 쫓기 숨김 ($ctx)")
                    } else {
                        assertTrue(chase != null, "오답 있으면 먹구름 쫓기 표시 ($ctx)")
                        for ((table, hitRect) in plan.islandHitRects) {
                            assertEquals(0f, chase.overlapArea(hitRect), "먹구름 쫓기 ∩ ${table}단 ($ctx)")
                        }
                        assertEquals(0f, chase.overlapArea(plan.mixedRect), "먹구름 쫓기 ∩ 무지개 ($ctx)")
                        assertEquals(0f, chase.overlapArea(plan.hereTagRect), "먹구름 쫓기 ∩ 꼬리표 ($ctx)")
                        assertTrue(chase.bottom <= plan.totalHeightDp, "캔버스가 단추 바닥까지 확장 ($ctx)")
                    }

                    // 6) 큰 글꼴도 지도 전체를 늘리지 않고 겹치는 곳에만 틈을 끼운다(U16). 기본 글꼴(1.0x)은 명세 좌표 그대로이되,
                    //    "오늘은 여기!" V1 자리를 만들려고 오늘의 섬 바로 위(섬 y−32)에 끼운 틈만 허용한다(U16b)
                    assertNear(1.0f, plan.layout.stretch, tol = 0.001f, msg = "지도 전체 세로 벌림 없음 ($ctx)")
                    if (preset.fontScale == 1.0f) {
                        val todayCut = todayTable?.let {
                            AdventureMapSpec.islandPosition(it).y - AdventureMapPlan.TODAY_GAP_CUT_OFFSET_DESIGN
                        }
                        assertTrue(
                            plan.layout.gaps.all { it.cutDesignY == todayCut },
                            "기본 글꼴은 오늘의 섬 위 틈 말고는 없음 ($ctx gaps=${plan.layout.gaps})",
                        )
                    }
                    // ko v1 먹구름 쫓기 right=378 top=1278
                    if (preset.fontScale == 1.0f && vpName == "v1_390x640") {
                        if (seedName == "v1" && preset.label == "ko_1.0") {
                            assertNear(378f, chase!!.right, tol = 0.5f, msg = "먹구름 V1 right=378")
                            assertNear(plan.layout.toScreen(0f, 1278f).y, chase.top, tol = 0.5f, msg = "먹구름 V1 top=1278")
                        }
                    }
                }
            }
        }
        assertTrue(overlapFailures.isEmpty(), "꼬리표·무지개·섬 겹침이 0이어야 함:\n" + overlapFailures.joinToString("\n"))
    }
}
