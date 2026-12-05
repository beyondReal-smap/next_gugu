package site.smap.gugudan.features.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PlayTriangle
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.rememberLongestWordWidthPx
import site.smap.gugudan.designsystem.rememberMotionSeconds
import site.smap.gugudan.designsystem.rememberReduceMotion
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.features.games.Minigames
import site.smap.gugudan.features.games.monster.MonsterArt
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.shared.Motion
import site.smap.gugudan.store.Minigame

// 게임 문 — 홈 아래 두 장(구구 계단·구구 몬스터, 계획서 redesign-v1 3-2, V1 shots/01-home.png, iOS GameDoor.swift 대응).
// 위는 게임 그림(문 그림 + 주인공, 고정 크기 그림 칸), 아래는 sun 이름판 "▶ 구구 계단"(두 줄까지 감김).
// 왼쪽 위 칩: 무료 "10문제 체험", 이용권 🏆 최고 기록(0 이면 없음). 두 장은 같은 줄이라 이름판이 늘어나 키를 맞춘다(3-0).
// 주인공 그림은 천천히 숨쉰다(Motion.cardBreath — 동작 줄이기면 멈춤, 덮여 있으면 쉼).

/** 그림 칸 기본 높이 — 작은 화면·큰 글꼴 스크롤 기준 */
internal val GAME_DOOR_ART_HEIGHT = 138.dp

/** 키 큰 화면에서 남는 높이를 먼저 채워 키우는 그림 칸 상한(시안 높이) */
internal val GAME_DOOR_MAX_ART_HEIGHT = 164.dp

@Composable
fun GameDoor(
    door: HomeYard.Door,
    paused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = true,
    artHeight: Dp = GAME_DOOR_ART_HEIGHT,
) {
    val world = LocalWorld.current
    val title = stringResource(Minigames.nameRes(door.game))
    val desc = stringResource(Minigames.descRes(door.game))
    val chipSpoken = door.chip?.let { chipSpoken(door.game, it) }
    val label = if (chipSpoken == null) title else "$title, $chipSpoken"
    val bg = when (door.game) {
        Minigame.STAIRS -> world.stairsDoor
        Minigame.MONSTER -> world.monsterDoor
        Minigame.BINGO -> world.bingoDoor
        Minigame.TRAIN -> world.trainDoor
    }

    PressableCard(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick(label = desc) {
                onClick()
                true
            }
        },
        onClickLabel = desc,
        onClick = onClick,
    ) {
        Column(
            (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .worldCard(radius = 28.dp, brush = bg, borderWidth = 3.dp, shadowOffset = 6.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(artHeight)
                    .clipToBounds(),
            ) {
                DoorArt(door.game, paused = paused, artHeight = artHeight)
                door.chip?.let { chip ->
                    DoorChipBadge(
                        chip = chip,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    )
                }
            }
            DoorNamePlate(
                title = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.weight(1f) else Modifier),
            )
        }
    }
}

@Composable
private fun chipSpoken(game: Minigame, chip: HomeYard.DoorChip): String = when (chip) {
    is HomeYard.DoorChip.Trial -> pluralStringResource(R.plurals.free_problems, chip.questions, chip.questions)
    is HomeYard.DoorChip.Best -> when (game) {
        Minigame.STAIRS -> pluralStringResource(R.plurals.best_steps, chip.count, chip.count)
        Minigame.MONSTER -> pluralStringResource(R.plurals.best_monsters, chip.count, chip.count)
        Minigame.BINGO -> pluralStringResource(R.plurals.best_lines, chip.count, chip.count)
        Minigame.TRAIN -> pluralStringResource(R.plurals.best_train_cars, chip.count, chip.count)
    }
}

/** 그림 칸 — 계단 = 문 왼쪽 + 점프하는 구구 오른쪽, 몬스터 = 숲 문 + 초록·분홍 몬스터.
 *  그림 칸이 138dp → 164dp 로 커져도 숲 문·몬스터 발이 이름판 위에 뜨지 않고 자연스럽게 커진다. */
