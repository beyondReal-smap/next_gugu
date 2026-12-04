package site.smap.gugudan.features.home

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BodyAccessory
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.drawWorldHill
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.WorldChip
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.features.games.Minigames
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.wardrobe.DressedGugu
import site.smap.gugudan.features.shell.GuardianKeyButton
import site.smap.gugudan.store.AppTab
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPlayRewards
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalRouter
import site.smap.gugudan.store.LocalSession
import site.smap.gugudan.store.Minigame
import java.text.NumberFormat
import java.time.LocalDate

// 홈 「구구네 마당」 (계획서 redesign-v1 3-2, V1 shots/01-home.png·01-home-night.png·01-home-vi.png, iOS HomeView.swift 대응).
// 블록: 머리 줄(연속 칩 · 코인 칩 · 보호자 열쇠) → 마당 장면(하늘·구름·새·무지개·집·언덕, 옷 입은 구구 + Lv 딱지 + 옷걸이, 오늘의 섬 말풍선)
// → 미션 판(구슬 3개 + 보물상자 + 이번 주 도장) → 게임 문 두 장 → (탭 바는 MainTabs).
// 누르는 곳: 말풍선 → 지도 탭 + 섬 시트, 구슬 → 그 게임, 보물상자(준비됐을 때만), 게임 문 → 게임, 옷걸이 → 옷장. 칩·Lv 딱지는 단추가 아니다.
// 일반 폰 기본 글꼴은 스크롤 없이 들어가고, 작은 화면·큰 글꼴은 세로 스크롤로 넘친다(장면을 줄여 맞추지 않는다).
// 넘침 규칙(3-0): 같은 줄의 칩·구슬·문은 높이를 맞추고, 안 들어가면 줄을 바꾼다(글자를 줄이거나 자르지 않는다).

/** 언덕 꼭대기가 장면 아래 끝보다 위로 올라오는 높이(V1: 장면 아래 312, 언덕 262) */
private val HILL_RISE = 52.dp

/** 키 큰 화면 홈 블록 간격 상한(대표님 결정 2026-11-25) — 넘는 높이는 마당 장면 위 하늘에 더한다 */
private val HOME_FILL_MAX_GAP = 48.dp

/** 연속 0일 불꽃 흑백 필터 */
private val STREAK_OFF_FILTER = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** 접근성 큰 글꼴 기준(iOS typeSize.isAccessibilitySize 대응) — 말풍선·Lv/옷걸이·게임 문 세로 전환 */
private const val LARGE_FONT_THRESHOLD = 1.5f

