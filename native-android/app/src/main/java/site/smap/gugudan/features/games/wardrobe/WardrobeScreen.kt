package site.smap.gugudan.features.games.wardrobe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BodyAccessory
import site.smap.gugudan.core.games.WardrobeCategory
import site.smap.gugudan.core.games.WardrobeItem
import site.smap.gugudan.designsystem.rememberMotionSeconds
import site.smap.gugudan.designsystem.rememberReduceMotion
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.shared.GameImages
import site.smap.gugudan.features.games.shared.GamePalette
import site.smap.gugudan.features.games.shared.GameViewport
import site.smap.gugudan.features.games.shared.HudBadgeState
import site.smap.gugudan.features.games.shared.JellyButton
import site.smap.gugudan.features.games.shared.LocalGameImages
import site.smap.gugudan.features.games.shared.Motion
import site.smap.gugudan.features.games.shared.PauseLayout
import site.smap.gugudan.features.games.shared.blockTouches
import site.smap.gugudan.features.games.shared.drawGameImage
import site.smap.gugudan.features.games.shared.drawGameImageFit
import site.smap.gugudan.features.games.shared.drawGameText
import site.smap.gugudan.features.games.shared.drawGugu
import site.smap.gugudan.features.games.shared.drawHudBadge
import site.smap.gugudan.features.games.shared.drawPill
import site.smap.gugudan.features.games.shared.jellyButtonHeight
import site.smap.gugudan.features.games.shared.measureGameTextBlock
import site.smap.gugudan.features.games.shared.multiplyFilter
import site.smap.gugudan.features.games.shared.placed
import site.smap.gugudan.features.games.shared.rememberGameImages
import site.smap.gugudan.features.games.shared.rememberGameInsets
import site.smap.gugudan.features.games.shared.rememberGameTextMeasurer
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.LocalPlayRewards
import kotlin.math.max
import kotlin.math.min

// 구구 꾸미기(옷장) 화면 (Unity 시험판 WardrobeScreen.cs 이식 → 2.11.0 24종 분류 + 스크롤 그리드 확장, iOS WardrobeView.swift 대응)

private val BACKDROP = Color(0xFFCFE9FF)
private val CARD_SIZE = Size(292f, 242f)
private const val CARD_GLOW_PAD = 26f
private const val PREVIEW_SIZE = 340f
private val CARD_COLORS = listOf(
    Color(0xFFFFC2CC), Color(0xFFD9F5C5), Color(0xFFCDEBFF),
    Color(0xFFD6D3E6), Color(0xFFE3D6FF), Color(0xFFFFF0B3),
)

@Composable
fun WardrobeScreen(onClose: () -> Unit) {
    val rewards = LocalPlayRewards.current
    val strings = rememberStrings()
    val model = remember { WardrobeModel(rewards, strings) }
    val images = rememberGameImages()
    remember(images) { images.preload(IMAGES) }

    BackHandler { onClose() }

    val running = model.running
    LaunchedEffect(model, running) {
        if (!running) return@LaunchedEffect
        var last = -1L
        while (true) {
            withFrameNanos { now ->
                if (last >= 0) model.advance(min((now - last) / 1_000_000_000.0, 0.1))
                last = now
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(BACKDROP)) {
        val density = LocalDensity.current
        val size = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        val insets = rememberGameInsets()
        val viewport = remember(size, insets) { GameViewport(size, insets) }
        Box(Modifier.fillMaxSize().blockTouches())
        CompositionLocalProvider(LocalGameImages provides images) {
            WardrobeContent(model, viewport, images, onClose)
        }
    }
}

@Composable
private fun WardrobeContent(model: WardrobeModel, viewport: GameViewport, images: GameImages, onClose: () -> Unit) {
    val measurer = rememberGameTextMeasurer()
    val density = LocalDensity.current
    val u = viewport.unit
    var category by remember { mutableStateOf(WardrobeCategory.ALL) }

    Box(Modifier.fillMaxSize()) {
        TopRow(model, viewport, images, measurer, onClose)

        val title = stringResource(R.string.wardrobe_title)
        val titleLayout = measureGameTextBlock(measurer, title, 76f * u, GamePalette.ink, density, maxWidth = 980f * u)
        val titleH = max(104f * u, titleLayout.height + 20f * u)
        Box(
            Modifier
                .placed(viewport.safeTop(0f, -192f), Size(1000f * u, titleH))
                .semantics {
                    heading()
                    contentDescription = title
                }
                .drawBehind { drawGameText(titleLayout, center) },
        )

        val actionBtnW = 860f * u
        val actionBtnH = jellyButtonHeight(measurer, model.actionTitle, actionBtnW, 152f * u, 60f * u, 0.75f, u, density)
        val extraActionU = max(0f, actionBtnH / u - 152f)

        val safe = viewport.safeRect
        val topLimitPx = safe.top + 250f * u + max(0f, titleH - 104f * u)
        val bottomLimitPx = safe.bottom - (54f + 152f + 26f + extraActionU) * u
        val middleHPx = max(200f, bottomLimitPx - topLimitPx)
        val middleW = with(density) { (1040f * u).toDp() }
        val middleH = with(density) { middleHPx.toDp() }

        Column(
            modifier = Modifier
                .placed(Offset(safe.center.x, topLimitPx + middleHPx / 2f), Size(1040f * u, middleHPx))
                .width(middleW)
                .height(middleH),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreviewBox(model, viewport, images)
            CategoryBar(selected = category, onSelect = {
                Haptics.selection()
                category = it
            })
            val items = remember(category) { category.allItems }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items, key = { it.sortOrder }) { item ->
                    GridCard(model, item, viewport, images, measurer)
                }
            }
        }

        ActionButton(model, viewport, actionBtnW, actionBtnH, extraActionU)
    }
}

