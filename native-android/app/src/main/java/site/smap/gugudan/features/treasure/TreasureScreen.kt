package site.smap.gugudan.features.treasure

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.AchievementDef
import site.smap.gugudan.core.Achievements
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.Level
import site.smap.gugudan.core.LevelInfo
import site.smap.gugudan.core.Modes
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BodyAccessory
import site.smap.gugudan.core.games.WardrobeItem
import site.smap.gugudan.core.games.MonsterChapter
import site.smap.gugudan.core.games.MonsterDex
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.Wardrobe
import site.smap.gugudan.core.games.WardrobeSlot
import site.smap.gugudan.designsystem.BadgeMedal
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.features.games.Minigames
import site.smap.gugudan.features.games.monster.MonsterArt
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.wardrobe.DressedGugu
import site.smap.gugudan.features.shell.GuardianKeyButton
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPlayRewards
import site.smap.gugudan.store.LocalRouter
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.PlayRewardsStore
import java.text.NumberFormat

// 보물 탭 — 아이가 모은 것을 본다 (계획서 redesign-v1 3-5, V1 shots/04-treasure.png, iOS TreasureView.swift 대응).
// 블록: 머리("보물" + 보호자 열쇠) → 나 판(옷 입은 구구·레벨·XP) → 옷장 판(판 전체가 옷장 단추) → 몬스터 도감 판
// → 배지 판(메달 → 업적 상세, 머리 줄 → 배지 목록) → 최고 기록 판.
// 넘침·높이 통일 규칙(3-0): 글이 든 상자는 내용대로 커지고, 한 줄에 안 들어가면 칸 수를 줄이거나 세로로 쌓는다.
// 같은 가로 줄에 나란히 놓인 칸들은 가장 높은 칸의 높이에 맞춘다.

/** 배지 판에 보이는 메달 수 */
internal const val TREASURE_MEDAL_COUNT = 5

/** 별이 모자란 옷장 장신구 채도 낮춤 (iOS grayscale(0.6) 대응) */
private val TOO_PRICEY_GRAYSCALE = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.4f) })

/** 한 줄 칸 수로 묶는다 (iOS TreasureView.chunked 대응) */
internal fun <T> chunkRows(items: List<T>, size: Int): List<List<T>> {
    require(size > 0) { "한 줄 칸 수는 1 이상이어야 함: $size" }
    return items.chunked(size)
}

@Composable
fun TreasureScreen() {
    val world = LocalWorld.current
    val game = LocalGame.current
    val rewards = LocalPlayRewards.current
    val router = LocalRouter.current

    var selectedAchievement by remember { mutableStateOf<AchievementDef?>(null) }
    var badgeListOpen by remember { mutableStateOf(false) }

    // 상태 표시줄 영역은 스크롤 밖에 두어 스크롤한 내용이 시계·배터리 밑으로 비치지 않게 한다
    Box(
        Modifier
            .fillMaxSize()
            .background(world.cream)
            .statusBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .readableWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            TreasureHeader()
            MeCard(info = game.levelInfo, wearing = rewards.equipped, bodyItem = rewards.equippedBody)
            WardrobeCard(rewards = rewards, onOpenWardrobe = router::openWardrobe)
            DexCard(rewards = rewards)
            BadgeCard(
                unlocked = game.state.unlockedAchievements.toSet(),
                onOpenList = { badgeListOpen = true },
                onSelect = { selectedAchievement = it },
            )
            RecordsCard(rewards = rewards, bestScores = game.state.bestScores)
        }
    }

    selectedAchievement?.let { def ->
        AchievementDetailSheet(def = def, onDismiss = { selectedAchievement = null })
    }
    if (badgeListOpen) {
        BadgeListSheet(onDismiss = { badgeListOpen = false })
    }
}

// MARK: 머리

@Composable
private fun TreasureHeader() {
    val world = LocalWorld.current
    FitOrStackRow(
        gap = 8.dp,
        stackGap = 10.dp,
        leading = {
            Text(
                stringResource(R.string.game_result_treasures),
                style = suite(FontWeight.Black, 30),
                color = world.text,
                modifier = Modifier.semantics { heading() },
            )
        },
        trailing = { GuardianKeyButton() },
    )
}