@Composable
fun HomeScreen() {
    val world = LocalWorld.current
    val game = LocalGame.current
    val session = LocalSession.current
    val rewards = LocalPlayRewards.current
    val premium = LocalPremium.current
    val router = LocalRouter.current

    // 앱으로 돌아올 때마다 오늘 날짜를 다시 읽는다 — 그사이 날이 바뀌었으면 새 미션·연속 기록을 반영
    var today by remember { mutableStateOf(LocalDate.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) today = LocalDate.now()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val yard = HomeYard.from(
        state = game.state,
        rewards = rewards.rewards,
        isPremium = premium.isPremium,
        now = today,
    )
    // 게임·세션·옷장이 홈을 덮거나 다른 탭이 보이는 동안은 문 그림 숨쉬기를 쉰다
    val covered = router.minigame != null || router.wardrobeOpen || session.active != null || router.tab != AppTab.HOME
    val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_THRESHOLD
    val doorMinWidthPx = rememberGameDoorMinWidthPx(yard.doors)
    val hillRisePx = with(LocalDensity.current) { HILL_RISE.toPx() }

    Column(Modifier.fillMaxSize().background(world.grass2)) {
        // 스크롤한 내용이 상태 표시줄 글자 밑으로 비치지 않게 그 자리를 하늘 윗색으로 덮는다
        Box(
            Modifier
                .fillMaxWidth()
                .background(world.sky1)
                .windowInsetsPadding(WindowInsets.statusBars),
        )

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewportHeightPx = constraints.maxHeight

            Box(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                // 단일 패스 SubcomposeLayout — 보이는 높이와 각 블록 자연 높이를 첫 프레임에 바로 계산해
                // 출렁임 없이 게임 문 그림 칸(138→164dp)과 4개 간격을 채우고, 언덕 높이도 동시에 맞춘다
                SubcomposeLayout(Modifier.fillMaxWidth()) { scConstraints ->
                    val maxW = scConstraints.maxWidth
                    val horizontalPadPx = 16.dp.roundToPx()
                    val readableMaxPx = 640.dp.roundToPx()
                    val contentW = (minOf(maxW, readableMaxPx) - horizontalPadPx * 2).coerceAtLeast(1)
                    val contentX = (maxW - contentW) / 2
                    val contentConstraints = Constraints.fixedWidth(contentW)

                    val topPadPx = 8.dp.roundToPx()   // 지도·보물 머리와 같은 위 여백 — 탭을 바꿔도 보호자 열쇠가 같은 자리에 있다
                    val baseGapPx = 10.dp.roundToPx()
                    val baseBottomPadPx = 16.dp.roundToPx()
                    val maxGapPx = HOME_FILL_MAX_GAP.roundToPx()
                    val baseArtPx = GAME_DOOR_ART_HEIGHT.roundToPx()
                    val maxArtPx = GAME_DOOR_MAX_ART_HEIGHT.roundToPx()
                    // 두 장을 나란히 둘 때 이름판·체험 칩의 가장 긴 낱말이 안 들어가면 1열 세로로 내린다(TodayBubble 과 같은 규칙)
                    val sideDoorGapPx = 14.dp.roundToPx()
                    val stackDoors = largeFont || (doorMinWidthPx * 2 + sideDoorGapPx > contentW)
                    val doorGapPx = if (stackDoors) 16.dp.roundToPx() else sideDoorGapPx
                    val doorColW = if (stackDoors) contentW else ((contentW - doorGapPx) / 2).coerceAtLeast(1)

                    val headerP = subcompose("header") {
                        YardHeader(streak = yard.streak, coins = yard.coins)
                    }.map { it.measure(contentConstraints) }

                    val sceneP = subcompose("scene") {
                        YardScene(
                            yard = yard,
                            wearing = rewards.equipped,
                            bodyItem = rewards.equippedBody,
                            largeFont = largeFont,
                            onBubble = { router.openIsland(yard.bubble) },
                            onWardrobe = router::openWardrobe,
                        )
                    }.map { it.measure(contentConstraints) }

                    val missionsP = subcompose("missions") {
                        DailyMissionsCard(
                            yard = yard,
                            today = today,
                            onOrb = { router.openMinigame(it) },
                        )
                    }.map { it.measure(contentConstraints) }

                    val plateHeights = subcompose("doorPlates") {
                        yard.doors.forEach { door ->
                            DoorNamePlate(title = stringResource(Minigames.nameRes(door.game)))
                        }
                    }.map { it.measure(Constraints.fixedWidth(doorColW)).height }

                    val h0 = headerP.sumOf { it.height }
                    val h1 = sceneP.sumOf { it.height }
                    val h2 = missionsP.sumOf { it.height }
                    val pairPlates = plateHeights.take(2)
                    val extraPlates = plateHeights.drop(2)
                    val doorsBaseH = if (stackDoors) {
                        plateHeights.sumOf { baseArtPx + it } + doorGapPx * (plateHeights.size - 1).coerceAtLeast(0)
                    } else {
                        val row1H = baseArtPx + (pairPlates.maxOrNull() ?: 50.dp.roundToPx())
                        val extraH = extraPlates.sumOf { baseArtPx + it + doorGapPx }
                        row1H + extraH
                    }

                    val fill = HomeFill.compute(
                        viewportHeightPx = viewportHeightPx,
                        topPaddingPx = topPadPx,
                        headerHeightPx = h0,
                        sceneHeightPx = h1,
                        missionsHeightPx = h2,
                        doorsBaseHeightPx = doorsBaseH,
                        baseArtPx = baseArtPx,
                        maxArtPx = maxArtPx,
                        doorRows = if (stackDoors) yard.doors.size.coerceAtLeast(1) else 1 + extraPlates.size,
                        baseGapPx = baseGapPx,
                        baseBottomPaddingPx = baseBottomPadPx,
                        maxGapPx = maxGapPx,
                    )

                    val doorArtDp = fill.doorArtPx.toDp()
                    val doorsP = subcompose("doors") {
                        YardDoors(
                            doors = yard.doors,
                            paused = covered,
                            stacked = stackDoors,
                            artHeight = doorArtDp,
                            onOpen = { router.openMinigame(it) },
                        )
                    }.map { it.measure(contentConstraints) }

                    val h3 = doorsP.sumOf { it.height }
                    val y0 = topPadPx
                    val y1 = y0 + h0 + fill.headerToScenePx
                    val sceneTotalH = h1 + fill.sceneExtraPx
                    val y2 = y1 + sceneTotalH + fill.sceneToMissionsPx
                    val y3 = y2 + h2 + fill.missionsToDoorsPx
                    val totalH = maxOf(viewportHeightPx, y3 + h3 + fill.bottomPaddingPx)
                    val hillTopPx = (y1 + sceneTotalH - hillRisePx).coerceAtLeast(0f)

                    // 하늘·언덕은 읽기 폭(640dp) 밖 화면 끝까지
                    val backdropP = subcompose("backdrop") {
                        YardBackdrop(hillTopPx = hillTopPx, modifier = Modifier.fillMaxSize())
                    }.map { it.measure(Constraints.fixed(maxW, totalH)) }

                    layout(maxW, totalH) {
                        backdropP.forEach { it.place(0, 0) }
                        var curY = y0
                        headerP.forEach { it.place(contentX, curY); curY += it.height }
                        // 간격 상한(48dp) 때문에 남은 높이는 장면 위 하늘로 더하고, 구구·집·말풍선·언덕은 장면 아래쪽에 붙인다
                        curY = y1 + fill.sceneExtraPx
                        sceneP.forEach { it.place(contentX, curY); curY += it.height }
                        curY = y2
                        missionsP.forEach { it.place(contentX, curY); curY += it.height }
                        curY = y3
                        doorsP.forEach { it.place(contentX, curY); curY += it.height }
                    }
                }
            }
        }
    }
}