@Composable
private fun CategoryBar(selected: WardrobeCategory, onSelect: (WardrobeCategory) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WardrobeCategory.entries.forEach { cat ->
            val active = selected == cat
            val label = stringResource(
                when (cat) {
                    WardrobeCategory.ALL -> R.string.wardrobe_cat_all
                    WardrobeCategory.CUTE -> R.string.wardrobe_cat_cute
                    WardrobeCategory.ADVENTURE -> R.string.wardrobe_cat_adventure
                    WardrobeCategory.SPECIAL -> R.string.wardrobe_cat_special
                    WardrobeCategory.BAG -> R.string.wardrobe_cat_bag
                    WardrobeCategory.CAPE_WING -> R.string.wardrobe_cat_cape_wing
                },
            )
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) GamePalette.gold else Color.White.copy(alpha = 0.78f))
                    .border(if (active) 2.5.dp else 1.5.dp, GamePalette.ink, CircleShape)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(cat) }
                    .semantics { this.selected = active }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(label, style = suite(FontWeight.Black, 14), color = GamePalette.ink)
            }
        }
    }
}

@Composable
private fun TopRow(
    model: WardrobeModel,
    viewport: GameViewport,
    images: GameImages,
    measurer: TextMeasurer,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val u = viewport.unit
    val back = stringResource(R.string.wardrobe_back)
    val backLayout = measureGameTextBlock(measurer, back, 50f * u, GamePalette.ink, density, maxWidth = 340f * u)
    val backW = max(260f * u, backLayout.width + 76f * u)
    val backH = max(HudBadgeState.HEIGHT * u, backLayout.height + 36f * u)
    val backCenterX = -500f + (backW / u) / 2f
    Box(
        Modifier
            .placed(viewport.safeTop(backCenterX, PauseLayout.HUD_ROW_Y), Size(backW, backH))
            .semantics { contentDescription = back }
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                Haptics.impactLight()
                onClose()
            }
            .drawBehind {
                drawPill(images, Rect(Offset.Zero, size))
                drawGameText(backLayout, center)
            },
    )
    val starsLabel = pluralStringResource(R.plurals.coins_collected, model.stars, model.stars)
    val badgeWidth = 340f
    Box(
        Modifier
            .placed(viewport.safeTop(526f - badgeWidth / 2f, PauseLayout.HUD_ROW_Y), viewport.px(badgeWidth, HudBadgeState.HEIGHT))
            .semantics { contentDescription = starsLabel }
            .drawBehind {
                model.frame
                drawHudBadge(model.starsBadge, images, measurer, R.drawable.game_icon_coin, center, badgeWidth, u)
            },
    )
}

