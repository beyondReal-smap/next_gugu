package site.smap.gugudan.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.Problems
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

// 재디자인 V1 "구구의 모험 지도" 아이 화면 색 토큰·젤리 판·칩·격자·원·그림 이름 (계획서 3-0, 5-3 — iOS WorldTheme.swift · Layout.swift 대응)

data class WorldColors(
    /** 외곽선(3dp)과 블러 없는 아래 그림자(5dp) */
    val line: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    /** 홈·지도 하늘 바탕 세로 그라데이션 */
    val sky1: Color,
    val sky2: Color,
    val sky3: Color,
    /** 홈 언덕과 땅 */
    val grass: Color,
    val grass2: Color,
    /** 판, 시트, 탭 바 */
    val paper: Color,
    val paper2: Color,
    /** 보물 탭 바탕 (위 그라데이션 creamTop → 아래 cream) */
    val cream: Color,
    val creamTop: Color,
    /** 진행 고리·XP 막대·점선 트랙 */
    val track: Color,
    /** 누르면 시작하는 것에만 (게임 이름판, ▶, 오늘의 섬 숫자, 켜진 탭) */
    val sun: Color,
    /** 미션 진행 고리·완료 표시 */
    val ok: Color,
    /** 이번 주 도장 */
    val pink: Color,
    /** 착용 중 옷장 칸 */
    val mint: Color,
    /** 레벨·XP */
    val lav: Color,
    /** 오답·경고 배지 */
    val danger: Color,
    /** 구구 계단 문 바탕 그라데이션 */
    val stairs1: Color,
    val stairs2: Color,
    /** 구구 몬스터 문 바탕 그라데이션 */
    val monster1: Color,
    val monster2: Color,
    /** 구구 빙고 문 바탕 그라데이션 */
    val bingo1: Color,
    val bingo2: Color,
    /** 구구 기차 문 바탕 그라데이션 */
    val train1: Color,
    val train2: Color,
    /** sun·lav·흰 숫자 원 등 밝은 고정 색 위 고정 남색 글자 */
    val ink: Color,
    val isDark: Boolean,
) {
    /** 홈·지도 하늘 바탕 세로 그라데이션 (위 → 아래) */
    val skyGradient: Brush get() = Brush.verticalGradient(listOf(sky1, sky2, sky3))
    /** 구구 계단 문 바탕 그라데이션 (위 → 아래) */
    val stairsDoor: Brush get() = Brush.verticalGradient(listOf(stairs1, stairs2))
    /** 구구 몬스터 문 바탕 그라데이션 (위 → 아래) */
    val monsterDoor: Brush get() = Brush.verticalGradient(listOf(monster1, monster2))
    /** 구구 빙고 문 바탕 그라데이션 (위 → 아래) */
    val bingoDoor: Brush get() = Brush.verticalGradient(listOf(bingo1, bingo2))
    /** 구구 기차 문 바탕 그라데이션 (위 → 아래) */
    val trainDoor: Brush get() = Brush.verticalGradient(listOf(train1, train2))
}

val DayWorldColors = WorldColors(
    line = Color(0xFF2B2D5E),
    text = Color(0xFF2B2D5E),
    text2 = Color(0xFF5B6092),
    text3 = Color(0xFF98A0C6),
    sky1 = Color(0xFF79CBFF),
    sky2 = Color(0xFFBDE7FF),
    sky3 = Color(0xFFEDF9FF),
    grass = Color(0xFF93DE72),
    grass2 = Color(0xFF62C760),
    paper = Color(0xFFFFFFFF),
    paper2 = Color(0xFFF3F7FD),
    cream = Color(0xFFFFF5DC),
    creamTop = Color(0xFFFFE9B8),
    track = Color(0xFFE1E8F4),
    sun = Color(0xFFFFD45C),
    ok = Color(0xFF1FAE6E),
    pink = Color(0xFFFF9DBB),
    mint = Color(0xFF7FE3B4),
    lav = Color(0xFFB3B1F7),
    danger = Color(0xFFD03B3B),
    stairs1 = Color(0xFFBFE6FF),
    stairs2 = Color(0xFFEAF7FF),
    monster1 = Color(0xFFBFF0D2),
    monster2 = Color(0xFFE9FBF0),
    bingo1 = Color(0xFFFFD9EB),
    bingo2 = Color(0xFFFFF0F7),
    train1 = Color(0xFFFFE9B8),
    train2 = Color(0xFFFFF7E3),
    ink = Color(0xFF2B2D5E),
    isDark = false,
)