// MARK: 머리 줄

/** 한 줄에 다 들어가면 [연속 코인 … 열쇠], 아니면 칩 줄 아래 열쇠, 그래도 넘치면 하나씩. 같은 줄이면 키를 맞춘다(3-0) */
@Composable
private fun YardHeader(streak: Int, coins: Int) {
    HorizontalViewThatFits(
        modifier = Modifier.fillMaxWidth(),
        choices = listOf(
            HorizontalFitChoice(
                probe = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StreakChip(streak, fillHeight = false)
                        CoinChip(coins, fillHeight = false)
                        GuardianKeyButton(fillHeight = false)
                    }
                },
                content = {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StreakChip(streak, fillHeight = true)
                        CoinChip(coins, fillHeight = true)
                        Spacer(Modifier.weight(1f))
                        GuardianKeyButton(fillHeight = true)
                    }
                },
            ),
            HorizontalFitChoice(
                probe = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StreakChip(streak, fillHeight = false)
                        CoinChip(coins, fillHeight = false)
                    }
                },
                content = {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Row(
                            Modifier.height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StreakChip(streak, fillHeight = true)
                            CoinChip(coins, fillHeight = true)
                        }
                        GuardianKeyButton()
                    }
                },
            ),
            HorizontalFitChoice(
                probe = {},
                content = {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        StreakChip(streak, fillHeight = false)
                        CoinChip(coins, fillHeight = false)
                        GuardianKeyButton()
                    }
                },
            ),
        ),
    )
}