@Composable
private fun PreviewBox(model: WardrobeModel, viewport: GameViewport, images: GameImages) {
    val u = viewport.unit
    val density = LocalDensity.current
    val wearing = model.previewWearing
    val bodyItem = model.previewBody
    val parts = buildList {
        if (wearing != null) add(accessoryName(wearing))
        if (bodyItem != null) add(bodyAccessoryName(bodyItem))
    }
    val label = if (parts.isEmpty()) {
        stringResource(R.string.wardrobe_preview_bare)
    } else {
        stringResource(R.string.wardrobe_preview_wearing, parts.joinToString(", "))
    }
    val boxPx = (PREVIEW_SIZE + 52f) * u
    val guguPx = PREVIEW_SIZE * u
    val boxDp = with(density) { boxPx.toDp() }
    val breathing = !rememberReduceMotion()
    val time = rememberMotionSeconds(running = breathing)

    Box(
        Modifier
            .size(boxDp)
            .semantics { contentDescription = label }
            .drawBehind {
                model.frame
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(Color.White.copy(alpha = 0.6f), radius = size.minDimension / 2f, center = Offset(c.x, c.y - 6f * u))
                val breath = if (breathing) Motion.cardBreath(time.value) else Motion.CardBreath(0.0, 1.0)
                translate(top = (-breath.lift).toFloat().dp.toPx()) {
                    scale((model.previewScale * breath.scale).toFloat(), pivot = c) {
                        drawGugu(images, GameArt.GuguPose.HAPPY, model.previewWearing, c, guguPx, bodyItem = model.previewBody)
                    }
                }
            },
    )
}

