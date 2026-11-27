package site.smap.gugudan.designsystem

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 월드 풀밭 언덕 — 가운데 꼭대기가 [topPx], 양 끝이 [dropPx] 만큼 낮은 둥근 언덕을 화면 폭 끝까지(좌우 60dp 더) 그리고
 * 그 아래를 [bottomPx] 까지 grass → grass2 로 채운 뒤 위 테두리를 line 으로 긋는다.
 * 홈 마당 바탕(HomeScreen YardBackdrop)과 지도 맨 아래 땅(MapScreen, U16)이 같은 모양·색을 쓴다.
 */
fun DrawScope.drawWorldHill(world: WorldColors, topPx: Float, dropPx: Float, bottomPx: Float = size.height) {
    val left = -60.dp.toPx()
    val right = size.width + 60.dp.toPx()
    val midX = size.width / 2f

    val edgePath = Path().apply {
        moveTo(left, topPx + dropPx)
        cubicTo(
            left, topPx + dropPx * 0.45f,
            midX - (midX - left) * 0.55f, topPx,
            midX, topPx,
        )
        cubicTo(
            midX + (right - midX) * 0.55f, topPx,
            right, topPx + dropPx * 0.45f,
            right, topPx + dropPx,
        )
    }
    val fillPath = Path().apply {
        addPath(edgePath)
        lineTo(right, bottomPx)
        lineTo(left, bottomPx)
        close()
    }
    val hillHeight = (size.height - topPx).coerceAtLeast(1f)
    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(world.grass, world.grass2),
            startY = topPx,
            endY = topPx + hillHeight * 0.35f,
        ),
    )
    drawPath(
        path = edgePath,
        color = world.line,
        style = Stroke(width = 3.dp.toPx()),
    )
}