/** 끊긴 연속 기록은 0일째 + 불 꺼진 그림 — 오늘 다시 시작하게 한다 */
@Composable
private fun StreakChip(streak: Int, fillHeight: Boolean) {
    val label = if (streak > 0) {
        pluralStringResource(R.plurals.practiced_days_in_a_row, streak, streak)
    } else {
        stringResource(R.string.no_streak_yet_let_s_start_today)
    }
    WorldChip(
        text = pluralStringResource(R.plurals.days_2, streak, streak),
        fillHeight = fillHeight,
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
    ) {
        Image(
            painter = painterResource(R.drawable.game_combo_flame),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = if (streak > 0) null else STREAK_OFF_FILTER,
            modifier = Modifier
                .size(22.dp)
                .alpha(if (streak > 0) 1f else 0.45f),
        )
    }
}

@Composable
private fun CoinChip(coins: Int, fillHeight: Boolean) {
    val formatted = remember(coins, AppLanguage.formatLocale) {
        NumberFormat.getIntegerInstance(AppLanguage.formatLocale).format(coins)
    }
    val label = pluralStringResource(R.plurals.coins, coins, coins)
    WorldChip(
        text = formatted,
        fillHeight = fillHeight,
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
    ) {
        Image(
            painter = painterResource(R.drawable.game_icon_coin),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(22.dp),
        )
    }
}

// MARK: 마당 장면

/**
 * 왼쪽 구구(+ Lv 딱지·옷걸이), 오른쪽 말풍선 + 집.
 * 구구 옆 칸에 말풍선 글의 가장 긴 낱말이 안 들어가면 말풍선을 위 한 줄 전체로 올린다 — 좁은 칸에서 낱말이 가운데서 잘리지 않게.
 * 접근성 큰 글꼴은 늘 위로 올리고, Lv 딱지·옷걸이도 구구 아래 줄로 내린다.
 */