/** 밤 테마 — line 은 바탕에 묻히지 않게 판(#283170)보다 어두운 #0F1236 (계획서 3-0) */
val NightWorldColors = WorldColors(
    line = Color(0xFF0F1236),
    text = Color(0xFFF4F6FF),
    text2 = Color(0xFFC3C9F2),
    text3 = Color(0xFF8C94CC),
    sky1 = Color(0xFF161A4A),
    sky2 = Color(0xFF2A3379),
    sky3 = Color(0xFF4352A6),
    grass = Color(0xFF3E9A6C),
    grass2 = Color(0xFF2B7756),
    paper = Color(0xFF283170),
    paper2 = Color(0xFF333E86),
    cream = Color(0xFF333E86),
    creamTop = Color(0xFF1E2360),
    track = Color(0xFF3D4892),
    sun = Color(0xFFFFD45C),
    ok = Color(0xFF1FAE6E),
    pink = Color(0xFFFF9DBB),
    mint = Color(0xFF7FE3B4),
    lav = Color(0xFFB3B1F7),
    danger = Color(0xFFD03B3B),
    stairs1 = Color(0xFF2F4FA0),
    stairs2 = Color(0xFF4366B8),
    monster1 = Color(0xFF256B58),
    monster2 = Color(0xFF318469),
    bingo1 = Color(0xFF5B357A),
    bingo2 = Color(0xFF764799),
    train1 = Color(0xFF6A4A22),
    train2 = Color(0xFF86602E),
    ink = Color(0xFF2B2D5E),
    isDark = true,
)

val LocalWorld = staticCompositionLocalOf { DayWorldColors }

/**
 * 젤리 판 모양 (계획서 3-0) — line 3dp 테두리 + 아래로 5dp 어긋난 블러 없는 line 그림자, 모서리 22~28dp.
 * drawBehind 를 clip 앞에 두어 아래쪽 오프셋 그림자가 잘리지 않는다.
 */
@Composable
fun Modifier.worldCard(
    radius: Dp = 24.dp,
    fill: Color? = null,
    brush: Brush? = null,
    borderWidth: Dp = 3.dp,
    shadowOffset: Dp = 5.dp,
): Modifier {
    val world = LocalWorld.current
    val bg = fill ?: world.paper
    val line = world.line
    val shape = RoundedCornerShape(radius)
    val surface = if (brush != null) {
        Modifier.background(brush, shape)
    } else {
        Modifier.background(bg, shape)
    }
    return this
        .drawBehind {
            val r = radius.toPx()
            val dy = shadowOffset.toPx()
            drawRoundRect(
                color = line,
                topLeft = Offset(0f, dy),
                size = size,
                cornerRadius = CornerRadius(r, r),
            )
        }
        .clip(shape)
        .then(surface)
        .border(borderWidth, line, shape)
}

/**
 * 섬 시트 타일 테두리 (iOS worldTile 대응) — 안쪽 칸(바탕색)을 잘라 담고 line 2.5dp 테두리 + 아래 4dp 그림자.
 * drawBehind 를 clip 앞에 두어 그림자가 잘리지 않고, border 는 안쪽 내용 위에 그려진다.
 */
@Composable
fun Modifier.worldTile(radius: Dp = 20.dp): Modifier {
    val line = LocalWorld.current.line
    val shape = RoundedCornerShape(radius)
    return this
        .drawBehind {
            val r = radius.toPx()
            val dy = 4.dp.toPx()
            drawRoundRect(
                color = line,
                topLeft = Offset(0f, dy),
                size = size,
                cornerRadius = CornerRadius(r, r),
            )
        }
        .clip(shape)
        .border(2.5.dp, line, shape)
}

/**
 * 알약 칩 — 그림 + 글 (iOS WorldChip 대응). 폭은 내용대로 커지고 글이 길면 두 줄로 감긴다(계획서 3-0).
 * fillHeight = true 로 같은 줄(Row IntrinsicSize.Max)에 두면 열쇠 단추 등 옆 상자 높이에 맞춰 늘어난다.
 */