@Composable
private fun GridCard(
    model: WardrobeModel,
    item: WardrobeItem,
    viewport: GameViewport,
    images: GameImages,
    measurer: TextMeasurer,
) {
    val u = viewport.unit
    val density = LocalDensity.current
    val owned = model.owns(item)
    val isSelected = model.selectedItem == item
    val cannotAfford = model.cannotAfford(item)
    val priceText = when {
        model.isEquipped(item) -> stringResource(R.string.wardrobe_wearing)
        owned -> stringResource(R.string.wardrobe_owned)
        else -> "${item.price}"
    }
    val label = "${wardrobeItemName(item)}, $priceText"
    val cellW = with(density) { ((CARD_SIZE.width + CARD_GLOW_PAD) * u).toDp() }
    val cellH = with(density) { ((CARD_SIZE.height + CARD_GLOW_PAD) * u).toDp() }

    Box(
        Modifier
            .width(cellW)
            .height(cellH)
            .semantics {
                contentDescription = label
                selected = isSelected
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { model.select(item) }
            .drawBehind {
                val c = Offset(size.width / 2f, size.height / 2f)
                val w = CARD_SIZE.width * u
                val h = CARD_SIZE.height * u
                val jelly = images[R.drawable.game_card_jelly]
                if (isSelected) drawGameImage(jelly, c, size)
                drawGameImage(jelly, c, Size(w, h), colorFilter = multiplyFilter(CARD_COLORS[item.colorIndex % CARD_COLORS.size]))
                if (owned) {
                    val ownedLayout = measureGameTextBlock(measurer, priceText, 48f * u, GamePalette.ink, this, maxWidth = 252f * u)
                    val artY = if (ownedLayout.lineCount > 1) c.y - 44f * u else c.y - 34f * u
                    val textY = if (ownedLayout.lineCount > 1) c.y + 50f * u else c.y + 62f * u
                    drawGameImageFit(images[GameArt.res(item)], Offset(c.x, artY), Size(176f * u, 112f * u))
                    drawGameText(ownedLayout, Offset(c.x, textY))
                } else {
                    drawGameImageFit(images[GameArt.res(item)], Offset(c.x, c.y - 34f * u), Size(176f * u, 112f * u))
                    val priceColor = if (cannotAfford) GamePalette.wrong else GamePalette.ink
                    val priceLayout = measureGameTextBlock(measurer, priceText, 48f * u, priceColor, this)
                    val coinSide = 50f * u
                    val gap = 10f * u
                    val groupW = coinSide + gap + priceLayout.width
                    val groupLeft = c.x - groupW / 2f
                    drawGameImageFit(images[R.drawable.game_icon_coin], Offset(groupLeft + coinSide / 2f, c.y + 64f * u), Size(coinSide, coinSide))
                    drawGameText(priceLayout, Offset(groupLeft + coinSide + gap + priceLayout.width / 2f, c.y + 62f * u))
                }
            },
    )
}

@Composable
private fun ActionButton(
    model: WardrobeModel,
    viewport: GameViewport,
    btnW: Float,
    btnH: Float,
    extraU: Float,
) {
    val u = viewport.unit
    val color = when (model.action) {
        is WardrobeModel.Action.Buy, WardrobeModel.Action.Wear -> GamePalette.correct
        WardrobeModel.Action.TakeOff -> GamePalette.gold
        WardrobeModel.Action.None, is WardrobeModel.Action.NeedMore -> GamePalette.quit
    }
    JellyButton(
        model.actionTitle, color, GamePalette.ink, fontSize = 60f, jellyScale = 0.75f, unit = u,
        modifier = Modifier
            .placed(viewport.safeBottom(0f, 130f + extraU / 2f), Size(btnW, btnH))
            .graphicsLayer {
                model.frame
                translationX = model.actionShakeX.toFloat() * u
            },
        onClick = model::pressAction,
    )
}

@Composable
private fun accessoryName(item: Accessory): String = stringResource(
    when (item) {
        Accessory.RIBBON -> R.string.accessory_ribbon
        Accessory.FLOWER_CROWN -> R.string.accessory_flower_crown
        Accessory.PARTY_HAT -> R.string.accessory_party_hat
        Accessory.PIRATE_HAT -> R.string.accessory_pirate_hat
        Accessory.WIZARD_HAT -> R.string.accessory_wizard_hat
        Accessory.CROWN -> R.string.golden_crown
        Accessory.SPROUT -> R.string.accessory_sprout
        Accessory.CAP -> R.string.accessory_cap
        Accessory.BERET -> R.string.accessory_beret
        Accessory.BEANIE -> R.string.accessory_beanie
        Accessory.BUNNY_EARS -> R.string.accessory_bunny_ears
        Accessory.CAT_EARS -> R.string.accessory_cat_ears
        Accessory.CHEF_HAT -> R.string.accessory_chef_hat
        Accessory.EXPLORER_HAT -> R.string.accessory_explorer_hat
        Accessory.SAILOR_HAT -> R.string.accessory_sailor_hat
        Accessory.GRADUATION_CAP -> R.string.accessory_graduation_cap
        Accessory.KNIGHT_HELMET -> R.string.accessory_knight_helmet
        Accessory.ASTRONAUT_HELMET -> R.string.accessory_astronaut_helmet
        Accessory.HALO -> R.string.accessory_halo
        Accessory.WITCH_HAT -> R.string.accessory_witch_hat
        Accessory.DINO_HOOD -> R.string.accessory_dino_hood
        Accessory.UNICORN_HORN -> R.string.accessory_unicorn_horn
        Accessory.STAR_TIARA -> R.string.accessory_star_tiara
        Accessory.RAINBOW_CROWN -> R.string.accessory_rainbow_crown
    },
)

@Composable
private fun bodyAccessoryName(item: BodyAccessory): String = stringResource(
    when (item) {
        BodyAccessory.STAR_BAG -> R.string.body_star_bag
        BodyAccessory.STRAWBERRY_BAG -> R.string.body_strawberry_bag
        BodyAccessory.BEAR_BAG -> R.string.body_bear_bag
        BodyAccessory.CLOUD_BAG -> R.string.body_cloud_bag
        BodyAccessory.SCHOOL_BAG -> R.string.body_school_bag
        BodyAccessory.EXPLORER_PACK -> R.string.body_explorer_pack
        BodyAccessory.STAR_CAPE -> R.string.body_star_cape
        BodyAccessory.ANGEL_WINGS -> R.string.body_angel_wings
        BodyAccessory.BUTTERFLY_WINGS -> R.string.body_butterfly_wings
        BodyAccessory.DRAGON_WINGS -> R.string.body_dragon_wings
    },
)

@Composable
private fun wardrobeItemName(item: WardrobeItem): String = when (item) {
    is WardrobeItem.Head -> accessoryName(item.item)
    is WardrobeItem.Body -> bodyAccessoryName(item.item)
}

private val IMAGES: List<Int> = listOf(
    R.drawable.game_card_jelly, R.drawable.game_badge_pill, R.drawable.game_icon_coin, GameArt.GuguPose.HAPPY.res,
) + Accessory.entries.map { GameArt.res(it) } + BodyAccessory.entries.map { GameArt.res(it) }