@Composable
private fun YardScene(
    yard: HomeYard,
    wearing: Accessory?,
    bodyItem: BodyAccessory? = null,
    largeFont: Boolean,
    onBubble: () -> Unit,
    onWardrobe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubbleMinWidthPx = rememberTodayBubbleMinWidthPx(yard.today)

    Box(modifier.fillMaxWidth()) {
        // 하늘·풀밭 장식 — 장면 크기 계산에 영향을 주지 않고 뒤에 깔린다
        Box(Modifier.matchParentSize()) {
            Image(
                painter = painterResource(R.drawable.game_sky_cloud_puff),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .width(120.dp)
                    .offset(x = (-46).dp, y = 4.dp)
                    .alpha(0.9f),
            )
            Image(
                painter = painterResource(R.drawable.game_sky_bird),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .width(34.dp)
                    .offset(x = 102.dp, y = 16.dp),
            )
            Image(
                painter = painterResource(R.drawable.game_grass_hill),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .wrapContentSize(Alignment.BottomStart, unbounded = true)
                    .width(120.dp)
                    .offset(x = (-36).dp, y = 34.dp),
            )
        }

        if (largeFont) {
            StackedScene(
                yard = yard,
                wearing = wearing,
                bodyItem = bodyItem,
                largeFont = true,
                onBubble = onBubble,
                onWardrobe = onWardrobe,
            )
        } else {
            SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
                val maxW = constraints.maxWidth
                // 구구 칸 폭(138dp + 오른쪽 여유 4dp)을 뺀 자리에 말풍선의 가장 긴 낱말이 들어가면 옆, 아니면 위 한 줄
                val guguColumnW = 142.dp.roundToPx()
                val sideBySide = guguColumnW + bubbleMinWidthPx <= maxW
                if (sideBySide) {
                    val rightW = (maxW - guguColumnW).coerceAtLeast(1)
                    // 옷걸이 단추(구구 오른쪽으로 26dp 내밈) 전체가 터치되도록 구구 칸은 164dp 폭으로 배치하고,
                    // 말풍선+집은 x=142dp 부터 겹치지 않는 위·오른쪽 자리에 놓는다
                    val guguPlaceables = subcompose("gugu") {
                        GuguColumn(
                            level = yard.level,
                            wearing = wearing,
                            bodyItem = bodyItem,
                            largeFont = false,
                            onWardrobe = onWardrobe,
                        )
                    }.map { it.measure(Constraints(minWidth = 0, maxWidth = maxW, minHeight = 0, maxHeight = Constraints.Infinity)) }
                    val rightPlaceables = subcompose("right") {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy((-24).dp),
                        ) {
                            TodayBubble(
                                today = yard.today,
                                onClick = onBubble,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(1f),
                            )
                            YardHouse()
                        }
                    }.map { it.measure(Constraints.fixedWidth(rightW)) }

                    val guguH = guguPlaceables.maxOfOrNull { it.height } ?: 0
                    val rightH = rightPlaceables.maxOfOrNull { it.height } ?: 0
                    val h = maxOf(guguH, rightH)
                    layout(maxW, h) {
                        rightPlaceables.forEach { it.place(x = guguColumnW, y = h - it.height) }
                        guguPlaceables.forEach { it.place(x = 0, y = h - it.height) }
                    }
                } else {
                    val stacked = subcompose("stacked") {
                        StackedScene(
                            yard = yard,
                            wearing = wearing,
                            bodyItem = bodyItem,
                            largeFont = false,
                            onBubble = onBubble,
                            onWardrobe = onWardrobe,
                        )
                    }.map { it.measure(Constraints.fixedWidth(maxW)) }
                    val h = stacked.sumOf { it.height }
                    layout(maxW, h) {
                        var y = 0
                        stacked.forEach { it.place(0, y); y += it.height }
                    }
                }
            }
        }
    }
}

@Composable
private fun StackedScene(
    yard: HomeYard,
    wearing: Accessory?,
    bodyItem: BodyAccessory? = null,
    largeFont: Boolean,
    onBubble: () -> Unit,
    onWardrobe: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TodayBubble(
            today = yard.today,
            onClick = onBubble,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            GuguColumn(
                level = yard.level,
                wearing = wearing,
                bodyItem = bodyItem,
                largeFont = largeFont,
                onWardrobe = onWardrobe,
            )
            Spacer(Modifier.weight(1f))
            YardHouse()
        }
    }
}

/**
 * 옷 입은 구구 + 발밑 Lv 딱지 + 옆 옷걸이 단추.
 * 접근성 큰 글꼴에서는 Lv 딱지가 길어져 옷걸이에 가리므로 둘을 구구 아래 한 줄로 내린다.
 * 기본 크기에서는 옷걸이가 구구 오른쪽으로 26dp 내밀므로 터치 영역이 잘리지 않게 바깥 상자 폭을 164dp 로 잡는다.
 */
@Composable
private fun GuguColumn(
    level: Int,
    wearing: Accessory?,
    bodyItem: BodyAccessory? = null,
    largeFont: Boolean,
    onWardrobe: () -> Unit,
) {
    if (largeFont) {
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DressedGugu(
                pose = GameArt.GuguPose.HAPPY,
                wearing = wearing,
                size = 138.dp,
                modifier = Modifier.padding(top = 22.dp),
                bodyItem = bodyItem,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LevelBadge(level)
                HangerButton(onClick = onWardrobe)
            }
        }
    } else {
        // 폭 138 + 26 = 164dp, 아래 4dp 여유 — Lv 딱지와 옷걸이 단추 전체가 부모 경계 안에 들어 터치가 잘리지 않는다
        Box(Modifier.width(164.dp).padding(bottom = 4.dp)) {
            DressedGugu(
                pose = GameArt.GuguPose.HAPPY,
                wearing = wearing,
                size = 138.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 22.dp),
                bodyItem = bodyItem,
            )
            LevelBadge(
                level = level,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 6.dp, y = 4.dp),
            )
            HangerButton(
                onClick = onWardrobe,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(y = (-16).dp),
            )
        }
    }
}

