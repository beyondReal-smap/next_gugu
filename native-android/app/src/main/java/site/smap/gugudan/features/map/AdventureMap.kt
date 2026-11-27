package site.smap.gugudan.features.map

import site.smap.gugudan.core.GameState
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.TodayIsland
import site.smap.gugudan.core.guardian.TableSkill
import site.smap.gugudan.core.guardian.TableSkills
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

// U12 지도 탭 2단계 — V1 섬 지도 순수 좌표·상태·경로·배치 모델 (spec-u12-map.md, iOS MapView 와 같은 좌표 상수).
// U16(spec-u16-map-sky-islands.md): 10~19단도 2~9단과 같은 섬으로 한 장의 세로 지도 위에 놓는다(하늘 섬 시트 없음).
// 화면(MapScreen)은 이 계산 결과를 그대로 그린다. Android·Compose 의존성이 없어 JVM 단위 테스트로 전부 검증한다.

/** 설계 캔버스 또는 화면상의 점 (단위 dp) */
data class MapPoint(val x: Float, val y: Float)

/** 사각형 크기 (단위 dp) */
data class MapSize(val width: Float, val height: Float)

/** 사각형 영역 (단위 dp 또는 px — 호출부가 통일) */
data class MapRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun expanded(pad: Float): MapRect = MapRect(left - pad, top - pad, right + pad, bottom + pad)

    fun overlapArea(other: MapRect): Float {
        val w = min(right, other.right) - max(left, other.left)
        val h = min(bottom, other.bottom) - max(top, other.top)
        return if (w > 0f && h > 0f) w * h else 0f
    }

    fun intersects(other: MapRect): Boolean = overlapArea(other) > 0f
}

/** 3차 베지어 곡선 한 구간 (시작점은 앞 구간의 끝점 또는 경로 첫 점) */
data class CubicSegment(
    val cp1: MapPoint,
    val cp2: MapPoint,
    val end: MapPoint,
)

/** 지도 장식 한 점 (설계 캔버스 왼쪽 위 기준). BALLOON 은 누르지 않는 장식(U16) */
enum class MapDecoKind { CLOUD, BIRD, SPARKLE, GRASS_HILL, MOON, PLANET, BALLOON }

data class MapDecoration(
    val kind: MapDecoKind,
    val x: Float,
    val y: Float,
    val width: Float,
    val alpha: Float = 1f,
)

/** 지도 2~19단 섬 하나의 상태 */
data class MapIslandNode(
    val table: Int,
    val stars: Int,
    val isToday: Boolean,
    /** 14일 기록 0 · 별 0 · 오늘의 섬이 아님 → 흐린 섬 + 점선 회색 숫자 원(누를 수 있음) */
    val isFog: Boolean,
    val hasFlag: Boolean,
    val hasCloud: Boolean,
    val position: MapPoint,
) {
    val showStars: Boolean get() = stars > 0
}

/** 화면 읽기(TalkBack) 탐색 순서 항목 — 화면 좌표와 무관하게 2→19 → 섞어서 → 먹구름 쫓기 */
sealed interface MapA11yItem {
    data class Land(val table: Int) : MapA11yItem
    data object Mixed : MapA11yItem
    data class CloudChase(val wrongCount: Int) : MapA11yItem
}

/** 지도 화면 전체의 데이터 상태 */
data class AdventureMapState(
    val islands: List<MapIslandNode>,
    val today: TodayIsland,
    val mixedToday: Boolean,
    val wrongCount: Int,
    /** 지나온 노란 길의 끝 섬(2~19). 오늘의 섬이 섞어서면 19단까지 전부 */
    val traveledEndTable: Int,
    val earnedStars: Int,
    val totalStars: Int,
    val a11yOrder: List<MapA11yItem>,
) {
    /** 시작점 → 오늘의 섬(섞어서면 19단)까지의 지나온 길 꼭짓점 목록 */
    val traveledPoints: List<MapPoint>
        get() = buildList {
            add(AdventureMapSpec.PATH_START)
            for (table in 2..traveledEndTable) {
                add(AdventureMapSpec.islandPosition(table))
            }
        }

    companion object {
        fun from(state: GameState, todayDate: String): AdventureMapState {
            val skills: Map<Int, TableSkill> = TableSkills.build(state.dayLog, today = todayDate)
            val todayIsland = TodayIsland.pick(state.tableMastery, skills)
            val cloudTables = Problems.tablesWithWrong(state.wrongPool)
            val wrongCount = state.wrongPool.values.count { it > 0 }

            val islands = MapScreenTables.ISLANDS.map { table ->
                val stars = state.tableMastery[table]?.stars ?: 0
                val attempts = skills[table]?.attempts ?: 0
                val isToday = todayIsland.isTable(table)
                val isFog = !isToday && stars == 0 && attempts == 0
                MapIslandNode(
                    table = table,
                    stars = stars,
                    isToday = isToday,
                    isFog = isFog,
                    hasFlag = table == 2,
                    hasCloud = table in cloudTables,
                    position = AdventureMapSpec.islandPosition(table),
                )
            }

            val mixedToday = todayIsland == TodayIsland.Mixed
            val traveledEndTable = when (todayIsland) {
                is TodayIsland.Table -> todayIsland.table
                TodayIsland.Mixed -> MapScreenTables.ISLANDS.last()
            }
            val earnedStars = islands.sumOf { it.stars }
            val totalStars = islands.size * 3

            val a11yOrder = buildList {
                islands.forEach { add(MapA11yItem.Land(it.table)) }
                add(MapA11yItem.Mixed)
                if (wrongCount > 0) add(MapA11yItem.CloudChase(wrongCount))
            }

            return AdventureMapState(
                islands = islands,
                today = todayIsland,
                mixedToday = mixedToday,
                wrongCount = wrongCount,
                traveledEndTable = traveledEndTable,
                earnedStars = earnedStars,
                totalStars = totalStars,
                a11yOrder = a11yOrder,
            )
        }
    }
}

/**
 * V1 시제품(proto/v1/index.html)과 spec-u12-map.md 에 고정된 좌표·비율 상수.
 * 두 플랫폼(iOS·Android)이 정확히 같은 숫자를 쓴다.
 */
object AdventureMapSpec {
    const val DESIGN_WIDTH = 390f
    /** U16: 기존 620 캔버스를 아래로 720 내리고 위에 하늘 구간(10~19단)을 더한 한 장의 세로 지도 */
    const val DESIGN_HEIGHT = 1340f
    const val MAX_SCALE = 1.5f

    /** 19단 꼬리표·구구 모자가 머리에 잘리지 않게 캔버스 위에 더하는 설계 여백 */
    const val TOP_INSET_DESIGN = 14f
    /** 2단 섬 바닥(1272+60=1332)·풀 언덕 아래 숨 쉴 설계 여백 */
    const val BOTTOM_INSET_DESIGN = 4f

    /** 숫자 원 큰 글꼴 상한(배율 1.5 → 기본 46×1.5 = 69dp) — 줄이기가 아니라 이웃 섬 겹침 방지 상한 */
    const val NUMBER_CIRCLE_MAX_FONT_SCALE = 1.5f
    const val NUMBER_CIRCLE_BASE_DP = 46f
    const val NUMBER_CIRCLE_TODAY_DP = 52f
    const val NUMBER_FONT_BASE_DP = 26f
    const val NUMBER_FONT_TODAY_DP = 29f