@Composable
fun WorldChip(
    text: String,
    modifier: Modifier = Modifier,
    fill: Color? = null,
    foreground: Color? = null,
    fillHeight: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    val world = LocalWorld.current
    val bg = fill ?: world.paper
    val fg = foreground ?: world.text
    val line = world.line

    Row(
        modifier
            .heightIn(min = 36.dp)
            .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
            .drawBehind {
                val r = size.height / 2f
                drawRoundRect(
                    color = line,
                    topLeft = Offset(0f, 3.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(r, r),
                )
            }
            .clip(CircleShape)
            .background(bg)
            .border(2.5.dp, line, CircleShape)
            .padding(start = 7.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) icon()
        PhraseText(
            text,
            style = suite(FontWeight.Black, 16),
            color = fg,
        )
    }
}

/**
 * 줄을 바꿀 수 있는 자리로 나눈 낱말 조각(iOS WordWrappedText.words 대응).
 * 띄어쓰기로 나누고(쉼표·느낌표·말줄임은 앞 낱말에 붙는다), 일본어는 공백·구두점 덩어리를 그대로 유지해
 * 띄어쓴 덩어리(わかち書き) 안에서 끊어지지 않게 한다(A1).
 */
fun splitWords(text: String, locale: Locale = Locale.getDefault()): List<String> {
    val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (locale.language == "ja") {
        return tokens.flatMap { token -> splitJapaneseBreakChunks(token) }.filter { it.isNotEmpty() }
    }
    return tokens.flatMap { token ->
        val iter = BreakIterator.getWordInstance(locale)
        iter.setText(token)
        val pieces = mutableListOf<String>()
        var start = iter.first()
        var end = iter.next()
        while (end != BreakIterator.DONE) {
            val sub = token.substring(start, end)
            if (sub.any { it.isLetterOrDigit() }) pieces.add(sub)
            start = end
            end = iter.next()
        }
        if (pieces.size > 1) pieces else listOf(token)
    }
}

/** 주어진 문자열 목록에서 가장 넓은 단일 낱말의 폭(px) — 낱말 중간 끊김 방지 기준 폭 */
@Composable
fun rememberLongestWordWidthPx(texts: List<String>, style: TextStyle): Int {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = AppLanguage.formatLocale
    return remember(texts, style, density.density, density.fontScale, locale) {
        texts.flatMap { splitWords(it, locale) }
            .maxOfOrNull { word -> measurer.measure(text = word, style = style).size.width }
            ?: 0
    }
}

/**
 * 넘침 방지용 공용 감싸기 줄 (계획서 3-0) — 글자·칩이 한 줄에 안 들어가면 줄을 줄이거나 자르지 않고 다음 줄로 감싼다.
 * Android 는 Compose 기본 FlowRow 를 쓴다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldFlowRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    content: @Composable FlowRowScope.() -> Unit,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        content = content,
    )
}

/**
 * 내용을 감싸는 원 (계획서 3-0: 원형 딱지는 최소 지름만 고정, iOS CircleFit 대응).
 * 보호자 문 누르기 원(ringInset = 12dp, wrapContent = true), 지도·섬 시트 숫자 원·OX 원·단원 번호 원이 같이 쓴다.
 * intrinsic 측정을 구현해 TileGrid 안에서 열 수·줄 높이 계산에 정확한 지름이 반영된다.
 */
@Composable
fun CircleFit(
    minDiameter: Dp,
    padding: Dp,
    modifier: Modifier = Modifier,
    ringInset: Dp = 0.dp,
    breathing: Dp = 0.dp,
    wrapContent: Boolean = false,
    /** wrapContent 일 때 가장 긴 낱말이 중간에서 끊기지 않도록 보장하는 내부 최소 폭(px) */
    minContentWidthPx: Int = 0,
    background: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Layout(
        content = {
            Box { background() }
            Box { content() }
        },
        modifier = modifier,
        measurePolicy = object : MeasurePolicy {
            private fun IntrinsicMeasureScope.computeDiameter(contentW: Float, contentH: Float): Int {
                val minDiaPx = minDiameter.toPx()
                val padPx = padding.toPx()
                val ringPx = ringInset.toPx()
                val breathPx = breathing.toPx()
                val diag = hypot(contentW, contentH)
                val raw = if (ringPx > 0f || breathPx > 0f) {
                    maxOf(
                        minDiaPx,
                        maxOf(contentW, contentH) + (ringPx + breathPx) * 2f,
                        diag + ringPx * 2f + breathPx,
                    )
                } else {
                    maxOf(
                        minDiaPx,
                        maxOf(contentW, contentH) + padPx * 2f,
                        diag + 4.dp.toPx(),
                    )
                }
                return raw.roundToInt().coerceAtLeast(1)
            }

            private fun IntrinsicMeasureScope.innerLimitPx(maxOuter: Int): Int {
                val minDiaPx = minDiameter.toPx()
                val padPx = padding.toPx()
                val ringPx = ringInset.toPx()
                val baseInner = (minDiaPx - padPx * 2f) / sqrt(2f) * 1.25f * fontScale.coerceAtMost(1.8f)
                val cap = if (maxOuter == Int.MAX_VALUE) Int.MAX_VALUE
                else (maxOuter - ((ringPx + padPx) * 2f).roundToInt()).coerceAtLeast(1)
                return maxOf(baseInner.roundToInt(), minContentWidthPx).coerceIn(1, cap)
            }

            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                val maxOuter = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
                val contentMaxW = if (wrapContent) innerLimitPx(maxOuter) else maxOuter
                val contentPlaceable = measurables[1].measure(
                    Constraints(minWidth = 0, maxWidth = contentMaxW, minHeight = 0, maxHeight = Constraints.Infinity),
                )
                val diameter = computeDiameter(
                    contentPlaceable.width.toFloat(),
                    contentPlaceable.height.toFloat(),
                ).coerceAtMost(maxOuter).coerceAtLeast(1)
                val bgPlaceable = measurables[0].measure(Constraints.fixed(diameter, diameter))

                return layout(diameter, diameter) {
                    bgPlaceable.place(0, 0)
                    contentPlaceable.place(
                        x = (diameter - contentPlaceable.width) / 2,
                        y = (diameter - contentPlaceable.height) / 2,
                    )
                }
            }

            private fun IntrinsicMeasureScope.intrinsicDiameter(measurables: List<IntrinsicMeasurable>): Int {
                val content = measurables.getOrNull(1) ?: return minDiameter.toPx().roundToInt()
                val maxW = if (wrapContent) innerLimitPx(Int.MAX_VALUE) else Int.MAX_VALUE
                val w = content.maxIntrinsicWidth(Int.MAX_VALUE).coerceAtMost(maxW)
                val h = content.maxIntrinsicHeight(w.coerceAtLeast(1))
                return computeDiameter(w.toFloat(), h.toFloat())
            }

            override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
                intrinsicDiameter(measurables)

            override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
                intrinsicDiameter(measurables)

            override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                intrinsicDiameter(measurables)

            override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                intrinsicDiameter(measurables)
        },
    )
}

