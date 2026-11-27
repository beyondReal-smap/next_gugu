package site.smap.gugudan.features.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.WeeklyReport
import site.smap.gugudan.core.games.DailyMissionPlan
import site.smap.gugudan.core.games.MissionKind
import site.smap.gugudan.core.games.MissionText
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.core.games.WeekStamp
import site.smap.gugudan.designsystem.CircleFit
import site.smap.gugudan.designsystem.ConfettiView
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.TileGrid
import site.smap.gugudan.designsystem.WorldFlowRow
import site.smap.gugudan.designsystem.rememberReduceMotion
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.features.games.Minigames
import site.smap.gugudan.features.games.monster.MonsterArt
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.Sound
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.LocalPlayRewards
import site.smap.gugudan.store.Minigame
import java.time.LocalDate

// 홈 미션 판 (계획서 redesign-v1 3-2, V1 shots/01-home.png, iOS DailyMissionsCard.swift 대응) —
// "오늘의 미션" + "1 / 3", 미션 구슬 3개 + 보물상자, 점선, 이번 주 도장 7칸.
// 구슬 = 게임 그림 + ok 진행 고리 + 아래 "3 / 5", 다 하면 초록 ✓, 아니면 sun ▶. 누르면 그 미션의 게임을 시작한다(다 한 미션도).
// 보물상자는 준비됐을 때만 단추 — 기존 openChest + 꽃가루 + 소리 + 진동. 연 코인은 머리 줄 코인 칩에 바로 더해진다.
// 같은 줄 높이(3-0): 구슬 줄은 가장 큰 칸의 높이를 같이 쓰고, 한 줄에 안 들어가면(큰 글꼴) 2칸씩 두 줄로 바꾼다.

/** 구슬 고리 지름 — 그림이라 고정한다(글은 아래 줄이 받는다) */
private val MISSION_RING_SIZE = 64.dp

@Composable
fun DailyMissionsCard(
    yard: HomeYard,
    today: LocalDate,
    onOrb: (Minigame) -> Unit,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    val rewards = LocalPlayRewards.current
    val reduceMotion = rememberReduceMotion()

    var confetti by remember { mutableIntStateOf(0) }
    var popTrigger by remember { mutableIntStateOf(0) }
    val popScale = remember { Animatable(1f) }

    LaunchedEffect(popTrigger) {
        if (popTrigger <= 0) return@LaunchedEffect
        popScale.snapTo(1.35f)
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
        )
    }

    val bouncing = yard.chest == HomeYard.Chest.READY && !reduceMotion
    val bouncePhase = if (bouncing) {
        val transition = rememberInfiniteTransition(label = "chestBounce")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "chestY",
        )
        value
    } else {
        0f
    }

    fun openChest() {
        // 단추는 상자가 준비됐을 때만 보이지만, 연타로 두 번째 탭이 화면이 바뀌기 전에 오면 무시한다
        if (!rewards.missionBoard(today).chestReady) return
        rewards.openChest(today)
        Sound.complete()
        Haptics.success()
        confetti += 1
        if (!reduceMotion) popTrigger += 1
    }

    Box(modifier.fillMaxWidth().worldCard()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MissionHeader(doneCount = yard.doneCount, totalCount = yard.orbs.size)
            HorizontalViewThatFits(
                modifier = Modifier.fillMaxWidth(),
                choices = listOf(
                    HorizontalFitChoice(
                        probe = {
                            // TrailRow 는 4칸이 같은 폭(weight 1)을 나눠 쓰므로, 가장 넓은 칸 × 4 + 간격이 들어가야 한 줄 유지
                            EqualSlotRowProbe(spacing = 4.dp) {
                                yard.orbs.forEach { orb -> OrbContent(orb) }
                                ChestContent(state = yard.chest, bouncePhase = 0f, popScale = 1f)
                            }
                        },
                        content = {
                            TrailRow(
                                orbs = yard.orbs,
                                chest = yard.chest,
                                bouncePhase = bouncePhase,
                                popScale = popScale.value,
                                onOrb = onOrb,
                                onOpenChest = ::openChest,
                            )
                        },
                    ),
                    HorizontalFitChoice(
                        probe = {},
                        content = {
                            TrailGrid(
                                orbs = yard.orbs,
                                chest = yard.chest,
                                bouncePhase = bouncePhase,
                                popScale = popScale.value,
                                onOrb = onOrb,
                                onOpenChest = ::openChest,
                            )
                        },
                    ),
                ),
            )
            // 점선 구분선
            Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                val y = size.height / 2f
                drawLine(
                    color = world.track,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                )
            }
            WeekStamps(yard.week)
        }
        // 꽃가루는 카드 안에서만 — 카드를 덮어도 터치는 막지 않는다(Canvas 만 그림)
        ConfettiView(confetti, Modifier.matchParentSize())
    }
}

