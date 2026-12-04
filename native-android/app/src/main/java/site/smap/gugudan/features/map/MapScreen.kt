package site.smap.gugudan.features.map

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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import site.smap.gugudan.R
import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.Strings
import site.smap.gugudan.core.TodayIsland
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BodyAccessory
import site.smap.gugudan.designsystem.CircleFit
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.WorldChip
import site.smap.gugudan.designsystem.drawWorldHill
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.rememberReduceMotion
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.wardrobe.DressedGugu
import site.smap.gugudan.features.shell.GuardianKeyButton
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.IslandPick
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPlayRewards
import site.smap.gugudan.store.LocalRouter
import site.smap.gugudan.store.LocalSession
import site.smap.gugudan.store.MinigameStart
import kotlin.math.roundToInt

// 지도 탭 — U12 2단계 V1 섬 지도 (계획서 redesign-v1 5-6, spec-u12-map.md, V1 shots/02-map*.png).
// 머리("모험 지도" + 별 칩 + 보호자 열쇠) 아래, 맨 아래 땅(길 시작)에서 하늘로 2~19단 섬 18개가 한 줄 점선 길로 이어진다(U16).
// 9단에서 갈림길이 무지개(섞어서)로 이어지고, 맨 위 높은 하늘의 열기구는 누르지 않는 장식이다. 오른쪽 아래에 먹구름 쫓기 단추가 뜬다.
// 섬 시트·Router·디버그 훅(island:<2~19>)은 그대로 사용한다.
// 넘침 규칙(3-0): 숫자 원은 큰 글꼴을 따라 커지되 이웃 섬과 겹치지 않는 상한(1.5배)을 두고,
// 꼬리표와 먹구름 쫓기 단추는 빈 자리 선택·하단 여백 확장으로 섬·다른 꼬리표와 겹치지 않게 한다.

private val CLOUD_BADGE_RED = Color(0xFFF0506E)
private val FOG_CIRCLE_BG = Color(0xFFF4F7FC)
private val FOG_CIRCLE_TEXT = Color(0xFF8990B8)

object MapScreenTables {
    /** 지도에 섬으로 그리는 단 — 2~19단 전부(U16, 10~19단도 2~9단과 같은 섬) */
    val ISLANDS: List<Int> = (Problems.MIN_TABLE..Problems.MAX_TABLE).toList()
}

internal fun TodayIsland.isTable(table: Int): Boolean =
    this is TodayIsland.Table && this.table == table

/** 낭독 이름 뒤에 붙는 말 — 쉼표로 잇는 구(계획서 3-0 화면 읽기 공통) */
internal fun islandJoinedLabel(
    strings: Strings,
    base: String,
    today: Boolean,
    cloud: Boolean = false,
): String {
    val parts = mutableListOf(base)
    if (today) parts += strings.get(R.string.today_s_island)
    if (cloud) parts += strings.get(R.string.has_tricky_questions)
    return parts.joinToString(", ")
}