    /** 섬 그림 폭·중심→바닥 거리(시제품 .land width 112, bottom -60) */
    const val ISLAND_ART_WIDTH_DP = 112f
    const val ISLAND_ART_BOTTOM_OFFSET_DP = 60f

    /** 섬 하나 최소 누르는 영역(배율 전 64×64, 이웃과 겹치지 않는 상한 92×92) */
    const val MIN_HIT_SIZE_DESIGN = 64f
    const val MAX_HIT_WIDTH_DESIGN = 92f
    const val MAX_HIT_HEIGHT_DESIGN = 94f

    /**
     * 섬 누르는 영역 안 보이는 표시의 모양(설계) — 화면(MapIslandButton)과 꼬리표 자리 판정(islandMarkRects)이 같이 쓴다.
     * 숫자 원 아래 그림자(아래로 3) · 원과 별 줄 사이 2 · 별 줄(별 13 × 3, 좌우 안쪽 6, 위아래 안쪽 2.5, 별 사이 1dp)
     */
    const val NUMBER_CIRCLE_DROP_DESIGN = 3f
    const val ISLAND_STARS_GAP_DESIGN = 2f
    const val STAR_STRIP_STAR_DESIGN = 13f
    const val STAR_STRIP_PAD_H_DESIGN = 6f
    const val STAR_STRIP_PAD_V_DESIGN = 2.5f
    const val STAR_STRIP_SPACING_DP = 1f

    /**
     * 섬 하나에서 눈에 보이는 표시(숫자 원 + 그림자, 받은 별 줄) 사각형 — 누르는 영역 [hit] 안에서 가로 가운데·위 맞춤으로 놓인다.
     * "오늘은 여기!" 는 섬 단추보다 위 층이라 누르는 영역의 빈 여백은 덮어도 되고, 이 표시만 피한다(U16c).
     */
    fun islandMarkRects(node: MapIslandNode, hit: MapRect, scale: Float, numberFontScale: Float): List<MapRect> {
        val diameter = (if (node.isToday) NUMBER_CIRCLE_TODAY_DP else NUMBER_CIRCLE_BASE_DP) * scale * numberFontScale
        val circleLeft = hit.centerX - diameter / 2f
        val circle = MapRect(circleLeft, hit.top, circleLeft + diameter, hit.top + diameter + NUMBER_CIRCLE_DROP_DESIGN * scale)
        if (!node.showStars) return listOf(circle)
        val stripW = (STAR_STRIP_STAR_DESIGN * 3f + STAR_STRIP_PAD_H_DESIGN * 2f) * scale + STAR_STRIP_SPACING_DP * 2f
        val stripH = (STAR_STRIP_STAR_DESIGN + STAR_STRIP_PAD_V_DESIGN * 2f) * scale
        val stripTop = hit.top + diameter + ISLAND_STARS_GAP_DESIGN * scale
        val stripLeft = hit.centerX - stripW / 2f
        return listOf(circle, MapRect(stripLeft, stripTop, stripLeft + stripW, stripTop + stripH))
    }

    /** 길 시작점 · 무지개(섞어서, 9단과 10단 사이 왼쪽) · 먹구름 쫓기 V1 캔버스 자리(오른쪽 12, 위 558+720) */
    val PATH_START = MapPoint(30f, 1330f)
    // 명세 시작값 (76,748) 에서 y 를 760 으로 내림 — 10단 섬(306,748)과 위 끝·가운데가 같은 줄로 맞아 넘침 검사(row_height_mismatch)가 한 줄로 보던 것을 피한다
    val RAINBOW_POS = MapPoint(76f, 760f)
    const val RAINBOW_ART_WIDTH_DP = 92f
    const val CLOUD_CHASE_RIGHT_INSET_DESIGN = 12f
    const val CLOUD_CHASE_TOP_DESIGN = 1278f

    /**
     * 맨 아래 땅(풀밭 띠) — 화면 폭 전체를 덮는 둥근 언덕. 가운데 꼭대기 y, 양 끝은 [GROUND_EDGE_DROP_DESIGN] 만큼 낮다.
     * 언덕 아래는 콘텐츠 바닥(과 그 밑)까지 땅 색으로 채워 맨 아래에 빈 하늘이 보이지 않게 한다.
     */
    const val GROUND_TOP_DESIGN = 1292f
    const val GROUND_EDGE_DROP_DESIGN = 34f

    /** 2~19단 섬 중심 좌표 (2~9단은 시제품 y - 132 + 720, 10~19단은 그 위 하늘 구간) */
    val ISLAND_POSITIONS: Map<Int, MapPoint> = linkedMapOf(
        2 to MapPoint(86f, 1272f),
        3 to MapPoint(214f, 1222f),
        4 to MapPoint(312f, 1150f),
        5 to MapPoint(196f, 1086f),
        6 to MapPoint(84f, 1024f),
        7 to MapPoint(188f, 952f),
        8 to MapPoint(306f, 888f),
        9 to MapPoint(196f, 822f),
        10 to MapPoint(306f, 748f),
        11 to MapPoint(194f, 684f),
        12 to MapPoint(84f, 620f),
        13 to MapPoint(190f, 556f),
        14 to MapPoint(306f, 492f),
        15 to MapPoint(200f, 426f),
        16 to MapPoint(86f, 362f),
        17 to MapPoint(190f, 296f),
        18 to MapPoint(306f, 232f),
        19 to MapPoint(196f, 166f),
    )

    fun islandPosition(table: Int): MapPoint =
        ISLAND_POSITIONS[table] ?: throw IllegalArgumentException("지도 섬 좌표가 없는 단: $table")

    /** 2→19단 주 경로 꼭짓점 (길 시작점 포함) */
    val MAIN_PATH_POINTS: List<MapPoint> =
        listOf(PATH_START) + MapScreenTables.ISLANDS.map { islandPosition(it) }

    /** 9단 → 무지개(섞어서) 갈림길 */
    val FORK_MIXED_POINTS: List<MapPoint> = listOf(
        MapPoint(196f, 822f),
        MapPoint(136f, 790f),
        MapPoint(84f, 770f),
    )

    /** 하늘·언덕 장식 — 2~9단 구간은 시제품 좌표 y - 132 + 720, 하늘 구간(y 0~800)은 섬·꼬리표를 비켜 더한 것 */
    val DECORATIONS: List<MapDecoration> = listOf(
        // 2~9단 구간 (기존 6개)
        MapDecoration(MapDecoKind.CLOUD, x = 226f, y = 1008f, width = 130f, alpha = 0.85f),
        MapDecoration(MapDecoKind.CLOUD, x = -36f, y = 1148f, width = 120f, alpha = 0.85f),
        MapDecoration(MapDecoKind.CLOUD, x = 10f, y = 858f, width = 96f, alpha = 0.70f),
        MapDecoration(MapDecoKind.BIRD, x = 300f, y = 1058f, width = 36f, alpha = 1f),
        MapDecoration(MapDecoKind.SPARKLE, x = 120f, y = 1248f, width = 20f, alpha = 1f),
        MapDecoration(MapDecoKind.GRASS_HILL, x = -30f, y = 1314f, width = 150f, alpha = 1f),
        // 하늘 구간 (10~19단)
        MapDecoration(MapDecoKind.CLOUD, x = 276f, y = 586f, width = 112f, alpha = 0.80f),
        MapDecoration(MapDecoKind.CLOUD, x = -34f, y = 452f, width = 104f, alpha = 0.80f),
        MapDecoration(MapDecoKind.BIRD, x = 318f, y = 338f, width = 34f, alpha = 1f),
        MapDecoration(MapDecoKind.SPARKLE, x = 40f, y = 540f, width = 18f, alpha = 1f),
        MapDecoration(MapDecoKind.SPARKLE, x = 110f, y = 300f, width = 20f, alpha = 1f),
        MapDecoration(MapDecoKind.SPARKLE, x = 356f, y = 150f, width = 18f, alpha = 1f),
        MapDecoration(MapDecoKind.MOON, x = 26f, y = 196f, width = 52f, alpha = 1f),
        // 맨 위 높은 하늘 — 열기구(중심 318,96 · 폭 50 → 왼쪽 위 293,62)는 누르지 않는 장식
        MapDecoration(MapDecoKind.PLANET, x = 18f, y = 40f, width = 64f, alpha = 1f),
        MapDecoration(MapDecoKind.CLOUD, x = 150f, y = 20f, width = 90f, alpha = 0.60f),
        MapDecoration(MapDecoKind.BALLOON, x = 293f, y = 62f, width = 50f, alpha = 1f),
    )

