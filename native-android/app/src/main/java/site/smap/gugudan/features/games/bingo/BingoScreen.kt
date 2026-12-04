package site.smap.gugudan.features.games.bingo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import site.smap.gugudan.R
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BodyAccessory
import site.smap.gugudan.core.games.BingoCell
import site.smap.gugudan.core.games.BingoSession
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianStep
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.features.games.shared.GameCommit
import site.smap.gugudan.features.games.shared.GameCommitFeedback
import site.smap.gugudan.features.games.shared.GameImages
import site.smap.gugudan.features.games.shared.GamePalette
import site.smap.gugudan.features.games.shared.GameResultPanel
import site.smap.gugudan.features.games.shared.GameStartPanel
import site.smap.gugudan.features.games.shared.GameViewport
import site.smap.gugudan.features.games.shared.LocalGameImages
import site.smap.gugudan.features.games.shared.PauseButton
import site.smap.gugudan.features.games.shared.PauseLayout
import site.smap.gugudan.features.games.shared.PausePanel
import site.smap.gugudan.features.games.shared.centeredAt
import site.smap.gugudan.features.games.shared.drawBanner
import site.smap.gugudan.features.games.shared.drawCoinFlight
import site.smap.gugudan.features.games.shared.drawComboBadge
import site.smap.gugudan.features.games.shared.drawGameImage
import site.smap.gugudan.features.games.shared.drawGameText
import site.smap.gugudan.features.games.shared.drawGugu
import site.smap.gugudan.features.games.shared.drawHudBadge
import site.smap.gugudan.features.games.shared.drawOutlinedText
import site.smap.gugudan.features.games.shared.multiplyFilter
import site.smap.gugudan.features.games.shared.placed
import site.smap.gugudan.features.games.shared.rememberGameImages
import site.smap.gugudan.features.games.shared.rememberGameInsets
import site.smap.gugudan.features.games.shared.rememberGameTextMeasurer
import site.smap.gugudan.features.paywall.MinigameTrial
import site.smap.gugudan.features.paywall.TrialEndPanel
import site.smap.gugudan.features.paywall.TrialProgressPill
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.PaywallSource
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalGameOrders
import site.smap.gugudan.store.LocalPlayRewards
import site.smap.gugudan.store.LocalPrefs
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalRouter
import site.smap.gugudan.store.LocalSync
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.MinigameStart
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

// 구구 빙고 화면 (2.11.0, iOS BingoView.swift 대응)

private val BACKDROP_TOP = Color(0xFF45307A)
private val BACKDROP_BOTTOM = Color(0xFF23194A)
private val TILE_COLORS = listOf(
    Color(0xFFFFD6E8), Color(0xFFCDEBFF), Color(0xFFD9F5C5),
    Color(0xFFFFF0B3), Color(0xFFE3D6FF), Color(0xFFFFDDC4),
    Color(0xFFC8F4EE), Color(0xFFFFE1F0), Color(0xFFD6E4FF),
)

@Composable
fun BingoScreen(start: MinigameStart, onExit: () -> Unit) {
    val rewards = LocalPlayRewards.current
    val premium = LocalPremium.current
    val router = LocalRouter.current
    val prefs = LocalPrefs.current
    val strings = rememberStrings()
    val game = LocalGame.current
    val sync = LocalSync.current
    val auth = LocalAuth.current
    val orders = LocalGameOrders.current
    val commit: GameCommit = remember(game, sync, auth) {
        { result ->
            val done = game.commitSession(result)
            sync.record(result)
            sync.flush(auth)
            done
        }
    }
    val initialOrder = remember(orders, start) { orders.initialOrder(PlayGame.BINGO, start) }
    val engine = remember {
        BingoEngine(start, initialOrder, prefs.maxMultiplier, rewards, strings, commit)
    }
    val images = rememberGameImages()
    remember(images) { images.preload(IMAGES) }

    val exit: () -> Unit = {
        engine.abandon()
        onExit()
    }
    val onCallGuardian: () -> Unit = {
        if (router.guardian == GuardianStep.Idle) {
            AppAnalytics.log(AnalyticsEvent.PaywallRequest(PaywallSource.TrialEnd(Minigame.BINGO)))
        }
        router.send(GuardianEvent.CallGuardian)
    }

    BackHandler { if (!engine.pressBack()) exit() }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, engine) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) engine.openPause()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            engine.abandon()
        }
    }

    val running = engine.running
    LaunchedEffect(engine, running) {
        if (!running) return@LaunchedEffect
        var last = -1L
        while (true) {
            withFrameNanos { now ->
                if (last >= 0) engine.advance(min((now - last) / 1_000_000_000.0, BingoEngine.MAX_FRAME_SEC))
                last = now
            }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BACKDROP_TOP, BACKDROP_BOTTOM))),
    ) {
        val density = LocalDensity.current
        val size = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        val insets = rememberGameInsets()
        val viewport = remember(size, insets) { GameViewport(size, insets) }
        SideEffect { engine.setViewport(viewport) }

        CompositionLocalProvider(LocalGameImages provides images) {
            BingoPlayfield(
                engine = engine,
                viewport = viewport,
                images = images,
                isPremium = premium.isPremium,
                wearing = rewards.equipped,
                bodyItem = rewards.equippedBody,
                onOrder = { next ->
                    if (engine.phase == BingoEngine.Phase.READY) {
                        engine.setOrder(next)
                        orders.setOrder(next, PlayGame.BINGO)
                    }
                },
                onExit = exit,
                onCallGuardian = onCallGuardian,
            )
        }
    }
}

