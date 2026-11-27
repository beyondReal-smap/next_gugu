package site.smap.gugudan.features.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.TodayIsland
import site.smap.gugudan.designsystem.CircleFit
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PlayTriangle
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.rememberReduceMotion
import site.smap.gugudan.designsystem.splitWords
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import java.util.Locale

// 오늘의 섬 말풍선 — 홈 마당 오른쪽 위(계획서 redesign-v1 3-2, V1 shots/01-home.png, iOS TodayBubble.swift 대응).
// 섬 그림 + 단 숫자 원, "오늘의 섬" + "5단 가 볼까?", sun ▶. 누르면 지도 탭 + 그 단 섬 시트(섞어서면 섞어서 시트).
// 글은 내용만큼 키가 커진다(vi 3줄). 꼬리는 왼쪽 아래 — 구구 쪽을 가리킨다. 동작 줄이기가 아니면 위아래 2dp 둥실.
// 홈 장면이 구구 옆에 둘지 위로 올릴지 고를 때 가장 긴 낱말 폭(todayBubbleMinWidthPx)으로 판단해 낱말 중간 끊김을 막는다.

/** 꼬리 자리 — 말풍선 아래로 내미는 높이 */
internal val TODAY_BUBBLE_TAIL_HEIGHT = 14.dp

@Composable
fun TodayBubble(
    today: TodayIsland,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    val reduceMotion = rememberReduceMotion()
    val floatDp = if (!reduceMotion) {
        val transition = rememberInfiniteTransition(label = "bubbleFloat")
        val value by transition.animateFloat(
            initialValue = 2f,
            targetValue = -2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bubbleY",
        )
        value
    } else {
        0f
    }

    val title = stringResource(R.string.today_s_island)
    val prompt = todayBubblePrompt(today)
    val islandName = when (today) {
        is TodayIsland.Table -> stringResource(R.string.table, today.table)
        TodayIsland.Mixed -> stringResource(R.string.mix_tables)
    }
    val a11yLabel = stringResource(R.string.today_s_island_2, islandName)
    val clickHint = stringResource(R.string.tap_to_choose_how_to_practice)

    PressableCard(
        modifier = modifier
            .graphicsLayer { translationY = floatDp.dp.toPx() }
            .clearAndSetSemantics {
                contentDescription = a11yLabel
                role = Role.Button
                onClick(label = clickHint) {
                    onClick()
                    true
                }
            },
        onClickLabel = clickHint,
        onClick = onClick,
    ) {
        Box(Modifier.padding(bottom = TODAY_BUBBLE_TAIL_HEIGHT)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .worldCard(radius = 26.dp)
                    .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IslandArt(today)
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PhraseText(
                        title,
                        style = suite(FontWeight.ExtraBold, 12),
                        color = world.text2,
                    )
                    PhraseText(
                        prompt,
                        style = suite(FontWeight.Black, 17),
                        color = world.text,
                    )
                }
                GoCircle(size = 36.dp)
            }
            BubbleTail(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 24.dp, y = TODAY_BUBBLE_TAIL_HEIGHT),
            )
        }
    }
}

@Composable
private fun todayBubblePrompt(today: TodayIsland): String = when (today) {
    is TodayIsland.Table -> stringResource(R.string.table_let_s_go, today.table)
    TodayIsland.Mixed -> stringResource(R.string.mixed_tables_let_s_go)
}

/** 섬 그림(지도 칸과 같은 단 → 섬) + 위에 단 숫자 원. 섞어서는 무지개(지도 섞어서 칸과 같음) */
@Composable
private fun IslandArt(today: TodayIsland) {
    val world = LocalWorld.current
    when (today) {
        is TodayIsland.Table -> {
            Box(contentAlignment = Alignment.TopCenter) {
                Image(
                    painter = painterResource(WorldArt.isle(today.table)),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .width(54.dp)
                        .padding(top = 14.dp),
                )
                CircleFit(
                    minDiameter = 30.dp,
                    padding = 3.dp,
                    background = {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(2.5.dp, world.line, CircleShape),
                        )
                    },
                ) {
                    Text(
                        "${today.table}",
                        style = suite(FontWeight.Black, 18),
                        color = world.ink,
                    )
                }
            }
        }
        TodayIsland.Mixed -> {
            Image(
                painter = painterResource(R.drawable.game_sky_rainbow),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.width(54.dp),
            )
        }
    }
}

/**
 * 말풍선 글이 낱말 중간에서 끊기지 않고 감길 수 있는 최소 폭(px).
 * 홈 장면이 구구 옆 칸에 말풍선을 둘지 위 한 줄로 올릴지 고르는 기준이다(iOS WordWrappedText 대응).
 */
@Composable
internal fun rememberTodayBubbleMinWidthPx(today: TodayIsland): Int {
    val title = stringResource(R.string.today_s_island)
    val prompt = todayBubblePrompt(today)
    val titleStyle = suite(FontWeight.ExtraBold, 12)
    val promptStyle = suite(FontWeight.Black, 17)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = AppLanguage.formatLocale

    return remember(title, prompt, titleStyle, promptStyle, density.density, density.fontScale, locale) {
        val titleWordMax = splitBubbleWords(title, locale).maxOfOrNull { word ->
            measurer.measure(text = word, style = titleStyle).size.width
        } ?: 0
        val promptWordMax = splitBubbleWords(prompt, locale).maxOfOrNull { word ->
            measurer.measure(text = word, style = promptStyle).size.width
        } ?: 0
        // 패딩(10+12) + 섬 그림(54) + 간격(8+8) + ▶ 원(36) + 줄바꿈 여유(4)
        val chromePx = with(density) { (10 + 54 + 8 + 8 + 36 + 12 + 4).dp.roundToPx() }
        chromePx + maxOf(titleWordMax, promptWordMax)
    }
}

/** 공용 낱말 분할(WorldTheme.splitWords) 위임 — 기존 호출·테스트 호환 유지 */
internal fun splitBubbleWords(text: String, locale: Locale = Locale.getDefault()): List<String> =
    splitWords(text, locale)

/** sun 원 + 남색 ▶ — 누르면 시작하는 것에만 쓴다(말풍선, 구슬 딱지) */
@Composable
internal fun GoCircle(size: Dp, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val borderWidth = if (size > 30.dp) 2.5.dp else 2.dp
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                drawCircle(
                    color = world.line,
                    center = Offset(center.x, center.y + this.size.height / 12f),
                )
            }
            .clip(CircleShape)
            .background(world.sun)
            .border(borderWidth, world.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        PlayTriangle(
            color = world.ink,
            modifier = Modifier
                .size(width = size * 0.30f, height = size * 0.36f)
                .offset(x = size * 0.05f),
        )
    }
}

/** 말풍선 꼬리 — 위 5dp 는 말풍선 테두리와 안쪽 가장자리까지 덮어 이음매를 지운다. 테두리는 아래 두 변만 */
@Composable
private fun BubbleTail(modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val overlap = 5.dp
    Canvas(modifier.size(width = 24.dp, height = TODAY_BUBBLE_TAIL_HEIGHT + overlap)) {
        val borderJoinY = 2.dp.toPx()
        val fillPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(0f, borderJoinY)
            lineTo(size.width * 0.4f, size.height)
            lineTo(size.width, borderJoinY)
            lineTo(size.width, 0f)
            close()
        }
        val strokePath = Path().apply {
            moveTo(0f, borderJoinY)
            lineTo(size.width * 0.4f, size.height)
            lineTo(size.width, borderJoinY)
        }
        drawPath(fillPath, world.paper)
        drawPath(
            strokePath,
            world.line,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