    /** 열기구 그림 가로:세로 = 169:227 (game_sky_balloon) */
    const val BALLOON_ASPECT_H_OVER_W = 227f / 169f

    /** 열기구 장식이 화면에서 차지하는 사각형 (dp) — 꼬리표 여유 여백 장애물 */
    fun balloonRect(layout: AdventureMapLayout): MapRect {
        val deco = DECORATIONS.single { it.kind == MapDecoKind.BALLOON }
        val topLeft = layout.toScreen(deco.x, deco.y)
        val w = deco.width * layout.scale
        return MapRect(topLeft.x, topLeft.y, topLeft.x + w, topLeft.y + w * BALLOON_ASPECT_H_OVER_W)
    }

    /** 시제품 smooth() 그대로: Catmull-Rom → 3차 베지어 (1/6 계수) */
    fun catmullRomSegments(points: List<MapPoint>): List<CubicSegment> {
        if (points.size < 2) return emptyList()
        return (0 until points.lastIndex).map { i ->
            val a = points[max(i - 1, 0)]
            val b = points[i]
            val c = points[i + 1]
            val e = points[min(i + 2, points.lastIndex)]
            CubicSegment(
                cp1 = MapPoint(b.x + (c.x - a.x) / 6f, b.y + (c.y - a.y) / 6f),
                cp2 = MapPoint(c.x - (e.x - b.x) / 6f, c.y - (e.y - b.y) / 6f),
                end = c,
            )
        }
    }

    /** 섬 위 구구·먹구름 딱지·깃발 배치 쪽 */
    enum class Side { LEFT, RIGHT, TOP }

    /**
     * 오늘의 섬 구구를 왼쪽에 세울지 결정.
     * 오른쪽 끝 섬(4·8단)은 화면 밖으로 나가지 않게, 2단 섬은 오른쪽 출발 깃발을 가리지 않게 왼쪽에 둔다.
     */
    fun guguOnLeft(table: Int): Boolean = table == 2 || islandPosition(table).x > 260f

    /** 먹구름 딱지 자리 — 깃발(오른쪽)·구구와 겹치지 않는 오른쪽 → 왼쪽 → 위 순서 */
    fun cloudSide(node: MapIslandNode): Side? {
        if (!node.hasCloud) return null
        val rightTaken = node.hasFlag || (node.isToday && !guguOnLeft(node.table))
        val leftTaken = node.isToday && guguOnLeft(node.table)
        return when {
            !rightTaken -> Side.RIGHT
            !leftTaken -> Side.LEFT
            else -> Side.TOP
        }
    }

    /** 숫자 원 큰 글꼴 배율 (1.0 ~ 1.5 상한) */
    fun cappedNumberFontScale(systemFontScale: Float): Float =
        systemFontScale.coerceIn(1f, NUMBER_CIRCLE_MAX_FONT_SCALE)

    /**
     * 꼬리표 자리 고르기에서 이 넓이(dp²) 미만의 겹침은 0 으로 본다(U16b) — 배율을 곱한 좌표의 부동소수 오차로
     * 맞닿은 두 사각형에 생기는 아주 작은 양수 겹침 때문에 V1 자리를 건너뛰지 않게. iOS 와 같은 값(0.5 pt²)
     */
    const val NEGLIGIBLE_OVERLAP_AREA = 0.5f

    /** 오늘의 섬 구구 위 끝 = 섬 중심 − 64(설계). 구구 그림 66×66 */
    const val GUGU_TOP_OFFSET_DESIGN = 64f

    /** "오늘은 여기!" V1 자리 — 꼬리표 아래 끝과 구구 위 끝(모자를 쓰면 모자 위 끝) 사이 간격(설계). 구구 쪽 가로 = 섬 중심 ± 8 */
    const val HERE_TAG_GUGU_GAP_DESIGN = 4f
    const val HERE_TAG_CENTER_INSET_DESIGN = 8f

    /** 구구가 장신구(모자 등)를 쓰면 그림 위로 삐져나오는 높이(설계) — 꼬리표가 모자를 덮지 않게 V1 자리를 그만큼 올린다 */
    const val GUGU_HAT_LIFT_DESIGN = 14f

    /**
     * "오늘은 여기!" V1 자리(구구 쪽 위)의 왼쪽 위 (U16b — 대표님 "구구 바로 위로").
     * 아래 끝 = 구구 위 끝(모자 포함) − 4·s → 모자가 없으면 섬 중심 − 68·s. 가로는 구구가 왼쪽이면 오른쪽 끝을 중심 − 8·s 에,
     * 오른쪽이면 왼쪽 끝을 중심 + 8·s 에 맞춘다(iOS MapPlacement.hereCandidates 첫 자리와 같다).
     */
    fun hereTagV1TopLeft(
        islandCenter: MapPoint,
        guguTop: Float,
        guguOnLeft: Boolean,
        tagWidth: Float,
        tagHeight: Float,
        scale: Float,
        hasHat: Boolean,
    ): MapPoint {
        val hatLift = if (hasHat) GUGU_HAT_LIFT_DESIGN * scale else 0f
        val bottom = guguTop - hatLift - HERE_TAG_GUGU_GAP_DESIGN * scale
        val x = if (guguOnLeft) {
            islandCenter.x - HERE_TAG_CENTER_INSET_DESIGN * scale - tagWidth
        } else {
            islandCenter.x + HERE_TAG_CENTER_INSET_DESIGN * scale
        }
        return MapPoint(x, bottom - tagHeight)
    }
}

/**
 * 지도 한 곳을 위아래로 벌리는 틈(U16). 설계 y 가 [cutDesignY] 이상인 것(화면에서 그 아래)은 모두 [gapDp] 만큼 내려간다.
 * 큰 글꼴에서 오늘의 섬 꼬리표·무지개가 이웃 섬과 겹칠 때 지도 전체를 늘리지 않고 그 자리만 벌린다(계획서 3-0 ③ 배치 바꾸기).
 */
data class MapGap(val cutDesignY: Float, val gapDp: Float)

/**
 * 현재 보이는 지도 영역(머리 아래 ~ 탭 바 위)에 맞춘 배율·원점·스크롤 계산.
 * [stretch] 는 기본 1f(V1 그대로)이며, 큰 글꼴에서 꼬리표가 섬 누르는 영역 사이에 안 들어가면
 * 글·그림은 줄이지 않고 섬 사이 세로 간격만 벌린다(계획서 3-0 ③ 배치 바꾸기). [gaps] 는 한 곳만 벌리는 틈(U16)으로, 먼저 쓴다.
 */