// MARK: 나 판

@Composable
private fun MeCard(info: LevelInfo, wearing: Accessory?, bodyItem: BodyAccessory? = null) {
    val largeFont = LocalDensity.current.fontScale >= 1.4f
    val levelTitle = stringResource(Level.titleRes(info.level))
    val toNext = info.xpForNextLevel - info.currentLevelXp
    val a11yLabel = stringResource(R.string.level_summary_a11y, info.level, levelTitle, toNext)

    Box(
        Modifier
            .fillMaxWidth()
            .worldCard()
            .padding(16.dp)
            .clearAndSetSemantics { contentDescription = a11yLabel },
    ) {
        // 칭호가 길면 옆 칸 안에서 줄을 바꾼다. 큰 글꼴(1.4배 이상)에서만 구구 아래로 쌓는다
        if (largeFont) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MeGugu(wearing, bodyItem)
                MeInfo(info = info, levelTitle = levelTitle, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MeGugu(wearing, bodyItem)
                MeInfo(info = info, levelTitle = levelTitle, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MeGugu(wearing: Accessory?, bodyItem: BodyAccessory? = null) {
    DressedGugu(
        pose = GameArt.GuguPose.HAPPY,
        wearing = wearing,
        size = 112.dp,
        // 모자가 판 테두리에 닿지 않게 위 여백을 둔다
        modifier = Modifier.padding(top = 14.dp),
        bodyItem = bodyItem,
    )
}

@Composable
private fun MeInfo(info: LevelInfo, levelTitle: String, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(world.lav)
                .border(2.5.dp, world.line, CircleShape)
                .padding(horizontal = 12.dp, vertical = 3.dp),
        ) {
            Text(
                stringResource(R.string.lv, info.level),
                style = suite(FontWeight.Black, 16).copy(fontFeatureSettings = "tnum"),
                color = world.ink,
            )
        }
        Text(
            levelTitle,
            style = suite(FontWeight.Black, 22),
            color = world.text,
        )
        XpBar(info.progress)
        Text(
            stringResource(R.string.xp, info.currentLevelXp, info.xpForNextLevel),
            style = suite(FontWeight.Bold, 14).copy(fontFeatureSettings = "tnum"),
            color = world.text2,
        )
    }
}

@Composable
private fun XpBar(progress: Double) {
    val world = LocalWorld.current
    Box(
        Modifier
            .fillMaxWidth()
            .widthIn(min = 120.dp)
            .height(16.dp)
            .clip(CircleShape)
            .background(world.paper2)
            .border(2.5.dp, world.line, CircleShape),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0.0, 1.0).toFloat())
                .clip(CircleShape)
                .background(world.lav),
        )
    }
}

// MARK: 옷장 판 (판 전체가 단추 하나 — 사기·쓰기는 옷장 화면에서만)

@Composable
private fun WardrobeCard(rewards: PlayRewardsStore, onOpenWardrobe: () -> Unit) {
    val world = LocalWorld.current
    val owned = Accessory.entries.count { rewards.owns(it) } + BodyAccessory.entries.count { rewards.owns(it) }
    val cardLabel = stringResource(R.string.closet_of_accessories_owned, Wardrobe.TOTAL_COUNT, owned)

    PressableCard(
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        onClickLabel = stringResource(R.string.tap_to_open_the_closet),
        onClick = onOpenWardrobe,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .worldCard()
                .padding(16.dp)
                .clearAndSetSemantics { contentDescription = cardLabel },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CardHeader(
                title = stringResource(R.string.closet),
                icon = {
                    Image(
                        painter = painterResource(R.drawable.game_icon_hanger),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(30.dp),
                    )
                },
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CountText(owned, Wardrobe.TOTAL_COUNT)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.game_icon_coin),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(26.dp),
                            )
                            Text(
                                formatCount(rewards.stars),
                                style = suite(FontWeight.Black, 18).copy(fontFeatureSettings = "tnum"),
                                color = world.text,
                            )
                        }
                    }
                },
            )
            ResponsiveWardrobeSlots(rewards)
        }
    }
}