@Composable
private fun BingoPlayfield(
    engine: BingoEngine,
    viewport: GameViewport,
    images: GameImages,
    isPremium: Boolean,
    wearing: Accessory?,
    bodyItem: BodyAccessory? = null,
    onOrder: (ProblemOrder) -> Unit,
    onExit: () -> Unit,
    onCallGuardian: () -> Unit,
) {
    val measurer = rememberGameTextMeasurer()
    val density = LocalDensity.current
    val u = viewport.unit
    val hint = stringResource(R.string.bingo_hint)
    val timeUp = stringResource(R.string.game_time_up)

    Box(Modifier.fillMaxSize()) {
        // 별 장식 + 문제 판 + 구구 응원
        Canvas(Modifier.fillMaxSize()) {
            engine.frame
            for (i in 0 until 10) {
                val sx = ((i * 197 + 80) % 960 - 480).toFloat()
                val sy = ((i * 313 + 120) % 1500 - 750).toFloat()
                val s = (24 + (i % 3) * 14) * u
                val alpha = (0.22 + 0.16 * abs(sin(engine.time * 1.4 + i))).toFloat()
                drawGameImage(images[R.drawable.game_sparkle], viewport.safeCenter(sx, sy), Size(s, s), alpha = alpha)
            }
            // 문제 판
            val boardCenter = viewport.safeTop(0f, -320f)
            drawGameImage(images[R.drawable.game_board_star], boardCenter, viewport.px(980f, 256f))
            val probColor = if (engine.problemRevealing) GamePalette.correct else GamePalette.text
            val probScale = (1.0 + 0.12 * engine.problemPulse).toFloat()
            drawGameText(
                measurer, engine.problemText, viewport.safeTop(0f, -298f), 116f * u * probScale, probColor,
            )
            if (engine.subText.isNotEmpty()) {
                val subColor = if (engine.problemRevealing) GamePalette.wrong else GamePalette.gold
                drawGameText(measurer, engine.subText, viewport.safeTop(0f, -396f), 48f * u, subColor)
            }
            // 옷 입은 구구 응원
            drawGugu(images, engine.guguPose, wearing, viewport.safeTop(390f, -595f), 170f * u, bodyItem = bodyItem)
            if (engine.hintVisible) {
                val alpha = (0.55 + 0.45 * abs(sin(engine.time * 3.0))).toFloat()
                drawOutlinedText(measurer, hint, viewport.safeTop(-50f, -580f), 48f * u, Color.White, outlineWidth = 4f * u, alpha = alpha)
            }
        }

        // 3×3 빙고판
        val boardSidePx = 940f * u
        val cellSidePx = 276f * u
        val spacingPx = 22f * u
        val boardSideDp = with(density) { boardSidePx.toDp() }
        val cellSideDp = with(density) { cellSidePx.toDp() }
        val spacingDp = with(density) { spacingPx.toDp() }
        val boardCornerDp = with(density) { (48f * u).toDp() }
        val boardBorderDp = with(density) { (5f * u).toDp() }

        Box(
            modifier = Modifier
                .placed(viewport.safeBottom(0f, 710f), Size(boardSidePx, boardSidePx))
                .size(boardSideDp)
                .clip(RoundedCornerShape(boardCornerDp))
                .background(Color.White.copy(alpha = 0.14f))
                .border(boardBorderDp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(boardCornerDp)),
            contentAlignment = Alignment.Center,
        ) {
            // 프레임 상태 구독
            val currentFrame = engine.frame
            Column(verticalArrangement = Arrangement.spacedBy(spacingDp)) {
                for (row in 0 until BingoSession.GRID_SIZE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacingDp)) {
                        for (col in 0 until BingoSession.GRID_SIZE) {
                            val idx = row * BingoSession.GRID_SIZE + col
                            val cell = engine.session.cells[idx]
                            val look = engine.cellLook(idx)
                            BingoCellTile(
                                index = idx,
                                cell = cell,
                                look = look,
                                isPop = engine.lastStampedIndex == idx && engine.stampPop > 0,
                                stampPop = engine.stampPop,
                                enabled = !cell.stamped && !engine.roundOver && engine.phase == BingoEngine.Phase.PLAYING,
                                sidePx = cellSidePx,
                                sideDp = cellSideDp,
                                u = u,
                                images = images,
                                frameKey = currentFrame,
                                onTap = { engine.tapCell(idx) },
                            )
                        }
                    }
                }
            }

            // 완성된 빙고 줄 황금빛 연결선
            Canvas(Modifier.fillMaxSize()) {
                engine.frame
                val step = cellSidePx + spacingPx
                val originX = (size.width - (cellSidePx * 3f + spacingPx * 2f)) / 2f + cellSidePx / 2f
                val originY = (size.height - (cellSidePx * 3f + spacingPx * 2f)) / 2f + cellSidePx / 2f
                fun pt(idx: Int) = Offset(originX + (idx % 3) * step, originY + (idx / 3) * step)
                for (lineIdx in engine.session.completedLines) {
                    val line = BingoSession.WINNING_LINES[lineIdx]
                    drawLine(GamePalette.gold.copy(alpha = 0.75f), pt(line[0]), pt(line[2]), strokeWidth = 20f * u, cap = StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.85f), pt(line[0]), pt(line[2]), strokeWidth = 8f * u, cap = StrokeCap.Round)
                }
            }
        }

        // 위 HUD·알림·불꽃·코인
        Canvas(Modifier.fillMaxSize()) {
            engine.frame
            drawHudBadge(engine.linesBadge, images, measurer, R.drawable.game_icon_bingo, viewport.safeTop(BingoEngine.HUD_LINES_X, PauseLayout.HUD_ROW_Y), BingoEngine.HUD_W, u)
            drawHudBadge(engine.timeBadge, images, measurer, R.drawable.game_icon_hourglass, viewport.safeTop(BingoEngine.HUD_TIME_X, PauseLayout.HUD_ROW_Y), BingoEngine.HUD_W, u)
            drawHudBadge(engine.reward.coins, images, measurer, R.drawable.game_icon_coin, viewport.safeTop(BingoEngine.HUD_COIN_X, PauseLayout.HUD_ROW_Y), BingoEngine.HUD_W, u)
            drawBanner(engine.banner, measurer, viewport.safeCenter(0f, 240f), 72f, u)
            if (engine.timeUpVisible) {
                drawOutlinedText(measurer, timeUp, viewport.safeCenter(0f, 200f), 170f * u, GamePalette.gold, outlineWidth = 7f * u)
            }
            drawComboBadge(engine.reward.combo, images, measurer, u)
            drawCoinFlight(engine.reward.flight, images, u)
        }

        val left = engine.trialLeft
        if (left != null && engine.phase == BingoEngine.Phase.PLAYING && !engine.roundOver) {
            Box(Modifier.centeredAt(viewport.safeBottom(0f, 100f))) { TrialProgressPill(left) }
        }
        if (engine.pauseButtonVisible) PauseButton(viewport) { engine.openPause() }

        // 오버레이 창
        val res = engine.result
        if (engine.phase == BingoEngine.Phase.READY) {
            val table = engine.playedTable
            GameStartPanel(
                title = if (table == null) stringResource(R.string.bingo_title) else stringResource(R.string.bingo_title_table, table),
                summary = stringResource(R.string.bingo_summary),
                art = R.drawable.game_icon_bingo,
                isPremium = isPremium,
                order = engine.order,
                onOrder = onOrder,
                onStart = {
                    if (engine.phase == BingoEngine.Phase.READY) engine.start(MinigameTrial.limit(isPremium))
                },
                onExit = onExit,
            )
        } else if (res != null) {
            if (engine.trialFinished && !isPremium) {
                TrialEndPanel(
                    correct = engine.session.correctCount,
                    onCallGuardian = onCallGuardian,
                    onExit = onExit,
                    lead = { pluralStringResource(R.plurals.bingo_trial_lines, engine.session.lines, engine.session.lines) },
                    xpEarned = res.xpEarned,
                    missionNote = res.missionNote,
                )
            } else {
                GameResultPanel(
                    viewport, res, engine.restartArmed,
                    onRestart = { engine.restart(MinigameTrial.limit(isPremium)) },
                    onExit = onExit,
                )
            }
        }
        if (engine.paused) {
            PausePanel(viewport, engine.session.stars, onResume = { engine.resume() }, onQuit = onExit)
        }
        GameCommitFeedback(engine.learning.commit, viewport)
    }
}