@Composable
fun MapScreen() {
    val world = LocalWorld.current
    val game = LocalGame.current
    val rewards = LocalPlayRewards.current
    val session = LocalSession.current
    val router = LocalRouter.current
    val density = LocalDensity.current

    /** 시트에서 고른 시작 — 섬 시트·표 시트가 닫힌 뒤 실행한다 */
    var pendingStart by remember { mutableStateOf<PracticeStart?>(null) }

    LaunchedEffect(router.islandSheet, router.tableSheet, pendingStart) {
        val start = pendingStart ?: return@LaunchedEffect
        if (router.islandSheet != null || router.tableSheet != null) return@LaunchedEffect
        pendingStart = null
        when (start) {
            is PracticeStart.Session -> session.start(start.mode, start.table)
            is PracticeStart.Game -> router.openMinigame(start.game, MinigameStart.Table(start.table))
        }
    }

    val todayDate = Commit.todayStr()
    val mapState = remember(game.state, todayDate) {
        AdventureMapState.from(game.state, todayDate)
    }

    Column(Modifier.fillMaxSize().background(world.skyGradient)) {
        // 스크롤한 내용이 상태 표시줄 글자 밑으로 비치지 않게 하늘 윗색으로 덮는다
        Box(
            Modifier
                .fillMaxWidth()
                .background(world.sky1)
                .windowInsetsPadding(WindowInsets.statusBars),
        )

        // 고정 머리 줄("모험 지도" + 별 칩 + 보호자 열쇠) — 지도 영역은 이 아래부터 탭 바 위까지
        Box(
            Modifier
                .fillMaxWidth()
                .readableWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 4.dp),
        ) {
            MapHeader(earnedStars = mapState.earnedStars, totalStars = mapState.totalStars)
        }

        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .semantics { isTraversalGroup = true },
        ) {
            val viewportWidthDp = maxWidth.value
            val viewportHeightDp = maxHeight.value
            val scrollState = rememberScrollState()

            val layout = remember(viewportWidthDp, viewportHeightDp) {
                AdventureMapLayout.compute(viewportWidthDp, viewportHeightDp)
            }
            var resolvedLayout by remember(viewportWidthDp, viewportHeightDp) {
                mutableStateOf(layout)
            }

            // 스크롤이 필요하면 맨 아래(2단·길 시작)로, 오늘의 섬이 밖이면 그 자리로 맞춘다.
            // 큰 글꼴에서 세로 벌림·먹구름 단추로 늘어난 실제 레이아웃과 최대 스크롤(scrollState.maxValue)을 반영한다.
            val maxScrollPx = scrollState.maxValue
            LaunchedEffect(maxScrollPx, resolvedLayout, mapState.today) {
                if (maxScrollPx > 0) {
                    val actualContentHeightDp = viewportHeightDp + with(density) { maxScrollPx.toDp().value }
                    val targetPx = with(density) {
                        resolvedLayout.initialScrollDp(mapState.today, actualContentHeightDp).dp.roundToPx()
                    }.coerceIn(0, maxScrollPx)
                    scrollState.scrollTo(targetPx)
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
                AdventureMapCanvas(
                    state = mapState,
                    layout = layout,
                    wearing = rewards.equipped,
                    bodyItem = rewards.equippedBody,
                    onLayoutResolved = { next ->
                        if (resolvedLayout != next) resolvedLayout = next
                    },
                    onPick = { router.openIsland(it) },
                    onCloudChase = { session.startReview() },
                )
            }
        }
    }

    router.islandSheet?.let { pick ->
        IslandSheet(
            pick = pick,
            onDismiss = { router.islandSheet = null },
            onStudy = { table -> router.openTableSheet(table) },
            onStart = { start ->
                pendingStart = start
                router.islandSheet = null
            },
        )
    }

    // 표 보고 외우기 — 섬 시트가 다 닫힌 뒤 새 시트로 올라온다(U16c). [뒤로]는 이 시트가 닫힌 뒤 그 단 섬 시트로
    router.tableSheet?.let { table ->
        TableSheet(
            table = table,
            onDismiss = { router.closeTableSheet() },
            onBack = { router.backToIsland(table) },
            onPractice = {
                pendingStart = PracticeStart.Session(GameMode.PRACTICE, table)
                router.closeTableSheet()
            },
        )
    }
}

/**
 * V1 섬 지도 본문 — 단일 패스 SubcomposeLayout.
 * 장식·점선 길·땅은 화면 읽기에서 숨기고, 누르는 요소는 2→19단 → 섞어서 → 먹구름 쫓기 순으로 subcompose + traversalIndex 를 고정한다.
 * 먹구름 쫓기 단추도 캔버스 안 V1 자리(오른쪽 12, 위 1278·s)에 함께 놓아 지도와 같이 스크롤되므로 어떤 스크롤 위치에서도 섬을 가리지 않는다.
 */