// MARK: 머리

@Composable
private fun MissionHeader(doneCount: Int, totalCount: Int) {
    val world = LocalWorld.current
    val summary = stringResource(R.string.mission_board_label, totalCount, doneCount)
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = summary
                heading()
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.game_flag),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(22.dp),
        )
        PhraseText(
            stringResource(R.string.mission_title),
            style = suite(FontWeight.Black, 16),
            color = world.text,
            modifier = Modifier.weight(1f),
        )
        Text(
            "$doneCount / $totalCount",
            style = suite(FontWeight.Black, 14),
            color = world.text2,
        )
    }
}

// MARK: 구슬 줄

/** 한 줄: 구슬 3개 + 상자, 고리 가운데 높이에 점선 길 */
@Composable
private fun TrailRow(
    orbs: List<HomeYard.Orb>,
    chest: HomeYard.Chest,
    bouncePhase: Float,
    popScale: Float,
    onOrb: (Minigame) -> Unit,
    onOpenChest: () -> Unit,
) {
    val world = LocalWorld.current
    Box(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 30.dp)
                .padding(top = MISSION_RING_SIZE / 2 - 2.5.dp)
                .height(5.dp),
        ) {
            val y = size.height / 2f
            drawLine(
                color = world.track,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 9.dp.toPx())),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            orbs.forEach { orb ->
                OrbButton(
                    orb = orb,
                    onClick = { onOrb(orb.game) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            ChestSlot(
                state = chest,
                bouncePhase = bouncePhase,
                popScale = popScale,
                onOpen = onOpenChest,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

/** 두 줄 이상: 2칸씩(그래도 안 들어가면 1칸씩), 마지막 칸이 상자 — 줄마다 높이를 맞춘다(TileGrid) */
@Composable
private fun TrailGrid(
    orbs: List<HomeYard.Orb>,
    chest: HomeYard.Chest,
    bouncePhase: Float,
    popScale: Float,
    onOrb: (Minigame) -> Unit,
    onOpenChest: () -> Unit,
) {
    TileGrid(maxColumns = 2, spacing = 12.dp, modifier = Modifier.fillMaxWidth()) {
        orbs.forEach { orb ->
            OrbButton(
                orb = orb,
                onClick = { onOrb(orb.game) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        ChestSlot(
            state = chest,
            bouncePhase = bouncePhase,
            popScale = popScale,
            onOpen = onOpenChest,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun OrbButton(
    orb: HomeYard.Orb,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = rememberStrings()
    val missionTitle = MissionText.title(strings, orb.mission)
    val gameTitle = stringResource(Minigames.nameRes(orb.game))
    val hint = stringResource(R.string.tap_to_start, gameTitle)
    val a11yLabel = "$missionTitle, ${orb.progress} / ${orb.mission.target}"

    PressableCard(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = a11yLabel
            role = Role.Button
            onClick(label = hint) {
                onClick()
                true
            }
        },
        onClickLabel = hint,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            OrbContent(orb)
        }
    }
}

@Composable
private fun OrbContent(orb: HomeYard.Orb) {
    val world = LocalWorld.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OrbRing(orb)
        Text(
            "${orb.progress} / ${orb.mission.target}",
            style = suite(FontWeight.Black, 14),
            color = if (orb.done) world.ok else world.text,
            textAlign = TextAlign.Center,
        )
    }
}

/** 그림 원 + ok 진행 고리 + 오른쪽 아래 딱지(완료 ✓ / 아직 ▶) */
@Composable
private fun OrbRing(orb: HomeYard.Orb) {
    val world = LocalWorld.current
    val fraction = (orb.progress.toFloat() / orb.mission.target.coerceAtLeast(1)).coerceIn(0f, 1f)
    val innerBg = orbBackground(orb.mission.kind)
    val artRes = when (orb.mission.kind) {
        MissionKind.STAIRS_STEPS -> R.drawable.game_icon_stairs
        MissionKind.MONSTERS_DEFEATED -> MonsterArt.res(MonsterKind.GREEN)
        MissionKind.BEST_STREAK -> R.drawable.game_combo_flame
        MissionKind.STARS_EARNED -> R.drawable.game_icon_coin
    }

    Box(Modifier.size(MISSION_RING_SIZE), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(color = world.track, radius = radius)
            if (fraction > 0f) {
                val stroke = 6.dp.toPx()
                val inset = 3.dp.toPx()
                val arcSize = size.minDimension - inset * 2f
                drawArc(
                    color = world.ok,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = stroke, cap = StrokeCap.Butt),
                )
            }
            drawCircle(color = innerBg, radius = (radius - 6.dp.toPx()).coerceAtLeast(0f))
            val borderStroke = 2.5.dp.toPx()
            drawCircle(
                color = world.line,
                radius = radius - borderStroke / 2f,
                style = Stroke(width = borderStroke),
            )
        }
        Image(
            painter = painterResource(artRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(38.dp),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 4.dp, y = 2.dp),
        ) {
            if (orb.done) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(world.ok)
                        .border(2.dp, world.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else {
                GoCircle(size = 24.dp)
            }
        }
    }
}

private fun orbBackground(kind: MissionKind): Color = when (kind) {
    MissionKind.STAIRS_STEPS -> Color(0xFFDDF1FF)
    MissionKind.MONSTERS_DEFEATED -> Color(0xFFDDF7E7)
    MissionKind.BEST_STREAK -> Color(0xFFFFE5DC)
    MissionKind.STARS_EARNED -> Color(0xFFFFF3C4)
}

// MARK: 보물상자

@Composable
private fun ChestSlot(
    state: HomeYard.Chest,
    bouncePhase: Float,
    popScale: Float,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == HomeYard.Chest.READY) {
        val openLabel = stringResource(R.string.mission_open_chest)
        PressableCard(
            modifier = modifier.clearAndSetSemantics {
                contentDescription = openLabel
                role = Role.Button
                onClick(label = openLabel) {
                    onOpen()
                    true
                }
            },
            onClickLabel = openLabel,
            onClick = onOpen,
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                ChestContent(state = state, bouncePhase = bouncePhase, popScale = popScale)
            }
        }
    } else {
        val label = if (state == HomeYard.Chest.OPENED) {
            stringResource(R.string.mission_come_back_tomorrow)
        } else {
            stringResource(R.string.mission_chest_hint)
        }
        Box(
            modifier = modifier.clearAndSetSemantics { contentDescription = label },
            contentAlignment = Alignment.TopCenter,
        ) {
            ChestContent(state = state, bouncePhase = 0f, popScale = popScale)
        }
    }
}

@Composable
private fun ChestContent(
    state: HomeYard.Chest,
    bouncePhase: Float,
    popScale: Float,
) {
    val world = LocalWorld.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(MISSION_RING_SIZE), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(
                    if (state == HomeYard.Chest.OPENED) R.drawable.game_chest_open else R.drawable.game_chest_closed,
                ),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(width = 62.dp, height = 58.dp)
                    .graphicsLayer {
                        translationY = -bouncePhase * 6.dp.toPx()
                        scaleX = popScale
                        scaleY = popScale
                    },
            )
        }
        Row(
            Modifier.alpha(if (state == HomeYard.Chest.OPENED) 0.45f else 1f),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "+${DailyMissionPlan.CHEST_STARS}",
                style = suite(FontWeight.Black, 13),
                color = world.text,
            )
            Image(
                painter = painterResource(R.drawable.game_icon_coin),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** 균등 분할 가로 줄(weight 1f)의 자연 폭 계산용 프로브 — 가장 넓은 칸 폭 × 칸 수 + 간격 */
@Composable
private fun EqualSlotRowProbe(
    spacing: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        val maxSlotW = placeables.maxOfOrNull { it.width } ?: 0
        val maxH = placeables.maxOfOrNull { it.height } ?: 0
        val gap = spacing.roundToPx()
        val totalW = if (placeables.isEmpty()) 0 else maxSlotW * placeables.size + gap * (placeables.size - 1)
        layout(totalW, maxH) {}
    }
}

// MARK: 이번 주 도장 — 월~일, 상자를 연 날은 분홍 ✓, 오늘은 line 테두리

@Composable
private fun WeekStamps(week: List<WeekStamp>) {
    val title = stringResource(R.string.mission_week_stamps)
    val stamped = week.filter { it.stamped }.map { WeeklyReport.weekdayName(Commit.todayStr(it.date)) }
    val a11yLabel = if (stamped.isEmpty()) title else "$title, ${stamped.joinToString(", ")}"

    // 큰 글꼴에서 긴 낱말(예: id "Stempel")이 84dp 안에서 가운데가 끊기지 않게 가장 긴 낱말 폭을 확인
    val titleStyle = suite(FontWeight.ExtraBold, 12)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = AppLanguage.formatLocale
    val titleFitsInline = remember(title, titleStyle, density.density, density.fontScale, locale) {
        val longestWordPx = splitBubbleWords(title, locale).maxOfOrNull { word ->
            measurer.measure(text = word, style = titleStyle).size.width
        } ?: 0
        longestWordPx <= with(density) { 82.dp.roundToPx() }
    }

    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = a11yLabel }) {
        if (!titleFitsInline) {
            StackedWeekStamps(title = title, week = week)
        } else {
            HorizontalViewThatFits(
                modifier = Modifier.fillMaxWidth(),
                choices = listOf(
                    HorizontalFitChoice(
                        probe = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.widthIn(max = 84.dp)) { WeekTitle(title) }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { DayCircles(week) }
                            }
                        },
                        content = {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.widthIn(max = 84.dp)) { WeekTitle(title) }
                                Spacer(Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { DayCircles(week) }
                            }
                        },
                    ),
                    HorizontalFitChoice(
                        probe = {},
                        content = { StackedWeekStamps(title = title, week = week) },
                    ),
                ),
            )
        }
    }
}