data class AdventureMapLayout(
    val viewportWidthDp: Float,
    val viewportHeightDp: Float,
    val scale: Float,
    val stretch: Float = 1f,
    val gaps: List<MapGap> = emptyList(),
    val canvasWidthDp: Float,
    val canvasHeightDp: Float,
    /** 설계 캔버스 (0, 0) 의 화면 안 x 좌표 (넓은 화면에서는 가운데 정렬) */
    val originX: Float,
    /** 설계 캔버스 (0, 0) 의 스크롤 콘텐츠 안 y 좌표 (보이는 칸이 더 높으면 아래에 붙이고 남는 높이는 위쪽 하늘로) */
    val originY: Float,
    val contentHeightDp: Float,
    val needsScroll: Boolean,
) {
    fun toScreen(point: MapPoint): MapPoint = toScreen(point.x, point.y)

    fun toScreen(x: Float, y: Float): MapPoint =
        MapPoint(originX + x * scale, originY + y * scale * stretch + gapAbove(y))

    /** 설계 y 위쪽에 끼운 틈의 합 (dp) */
    private fun gapAbove(designY: Float): Float {
        var sum = 0f
        for (gap in gaps) if (designY >= gap.cutDesignY) sum += gap.gapDp
        return sum
    }

    /**
     * 처음 열 때의 세로 스크롤 위치(dp).
     * 스크롤이 필요 없으면 0. 필요하면 맨 아래(2단·길 시작)를 먼저 보되,
     * 오늘의 섬(2~19단) 또는 섞어서(무지개)가 그 화면 밖에 있으면 그 자리가 가운데쯤 오도록 스크롤한다.
     * 큰 글꼴에서 먹구름 쫓기 단추가 아래로 확장된 경우 [actualContentHeightDp] 를 반영한다.
     */
    fun initialScrollDp(
        today: TodayIsland,
        actualContentHeightDp: Float = contentHeightDp,
    ): Float {
        val effectiveContentH = max(contentHeightDp, actualContentHeightDp)
        if (effectiveContentH <= viewportHeightDp) return 0f
        val maxScroll = (effectiveContentH - viewportHeightDp).coerceAtLeast(0f)
        val targetDesign = when (today) {
            is TodayIsland.Table -> AdventureMapSpec.islandPosition(today.table)
            TodayIsland.Mixed -> AdventureMapSpec.RAINBOW_POS
        }
        val targetY = toScreen(targetDesign).y
        val marginTop = 96f * scale
        val marginBottom = 60f * scale
        val bottomVisibleTop = maxScroll
        val bottomVisibleBottom = maxScroll + viewportHeightDp
        if (targetY - marginTop >= bottomVisibleTop && targetY + marginBottom <= bottomVisibleBottom) {
            return maxScroll
        }
        return (targetY - viewportHeightDp * 0.48f).coerceIn(0f, maxScroll)
    }

    companion object {
        fun compute(
            viewportWidthDp: Float,
            viewportHeightDp: Float,
            extraBottomDp: Float = 0f,
            stretch: Float = 1f,
            gaps: List<MapGap> = emptyList(),
        ): AdventureMapLayout {
            val safeW = viewportWidthDp.coerceAtLeast(1f)
            val safeH = viewportHeightDp.coerceAtLeast(1f)
            val safeStretch = stretch.coerceAtLeast(1f)
            val scale = (safeW / AdventureMapSpec.DESIGN_WIDTH).coerceAtMost(AdventureMapSpec.MAX_SCALE)
            val canvasW = AdventureMapSpec.DESIGN_WIDTH * scale
            require(gaps.all { it.gapDp >= 0f }) { "지도 틈은 0 이상: $gaps" }
            val canvasH = AdventureMapSpec.DESIGN_HEIGHT * scale * safeStretch + gaps.sumOf { it.gapDp.toDouble() }.toFloat()
            val originX = (safeW - canvasW) / 2f
            val topInset = AdventureMapSpec.TOP_INSET_DESIGN * scale
            val bottomInset = AdventureMapSpec.BOTTOM_INSET_DESIGN * scale + extraBottomDp.coerceAtLeast(0f)
            val naturalH = topInset + canvasH + bottomInset
            val needsScroll = naturalH > safeH
            val contentH = max(safeH, naturalH)
            // 지도보다 보이는 칸이 크면 세로 가운데가 아니라 아래(땅)에 붙인다 — 땅 아래가 비지 않게(U16 2절)
            val originY = if (needsScroll) {
                topInset
            } else {
                topInset + (safeH - naturalH)
            }
            return AdventureMapLayout(
                viewportWidthDp = safeW,
                viewportHeightDp = safeH,
                scale = scale,
                stretch = safeStretch,
                gaps = gaps,
                canvasWidthDp = canvasW,
                canvasHeightDp = canvasH,
                originX = originX,
                originY = originY,
                contentHeightDp = contentH,
                needsScroll = needsScroll,
            )
        }
    }
}

/**
 * 꼬리표("오늘은 여기!" 등) 후보 자리 중 장애물(보이는 표시·무지개 등)과 가장 덜 겹치는 자리를 고른다.
 * 겹침이 0 인(0.5dp² 미만은 0 으로 본다) 첫 번째 후보를 우선 선택하며, 모든 후보는 화면 경계 [bounds] 안에 맞춰 자르지 않는다.
 */
internal fun chooseNonOverlappingRect(
    candidates: List<MapPoint>,
    width: Float,
    height: Float,
    obstacles: List<MapRect>,
    bounds: MapRect,
): MapRect {
    require(candidates.isNotEmpty()) { "꼬리표 후보 자리가 비어 있음" }
    val clamped = candidates.map { topLeft ->
        val maxL = (bounds.right - width).coerceAtLeast(bounds.left)
        val maxT = (bounds.bottom - height).coerceAtLeast(bounds.top)
        val l = topLeft.x.coerceIn(bounds.left, maxL)
        val t = topLeft.y.coerceIn(bounds.top, maxT)
        MapRect(l, t, l + width, t + height)
    }
    var best = clamped.first()
    var bestOverlap = Float.MAX_VALUE
    for (rect in clamped) {
        val overlap = obstacles.sumOf { rect.overlapArea(it).toDouble() }.toFloat()
        // 부동소수 오차만큼의 아주 작은 겹침은 0 으로 본다(U16b)
        if (overlap < AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA) return rect
        if (overlap < bestOverlap) {
            bestOverlap = overlap
            best = rect
        }
    }
    return best
}

/**
 * "오늘은 여기!" V1 자리에서 세로는 그대로 두고 가로만 [step](2·s) 단위로 옮겨 본 후보 목록(U16d, 대표님 11-27 "추천안대로").
 * 작은 옮김부터 보고, 같은 크기면 옮김 0 자리에서 겹친 장애물(넓이 가중 가운데)에서 멀어지는 쪽을 먼저 둔다.
 * 꼬리표 가로 구간이 구구 그림 가로 가운데 [guguCenterX] 를 늘 포함하고(구구 위를 벗어나지 않음), 왼쪽 끝이 [minLeft]~[maxLeft](캔버스 좌우 끝 안)인 자리만 넣는다.
 * 옮김 0 은 V1 x 를 캔버스 안으로 밀어 넣은 자리다. 비어 있으면 V1 자리가 막힌 것이다.
 */