@Composable
private fun AdventureMapCanvas(
    state: AdventureMapState,
    layout: AdventureMapLayout,
    wearing: Accessory?,
    bodyItem: BodyAccessory? = null,
    onLayoutResolved: (AdventureMapLayout) -> Unit,
    onPick: (IslandPick) -> Unit,
    onCloudChase: () -> Unit,
) {
    val strings = rememberStrings()
    val density = LocalDensity.current
    val reduceMotion = rememberReduceMotion()
    val s = layout.scale

    val numberFontScale = AdventureMapSpec.cappedNumberFontScale(density.fontScale)
    val a11yHint = stringResource(R.string.tap_to_choose_how_to_practice)
    val mixedTitle = stringResource(R.string.mix_tables)
    val mixedA11y = islandJoinedLabel(
        strings = strings,
        base = stringResource(R.string.mixed_all_tables_evenly),
        today = state.mixedToday,
    )
    val todayPick: IslandPick = when (val t = state.today) {
        is TodayIsland.Table -> IslandPick.Table(t.table)
        TodayIsland.Mixed -> IslandPick.Mixed
    }

    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val viewportW = maxW.toDp().value
        val viewportH = layout.viewportHeightDp
        val unitPx = s.dp.toPx()
        val loose = Constraints(minWidth = 0, maxWidth = maxW, minHeight = 0, maxHeight = Constraints.Infinity)

        // 1. 하늘·언덕 장식 (비접근성) — 열기구도 누르지 않는 장식(U16)
        val decoPlaceables = AdventureMapSpec.DECORATIONS.mapIndexed { idx, deco ->
            val p = subcompose("deco_$idx") {
                val res = when (deco.kind) {
                    MapDecoKind.CLOUD -> R.drawable.game_sky_cloud_puff
                    MapDecoKind.BIRD -> R.drawable.game_sky_bird
                    MapDecoKind.SPARKLE -> R.drawable.game_sparkle
                    MapDecoKind.GRASS_HILL -> R.drawable.game_grass_hill
                    MapDecoKind.MOON -> R.drawable.game_sky_moon
                    MapDecoKind.PLANET -> R.drawable.game_sky_planet
                    MapDecoKind.BALLOON -> R.drawable.game_sky_balloon
                }
                Image(
                    painter = painterResource(res),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .width((deco.width * s).dp)
                        .alpha(deco.alpha)
                        .clearAndSetSemantics {},
                )
            }.map { it.measure(Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)) }
            deco to p
        }

        // 2. 섬 바탕 그림·출발 깃발·먹구름 딱지 (비접근성 장식층)
        val landArtItems = state.islands.map { node ->
            val landP = subcompose("land_${node.table}") {
                Image(
                    painter = painterResource(WorldArt.isle(node.table)),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .width((AdventureMapSpec.ISLAND_ART_WIDTH_DP * s).dp)
                        .alpha(if (node.isFog) 0.5f else 1f)
                        .clearAndSetSemantics {},
                )
            }.map { it.measure(loose) }

            val flagP = if (node.hasFlag) {
                subcompose("flag_${node.table}") {
                    Image(
                        painter = painterResource(R.drawable.game_flag),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .width((30f * s).dp)
                            .clearAndSetSemantics {},
                    )
                }.map { it.measure(loose) }
            } else {
                emptyList()
            }

            val cloudP = if (node.hasCloud) {
                subcompose("cloud_${node.table}") {
                    Image(
                        painter = painterResource(R.drawable.game_icon_cloud),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .width((44f * s).dp)
                            .clearAndSetSemantics {},
                    )
                }.map { it.measure(loose) }
            } else {
                emptyList()
            }

            Triple(node, landP, flagP to cloudP)
        }

        // 3. 클릭 가능한 2~19단 섬 (정확히 2→19 순서로 subcompose + traversalIndex 0~17)
        val minHitPx = (AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s).dp.roundToPx()
        val maxHitWPx = (AdventureMapSpec.MAX_HIT_WIDTH_DESIGN * s).dp.roundToPx()
        val maxHitHPx = (AdventureMapSpec.MAX_HIT_HEIGHT_DESIGN * s).dp.roundToPx()

        val landButtonPlaceables = state.islands.associate { node ->
            val baseA11y = strings.get(R.string.island_stars, node.table, node.stars)
            val a11yLabel = islandJoinedLabel(
                strings = strings,
                base = baseA11y,
                today = node.isToday,
                cloud = node.hasCloud,
            )
            val p = subcompose("island_btn_${node.table}") {
                MapIslandButton(
                    node = node,
                    scale = s,
                    numberFontScale = numberFontScale,
                    animatePulse = node.isToday && !reduceMotion,
                    a11yLabel = a11yLabel,
                    a11yHint = a11yHint,
                    traversalOrder = (node.table - 2).toFloat(),
                    minHitDp = (AdventureMapSpec.MIN_HIT_SIZE_DESIGN * s).dp,
                    onClick = { onPick(IslandPick.Table(node.table)) },
                )
            }.map {
                it.measure(
                    Constraints(
                        minWidth = minHitPx,
                        maxWidth = maxOf(minHitPx, maxHitWPx),
                        minHeight = minHitPx,
                        maxHeight = maxOf(minHitPx, maxHitHPx),
                    ),
                )
            }.first()
            node.table to p
        }

        // 4. 무지개(섞어서) — 섬 18개 바로 뒤 화면 읽기 순서
        val mixedTraversal = MapScreenTables.ISLANDS.size.toFloat()
        val portalMaxWPx = ((maxW / 2) - 16.dp.roundToPx()).coerceAtLeast(minHitPx)
        val mixedP = subcompose("portal_mixed") {
            MapPortalButton(
                artRes = R.drawable.game_sky_rainbow,
                artWidth = (AdventureMapSpec.RAINBOW_ART_WIDTH_DP * s).dp,
                title = mixedTitle,
                tagGap = (6f * s).dp,
                a11yLabel = mixedA11y,
                a11yHint = a11yHint,
                traversalOrder = mixedTraversal,
                onClick = { onPick(IslandPick.Mixed) },
            )
        }.map { it.measure(Constraints(minWidth = minHitPx, maxWidth = portalMaxWPx, minHeight = minHitPx, maxHeight = Constraints.Infinity)) }.first()

        // 5. 먹구름 쫓기 단추 — 무지개 바로 뒤에 subcompose + traversalIndex 로 화면 읽기 순서를 마지막에 고정한다
        val cloudChaseMaxWPx = (maxW - 24.dp.roundToPx()).coerceAtLeast(minHitPx)
        val cloudChaseP = if (state.wrongCount > 0) {
            subcompose("cloud_chase") {
                CloudChaseButton(
                    wrongCount = state.wrongCount,
                    modifier = Modifier.semantics { traversalIndex = mixedTraversal + 1f },
                    onClick = onCloudChase,
                )
            }.map {
                it.measure(
                    Constraints(
                        minWidth = 0,
                        maxWidth = cloudChaseMaxWPx,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity,
                    ),
                )
            }.first()
        } else {
            null
        }

        // 6. 오늘의 섬 구구(DressedGugu, 2~19단일 때) + "오늘은 여기!" 꼬리표
        // 꼬리표는 오늘의 섬 단추와 같은 동작(누름 효과·햅틱 → 오늘의 섬 시트, 섞어서면 섞어서 시트)이다(U16c, 대표님 11-27).
        // 섬 단추들보다 위 층(z=5)이라 다른 섬 누르는 영역의 빈 여백 위에 걸쳐도 꼬리표가 탭을 받는다.
        // 섬 단추 이름에 이미 "오늘의 섬" 이 있어 화면 읽기에서는 숨긴다(같은 곳 두 번 읽지 않게).
        val todayLand = state.islands.firstOrNull { it.isToday }
        val guguSizePx = (66f * s).dp.roundToPx()
        val guguP = if (todayLand != null) {
            subcompose("today_gugu") {
                MapTodayGugu(
                    wearing = wearing,
                    bodyItem = bodyItem,
                    size = (66f * s).dp,
                    bobAmplitudeDp = 5f * s,
                    animate = !reduceMotion,
                )
            }.map { it.measure(Constraints.fixed(guguSizePx, guguSizePx)) }.first()
        } else {
            null
        }

        val edgePadPx = 8.dp.roundToPx()
        val tagMaxWPx = minOf(maxW - edgePadPx * 2, (220f * s).dp.roundToPx()).coerceAtLeast(80)
        val hereTagP = subcompose("here_tag") {
            PressableCard(
                modifier = Modifier
                    .widthIn(max = tagMaxWPx.toDp())
                    .clearAndSetSemantics {},
                onClick = { onPick(todayPick) },
            ) {
                MapHereTag()
            }
        }.map { it.measure(Constraints(minWidth = 0, maxWidth = tagMaxWPx, minHeight = 0, maxHeight = Constraints.Infinity)) }.first()

        // 7. 순수 배치 모델(AdventureMapPlan)로 모든 좌표 계산 — 꼬리표 ∩ 보이는 표시 = 0 보장
        val measuredCloud = landArtItems.firstNotNullOfOrNull { it.third.second.firstOrNull() }
        val measuredFlag = landArtItems.firstNotNullOfOrNull { it.third.first.firstOrNull() }
        val plan = AdventureMapPlan.compute(
            state = state,
            viewportWidthDp = viewportW,
            viewportHeightDp = viewportH,
            islandButtonSizes = landButtonPlaceables.mapValues { (_, p) -> MapSize(p.width.toDp().value, p.height.toDp().value) },
            mixedSize = MapSize(mixedP.width.toDp().value, mixedP.height.toDp().value),
            hereTagSize = MapSize(hereTagP.width.toDp().value, hereTagP.height.toDp().value),
            cloudChaseSize = cloudChaseP?.let { MapSize(it.width.toDp().value, it.height.toDp().value) },
            numberFontScale = numberFontScale,
            hasHat = wearing != null,
            cloudBadgeSize = measuredCloud?.let { MapSize(it.width.toDp().value, it.height.toDp().value) },
            flagSize = measuredFlag?.let { MapSize(it.width.toDp().value, it.height.toDp().value) },
        )
        onLayoutResolved(plan.layout)

        val resolvedLayout = plan.layout
        val totalH = plan.totalHeightDp.dp.roundToPx()
        val pathH = resolvedLayout.contentHeightDp.dp.roundToPx()

        // 8. 맨 아래 땅(풀밭 띠) — 콘텐츠 전체 높이 캔버스에 언덕 꼭대기부터 바닥까지 채운다(U16 2절, 비접근성)
        val groundP = subcompose("ground") {
            MapGroundCanvas(
                layout = resolvedLayout,
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics {},
            )
        }.map { it.measure(Constraints.fixed(maxW, totalH)) }

        // 9. 점선 길·지나온 노란 길·갈림길 캔버스 (결정된 stretch 레이아웃으로 그린다)
        val pathP = subcompose("paths") {
            MapPathsCanvas(
                state = state,
                layout = resolvedLayout,
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics {},
            )
        }.map { it.measure(Constraints.fixed(maxW, pathH)) }

        fun toPx(point: MapPoint): Offset {
            val sp = resolvedLayout.toScreen(point)
            return Offset(sp.x.dp.toPx(), sp.y.dp.toPx())
        }

        layout(maxW, totalH) {
            // z=-1: 맨 아래 땅
            groundP.forEach { it.place(0, 0, zIndex = -1f) }
            // z=0: 구름·새·반짝이·달·행성·열기구·풀 언덕 장식 (풀 언덕은 화면이 길어 여백이 생겨도 바닥에 닿아 공중에 뜨지 않게 한다)
            decoPlaceables.forEach { (deco, placeables) ->
                val pos = toPx(MapPoint(deco.x, deco.y))
                placeables.forEach { p ->
                    val y = if (deco.kind == MapDecoKind.GRASS_HILL) {
                        maxOf(pos.y.roundToInt(), totalH - p.height)
                    } else {
                        pos.y.roundToInt()
                    }
                    p.place(pos.x.roundToInt(), y, zIndex = 0f)
                }
            }
            // z=1: 점선 길·지나온 노란 길·갈림길
            pathP.forEach { it.place(0, 0, zIndex = 1f) }
            // z=2: 섬 바탕 그림 · 출발 깃발 / z=4: 먹구름 딱지
            landArtItems.forEach { (node, landP, extras) ->
                val (flagP, cloudP) = extras
                val c = toPx(node.position)
                landP.forEach { p ->
                    val lx = (c.x - p.width / 2f).roundToInt()
                    val ly = (c.y + AdventureMapSpec.ISLAND_ART_BOTTOM_OFFSET_DP * unitPx - p.height).roundToInt()
                    p.place(lx, ly, zIndex = 2f)
                }
                if (flagP.isNotEmpty() && plan.flagRect != null) {
                    val fx = plan.flagRect.left.dp.roundToPx()
                    val fy = plan.flagRect.top.dp.roundToPx()
                    flagP.forEach { it.place(fx, fy, zIndex = 2.2f) }
                }
                plan.cloudRects[node.table]?.let { rect ->
                    val cx = rect.left.dp.roundToPx()
                    val cy = rect.top.dp.roundToPx()
                    cloudP.forEach { it.place(cx, cy, zIndex = 4f) }
                }
            }
            // z=3: 클릭 가능한 2~19단 섬 숫자 원 + 별 줄, 무지개(섞어서), z=6: 먹구름 쫓기
            state.islands.forEach { node ->
                val p = landButtonPlaceables.getValue(node.table)
                val rect = plan.islandHitRects.getValue(node.table)
                p.place(rect.left.dp.roundToPx(), rect.top.dp.roundToPx(), zIndex = 3f)
            }
            mixedP.place(plan.mixedRect.left.dp.roundToPx(), plan.mixedRect.top.dp.roundToPx(), zIndex = 3f)
            if (cloudChaseP != null && plan.cloudChaseRect != null) {
                cloudChaseP.place(plan.cloudChaseRect.left.dp.roundToPx(), plan.cloudChaseRect.top.dp.roundToPx(), zIndex = 6f)
            }
            // z=4.5: 오늘의 섬 구구
            if (guguP != null && plan.guguRect != null) {
                guguP.place(plan.guguRect.left.dp.roundToPx(), plan.guguRect.top.dp.roundToPx(), zIndex = 4.5f)
            }
            // z=5: "오늘은 여기!" 꼬리표
            hereTagP.place(plan.hereTagRect.left.dp.roundToPx(), plan.hereTagRect.top.dp.roundToPx(), zIndex = 5f)
        }
    }
}