/**
 * 타일 격자 — 열 수는 내용이 정하고, 한 줄의 타일은 그 줄에서 가장 큰 타일의 높이를 같이 쓴다 (계획서 3-0, iOS TileGrid 대응).
 * 열 폭이 minColumnWidth 와 가장 넓은 줄일 수 없는 타일 폭(minIntrinsicWidth) 중 큰 값보다 좁아지면 열을 하나씩 줄인다.
 * 각 타일은 고정(colWidth × rowHeight) 제약을 받으므로 안쪽 배경이 fillMaxSize() 면 줄 높이가 정확히 맞춰진다.
 */
@Composable
fun TileGrid(
    modifier: Modifier = Modifier,
    minColumnWidth: Dp = 0.dp,
    maxColumns: Int = 2,
    spacing: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(0, 0) {}

        val spacingPx = spacing.roundToPx()
        val minColPx = minColumnWidth.roundToPx()
        val floorPx = measurables.maxOf { it.minIntrinsicWidth(Int.MAX_VALUE) }
        val needPx = maxOf(minColPx, floorPx)
        var columns = maxColumns.coerceIn(1, measurables.size)
        val totalWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            val ideal = measurables.maxOf { it.maxIntrinsicWidth(Int.MAX_VALUE) }
            columns * maxOf(needPx, ideal) + (columns - 1) * spacingPx
        }
        while (columns > 1 && (totalWidth - (columns - 1) * spacingPx) / columns < needPx) {
            columns -= 1
        }
        val colWidth = ((totalWidth - (columns - 1) * spacingPx) / columns).coerceAtLeast(1)

        val rows = measurables.chunked(columns)
        val rowPlaceables = rows.map { row ->
            val rowHeight = row.maxOf { it.maxIntrinsicHeight(colWidth) }.coerceAtLeast(1)
            rowHeight to row.map { it.measure(Constraints.fixed(colWidth, rowHeight)) }
        }
        val totalHeight = rowPlaceables.sumOf { it.first } + (rowPlaceables.size - 1).coerceAtLeast(0) * spacingPx

        layout(totalWidth.coerceIn(constraints.minWidth, constraints.maxWidth), totalHeight) {
            var y = 0
            rowPlaceables.forEach { (rowHeight, placeables) ->
                placeables.forEachIndexed { col, placeable ->
                    val x = col * (colWidth + spacingPx)
                    placeable.place(x, y)
                }
                y += rowHeight + spacingPx
            }
        }
    }
}