@Composable
private fun LevelBadge(level: Int, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val a11yLabel = stringResource(R.string.level, level)
    Box(
        modifier
            .clip(CircleShape)
            .background(world.lav)
            .border(2.5.dp, world.line, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = a11yLabel },
    ) {
        Text(
            "Lv.$level",
            style = suite(FontWeight.Black, 14),
            color = world.ink,
        )
    }
}

@Composable
private fun HangerButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val label = stringResource(R.string.wardrobe_card_open)
    PressableCard(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick(label = label) {
                onClick()
                true
            }
        },
        onClickLabel = label,
        onClick = onClick,
    ) {
        Box(
            Modifier
                .size(50.dp)
                .drawBehind {
                    drawCircle(
                        color = world.line,
                        center = Offset(center.x, center.y + 4.dp.toPx()),
                    )
                }
                .clip(CircleShape)
                .background(world.paper)
                .border(3.dp, world.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.game_icon_hanger),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/** 구구네 집 + 뒤 무지개 */
@Composable
private fun YardHouse(modifier: Modifier = Modifier) {
    Box(modifier.offset(y = 8.dp)) {
        Box(Modifier.matchParentSize()) {
            Image(
                painter = painterResource(R.drawable.game_sky_rainbow),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentSize(Alignment.TopEnd, unbounded = true)
                    .width(150.dp)
                    .offset(x = 38.dp, y = (-12).dp)
                    .alpha(0.75f),
            )
        }
        Image(
            painter = WorldArt.image("house_gugu"),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.width(116.dp),
        )
    }
}

// MARK: 게임 문

/** 두 장 나란히(같은 높이). 큰 글꼴이거나 이름판·칩의 가장 긴 낱말이 안 들어가면 한 장씩 세로로 */
@Composable
private fun YardDoors(
    doors: List<HomeYard.Door>,
    paused: Boolean,
    stacked: Boolean,
    artHeight: Dp,
    onOpen: (Minigame) -> Unit,
) {
    if (stacked) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            doors.forEach { door ->
                GameDoor(
                    door = door,
                    paused = paused,
                    onClick = { onOpen(door.game) },
                    modifier = Modifier.fillMaxWidth(),
                    fillHeight = false,
                    artHeight = artHeight,
                )
            }
        }
    } else {
        val pair = doors.take(2)
        val extra = doors.drop(2)
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pair.forEach { door ->
                    GameDoor(
                        door = door,
                        paused = paused,
                        onClick = { onOpen(door.game) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        artHeight = artHeight,
                    )
                }
            }
            extra.forEach { door ->
                GameDoor(
                    door = door,
                    paused = paused,
                    onClick = { onOpen(door.game) },
                    modifier = Modifier.fillMaxWidth(),
                    fillHeight = false,
                    artHeight = artHeight,
                )
            }
        }
    }
}

// MARK: 하늘·언덕 바탕

/** 마당 바탕 — 하늘 그라데이션 위에 hillTopPx 부터 둥근 언덕(grass → grass2, 위 테두리 line). 폭은 화면 끝까지 */
@Composable
private fun YardBackdrop(hillTopPx: Float, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Canvas(modifier.clipToBounds()) {
        drawRect(brush = world.skyGradient)
        if (hillTopPx <= 0f) return@Canvas
        drawWorldHill(world = world, topPx = hillTopPx, dropPx = 90.dp.toPx())
    }
}