/**
 * 맨 아래 땅 — 홈 마당과 같은 풀밭 언덕(drawWorldHill)을 화면 폭 전체에 그리고, 콘텐츠 바닥 밑으로도 한 화면 높이만큼 더 채운다.
 * Android 는 늘어나기(stretch) 넘침 효과라 콘텐츠 밖이 드러나지 않지만, 어떤 경우에도 땅 아래에 빈 하늘이 보이지 않게 한다.
 */
@Composable
private fun MapGroundCanvas(
    layout: AdventureMapLayout,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    Canvas(modifier) {
        val top = layout.toScreen(0f, AdventureMapSpec.GROUND_TOP_DESIGN).y.dp.toPx()
        val drop = (AdventureMapSpec.GROUND_EDGE_DROP_DESIGN * layout.scale * layout.stretch).dp.toPx()
        drawWorldHill(
            world = world,
            topPx = top,
            dropPx = drop,
            bottomPx = size.height + layout.viewportHeightDp.dp.toPx(),
        )
    }
}

/** 점선 주 경로 · 지나온 노란 길 · 9단 갈림길(무지개) */
@Composable
private fun MapPathsCanvas(
    state: AdventureMapState,
    layout: AdventureMapLayout,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    Canvas(modifier) {
        val unitPx = layout.scale.dp.toPx()

        fun buildPath(points: List<MapPoint>): Path {
            val path = Path()
            if (points.isEmpty()) return path
            val first = layout.toScreen(points.first())
            path.moveTo(first.x.dp.toPx(), first.y.dp.toPx())
            AdventureMapSpec.catmullRomSegments(points).forEach { seg ->
                val cp1 = layout.toScreen(seg.cp1)
                val cp2 = layout.toScreen(seg.cp2)
                val end = layout.toScreen(seg.end)
                path.cubicTo(
                    cp1.x.dp.toPx(), cp1.y.dp.toPx(),
                    cp2.x.dp.toPx(), cp2.y.dp.toPx(),
                    end.x.dp.toPx(), end.y.dp.toPx(),
                )
            }
            return path
        }

        val mainPath = buildPath(AdventureMapSpec.MAIN_PATH_POINTS)
        val donePath = buildPath(state.traveledPoints)
        val forkMixed = buildPath(AdventureMapSpec.FORK_MIXED_POINTS)

        val mainDash = PathEffect.dashPathEffect(floatArrayOf(0.1f * unitPx, 21f * unitPx))
        val forkDash = PathEffect.dashPathEffect(floatArrayOf(0.1f * unitPx, 16f * unitPx))

        // 주 경로: 외곽선(line 13) + 안쪽 흰 점(8)
        drawPath(
            path = mainPath,
            color = world.line,
            style = Stroke(width = 13f * unitPx, cap = StrokeCap.Round, pathEffect = mainDash),
        )
        drawPath(
            path = mainPath,
            color = Color.White,
            style = Stroke(width = 8f * unitPx, cap = StrokeCap.Round, pathEffect = mainDash),
        )
        // 지나온 길: 시작점 → 오늘의 섬(노란 sun 8)
        drawPath(
            path = donePath,
            color = world.sun,
            style = Stroke(width = 8f * unitPx, cap = StrokeCap.Round, pathEffect = mainDash),
        )
        // 갈림길(9단 → 무지개): line 55%(9) + 흰 점(5)
        val forkOutline = Stroke(width = 9f * unitPx, cap = StrokeCap.Round, pathEffect = forkDash)
        val forkInner = Stroke(width = 5f * unitPx, cap = StrokeCap.Round, pathEffect = forkDash)
        drawPath(path = forkMixed, color = world.line.copy(alpha = 0.55f), style = forkOutline)
        drawPath(path = forkMixed, color = Color.White, style = forkInner)
    }
}

