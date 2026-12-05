package site.smap.gugudan.features.map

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.IslandPlan
import site.smap.gugudan.core.Modes
import site.smap.gugudan.core.Problem
import site.smap.gugudan.designsystem.CircleFit
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldTile
import site.smap.gugudan.features.games.Minigames
import site.smap.gugudan.features.paywall.MinigameTrial
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.Minigame

// 섬 시트 타일 (계획서 redesign-v1 3-4, V1 shots/03-island-sheet.png, iOS MethodTile.swift 대응).
// MethodTile = ② 풀기(위 칸에 실제 문제 모양, 아래 칸에 모드 이름), StudyTile = ① 배우기, GameTile = ③ 놀기.
// 넘침 규칙(3-0): 숫자 상자는 내용 폭(최소 정사각)이고 식은 한 줄로 둔다 — 안 들어가면 TileGrid 가 1열로 바꾼다.
// 이름은 감겨서 두 줄이 될 수 있고, 같은 줄의 타일은 TileGrid 가 높이를 맞춘다.
// 타일 바탕은 낮·밤 모두 같은 파스텔이다 — 위에 남색(world.ink) 식을 그려 밤 테마에서도 대비가 유지된다.

private val OX_GREEN = Color(0xFF22B573)
private val OX_ROSE = Color(0xFFF0506E)
private val BLANK_FILL = Color(0xFFFFF3C4)
private val STUDY_TINT = Color(0xFFE3F3FF)
private val STAIRS_TINT = Color(0xFFD6EEFF)
private val MONSTER_TINT = Color(0xFFD4F5E1)
private val TRAIN_TINT = Color(0xFFDDF3FF)
private val DISABLED_TINT = Color(0xFFE6E9F2)
private val GRAYSCALE = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun MethodTile(
    mode: GameMode,
    sample: Problem,
    recommended: Boolean,
    locked: Boolean,
    best: Int,
    onClick: () -> Unit,
) {
    require(Modes.list.any { it.id == mode }) { "섬 시트 풀기 타일이 없는 모드: $mode" }
    val world = LocalWorld.current
    val name = stringResource(Modes.def(mode).nameRes)
    val hasTextCorner = !locked && (recommended || best > 0)
    val accessibilityName = when {
        locked -> stringResource(R.string.locked, name)
        recommended -> stringResource(R.string.recommended, name)
        best > 0 -> pluralStringResource(R.plurals.best_points_2, best, name, best)
        else -> name
    }
    val clickHint = stringResource(if (locked) R.string.tap_to_call_a_grown_up else R.string.tap_to_start_right_away)

    PressableCard(
        modifier = Modifier
            .fillMaxSize()
            .clearAndSetSemantics {
                contentDescription = accessibilityName
                role = Role.Button
                onClick(label = clickHint) { onClick(); true }
            },
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize().worldTile()) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(methodTint(mode))
                        .padding(horizontal = 8.dp)
                        .padding(top = if (hasTextCorner) 0.dp else 16.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // 글 딱지(추천·최고 기록) 자리를 비워 둔다 — 큰 글꼴에서 커진 딱지가 식을 덮지 않게 한다
                        if (hasTextCorner) {
                            Box(Modifier.alpha(0f)) {
                                MethodCorner(locked = false, recommended = recommended, best = best)
                            }
                        }
                        TileFigure(mode = mode, sample = sample, modifier = Modifier.alpha(if (locked) 0.45f else 1f))
                    }
                }
                Box(Modifier.fillMaxWidth().height(2.5.dp).background(world.line))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                        .background(world.paper)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PhraseText(
                        name,
                        style = suite(FontWeight.Black, 15),
                        color = world.text,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                MethodCorner(locked = locked, recommended = recommended, best = best)
            }
        }
    }
}