internal fun hereTagShiftCandidates(
    v1: MapPoint,
    tagWidth: Float,
    tagHeight: Float,
    guguCenterX: Float,
    minLeft: Float,
    maxLeft: Float,
    step: Float,
    obstacles: List<MapRect>,
): List<MapPoint> {
    require(step > 0f) { "옮김 단위는 0 보다 커야 함: $step" }
    val baseLeft = v1.x.coerceIn(minLeft, max(minLeft, maxLeft))
    val base = MapRect(baseLeft, v1.y, baseLeft + tagWidth, v1.y + tagHeight)
    var weight = 0f
    var weightedX = 0f
    for (o in obstacles) {
        val a = base.overlapArea(o)
        if (a > 0f) {
            weight += a
            weightedX += a * o.centerX
        }
    }
    // 겹친 것이 꼬리표 가운데보다 오른쪽에 있으면 왼쪽(−)으로 먼저 비킨다
    val leftFirst = weight > 0f && weightedX / weight > base.centerX
    val tol = 0.001f
    fun allowed(left: Float): Boolean =
        left >= minLeft - tol && left <= max(minLeft, maxLeft) + tol &&
            left <= guguCenterX + tol && left + tagWidth >= guguCenterX - tol
    val maxSteps = ceil(tagWidth / step).toInt() + 1
    return buildList {
        if (allowed(baseLeft)) add(MapPoint(baseLeft, v1.y))
        for (k in 1..maxSteps) {
            val d = k * step
            for (offset in if (leftFirst) listOf(-d, d) else listOf(d, -d)) {
                val left = baseLeft + offset
                if (allowed(left)) add(MapPoint(left, v1.y))
            }
        }
    }
}

/**
 * 지도 캔버스 안 먹구름 쫓기 단추 자리 결정:
 * ① 시제품 .rev 기본 자리(오른쪽 12, 위 1278·s) → ② 3단 섬 바로 아래 오른쪽 → ③ 아래쪽 섬(2·3·4단) 전부 아래 오른쪽/가운데.
 * 어떤 섬 누르는 영역·꼬리표와도 겹치지 않는 첫 자리를 선택하며, 필요하면 캔버스 아래쪽으로 확장된다.
 */
internal fun placeCloudChaseRect(
    width: Float,
    height: Float,
    preferredRight: Float,
    preferredTop: Float,
    island3Bottom: Float,
    lowestIslandBottom: Float,
    obstacles: List<MapRect>,
    horizontalMin: Float,
    horizontalMax: Float,
    gap: Float,
): MapRect {
    val maxL = (horizontalMax - width).coerceAtLeast(horizontalMin)
    val rightAlignedX = (preferredRight - width).coerceIn(horizontalMin, maxL)
    val centeredX = ((horizontalMin + horizontalMax - width) / 2f).coerceIn(horizontalMin, maxL)
    val below3Y = max(preferredTop, island3Bottom + gap)
    val belowAllY = max(preferredTop, lowestIslandBottom + gap)
    val candidates = listOf(
        MapPoint(rightAlignedX, preferredTop),
        MapPoint(rightAlignedX, below3Y),
        MapPoint(rightAlignedX, belowAllY),
        MapPoint(centeredX, belowAllY),
    )
    val unboundedBounds = MapRect(
        left = horizontalMin,
        top = 0f,
        right = horizontalMax,
        bottom = belowAllY + height + gap * 4f,
    )
    return chooseNonOverlappingRect(candidates, width, height, obstacles, unboundedBounds)
}

/**
 * 지도 캔버스 한 장의 순수 배치 결과 (단위 dp, 스크롤 콘텐츠 원점 기준).
 * 화면(MapScreen)은 측정된 자식 크기를 넘겨 이 배치표를 그대로 배치하며,
 * 단위 테스트(AdventureMapTests)는 모든 언어·글꼴·화면 조합에서 꼬리표 ∩ 보이는 표시 = 0 을 검증한다.
 */