/** 오늘의 섬 위 구구 — 그래픽 레이어 이동(graphicsLayer)으로만 둥실 움직여 레이아웃 재측정을 유발하지 않는다 */
@Composable
private fun MapTodayGugu(
    wearing: Accessory?,
    bodyItem: BodyAccessory? = null,
    size: Dp,
    bobAmplitudeDp: Float,
    animate: Boolean,
) {
    val bobDp = if (animate) {
        val transition = rememberInfiniteTransition(label = "mapGuguBob")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = -bobAmplitudeDp,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bobY",
        )
        value
    } else {
        0f
    }
    DressedGugu(
        pose = GameArt.GuguPose.IDLE,
        wearing = wearing,
        size = size,
        modifier = Modifier
            .graphicsLayer { translationY = bobDp.dp.toPx() }
            .clearAndSetSemantics {},
        bodyItem = bodyItem,
    )
}

/** 2~19단 섬 누르는 영역 — 숫자 원(일반/오늘/안개 점선) + 받은 별 줄 */
@Composable
private fun MapIslandButton(
    node: MapIslandNode,
    scale: Float,
    numberFontScale: Float,
    animatePulse: Boolean,
    a11yLabel: String,
    a11yHint: String,
    traversalOrder: Float,
    minHitDp: Dp,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val density = LocalDensity.current
    val pulseScale = if (animatePulse) {
        val transition = rememberInfiniteTransition(label = "mapTodayPulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "scale",
        )
        value
    } else {
        1f
    }
    val baseDiameter = if (node.isToday) AdventureMapSpec.NUMBER_CIRCLE_TODAY_DP else AdventureMapSpec.NUMBER_CIRCLE_BASE_DP
    val baseFont = if (node.isToday) AdventureMapSpec.NUMBER_FONT_TODAY_DP else AdventureMapSpec.NUMBER_FONT_BASE_DP
    val targetDiameter = (baseDiameter * scale * numberFontScale).dp
    // 숫자 원은 큰 글꼴을 따라 커지되 이웃 섬과 겹치지 않는 상한(1.5배)에서 멈춘다(spec-u12-map.md 3절)
    val fontSizeSp = with(density) { (baseFont * scale * numberFontScale).dp.toSp() }

    PressableCard(
        modifier = Modifier
            .widthIn(min = minHitDp)
            .heightIn(min = minHitDp)
            .semantics { traversalIndex = traversalOrder }
            .clearAndSetSemantics {
                contentDescription = a11yLabel
                role = Role.Button
                onClick(label = a11yHint) { onClick(); true }
            },
        onClickLabel = a11yHint,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = minHitDp)
                .heightIn(min = minHitDp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((AdventureMapSpec.ISLAND_STARS_GAP_DESIGN * scale).dp, Alignment.Top),
        ) {
            CircleFit(
                minDiameter = targetDiameter,
                padding = (3f * scale).dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                },
                background = {
                    val lineColor = world.line
                    val fillColor = when {
                        node.isToday -> world.sun
                        node.isFog -> FOG_CIRCLE_BG
                        else -> Color.White
                    }
                    if (node.isFog) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val strokeW = (3f * scale).dp.toPx()
                                    val radius = (size.minDimension - strokeW) / 2f
                                    drawCircle(color = fillColor, radius = radius)
                                    drawCircle(
                                        color = lineColor,
                                        radius = radius,
                                        style = Stroke(
                                            width = strokeW,
                                            pathEffect = PathEffect.dashPathEffect(
                                                floatArrayOf((6.5f * scale).dp.toPx(), (4.5f * scale).dp.toPx()),
                                            ),
                                        ),
                                    )
                                },
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    drawCircle(
                                        color = lineColor,
                                        radius = size.minDimension / 2f,
                                        center = Offset(size.width / 2f, size.height / 2f + (AdventureMapSpec.NUMBER_CIRCLE_DROP_DESIGN * scale).dp.toPx()),
                                    )
                                }
                                .clip(CircleShape)
                                .background(fillColor)
                                .border((3f * scale).dp, lineColor, CircleShape),
                        )
                    }
                },
            ) {
                Text(
                    "${node.table}",
                    style = suite(FontWeight.Black, 26).copy(fontSize = fontSizeSp, lineHeight = fontSizeSp * 1.05f),
                    color = if (node.isFog) FOG_CIRCLE_TEXT else world.ink,
                )
            }
            if (node.showStars) {
                StarStrip(
                    count = node.stars,
                    size = (AdventureMapSpec.STAR_STRIP_STAR_DESIGN * scale).dp,
                    horizontalPad = (AdventureMapSpec.STAR_STRIP_PAD_H_DESIGN * scale).dp,
                    verticalPad = (AdventureMapSpec.STAR_STRIP_PAD_V_DESIGN * scale).dp,
                )
            }
        }
    }
}