@Composable
private fun MethodCorner(locked: Boolean, recommended: Boolean, best: Int) {
    val world = LocalWorld.current
    when {
        locked -> Image(
            painter = painterResource(R.drawable.game_icon_lock),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.padding(6.dp).size(28.dp),
        )
        recommended -> RecommendRibbon()
        best > 0 -> Box(
            Modifier
                .padding(6.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.dp, world.ink, CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                stringResource(R.string.best, best),
                style = suite(FontWeight.Black, 11),
                color = world.ink,
            )
        }
    }
}

private fun methodTint(mode: GameMode): Color = when (mode) {
    GameMode.PRACTICE -> Color(0xFFE9E8FF)
    GameMode.TIME_ATTACK -> Color(0xFFFFF0CC)
    GameMode.MISSING -> Color(0xFFF3E6FF)
    GameMode.TRUEFALSE -> Color(0xFFDFF7EA)
    GameMode.CHALLENGE -> Color(0xFFFFE6D5)
    GameMode.SURVIVAL -> Color(0xFFFFE1E8)
    else -> Color(0xFFEEF2FF)
}

/** 타일 위 칸의 문제 모양 — 한 줄(식을 쪼개지 않는다) */
@Composable
private fun TileFigure(mode: GameMode, sample: Problem, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val a = sample.a
    val b = sample.b
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (mode) {
            GameMode.PRACTICE -> {
                NumberBox("$a"); Operator("×"); NumberBox("$b"); Operator("="); NumberBox("?", blank = true)
            }
            GameMode.TIME_ATTACK -> {
                Image(
                    painter = painterResource(R.drawable.game_icon_hourglass),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 30.dp, height = 40.dp),
                )
                NumberBox("$a"); Operator("×"); NumberBox("$b")
            }
            GameMode.MISSING -> {
                NumberBox("$a"); Operator("×"); NumberBox("?", blank = true); Operator("="); NumberBox("${a * b}")
            }
            GameMode.TRUEFALSE -> {
                NumberBox("$a×$b=${IslandPlan.oxShown(sample)}", small = true)
                OxCircle("O", OX_GREEN)
                OxCircle("✕", OX_ROSE)
            }
            GameMode.CHALLENGE -> {
                CircleFit(
                    minDiameter = 36.dp,
                    padding = 3.dp,
                    background = {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(2.5.dp, world.ink, CircleShape),
                        )
                    },
                ) {
                    Text("60", style = suite(FontWeight.Black, 15), color = world.ink)
                }
                NumberBox("$a"); Operator("×"); NumberBox("$b")
            }
            GameMode.SURVIVAL -> {
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(3) {
                        Icon(Icons.Filled.Favorite, null, tint = OX_ROSE, modifier = Modifier.size(15.dp))
                    }
                }
                NumberBox("$a"); Operator("×"); NumberBox("$b")
            }
            else -> Unit
        }
    }
}

/** 숫자 상자 — 내용 폭, 최소 정사각. 빈칸(?)은 점선 + 노란 바탕 */
@Composable
private fun NumberBox(text: String, blank: Boolean = false, small: Boolean = false) {
    val world = LocalWorld.current
    val radius = if (small) 8.dp else 10.dp
    val strokeWidth = if (small) 2.dp else 2.5.dp
    val shape = RoundedCornerShape(radius)
    val ink = world.ink

    Box(
        Modifier
            .widthIn(min = if (small) 0.dp else 32.dp)
            .heightIn(min = if (small) 26.dp else 34.dp)
            .clip(shape)
            .background(if (blank) BLANK_FILL else Color.White)
            .then(
                if (blank) {
                    Modifier.drawWithContent {
                        drawContent()
                        val sw = strokeWidth.toPx()
                        val half = sw / 2f
                        val r = (radius.toPx() - half).coerceAtLeast(0f)
                        drawRoundRect(
                            color = ink,
                            topLeft = Offset(half, half),
                            size = Size(size.width - sw, size.height - sw),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(
                                width = sw,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                            ),
                        )
                    }
                } else {
                    Modifier.border(strokeWidth, ink, shape)
                },
            )
            .padding(horizontal = if (small) 6.dp else 5.dp, vertical = if (small) 3.dp else 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = suite(FontWeight.Black, if (small) 14 else 20),
            color = ink,
        )
    }
}