/**
 * 가로 넘침 맞춤 후보 — probe 는 자연 폭을 재는 가벼운 뷰(weight/fillMaxWidth 없음),
 * content 는 선택됐을 때 실제 제약 안에서 그릴 뷰(기본값은 probe 와 같다).
 */
class HorizontalFitChoice(
    val probe: @Composable () -> Unit,
    val content: @Composable () -> Unit = probe,
)

/**
 * 가로 방향 첫 번째 맞는 배치 선택 (SwiftUI ViewThatFits(in: .horizontal) 대응).
 * 마지막 후보 앞까지 자연 폭(maxWidth = Infinity)을 재어 현재 가용 폭에 처음 들어가는 후보를 고르고,
 * 아무것도 안 들어가면 마지막(가장 좁은) 후보를 그린다.
 */
@Composable
fun HorizontalViewThatFits(
    choices: List<HorizontalFitChoice>,
    modifier: Modifier = Modifier,
) {
    require(choices.isNotEmpty()) { "HorizontalViewThatFits 후보가 비어 있음" }
    SubcomposeLayout(modifier = modifier) { constraints ->
        val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        var picked = choices.lastIndex
        for (i in 0 until choices.lastIndex) {
            val probeMeasurables = subcompose("probe_$i", choices[i].probe)
            val naturalWidth = probeMeasurables.maxOfOrNull {
                it.measure(Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)).width
            } ?: 0
            if (naturalWidth <= maxW) {
                picked = i
                break
            }
        }
        val placeables = subcompose("picked_$picked", choices[picked].content).map { it.measure(constraints) }
        val w = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val h = (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(w, h) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}

/** 재디자인 V1 그림 자원 (계획서 5-3 — res/drawable-nodpi/world_<이름>.webp) */
object WorldArt {
    val ALL_NAMES: List<String> = listOf(
        "tab_home", "tab_map", "tab_treasure",
        "icon_key", "icon_book", "icon_trophy",
        "house_gugu", "portal_stairs", "portal_forest", "portal_bingo", "portal_train",
        "isle_1", "isle_2", "isle_3", "isle_4", "isle_5", "isle_6",
    )

    @DrawableRes
    fun res(name: String): Int = when (name) {
        "tab_home" -> R.drawable.world_tab_home
        "tab_map" -> R.drawable.world_tab_map
        "tab_treasure" -> R.drawable.world_tab_treasure
        "icon_key" -> R.drawable.world_icon_key
        "icon_book" -> R.drawable.world_icon_book
        "icon_trophy" -> R.drawable.world_icon_trophy
        "house_gugu" -> R.drawable.world_house_gugu
        "portal_stairs" -> R.drawable.world_portal_stairs
        "portal_forest" -> R.drawable.world_portal_forest
        "portal_bingo" -> R.drawable.world_portal_bingo
        "portal_train" -> R.drawable.world_portal_train
        "isle_1" -> R.drawable.world_isle_1
        "isle_2" -> R.drawable.world_isle_2
        "isle_3" -> R.drawable.world_isle_3
        "isle_4" -> R.drawable.world_isle_4
        "isle_5" -> R.drawable.world_isle_5
        "isle_6" -> R.drawable.world_isle_6
        else -> throw IllegalArgumentException("알 수 없는 WorldArt 그림 이름: $name")
    }

    @Composable
    fun image(name: String): Painter = painterResource(res(name))

    private val SKY_ISLE_ORDER = listOf(2, 3, 4, 5, 6, 1)

    /**
     * 단 번호(2~19) → 6종 섬 그림 대응 (iOS IslandCell.art 대응).
     * 2열 격자에서 옆·위아래 칸이 같은 그림이 되지 않게 골랐다(5단 분홍 섬 isle_3 은 V1 섬 시트 머리와 같다).
     */
    @DrawableRes
    fun isle(table: Int): Int {
        val index = when (table) {
            2 -> 1
            3 -> 6
            4 -> 2
            5 -> 3
            6 -> 4
            7 -> 5
            8 -> 6
            9 -> 1
            in 10..Problems.MAX_TABLE -> SKY_ISLE_ORDER[(table - 10) % SKY_ISLE_ORDER.size]
            else -> throw IllegalArgumentException("섬이 없는 단: $table")
        }
        return res("isle_$index")
    }
}