/** 포털 단추 — 무지개(섞어서) */
@Composable
private fun MapPortalButton(
    artRes: Int,
    artWidth: Dp,
    title: String,
    tagGap: Dp,
    a11yLabel: String,
    a11yHint: String,
    traversalOrder: Float,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    PressableCard(
        modifier = Modifier
            .semantics { traversalIndex = traversalOrder }
            .clearAndSetSemantics {
                contentDescription = a11yLabel
                role = Role.Button
                onClick(label = a11yHint) { onClick(); true }
            },
        onClickLabel = a11yHint,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(tagGap, Alignment.Bottom),
        ) {
            Image(
                painter = painterResource(artRes),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.width(artWidth),
            )
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(world.paper)
                    .border(2.5.dp, world.line, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                PhraseText(
                    title,
                    style = suite(FontWeight.Black, 13),
                    color = world.text,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** "오늘은 여기!" 지도 꼬리표 */
@Composable
private fun MapHereTag(modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Box(
        modifier
            .clip(CircleShape)
            .background(world.paper)
            .border(2.5.dp, world.line, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        PhraseText(
            stringResource(R.string.today_here),
            style = suite(FontWeight.Black, 13),
            color = world.text,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 머리 — 한 줄에 다 들어가면 [제목 별 … 열쇠], 아니면 제목 아래 줄로 [별 … 열쇠], 그래도 넘치면 한 줄씩.
 * 별 칩과 열쇠는 같은 줄이면 키를 맞춘다(계획서 3-0).
 */
@Composable
private fun MapHeader(earnedStars: Int, totalStars: Int) {
    val world = LocalWorld.current
    val titleText = stringResource(R.string.adventure_map)
    val starA11y = stringResource(R.string.table_stars_of, earnedStars, totalStars)

    val title: @Composable () -> Unit = {
        PhraseText(
            titleText,
            style = suite(FontWeight.Black, 28),
            color = world.text,
            modifier = Modifier.semantics { heading() },
        )
    }
    val starChip: @Composable (Boolean) -> Unit = { fillHeight ->
        WorldChip(
            text = "$earnedStars / $totalStars",
            fillHeight = fillHeight,
            modifier = Modifier.clearAndSetSemantics { contentDescription = starA11y },
            icon = {
                Image(
                    painter = painterResource(R.drawable.game_star),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp),
                )
            },
        )
    }

    HorizontalViewThatFits(
        choices = listOf(
            // ① 한 줄: [제목 별 … 열쇠]
            HorizontalFitChoice(
                probe = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        title()
                        starChip(false)
                        GuardianKeyButton()
                    }
                },
                content = {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            title()
                            starChip(true)
                        }
                        GuardianKeyButton(fillHeight = true)
                    }
                },
            ),
            // ② 두 줄: 제목 / [별 … 열쇠]
            HorizontalFitChoice(
                probe = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        starChip(false)
                        GuardianKeyButton()
                    }
                },
                content = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        title()
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            starChip(true)
                            GuardianKeyButton(fillHeight = true)
                        }
                    }
                },
            ),
            // ③ 세 줄: 제목 / 별 / 열쇠
            HorizontalFitChoice(
                probe = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        title()
                        starChip(false)
                        GuardianKeyButton()
                    }
                },
            ),
        ),
    )
}