@Composable
private fun Operator(symbol: String) {
    val world = LocalWorld.current
    Text(symbol, style = suite(FontWeight.Black, 18), color = world.ink.copy(alpha = 0.75f))
}

@Composable
private fun OxCircle(mark: String, fill: Color) {
    val world = LocalWorld.current
    CircleFit(
        minDiameter = 30.dp,
        padding = 3.dp,
        background = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(fill)
                    .border(2.5.dp, world.ink, CircleShape),
            )
        },
    ) {
        Text(mark, style = suite(FontWeight.Black, 16), color = Color.White)
    }
}

/** "추천" 딱지 — 타일 오른쪽 위 모서리에 걸친다(sun 은 시작하는 것에만: 추천 타일이 곧 시작 단추라 sun) */
@Composable
private fun RecommendRibbon() {
    val world = LocalWorld.current
    val shape = RoundedCornerShape(topStart = 0.dp, topEnd = 18.dp, bottomEnd = 0.dp, bottomStart = 14.dp)
    Box(
        Modifier
            .clip(shape)
            .background(world.sun)
            .border(2.5.dp, world.line, shape)
            .padding(start = 10.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
    ) {
        Text(
            stringResource(R.string.pick),
            style = suite(FontWeight.Black, 12),
            color = world.ink,
        )
    }
}

// MARK: - ① 배우기

/**
 * 한 줄 전체 폭 타일 — 책 그림 + 식 칩 1개("5 × 2 = 10") + "표 보고 외우기" (iOS StudyTile 대응).
 * 한 줄에 안 들어가면 글이 칩 아래로 내려가고, 그래도 넘치면 책 그림·칩·글을 한 줄씩 쌓는다.
 */
@Composable
fun StudyTile(
    table: Int,
    recommended: Boolean,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val name = stringResource(R.string.table_listen)
    val a11yLabel = if (recommended) stringResource(R.string.recommended, name) else name
    val a11yHint = stringResource(R.string.see_the_table_and_learn_it_by_ear)
    // 식 칩 안 공백은 줄바꿈 없는 공백(\u00A0)으로 둬서 "19 × 2 = 38" 이 두 줄로 쪼개지지 않게 한다
    val chipText = IslandPlan.studyChip(table).replace(' ', '\u00A0')

    val book: @Composable () -> Unit = {
        Image(
            painter = WorldArt.image("icon_book"),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(width = 46.dp, height = 42.dp),
        )
    }
    val chip: @Composable () -> Unit = { NumberBox(chipText, small = true) }
    val label: @Composable () -> Unit = {
        PhraseText(
            name,
            style = suite(FontWeight.Black, 16),
            color = world.text,
            textAlign = TextAlign.Center,
        )
    }
    val ribbonRoom: @Composable () -> Unit = {
        if (recommended) {
            Box(Modifier.alpha(0f)) { RecommendRibbon() }
        }
    }

    PressableCard(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = a11yLabel
                role = Role.Button
                onClick(label = a11yHint) { onClick(); true }
            },
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxWidth().worldTile()) {
            HorizontalViewThatFits(
                choices = listOf(
                    // ① 한 줄: [책 + 식 칩 | 표 보고 외우기]
                    HorizontalFitChoice(
                        probe = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    book(); chip()
                                }
                                Spacer(Modifier.width(2.5.dp))
                                Column(
                                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    ribbonRoom(); label()
                                }
                            }
                        },
                        content = {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(STUDY_TINT)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    book(); chip()
                                }
                                Box(Modifier.width(2.5.dp).fillMaxHeight().background(world.line))
                                Column(
                                    Modifier
                                        .fillMaxHeight()
                                        .background(world.paper)
                                        .padding(horizontal = 14.dp)
                                        .padding(top = if (recommended) 0.dp else 10.dp, bottom = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                                ) {
                                    ribbonRoom(); label()
                                }
                            }
                        },
                    ),
                    // ② 두 줄: [책 + 식 칩] / [표 보고 외우기]
                    HorizontalFitChoice(
                        probe = {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                book(); chip()
                            }
                        },
                        content = {
                            Column(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(STUDY_TINT)
                                        .padding(horizontal = 12.dp)
                                        .padding(top = if (recommended) 0.dp else 10.dp, bottom = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    ribbonRoom()
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        book(); chip()
                                    }
                                }
                                Box(Modifier.fillMaxWidth().height(2.5.dp).background(world.line))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(world.paper)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    label()
                                }
                            }
                        },
                    ),
                    // ③ 세 줄: [책 / 식 칩] / [표 보고 외우기]
                    HorizontalFitChoice(
                        probe = {
                            Column(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(STUDY_TINT)
                                        .padding(horizontal = 12.dp)
                                        .padding(top = if (recommended) 0.dp else 10.dp, bottom = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    ribbonRoom()
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        book(); chip()
                                    }
                                }
                                Box(Modifier.fillMaxWidth().height(2.5.dp).background(world.line))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(world.paper)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    label()
                                }
                            }
                        },
                    ),
                ),
            )
            if (recommended) {
                Box(Modifier.align(Alignment.TopEnd)) { RecommendRibbon() }
            }
        }
    }
}

