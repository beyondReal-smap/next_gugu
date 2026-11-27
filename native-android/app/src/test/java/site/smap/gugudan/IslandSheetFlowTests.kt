package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.PushRoute
import site.smap.gugudan.features.map.AdventureMapSpec
import site.smap.gugudan.features.map.MapIslandNode
import site.smap.gugudan.features.map.MapRect
import site.smap.gugudan.store.AppTab
import site.smap.gugudan.store.IslandPick
import site.smap.gugudan.store.Router
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * U16c(대표님 11-27) — 섬 시트 ① 배우기 "표 보고 외우기"는 섬 시트가 닫힌 뒤 새 표 시트로 뜨고,
 * 표 시트 [뒤로]는 그 단 섬 시트로, 아래로 끌기·[N단 연습]은 그냥 닫힌다. 두 시트는 동시에 열리지 않는다.
 * 화면은 시트가 다 내려간 뒤에 이 Router 함수를 부른다(IslandSheet·TableSheet 의 hide → invokeOnCompletion).
 */
class IslandSheetFlowTests {

    @Test fun studyOpensTableSheetAfterIslandSheetAndBackReturnsToThatIsland() {
        val r = Router()
        r.openIsland(IslandPick.Table(7))
        assertEquals(AppTab.MAP, r.tab)
        assertEquals(IslandPick.Table(7), r.islandSheet)
        assertNull(r.tableSheet)

        // 배우기 → 섬 시트 자리는 비고 표 시트만
        r.openTableSheet(7)
        assertNull(r.islandSheet)
        assertEquals(7, r.tableSheet)

        // [뒤로] → 표 시트는 닫히고 같은 단 섬 시트가 다시
        r.backToIsland(7)
        assertNull(r.tableSheet)
        assertEquals(IslandPick.Table(7), r.islandSheet)
        assertEquals(AppTab.MAP, r.tab)

        // 10~19단도 같은 흐름
        r.openTableSheet(19)
        r.backToIsland(19)
        assertEquals(IslandPick.Table(19), r.islandSheet)
    }

    @Test fun dragDismissAndPracticeCloseTableSheetWithoutReturningToIsland() {
        val r = Router()
        r.openIsland(IslandPick.Table(5))
        r.openTableSheet(5)
        r.closeTableSheet()
        assertNull(r.tableSheet)
        assertNull(r.islandSheet, "닫기는 섬 시트로 돌아가지 않음")
    }

    @Test fun otherEntriesCloseTableSheetFirst() {
        // 홈 말풍선 등으로 다른 섬을 열면 표 시트는 닫힌다(두 시트 동시 없음)
        val r = Router()
        r.openTableSheet(8)
        r.openIsland(IslandPick.Mixed)
        assertNull(r.tableSheet)
        assertEquals(IslandPick.Mixed, r.islandSheet)

        // 알림 이동은 떠 있는 표 시트도 닫는다
        r.openTableSheet(8)
        r.follow(PushRoute.HOME, isPremium = true)
        assertNull(r.tableSheet)
        assertNull(r.islandSheet)
        assertEquals(AppTab.HOME, r.tab)

        assertFailsWith<IllegalArgumentException> { r.openTableSheet(1) }
        assertFailsWith<IllegalArgumentException> { r.openTableSheet(20) }
    }

    /** 꼬리표가 피하는 섬 표시 — 숫자 원(+그림자)·별 줄이 누르는 영역 안 가로 가운데·위 맞춤 */
    @Test fun islandMarksSitInsideHitAreaTopCentered() {
        val s = 1.1f
        val hit = MapRect(100f, 200f, 100f + 64f * s, 200f + 70f * s)
        val node = MapIslandNode(
            table = 8, stars = 2, isToday = false, isFog = false, hasFlag = false, hasCloud = false,
            position = AdventureMapSpec.islandPosition(8),
        )
        val marks = AdventureMapSpec.islandMarkRects(node, hit, s, numberFontScale = 1f)
        assertEquals(2, marks.size)
        val (circle, strip) = marks
        assertEquals(hit.top, circle.top)
        assertEquals(46f * s, circle.width, 0.001f)
        assertEquals(46f * s + 3f * s, circle.height, 0.001f)
        assertEquals(hit.centerX, circle.centerX, 0.001f)
        assertEquals(hit.top + 46f * s + 2f * s, strip.top, 0.001f)
        assertEquals((13f * 3 + 12f) * s + 2f, strip.width, 0.001f)
        assertEquals(hit.centerX, strip.centerX, 0.001f)
        // 누르는 영역 좌우 빈 여백은 표시가 아니다
        assertTrue(circle.left > hit.left && strip.left > hit.left)

        val noStars = AdventureMapSpec.islandMarkRects(node.copy(stars = 0), hit, s, 1f)
        assertEquals(1, noStars.size)
    }
}