@Composable
private fun CloudChaseButton(
    wrongCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val a11yLabel = stringResource(R.string.chase_the_clouds_review_tricky_questions, wrongCount)

    PressableCard(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = a11yLabel
            role = Role.Button
            onClick { onClick(); true }
        },
        onClick = onClick,
    ) {
        // 숫자 딱지는 단추 위에 따로 세우고 14dp 겹친다 — 겹쳐 그리기는 큰 글꼴에서 커진 딱지가 글을 덮었다.
        // 오른쪽 끝에서 3dp 안쪽, 단추 오른쪽 위 어깨에 얹는다(대표님 11-27 — 곡선 바깥에 걸치면 떨어져 보이고, 더 안쪽이면 단추 가운데로 파고든다)
        Column(
            modifier = Modifier.padding(end = 6.dp, bottom = 5.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy((-14).dp),
        ) {
            Box(
                Modifier
                    .offset(x = (-3).dp)
                    .zIndex(1f)
                    .widthIn(min = 26.dp)
                    .heightIn(min = 26.dp)
                    .clip(CircleShape)
                    .background(CLOUD_BADGE_RED)
                    .border(2.5.dp, world.line, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$wrongCount",
                    style = suite(FontWeight.Black, 13),
                    color = Color.White,
                )
            }
            Row(
                Modifier
                    .heightIn(min = 56.dp)
                    .worldCard(radius = 28.dp)
                    .padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.game_icon_cloud),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(42.dp),
                )
                PhraseText(
                    stringResource(R.string.chase_the_clouds),
                    style = suite(FontWeight.Black, 16),
                    color = world.text,
                )
            }
        }
    }
}

/** 별 줄 — 받은 별만 채운 3칸 알약 */
@Composable
fun StarStrip(
    count: Int,
    size: Dp = 16.dp,
    horizontalPad: Dp = 8.dp,
    verticalPad: Dp = 3.dp,
) {
    val world = LocalWorld.current
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.White)
            .border(2.dp, world.line, CircleShape)
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        horizontalArrangement = Arrangement.spacedBy(AdventureMapSpec.STAR_STRIP_SPACING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            Image(
                painter = painterResource(R.drawable.game_star),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size)
                    .alpha(if (i < count) 1f else 0.18f),
            )
        }
    }
}