@Composable
private fun BingoCellTile(
    index: Int,
    cell: BingoCell,
    look: BingoEngine.CellLook,
    isPop: Boolean,
    stampPop: Double,
    enabled: Boolean,
    sidePx: Float,
    sideDp: androidx.compose.ui.unit.Dp,
    u: Float,
    images: GameImages,
    frameKey: Int,
    onTap: () -> Unit,
) {
    val tint = when (look) {
        BingoEngine.CellLook.NORMAL -> TILE_COLORS[index]
        BingoEngine.CellLook.STAMPED -> Color(0xFFFFF4C2)
        BingoEngine.CellLook.WINNING_LINE -> GamePalette.gold
        BingoEngine.CellLook.CORRECT_REVEAL -> GamePalette.correct
        BingoEngine.CellLook.WRONG_REVEAL -> GamePalette.wrong
    }
    val popScale = if (isPop) (1.0 + 0.16 * sin(stampPop * PI)).toFloat() else 1f
    val a11y = if (cell.stamped) {
        stringResource(R.string.bingo_cell_stamped_a11y, cell.value)
    } else {
        stringResource(R.string.bingo_cell_a11y, cell.value)
    }
    val density = LocalDensity.current
    val fontSizeSp = with(density) { ((if (cell.value >= 100) 96f else 114f) * u).toSp() }
    val stampedFontSizeSp = with(density) { (48f * u).toSp() }

    Box(
        modifier = Modifier
            .size(sideDp)
            .semantics { contentDescription = a11y }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onTap,
            )
            .drawBehind {
                if (frameKey < 0) return@drawBehind
                drawGameImage(
                    images[R.drawable.game_card_jelly],
                    Offset(size.width / 2f, size.height / 2f),
                    Size(sidePx, sidePx),
                    colorFilter = multiplyFilter(tint),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (cell.stamped) {
            Image(
                painter = painterResource(R.drawable.game_bingo_stamp),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(sideDp * 0.62f)
                    .offset(y = -sideDp * 0.11f)
                    .scale(popScale),
            )
            Text(
                "${cell.value}",
                style = suite(FontWeight.Black, 18).copy(fontSize = stampedFontSizeSp),
                color = GamePalette.ink.copy(alpha = 0.78f),
                modifier = Modifier.offset(y = sideDp * 0.30f),
            )
        } else {
            Text(
                "${cell.value}",
                style = suite(FontWeight.Black, 28).copy(fontSize = fontSizeSp),
                color = GamePalette.ink,
                modifier = Modifier.offset(y = -sideDp * 0.06f),
            )
        }
    }
}

private val IMAGES: List<Int> = listOf(
    R.drawable.game_card_jelly,
    R.drawable.game_board_star,
    R.drawable.game_badge_pill,
    R.drawable.game_icon_bingo,
    R.drawable.game_icon_hourglass,
    R.drawable.game_icon_coin,
    R.drawable.game_bingo_stamp,
    R.drawable.game_sparkle,
    R.drawable.game_combo_flame,
    GameArt.GuguPose.IDLE.res,
    GameArt.GuguPose.JUMP.res,
    GameArt.GuguPose.HAPPY.res,
    GameArt.GuguPose.OOPS.res,
) + Accessory.entries.map { GameArt.res(it) } + BodyAccessory.entries.map { GameArt.res(it) }
