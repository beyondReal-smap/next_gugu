package site.smap.gugudan.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.services.Haptics

// 공용 UI 컴포넌트 (iOS Components.swift 이식) — 옛 보라 GGButton·ggCard·ChoiceChips 는 U15 에서 월드 부품(WorldButtons.kt·WorldControls.kt)으로 옮기고 지웠다

/** 눌림 스케일 탭 컨테이너 (카드형 탭 영역) */
@Composable
fun PressableCard(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** TalkBack 동작 이름 — "두 번 탭하여 <이름>" 으로 읽힌다 (iOS accessibilityHint 대응) */
    onClickLabel: String? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f, spring(dampingRatio = 0.6f), label = "press")
    Box(
        modifier
            .scale(scale)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClickLabel = onClickLabel) {
                Haptics.impactLight()
                onClick()
            }
    ) { content() }
}

/**
 * 진행 막대 (iOS GaugeBar 대응) — 세션 문제·시간 게이지, 업적 상세 진행에서 사용.
 * 월드 막대: track 바탕 + line 2dp 테두리, 채움은 ok(시간이 급할 때만 호출부가 빨강을 넘긴다).
 */
@Composable
fun GaugeBar(progress: Double, height: Dp = 10.dp, color: Color? = null) {
    val world = LocalWorld.current
    val p by animateFloatAsState(progress.coerceIn(0.0, 1.0).toFloat(), spring(stiffness = 120f), label = "gauge")
    Box(
        Modifier.fillMaxWidth().height(height).clip(CircleShape).background(world.track)
            .border(2.dp, world.line, CircleShape),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(p).clip(CircleShape).background(color ?: world.ok))
    }
}

/** 마스터리 별점 — 섬 시트 머리와 같은 별 그림(못 받은 별은 흐리게) */
@Composable
fun StarsView(count: Int, max: Int = 3, size: Dp = 14.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(max) { i ->
            Image(
                painter = painterResource(R.drawable.game_star),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size).alpha(if (i < count) 1f else 0.2f),
            )
        }
    }
}

/** 태블릿에서 한 줄이 지나치게 길어지지 않게 콘텐츠 폭을 제한하고 가운데 둔다 (iOS readableWidth) */
fun Modifier.readableWidth(max: Dp = 640.dp): Modifier =
    this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max).fillMaxWidth()

/**
 * 스파크라인 (iOS Sparkline.swift 이식) — 보호자 리포트 최근 정확도 추이에서 사용.
 * 월드 그래프(U15 2절): 선은 lav, 젤리 판처럼 line 테두리를 둘러 낮(흰 판)·밤(남색 판) 모두 또렷하게,
 * 기준선은 text3 점선, 마지막 점은 lav 원 + line 테두리.
 */
@Composable
fun Sparkline(
    data: List<Int>,
    modifier: Modifier = Modifier,
    // 고정 y축 범위. null 이면 데이터의 min~max 에 맞춘다.
    // 정확도처럼 눈금 자체에 의미가 있는 값은 반드시 고정해야 한다.
    lowerBound: Float? = null,
    upperBound: Float? = null,
    // 해석 기준선 (예: 정확도 50%). 범위 안에 있을 때만 그린다.
    baseline: Float? = null,
    // 마지막 값에 점을 찍어 "현재"를 집어 준다
    markLast: Boolean = false,
) {
    val world = LocalWorld.current
    val c = world.lav
    val edge = world.line
    val dash = world.text3
    Canvas(modifier) {
        if (data.size < 2) return@Canvas
        val low = lowerBound ?: data.min().toFloat()
        val high = maxOf(low + 1f, upperBound ?: data.max().toFloat())
        fun yFor(value: Float) =
            size.height - ((value - low) / (high - low)).coerceIn(0f, 1f) * size.height
        val stepX = size.width / (data.size - 1)
        val pts = data.mapIndexed { i, v -> Offset(i * stepX, yFor(v.toFloat())) }
        if (baseline != null && baseline > low && baseline < high) {
            val y = yFor(baseline)
            drawLine(
                dash, Offset(0f, y), Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
        }
        val fill = Path().apply {
            moveTo(pts.first().x, size.height)
            pts.forEach { lineTo(it.x, it.y) }
            lineTo(pts.last().x, size.height)
            close()
        }
        drawPath(fill, c.copy(alpha = 0.25f))
        val line = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(line, edge, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(line, c, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (markLast) {
            drawCircle(edge, radius = 5.5.dp.toPx(), center = pts.last())
            drawCircle(c, radius = 3.5.dp.toPx(), center = pts.last())
        }
    }
}