data class AdventureMapPlan(
    val layout: AdventureMapLayout,
    val islandHitRects: Map<Int, MapRect>,
    /** 섬마다 보이는 표시(숫자 원·별 줄) — "오늘은 여기!" 가 피하는 것(U16c) */
    val islandMarkRects: Map<Int, List<MapRect>>,
    val mixedRect: MapRect,
    val guguRect: MapRect?,
    val flagRect: MapRect?,
    val cloudRects: Map<Int, MapRect>,
    val hereTagRect: MapRect,
    val cloudChaseRect: MapRect?,
    val totalHeightDp: Float,
    /** 고른 배치에서 꼬리표가 보이는 표시와, 무지개·섬 누르는 영역이 서로 겹친 넓이 합 (0 이어야 정상) */
    val tagOverlap: Float,
    /** "오늘은 여기!" 가 V1 자리(구구 쪽 위)에 놓였는지 — 오늘이 2~19단인데 false 면 틈 최대로도 안 돼 기존 후보로 넘어간 것(U16b) */
    val hereAtV1: Boolean = false,
    /** V1 자리에서 가로로 옮긴 거리(dp, + 오른쪽) — 틈보다 먼저 옆으로 비킨 양(U16d) */
    val hereShiftDp: Float = 0f,
) {
    companion object {
        /** 섬 사이를 세로로 벌리는 단계 — 1.0(V1 그대로)부터 0.1씩 최대 3.0까지 (틈으로 안 될 때만) */
        val STRETCH_STEPS: List<Float> = (0..20).map { 1f + it * 0.1f }

        /** "오늘은 여기!" 가로 옮김 단위(설계) — 2·s (U16d) */
        const val HERE_SHIFT_STEP_DESIGN = 2f

        /** 한 곳에 끼우는 틈 크기 단계 (dp) — 8 부터 8 씩 최대 240 */
        val GAP_STEPS_DP: List<Float> = (1..30).map { it * 8f }

        /** 실제 겹침이 0 이 된 뒤 여유 여백(padded)만을 위해 더 벌릴 수 있는 틈 한도 (dp) */
        const val PADDING_ONLY_EXTRA_GAP_DP = 24f

        /** 오늘의 섬 중심에서 이만큼 위(설계 단위)를 자른다 — 이웃 섬(64 위)과 오늘의 섬 사이 */
        const val TODAY_GAP_CUT_OFFSET_DESIGN = 32f

        /** 무지개(760) 위 — 11단(684)과의 사이, 무지개 아래 — 9단(822)과의 사이 */
        val MIXED_GAP_CUTS_DESIGN: List<Float> = listOf(716f, 790f)

        fun compute(
            state: AdventureMapState,
            viewportWidthDp: Float,
            viewportHeightDp: Float,
            islandButtonSizes: Map<Int, MapSize>,
            mixedSize: MapSize,
            hereTagSize: MapSize,
            cloudChaseSize: MapSize?,
            numberFontScale: Float,
            hasHat: Boolean,
            cloudBadgeSize: MapSize? = null,
            flagSize: MapSize? = null,
        ): AdventureMapPlan {
            val baseScale = (viewportWidthDp.coerceAtLeast(1f) / AdventureMapSpec.DESIGN_WIDTH)
                .coerceAtMost(AdventureMapSpec.MAX_SCALE)
            val resolvedCloudSize = cloudBadgeSize ?: MapSize(44f * baseScale, 32f * baseScale)
            val resolvedFlagSize = flagSize ?: MapSize(30f * baseScale, 40f * baseScale)

            data class Trial(
                val layout: AdventureMapLayout,
                val islandHitRects: Map<Int, MapRect>,
                val islandMarkRects: Map<Int, List<MapRect>>,
                val mixedRect: MapRect,
                val guguRect: MapRect?,
                val flagRect: MapRect?,
                val cloudRects: Map<Int, MapRect>,
                val hereTagRect: MapRect,
                val rawOverlap: Float,
                val paddedOverlap: Float,
                /** 무지개 ∩ 섬 누르는 영역 넓이 — 0 보다 크면 무지개 위·아래에 틈을 끼운다 */
                val mixedIslandOverlap: Float,
                /** 꼬리표가 여백 포함 장애물과 겹친 넓이 — 0 보다 크면 오늘의 섬(또는 무지개) 자리에 틈을 끼운다 */
                val tagPaddedOverlap: Float,
                /** V1 자리만 볼 때, 화면 위·좌우 끝에 밀려 꼬리표가 구구 바로 위에 못 놓였는지(U16b) */
                val hereBlocked: Boolean = false,
                /** V1 가로 옮김(dp, + 오른쪽) — 옮김 0 자리(V1 x 를 캔버스 안으로 민 자리) 기준(U16d) */
                val hereShift: Float = 0f,
            ) {
                val clean: Boolean
                    get() = rawOverlap < AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA &&
                        paddedOverlap < AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA
            }

            /** [hereV1Only] 가 true 면 오늘의 섬(2~19단) "오늘은 여기!" 후보를 V1 자리 하나로만 둔다(U16b) */
            fun evaluate(stretch: Float, gaps: List<MapGap>, hereV1Only: Boolean = false): Trial {
                val layout = AdventureMapLayout.compute(
                    viewportWidthDp = viewportWidthDp,
                    viewportHeightDp = viewportHeightDp,
                    stretch = stretch,
                    gaps = gaps,
                )
                val s = layout.scale
                val edgePad = 8f
                val maxW = layout.viewportWidthDp
                val baseH = layout.contentHeightDp

                // 1. 2~19단 섬 누르는 영역 사각형
                val islandHitRects = linkedMapOf<Int, MapRect>()
                for (node in state.islands) {
                    val sz = islandButtonSizes[node.table]
                        ?: MapSize(AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s, AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s)
                    val c = layout.toScreen(node.position)
                    val left = (c.x - sz.width / 2f).coerceIn(0f, (maxW - sz.width).coerceAtLeast(0f))
                    val circleCenterOffsetY = (if (node.isToday) 28f else 25f) * s * numberFontScale
                    val top = (c.y - circleCenterOffsetY).coerceIn(0f, (baseH - sz.height).coerceAtLeast(0f))
                    islandHitRects[node.table] = MapRect(left, top, left + sz.width, top + sz.height)
                }

                // 2. 무지개(섞어서) 누르는 영역 — 무지개 그림 중심에서 30·s 위가 위 끝
                val mixedCenter = layout.toScreen(AdventureMapSpec.RAINBOW_POS)
                val mixedLeft = (mixedCenter.x - mixedSize.width / 2f)
                    .coerceIn(edgePad, (maxW - mixedSize.width - edgePad).coerceAtLeast(edgePad))
                val mixedTop = (mixedCenter.y - 30f * s)
                    .coerceIn(4f, (baseH - mixedSize.height).coerceAtLeast(0f))
                val mixedRect = MapRect(mixedLeft, mixedTop, mixedLeft + mixedSize.width, mixedTop + mixedSize.height)

                // 3. 출발 깃발 · 구구 · 먹구름 딱지
                val node2 = state.islands.firstOrNull { it.hasFlag }
                val flagRect = if (node2 != null) {
                    val c = layout.toScreen(node2.position)
                    val fx = (c.x + 22f * s).coerceIn(0f, (maxW - resolvedFlagSize.width).coerceAtLeast(0f))
                    val fy = (c.y - 58f * s).coerceIn(0f, (baseH - resolvedFlagSize.height).coerceAtLeast(0f))
                    MapRect(fx, fy, fx + resolvedFlagSize.width, fy + resolvedFlagSize.height)
                } else {
                    null
                }

                val todayLand = state.islands.firstOrNull { it.isToday }
                val guguSize = 66f * s
                val guguRect = if (todayLand != null) {
                    val c = layout.toScreen(todayLand.position)
                    val onLeft = AdventureMapSpec.guguOnLeft(todayLand.table)
                    val gx = if (onLeft) c.x - 82f * s else c.x + 16f * s
                    val gy = c.y - 64f * s
                    val cx = gx.coerceIn(4f, (maxW - guguSize - 4f).coerceAtLeast(4f))
                    val cy = gy.coerceIn(4f, (baseH - guguSize - 4f).coerceAtLeast(4f))
                    MapRect(cx, cy, cx + guguSize, cy + guguSize)
                } else {
                    null
                }

                val cloudRects = linkedMapOf<Int, MapRect>()
                for (node in state.islands) {
                    val side = AdventureMapSpec.cloudSide(node) ?: continue
                    val c = layout.toScreen(node.position)
                    val cx = when (side) {
                        AdventureMapSpec.Side.RIGHT -> c.x + 14f * s
                        AdventureMapSpec.Side.LEFT -> c.x - 58f * s
                        AdventureMapSpec.Side.TOP -> c.x - resolvedCloudSize.width / 2f
                    }
                    val cy = when (side) {
                        AdventureMapSpec.Side.TOP -> c.y - 66f * s
                        else -> c.y - 60f * s
                    }
                    val lx = cx.coerceIn(0f, (maxW - resolvedCloudSize.width).coerceAtLeast(0f))
                    val ty = cy.coerceIn(0f, (baseH - resolvedCloudSize.height).coerceAtLeast(0f))
                    cloudRects[node.table] = MapRect(lx, ty, lx + resolvedCloudSize.width, ty + resolvedCloudSize.height)
                }

                // 4. "오늘은 여기!" 꼬리표 — 보이는 것(숫자 원·별 줄·먹구름 딱지·깃발·구구·무지개·열기구)만 피한다.
                //    누르면 오늘의 섬이 열리고 섬 단추보다 위 층이라, 다른 섬 누르는 영역의 빈 여백 위에 걸쳐도 꼬리표가 탭을 받는다(U16c)
                val tw = hereTagSize.width
                val th = hereTagSize.height
                val gap = 4f
                val canvasMinX = max(edgePad, layout.originX + 4f * s)
                val canvasMaxX = min(maxW - edgePad, layout.originX + layout.canvasWidthDp - 4f * s)
                    .coerceAtLeast(canvasMinX)
                val lowestIslandBottom = islandHitRects.values.maxOf { it.bottom }
                val tagBounds = MapRect(
                    left = canvasMinX,
                    top = 4f,
                    right = canvasMaxX,
                    bottom = max(baseH - 4f, lowestIslandBottom + th + 24f),
                )

                val guguWithHat = guguRect?.let {
                    val hatPad = if (hasHat) 14f * s else 2f * s
                    MapRect(it.left, it.top - hatPad, it.right, it.bottom)
                }

                // 섬마다 보이는 표시(숫자 원·별 줄) — 꼬리표는 섬 단추보다 위 층에서 탭을 받으므로(U16c) 누르는 영역의 빈 여백은 장애물이 아니다
                val islandMarks = state.islands.associate { node ->
                    node.table to AdventureMapSpec.islandMarkRects(node, islandHitRects.getValue(node.table), s, numberFontScale)
                }

                // 여백 포함 장애물(시각적 여유 확보용) & 순수 충돌 검사 장애물(보이는 표시와 0 겹침 검증용)
                val paddedObstacles = buildList {
                    islandMarks.values.forEach { marks -> marks.forEach { add(it.expanded(4f * s)) } }
                    cloudRects.values.forEach { add(it.expanded(4f)) }
                    if (flagRect != null) add(flagRect.expanded(4f))
                    if (guguWithHat != null) add(guguWithHat)
                    add(mixedRect.expanded(4f))
                    // 열기구 장식은 누르는 곳이 아니라 여유 여백으로만 피한다(꼬리표가 그림을 덮지 않게)
                    add(AdventureMapSpec.balloonRect(layout))
                }
                val strictObstacles = buildList {
                    // 모든 섬의 보이는 표시(숫자 원·별 줄) + 무지개("섞어서" 꼬리표 포함) + 구구·먹구름 딱지·깃발
                    islandMarks.values.forEach { addAll(it) }
                    cloudRects.values.forEach { add(it) }
                    if (flagRect != null) add(flagRect)
                    if (guguWithHat != null) add(guguWithHat)
                    add(mixedRect)
                }

                // V1 자리(구구 쪽 위) — 오늘의 섬이 2~19단이면 늘 여기를 먼저(U16b 는 여기만) 본다
                val hereV1 = if (todayLand != null && guguRect != null) {
                    AdventureMapSpec.hereTagV1TopLeft(
                        islandCenter = layout.toScreen(todayLand.position),
                        guguTop = guguRect.top,
                        guguOnLeft = AdventureMapSpec.guguOnLeft(todayLand.table),
                        tagWidth = tw,
                        tagHeight = th,
                        scale = s,
                        hasHat = hasHat,
                    )
                } else {
                    null
                }

                // U16d: V1 만 볼 때는 세로는 V1 그대로, 가로만 2·s 씩 옮긴 후보(구구 가운데를 늘 덮는 범위)를 작은 옮김부터 본다
                val hereShifts = if (hereV1Only && hereV1 != null && guguRect != null) {
                    hereTagShiftCandidates(
                        v1 = hereV1,
                        tagWidth = tw,
                        tagHeight = th,
                        guguCenterX = guguRect.centerX,
                        minLeft = tagBounds.left,
                        maxLeft = tagBounds.right - tw,
                        step = HERE_SHIFT_STEP_DESIGN * s,
                        obstacles = paddedObstacles,
                    )
                } else {
                    null
                }
                val candidates = when {
                    hereShifts != null && hereShifts.isNotEmpty() -> hereShifts
                    hereV1Only && hereV1 != null -> listOf(hereV1)
                    todayLand != null && guguRect != null -> {
                        val ownRect = islandHitRects.getValue(todayLand.table)
                        val c = layout.toScreen(todayLand.position)
                        val hatTop = guguRect.top - (if (hasHat) 16f * s else 2f * s)
                        val belowY = ownRect.bottom + 6f
                        val aboveY = hatTop - th - gap
                        listOf(
                            // ① 시제품 기본 자리: 구구 모자 바로 위(가운데 · 오른쪽 끝 맞춤 · 왼쪽 끝 맞춤)
                            MapPoint(guguRect.centerX - tw / 2f, aboveY),
                            MapPoint(guguRect.right - tw, aboveY),
                            MapPoint(guguRect.left, aboveY),
                            // ② 섬 아래 빈 공간 (가운데 · 왼쪽 맞춤 · 오른쪽 맞춤 — 위 섬 꼬리표로 오해되지 않게 가운데 위보다 먼저)
                            MapPoint(c.x - tw / 2f, belowY),
                            MapPoint(ownRect.left, belowY),
                            MapPoint(ownRect.right - tw, belowY),
                            // ③ 섬 숫자 원 바로 위
                            MapPoint(c.x - tw / 2f, ownRect.top - th - 6f),
                            // ④ 섬 오른쪽·왼쪽 빈 공간
                            MapPoint(guguRect.right + 6f, c.y - th / 2f),
                            MapPoint(ownRect.left - tw - 8f, c.y - th / 2f),
                            MapPoint(ownRect.right + 8f, c.y - th / 2f),
                            // ⑤ 캔버스 가로 가운데 기준 아래 빈 공간 (큰 글꼴 2줄 꼬리표 대응)
                            MapPoint((canvasMinX + canvasMaxX - tw) / 2f, belowY),
                            // ⑥ U16 하늘 구간까지 섬이 촘촘해져 더한 자리: 구구 옆(가운데 높이) · 숫자 원 위 왼쪽/오른쪽 맞춤 · 구구 위 캔버스 끝 맞춤
                            MapPoint(guguRect.left - tw - 6f, guguRect.centerY - th / 2f),
                            MapPoint(guguRect.right + 6f, guguRect.centerY - th / 2f),
                            MapPoint(ownRect.left, ownRect.top - th - 6f),
                            MapPoint(ownRect.right - tw, ownRect.top - th - 6f),
                            MapPoint(canvasMinX, aboveY),
                            MapPoint(canvasMaxX - tw, aboveY),
                            MapPoint(canvasMinX, belowY),
                            MapPoint(canvasMaxX - tw, belowY),
                        )
                    }
                    state.mixedToday -> {
                        val below = mixedRect.bottom + gap
                        listOf(
                            MapPoint(mixedRect.right + 8f, mixedRect.centerY - th / 2f),
                            MapPoint(mixedRect.right + 8f, mixedRect.top + 4f),
                            MapPoint(mixedRect.centerX - tw / 2f, below),
                            MapPoint(mixedRect.left, below),
                            MapPoint(mixedRect.centerX - tw / 2f, mixedRect.top - th - gap),
                            MapPoint((canvasMinX + canvasMaxX - tw) / 2f, below),
                        )
                    }
                    else -> listOf(MapPoint(canvasMinX, 4f))
                }

                val hereTagRect = chooseNonOverlappingRect(candidates, tw, th, paddedObstacles, tagBounds)
                // 구구 가운데를 덮으면서 캔버스 안에 들어가는 가로 자리가 없거나, 화면 위 끝에 밀려 위로 못 올라갔으면 V1 자리가 막힌 것
                val hereBlocked = hereV1Only && hereV1 != null && (
                    hereShifts.isNullOrEmpty() || hereTagRect.top > hereV1.y + 0.01f
                    )
                val hereShift = if (hereV1Only && hereShifts?.isNotEmpty() == true) hereTagRect.left - hereShifts.first().x else 0f
                val tagStrictOverlap = strictObstacles.sumOf { hereTagRect.overlapArea(it).toDouble() }.toFloat()
                val tagPaddedOverlap = paddedObstacles.sumOf { hereTagRect.overlapArea(it).toDouble() }.toFloat()
                // 무지개(꼬리표 포함)가 2~19단 섬 누르는 영역과 겹치는지, 섬 누르는 영역끼리 겹치는지도 함께 본다
                val mixedIslandOverlap = islandHitRects.values.sumOf {
                    mixedRect.overlapArea(it).toDouble()
                }.toFloat()
                val portalIslandOverlap = mixedIslandOverlap + islandHitRects.values.toList().let { rects ->
                    var sum = 0f
                    for (i in rects.indices) for (j in i + 1 until rects.size) sum += rects[i].overlapArea(rects[j])
                    sum
                }
                val rawOverlap = tagStrictOverlap + portalIslandOverlap
                val paddedOverlap = tagPaddedOverlap + portalIslandOverlap

                return Trial(
                    layout = layout,
                    islandHitRects = islandHitRects,
                    islandMarkRects = islandMarks,
                    mixedRect = mixedRect,
                    guguRect = guguRect,
                    flagRect = flagRect,
                    cloudRects = cloudRects,
                    hereTagRect = hereTagRect,
                    rawOverlap = rawOverlap,
                    paddedOverlap = paddedOverlap,
                    mixedIslandOverlap = mixedIslandOverlap,
                    tagPaddedOverlap = tagPaddedOverlap,
                    hereBlocked = hereBlocked,
                    hereShift = hereShift,
                )
            }

            fun better(a: Trial, b: Trial?): Boolean =
                b == null || a.rawOverlap < b.rawOverlap ||
                    (a.rawOverlap == b.rawOverlap && a.paddedOverlap < b.paddedOverlap)

            // 틈을 끼울 자리 — 오늘의 섬 바로 위(구구·꼬리표 자리) · 무지개 위아래
            val todayCut = state.islands.firstOrNull { it.isToday }
                ?.let { it.position.y - TODAY_GAP_CUT_OFFSET_DESIGN }
            val eps = AdventureMapSpec.NEGLIGIBLE_OVERLAP_AREA

            fun mixedGaps(gap: Float): List<MapGap> =
                if (gap > 0f) MIXED_GAP_CUTS_DESIGN.map { MapGap(it, gap) } else emptyList()

            /**
             * ⓪ U16b: 오늘이 2~19단이면 "오늘은 여기!" 는 늘 V1 자리(구구 쪽 위). 겹치면 다른 후보로 옮기지 않고
             * 먼저 가로만 2·s 씩 옆으로 비켜 보고(U16d, evaluate 안 hereTagShiftCandidates), 그래도 안 되면
             * 오늘의 섬 바로 위(섬 y−32)의 틈을 8 씩 최대 240 까지 키워 위쪽 이웃 섬·장식을 위로 밀어 자리를 만든다(틈마다 옮김 0 부터 다시).
             * 기본 글꼴도 같다. 무지개가 섬과 겹치면(큰 글꼴) 무지개 위아래 틈을 먼저 정한다. 끝까지 안 되면 null → 기존 후보 순서.
             */
            fun searchHereAtV1(): Trial? {
                val cut = todayCut ?: return null
                val first = evaluate(1f, emptyList(), hereV1Only = true)
                if (first.hereBlocked) return null
                if (first.clean) return first
                var mixedGap = 0f
                if (first.mixedIslandOverlap >= eps) {
                    mixedGap = GAP_STEPS_DP.firstOrNull { gap ->
                        evaluate(1f, mixedGaps(gap), hereV1Only = true).mixedIslandOverlap < eps
                    } ?: return null
                }
                for (gap in listOf(0f) + GAP_STEPS_DP) {
                    val gaps = mixedGaps(mixedGap) + if (gap > 0f) listOf(MapGap(cut, gap)) else emptyList()
                    val trial = evaluate(1f, gaps, hereV1Only = true)
                    if (trial.hereBlocked) return null
                    if (trial.clean) return trial
                }
                return null
            }

            val atV1 = searchHereAtV1()
            var best: Trial? = atV1
            // ① 세로 벌림(stretch)은 마지막 수단: 먼저 1.0 에서 겹치는 곳에만 틈을 끼워 보고, 그래도 안 되면 0.1 씩 늘린다
            if (atV1 == null) stretchLoop@ for (stretch in STRETCH_STEPS) {
                val plain = evaluate(stretch, emptyList())
                if (better(plain, best)) best = plain
                if (plain.clean) break
                val cuts = buildList {
                    if (plain.tagPaddedOverlap >= eps) {
                        if (todayCut != null) add(todayCut)
                        if (state.mixedToday) addAll(MIXED_GAP_CUTS_DESIGN)
                    }
                    if (plain.mixedIslandOverlap >= eps) addAll(MIXED_GAP_CUTS_DESIGN)
                }.distinct()
                var firstCleanGap: Float? = null
                if (cuts.isNotEmpty()) {
                    for (gap in GAP_STEPS_DP) {
                        val trial = evaluate(stretch, cuts.map { MapGap(it, gap) })
                        if (better(trial, best)) best = trial
                        if (trial.clean) break@stretchLoop
                        if (trial.rawOverlap < eps) {
                            // 실제 겹침은 0 이고 여유 여백만 모자라면 틈을 더 벌리지 않는다 — 여백 때문에 벌리는 건 +24dp 까지
                            val clean = firstCleanGap
                            if (clean == null) {
                                firstCleanGap = gap
                            } else if (gap >= clean + PADDING_ONLY_EXTRA_GAP_DP - 0.001f) {
                                break@stretchLoop
                            }
                        }
                    }
                }
                if (firstCleanGap != null || plain.rawOverlap < eps) break
            }

            val chosen = best!!
            val layout = chosen.layout
            val s = layout.scale

            // 5. 먹구름 쫓기 단추 — 캔버스 안 V1 자리(오른쪽 12, 위 1278·s·stretch) 우선, 겹치면 아래로 이동·확장
            val cloudChaseRect = if (cloudChaseSize != null) {
                val canvasRightEdge = layout.toScreen(
                    AdventureMapSpec.DESIGN_WIDTH - AdventureMapSpec.CLOUD_CHASE_RIGHT_INSET_DESIGN,
                    0f,
                ).x
                val preferredRight = min(canvasRightEdge, layout.viewportWidthDp - 12f)
                val preferredTop = layout.toScreen(0f, AdventureMapSpec.CLOUD_CHASE_TOP_DESIGN).y
                val island3Bottom = chosen.islandHitRects.getValue(3).bottom
                val lowestIslandBottom = chosen.islandHitRects.values.maxOf { it.bottom }
                val ccObstacles = buildList {
                    chosen.islandHitRects.values.forEach { add(it.expanded(6f)) }
                    add(chosen.mixedRect.expanded(4f))
                    add(chosen.hereTagRect.expanded(4f))
                    chosen.guguRect?.let { add(it.expanded(4f)) }
                    chosen.flagRect?.let { add(it.expanded(4f)) }
                    chosen.cloudRects.values.forEach { add(it.expanded(4f)) }
                }
                placeCloudChaseRect(
                    width = cloudChaseSize.width,
                    height = cloudChaseSize.height,
                    preferredRight = preferredRight,
                    preferredTop = preferredTop,
                    island3Bottom = island3Bottom,
                    lowestIslandBottom = lowestIslandBottom,
                    obstacles = ccObstacles,
                    horizontalMin = max(12f, layout.originX + 4f * s),
                    horizontalMax = min(layout.viewportWidthDp - 12f, layout.originX + layout.canvasWidthDp - 4f * s)
                        .coerceAtLeast(12f),
                    gap = 8f,
                )
            } else {
                null
            }

            val totalHeightDp = max(
                layout.contentHeightDp,
                max(chosen.hereTagRect.bottom + 8f, (cloudChaseRect?.bottom ?: 0f) + 10f),
            )

            return AdventureMapPlan(
                layout = layout,
                islandHitRects = chosen.islandHitRects,
                islandMarkRects = chosen.islandMarkRects,
                mixedRect = chosen.mixedRect,
                guguRect = chosen.guguRect,
                flagRect = chosen.flagRect,
                cloudRects = chosen.cloudRects,
                hereTagRect = chosen.hereTagRect,
                cloudChaseRect = cloudChaseRect,
                totalHeightDp = totalHeightDp,
                tagOverlap = chosen.rawOverlap,
                hereAtV1 = atV1 != null,
                hereShiftDp = atV1?.hereShift ?: 0f,
            )
        }
    }
}