@Composable
private fun DoorArt(game: Minigame, paused: Boolean, artHeight: Dp) {
    val grow = (artHeight - GAME_DOOR_ART_HEIGHT).coerceAtLeast(0.dp)
    Box(Modifier.fillMaxSize()) {
        when (game) {
            Minigame.STAIRS -> {
                Image(
                    painter = WorldArt.image("portal_stairs"),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .width(148.dp + grow * 0.6f)
                        .offset(x = (-12).dp, y = 14.dp + grow * 0.3f),
                )
                BreathingArt(
                    res = GameArt.GuguPose.JUMP.res,
                    width = 100.dp + grow * 0.3f,
                    phase = 0.0,
                    paused = paused,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(Alignment.TopEnd, unbounded = true)
                        .offset(x = 4.dp, y = 20.dp + grow * 0.5f),
                )
            }
            Minigame.MONSTER -> {
                Image(
                    painter = WorldArt.image("portal_forest"),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .wrapContentSize(Alignment.BottomCenter, unbounded = true)
                        .width(156.dp + grow * 0.6f)
                        .offset(y = 16.dp),
                )
                BreathingArt(
                    res = MonsterArt.res(MonsterKind.GREEN),
                    width = 96.dp + grow * 0.35f,
                    phase = Motion.CARD_BREATH_PHASE_STEP,
                    paused = paused,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .wrapContentSize(Alignment.BottomCenter, unbounded = true)
                        .offset(x = (-14).dp, y = (-2).dp),
                )
                Image(
                    painter = painterResource(MonsterArt.res(MonsterKind.PINK)),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                        .width(62.dp + grow * 0.25f)
                        .offset(x = 12.dp, y = (-2).dp),
                )
            }
            Minigame.BINGO -> {
                Image(
                    painter = WorldArt.image("portal_bingo"),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .wrapContentSize(Alignment.Center, unbounded = true)
                        .width(146.dp + grow * 0.5f)
                        .offset(x = (-10).dp, y = 4.dp),
                )
                BreathingArt(
                    res = R.drawable.game_bingo_stamp,
                    width = 66.dp + grow * 0.2f,
                    phase = Motion.CARD_BREATH_PHASE_STEP * 2,
                    paused = paused,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(Alignment.TopEnd, unbounded = true)
                        .offset(x = (-16).dp, y = 26.dp + grow * 0.3f),
                )
            }
            Minigame.TRAIN -> {
                Image(
                    painter = WorldArt.image("portal_train"),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .wrapContentSize(Alignment.Center, unbounded = true)
                        .width(150.dp + grow * 0.5f)
                        .offset(x = (-6).dp, y = 4.dp),
                )
                BreathingArt(
                    res = MonsterArt.res(MonsterKind.PURPLE),
                    width = 58.dp + grow * 0.2f,
                    phase = Motion.CARD_BREATH_PHASE_STEP * 3,
                    paused = paused,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(Alignment.TopEnd, unbounded = true)
                        .offset(x = (-8).dp, y = 18.dp + grow * 0.3f),
                )
            }
        }
    }
}

@Composable
private fun BreathingArt(
    @DrawableRes res: Int,
    width: Dp,
    phase: Double,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val breathing = !paused && !reduceMotion
    val time = rememberMotionSeconds(running = breathing)
    Image(
        painter = painterResource(res),
        contentDescription = null,
        contentScale = ContentScale.FillWidth,
        modifier = modifier
            .width(width)
            .graphicsLayer {
                if (!breathing) return@graphicsLayer
                val b = Motion.cardBreath(time.value, phase)
                translationY = (-b.lift).toFloat().dp.toPx()
                scaleX = b.scale.toFloat()
                scaleY = b.scale.toFloat()
            },
    )
}

@Composable
private fun doorChipText(chip: HomeYard.DoorChip): String = when (chip) {
    is HomeYard.DoorChip.Trial -> pluralStringResource(R.plurals.free_problems, chip.questions, chip.questions)
    is HomeYard.DoorChip.Best -> "${chip.count}"
}

/**
 * 게임 문 한 장의 이름판·칩 글이 낱말 중간에서 끊기지 않는 최소 폭(px).
 * TodayBubble 과 같은 규칙으로, 두 장을 나란히 놓을 때 안 들어가면 홈이 1열 세로로 전환한다.
 */
@Composable
internal fun rememberGameDoorMinWidthPx(doors: List<HomeYard.Door>): Int {
    val titles = doors.map { stringResource(Minigames.nameRes(it.game)) }
    val chipTexts = doors.mapNotNull { it.chip?.let { c -> doorChipText(c) } }
    val hasBestChip = doors.any { it.chip is HomeYard.DoorChip.Best }
    val titleWordMax = rememberLongestWordWidthPx(titles, suite(FontWeight.Black, 18))
    val chipWordMax = rememberLongestWordWidthPx(chipTexts, suite(FontWeight.Black, 13))
    val density = LocalDensity.current
    // 이름판 크롬: 카드 테두리(3+3) + 안쪽 패딩(8+8) + ▶(13) + 간격(8) + 줄바꿈 여유(4)
    val plateChromePx = with(density) { (6 + 16 + 13 + 8 + 4).dp.roundToPx() }
    // 칩 크롬: 카드 테두리(6) + 바깥 패딩(10+10) + 칩 테두리(4) + 안쪽 패딩(8+10) + 트로피(있으면 18+3) + 여유(4)
    val chipChromeDp = 6 + 20 + 4 + 18 + (if (hasBestChip) 21 else 0) + 4
    val chipChromePx = with(density) { chipChromeDp.dp.roundToPx() }
    return maxOf(plateChromePx + titleWordMax, if (chipTexts.isNotEmpty()) chipChromePx + chipWordMax else 0)
}

@Composable
private fun DoorChipBadge(chip: HomeYard.DoorChip, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val text = doorChipText(chip)
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 28.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.92f))
            .border(2.dp, world.line, shape)
            .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chip is HomeYard.DoorChip.Best) {
            Image(
                painter = WorldArt.image("icon_trophy"),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(18.dp),
            )
        }
        PhraseText(
            text,
            style = suite(FontWeight.Black, 13),
            color = world.ink,
        )
    }
}

@Composable
internal fun DoorNamePlate(title: String, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Row(
        modifier
            .heightIn(min = 50.dp)
            .background(world.sun)
            .drawWithContent {
                drawContent()
                val stroke = 3.dp.toPx()
                drawLine(
                    color = world.line,
                    start = Offset(0f, stroke / 2f),
                    end = Offset(size.width, stroke / 2f),
                    strokeWidth = stroke,
                )
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayTriangle(
            color = world.ink,
            modifier = Modifier.size(width = 13.dp, height = 18.dp),
        )
        PhraseText(
            title,
            style = suite(FontWeight.Black, 18),
            color = world.ink,
            textAlign = TextAlign.Center,
        )
    }
}