// MARK: - ③ 놀기

/**
 * 게임 타일 — 그림 + 이름 + 아래 줄(무료 "10문제 체험", 이용권 "5단으로"·"섞어서") (iOS GameTile 대응).
 * 고른 단을 못 쓰는 게임(구구 몬스터 10단 이상)은 회색 + "9단까지".
 */
@Composable
fun GameTile(
    game: Minigame,
    table: Int?,
    isPremium: Boolean,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val strings = rememberStrings()
    val enabled = game.supports(table)
    val name = stringResource(Minigames.nameRes(game))
    val note = when {
        !enabled -> stringResource(R.string.monster_up_to_nine)
        else -> MinigameTrial.badge(strings, isPremium)
            ?: table?.let { stringResource(R.string.with_table, it) }
            ?: stringResource(R.string.mix_tables)
    }
    val tint = when {
        !enabled -> DISABLED_TINT
        game == Minigame.STAIRS -> STAIRS_TINT
        game == Minigame.MONSTER -> MONSTER_TINT
        game == Minigame.TRAIN -> TRAIN_TINT
        else -> Color(0xFFFFE1F0)
    }
    val a11yLabel = if (enabled) "$name, $note" else stringResource(R.string.game_tile_up_to_nine_label, name)
    val a11yHint = if (enabled) {
        table?.let { stringResource(R.string.starts_with_the_times_table, it) }
            ?: stringResource(R.string.starts_with_mixed_tables)
    } else null

    PressableCard(
        modifier = Modifier
            .fillMaxSize()
            .clearAndSetSemantics {
                contentDescription = a11yLabel
                role = Role.Button
                if (enabled && a11yHint != null) {
                    onClick(label = a11yHint) { onClick(); true }
                } else {
                    disabled()
                }
            },
        enabled = enabled,
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .heightIn(min = 72.dp)
                .worldTile()
                .background(tint)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(Minigames.thumbnail(game)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (enabled) null else GRAYSCALE,
                modifier = Modifier
                    .size(56.dp)
                    .alpha(if (enabled) 1f else 0.5f),
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PhraseText(
                    name,
                    style = suite(FontWeight.Black, 16),
                    color = world.ink.copy(alpha = if (enabled) 1f else 0.55f),
                )
                PhraseText(
                    note,
                    style = suite(FontWeight.Bold, 12),
                    color = world.ink.copy(alpha = if (enabled) 0.75f else 0.55f),
                )
            }
        }
    }
}