/** 6칸 한 줄 → 안 들어가면 3칸 2줄 → 2칸 3줄. 같은 줄 칸 높이를 통일한다 */
@Composable
private fun ResponsiveWardrobeSlots(rewards: PlayRewardsStore) {
    val world = LocalWorld.current
    val previewItems = Wardrobe.showcaseAll(
        rewards.rewards.ownedMask,
        rewards.equipped,
        rewards.rewards.ownedBodyMask,
        rewards.equippedBody,
        rewards.stars,
        limit = 6,
    )
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val padH = 10.dp.roundToPx()
        val minBaseW = 46.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        // 가격 줄(코인 + 숫자)의 실제 폭을 재어 큰 글꼴에서 숫자가 줄 바꿈되지 않게 칸 수를 정한다
        val priceWidths = subcompose("slotPrices") {
            previewItems.forEach { item ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.game_icon_coin),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        formatCount(item.price),
                        style = suite(FontWeight.Black, 13).copy(fontFeatureSettings = "tnum"),
                        color = world.text,
                    )
                }
            }
        }.map { it.measure(loose).width }

        val minCellW = maxOf(minBaseW, (priceWidths.maxOrNull() ?: 0) + padH)
        val perRow = when {
            minCellW * 6 + gap * 5 <= maxW -> 6
            minCellW * 3 + gap * 2 <= maxW -> 3
            else -> 2
        }

        val rows = chunkRows(previewItems, perRow)
        val content = subcompose("slotGrid") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { item ->
                            WardrobeSlotCell(
                                item = item,
                                rewards = rewards,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val h = content.sumOf { it.height }
        layout(maxW, h) {
            var y = 0
            content.forEach { it.place(0, y); y += it.height }
        }
    }
}