@Composable
private fun StackedWeekStamps(title: String, week: List<WeekStamp>) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WeekTitle(title)
        WorldFlowRow(horizontalSpacing = 6.dp, verticalSpacing = 6.dp) {
            DayCircles(week)
        }
    }
}

@Composable
private fun WeekTitle(title: String) {
    val world = LocalWorld.current
    PhraseText(
        title,
        style = suite(FontWeight.ExtraBold, 12),
        color = world.text2,
    )
}

@Composable
private fun DayCircles(week: List<WeekStamp>) {
    val world = LocalWorld.current
    week.forEach { day ->
        CircleFit(
            minDiameter = 30.dp,
            padding = 3.dp,
            background = {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (day.stamped) world.pink else world.paper2)
                        .border(
                            width = if (day.isToday) 2.5.dp else 2.dp,
                            color = if (day.stamped || day.isToday) world.line else world.track,
                            shape = CircleShape,
                        ),
                )
            },
        ) {
            if (day.stamped) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text(
                    WeeklyReport.weekdayLabel(Commit.todayStr(day.date)),
                    style = suite(if (day.isToday) FontWeight.Black else FontWeight.ExtraBold, 12).copy(fontSize = 11.5.sp),
                    color = if (day.isToday) world.text else world.text3,
                )
            }
        }
    }
}