@Composable
private fun WardrobeSlotCell(
    item: WardrobeItem,
    rewards: PlayRewardsStore,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    val look = when (item) {
        is WardrobeItem.Head -> Wardrobe.slot(item.item, rewards.rewards.ownedMask, rewards.equipped, rewards.stars)
        is WardrobeItem.Body -> Wardrobe.slot(item.item, rewards.rewards.ownedBodyMask, rewards.equippedBody, rewards.stars)
    }
    val fill = when (look) {
        WardrobeSlot.WEARING -> world.ok.copy(alpha = 0.55f)
        WardrobeSlot.OWNED -> world.paper2
        WardrobeSlot.AFFORDABLE -> world.sun.copy(alpha = 0.45f)
        WardrobeSlot.TOO_PRICEY -> world.paper2
    }
    val shape = RoundedCornerShape(14.dp)

    // 바깥 Box 는 자르지 않아 착용 중 초록 체크 딱지가 오른쪽 위 모서리 위로 자연스럽게 얹힌다
    Box(modifier.heightIn(min = 58.dp)) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(fill)
                .border(2.5.dp, world.line, shape)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Image(
                painter = painterResource(GameArt.res(item)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (look == WardrobeSlot.TOO_PRICEY) TOO_PRICEY_GRAYSCALE else null,
                modifier = Modifier
                    .size(width = 36.dp, height = 28.dp)
                    .alpha(if (look == WardrobeSlot.TOO_PRICEY) 0.45f else 1f),
            )
            if (look == WardrobeSlot.AFFORDABLE || look == WardrobeSlot.TOO_PRICEY) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.game_icon_coin),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        formatCount(item.price),
                        style = suite(FontWeight.Black, 13).copy(fontFeatureSettings = "tnum"),
                        color = if (look == WardrobeSlot.TOO_PRICEY) world.text2 else world.text,
                    )
                }
            }
        }
        if (look == WardrobeSlot.WEARING) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(world.ok)
                    .border(2.dp, world.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

// MARK: 몬스터 도감 판 (단추 아님)

@Composable
private fun DexCard(rewards: PlayRewardsStore) {
    val world = LocalWorld.current
    val seen = MonsterDex.seenCount(rewards.dexSeenMask)
    var chapter by remember { mutableStateOf(MonsterChapter.FOREST) }

    Column(
        Modifier
            .fillMaxWidth()
            .worldCard()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CardHeader(
            title = stringResource(R.string.monster_book_2),
            icon = {
                Image(
                    painter = painterResource(MonsterArt.res(MonsterKind.GREEN)),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(30.dp),
                )
            },
            trailing = { CountText(seen, MonsterDex.KINDS) },
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MonsterChapter.entries.forEach { ch ->
                val selected = chapter == ch
                val chSeen = ch.kinds.count { MonsterDex.isSeen(it, rewards.dexSeenMask) }
                val label = stringResource(
                    when (ch) {
                        MonsterChapter.FOREST -> R.string.dex_chapter_forest
                        MonsterChapter.OCEAN_SKY -> R.string.dex_chapter_ocean_sky
                        MonsterChapter.LEGEND -> R.string.dex_chapter_legend
                    },
                )
                PressableCard(
                    modifier = Modifier.weight(1f),
                    onClick = { chapter = ch },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (selected) world.sun else world.paper2)
                            .border(2.dp, if (selected) world.line else world.track, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label,
                            style = suite(FontWeight.Black, 13),
                            color = if (selected) world.ink else world.text2,
                        )
                        Text(
                            "$chSeen/${ch.kinds.size}",
                            style = suite(FontWeight.Bold, 11).copy(fontFeatureSettings = "tnum"),
                            color = (if (selected) world.ink else world.text2).copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }
        ResponsiveDexGrid(rewards, chapter.kinds)
    }
}

/** 4열 2줄 → 안 들어가면 2열 4줄. 같은 줄 칸 높이를 통일한다 */
@Composable
private fun ResponsiveDexGrid(rewards: PlayRewardsStore, kinds: List<MonsterKind>) {
    val world = LocalWorld.current
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val padH = 22.dp.roundToPx()
        val minBaseW = 64.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val total = rewards.dexTotal
        val labelWidths = subcompose("dexLabels") {
            kinds.forEach { kind ->
                if (!MonsterDex.isUnlocked(kind, total)) {
                    Text(
                        "$total/${MonsterDex.unlockAt(kind)}",
                        style = suite(FontWeight.Black, 13).copy(fontFeatureSettings = "tnum"),
                        color = world.text2,
                    )
                }
            }
        }.map { it.measure(loose).width }

        val minCellW = maxOf(minBaseW, (labelWidths.maxOrNull() ?: 0) + padH)
        val perRow = if (minCellW * 4 + gap * 3 <= maxW) 4 else 2
        val rows = chunkRows(kinds, perRow)

        val content = subcompose("dexGrid") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { kind ->
                            DexCell(
                                kind = kind,
                                rewards = rewards,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val h = content.sumOf { it.height }
        layout(maxW, h) {
            var y = 0
            content.forEach { it.place(0, y); y += it.height }
        }
    }
}

@Composable
private fun DexCell(kind: MonsterKind, rewards: PlayRewardsStore, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val total = rewards.dexTotal
    val seen = MonsterDex.isSeen(kind, rewards.dexSeenMask)
    val unlocked = MonsterDex.isUnlocked(kind, total)
    val shape = RoundedCornerShape(16.dp)
    val bg = if (seen) world.ok.copy(alpha = 0.12f) else world.paper2
    val lineColor = world.line

    val borderMod = if (unlocked) {
        Modifier.border(2.5.dp, lineColor, shape)
    } else {
        Modifier.drawWithContent {
            drawContent()
            val stroke = 2.5.dp.toPx()
            val half = stroke / 2f
            val r = (16.dp.toPx() - half).coerceAtLeast(0f)
            drawRoundRect(
                color = lineColor,
                topLeft = Offset(half, half),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                ),
            )
        }
    }

    Box(
        modifier
            .heightIn(min = 74.dp)
            .clip(shape)
            .background(bg)
            .then(borderMod)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (seen) {
            Image(
                painter = painterResource(MonsterArt.res(kind)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(58.dp),
            )
        } else {
            Image(
                painter = painterResource(MonsterArt.res(kind)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(world.text3.copy(alpha = 0.45f), BlendMode.SrcIn),
                modifier = Modifier.size(58.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "?",
                    style = suite(FontWeight.Black, 26),
                    color = world.text2,
                )
                if (!unlocked) {
                    Text(
                        "$total/${MonsterDex.unlockAt(kind)}",
                        style = suite(FontWeight.Black, 13).copy(fontFeatureSettings = "tnum"),
                        color = world.text2,
                    )
                }
            }
        }
    }
}

// MARK: 배지 판

@Composable
private fun BadgeCard(
    unlocked: Set<String>,
    onOpenList: () -> Unit,
    onSelect: (AchievementDef) -> Unit,
) {
    val world = LocalWorld.current
    val earned = Achievements.all.count { it.id in unlocked }
    val total = Achievements.all.size
    val headerLabel = stringResource(R.string.badges_of, total, earned)
    val medals = Achievements.showcase(unlocked, TREASURE_MEDAL_COUNT)

    Column(
        Modifier
            .fillMaxWidth()
            .worldCard()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PressableCard(
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
            onClickLabel = stringResource(R.string.shows_all_badges),
            onClick = onOpenList,
        ) {
            Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = headerLabel }) {
                CardHeader(
                    title = stringResource(R.string.badges),
                    icon = {
                        Image(
                            painter = WorldArt.image("icon_trophy"),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(30.dp),
                        )
                    },
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CountText(earned, total)
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = world.text2,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            medals.forEach { achievement ->
                val on = achievement.id in unlocked
                val name = stringResource(achievement.nameRes)
                val medalLabel = stringResource(if (on) R.string.earned else R.string.in_progress, name)
                PressableCard(
                    modifier = Modifier.weight(1f).semantics { role = Role.Button },
                    onClick = { onSelect(achievement) },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .clearAndSetSemantics { contentDescription = medalLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        BadgeMedal(icon = achievement.icon, earned = on, diameter = 54.dp)
                    }
                }
            }
        }
    }
}

// MARK: 최고 기록 판 (단추 아님)

private data class BestRecordItem(
    val id: String,
    val name: String,
    val value: String,
)

@Composable
private fun RecordsCard(rewards: PlayRewardsStore, bestScores: Map<GameMode, Int>) {
    val world = LocalWorld.current
    val stairsBest = rewards.best(PlayGame.STAIRS)
    val monsterBest = rewards.best(PlayGame.MONSTER)
    val bingoBest = rewards.best(PlayGame.BINGO)
    val trainBest = rewards.best(PlayGame.TRAIN)
    val challengeBest = bestScores[GameMode.CHALLENGE] ?: 0
    val survivalBest = bestScores[GameMode.SURVIVAL] ?: 0

    val items = listOf(
        BestRecordItem(
            id = "stairs",
            name = stringResource(Minigames.nameRes(Minigame.STAIRS)),
            value = if (stairsBest > 0) pluralStringResource(R.plurals.steps, stairsBest, stairsBest) else "—",
        ),
        BestRecordItem(
            id = "monster",
            name = stringResource(Minigames.nameRes(Minigame.MONSTER)),
            value = if (monsterBest > 0) pluralStringResource(R.plurals.monsters, monsterBest, monsterBest) else "—",
        ),
        BestRecordItem(
            id = "bingo",
            name = stringResource(Minigames.nameRes(Minigame.BINGO)),
            value = if (bingoBest > 0) pluralStringResource(R.plurals.bingo_lines, bingoBest, bingoBest) else "—",
        ),
        BestRecordItem(
            id = "train",
            name = stringResource(Minigames.nameRes(Minigame.TRAIN)),
            value = if (trainBest > 0) pluralStringResource(R.plurals.train_cars, trainBest, trainBest) else "—",
        ),
        BestRecordItem(
            id = "challenge",
            name = stringResource(Modes.def(GameMode.CHALLENGE).nameRes),
            value = if (challengeBest > 0) pluralStringResource(R.plurals.pts, challengeBest, challengeBest) else "—",
        ),
        BestRecordItem(
            id = "survival",
            name = stringResource(Modes.def(GameMode.SURVIVAL).nameRes),
            value = if (survivalBest > 0) pluralStringResource(R.plurals.pts, survivalBest, survivalBest) else "—",
        ),
    )

    Column(
        Modifier
            .fillMaxWidth()
            .worldCard()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.best_scores),
            style = suite(FontWeight.Black, 20),
            color = world.text,
            modifier = Modifier.semantics { heading() },
        )
        ResponsiveRecordsGrid(items)
    }
}

/** 2열 2줄 → 값이나 긴 단어가 반 칸에 안 들어가거나 큰 글꼴이면 1열 4줄. 같은 줄 칸 높이를 통일한다 */
@Composable
private fun ResponsiveRecordsGrid(items: List<BestRecordItem>) {
    val world = LocalWorld.current
    val largeFont = LocalDensity.current.fontScale >= 1.4f

    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val padH = 24.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val valueWidths = subcompose("recVals") {
            items.forEach { rec ->
                Text(
                    rec.value,
                    style = suite(FontWeight.Black, 20).copy(fontFeatureSettings = "tnum"),
                    color = world.text,
                )
            }
        }.map { it.measure(loose).width }

        val words = items.flatMap { it.name.split(' ', '·') }.filter { it.isNotEmpty() }
        val wordWidths = subcompose("recWords") {
            words.forEach { w ->
                Text(w, style = suite(FontWeight.Bold, 13), color = world.text2)
            }
        }.map { it.measure(loose).width }

        val halfCol = (maxW - gap) / 2
        val maxValNeed = (valueWidths.maxOrNull() ?: 0) + padH
        val maxWordNeed = (wordWidths.maxOrNull() ?: 0) + padH
        val perRow = if (!largeFont && maxValNeed <= halfCol && maxWordNeed <= halfCol) 2 else 1
        val rows = chunkRows(items, perRow)

        val content = subcompose("recGrid") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { record ->
                            RecordTile(record, Modifier.weight(1f).fillMaxHeight())
                        }
                        if (row.size < perRow) {
                            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val h = content.sumOf { it.height }
        layout(maxW, h) {
            var y = 0
            content.forEach { it.place(0, y); y += it.height }
        }
    }
}

@Composable
private fun RecordTile(record: BestRecordItem, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(world.paper2)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clearAndSetSemantics { contentDescription = "${record.name} ${record.value}" },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            record.name,
            style = suite(FontWeight.Bold, 13),
            color = world.text2,
        )
        Text(
            record.value,
            style = suite(FontWeight.Black, 20).copy(fontFeatureSettings = "tnum"),
            color = world.text,
        )
    }
}

// MARK: 공통

/** 판 머리 — [그림 제목 … 오른쪽 값], 한 줄에 안 들어가면 값을 제목 아래 줄로 */
@Composable
private fun CardHeader(
    title: String,
    icon: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val world = LocalWorld.current
    FitOrStackRow(
        gap = 8.dp,
        stackGap = 6.dp,
        leading = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icon()
                Text(
                    title,
                    style = suite(FontWeight.Black, 20),
                    color = world.text,
                )
            }
        },
        trailing = trailing,
    )
}

@Composable
private fun CountText(count: Int, total: Int) {
    val world = LocalWorld.current
    Text(
        "$count / $total",
        style = suite(FontWeight.Black, 18).copy(fontFeatureSettings = "tnum"),
        color = world.text2,
    )
}

/** 한 줄에 들어가면 [leading … trailing], 아니면 [leading / trailing] 세로로 쌓는다 (SwiftUI ViewThatFits 대응) */
@Composable
private fun FitOrStackRow(
    gap: Dp,
    stackGap: Dp,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val leadW = subcompose("fitLead", leading).first().measure(loose).width
        val trailW = subcompose("fitTrail", trailing).first().measure(loose).width

        val content = subcompose("fitBody") {
            if (leadW + gapPx + trailW <= maxW) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leading()
                    trailing()
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(stackGap),
                ) {
                    leading()
                    trailing()
                }
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val h = content.sumOf { it.height }
        layout(maxW, h) {
            var y = 0
            content.forEach { it.place(0, y); y += it.height }
        }
    }
}

private fun formatCount(n: Int): String = NumberFormat.getIntegerInstance(AppLanguage.formatLocale).format(n)
