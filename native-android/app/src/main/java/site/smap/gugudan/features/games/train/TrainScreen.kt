package site.smap.gugudan.features.games.train

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import site.smap.gugudan.R
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.BodyAccessory
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.core.games.TrainSession
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianStep
import site.smap.gugudan.features.games.monster.MonsterArt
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
import site.smap.gugudan.features.games.shared.placed
import site.smap.gugudan.features.games.shared.rememberGameImages
import site.smap.gugudan.features.games.shared.rememberGameInsets
import site.smap.gugudan.features.games.shared.rememberGameTextMeasurer
import site.smap.gugudan.features.paywall.MinigameTrial
import site.smap.gugudan.features.paywall.TrialEndPanel
import site.smap.gugudan.features.paywall.TrialProgressPill
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.DevProps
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

// 구구 기차 화면 (2.12.0, iOS TrainView.swift·TrainScene.swift 대응)
// 별 테두리 문제 판 + 옆에서 본 세 갈래 선로 장면 + 선로 띠 단추 3개. 공통 시작/쉬는/결과/체험 종료 창을 쓴다.
// 장면 겹침 순서: 하늘~객차 → 운전석 구구(창 모양으로 잘라 기관차 그림 뒤에) → 기관차 → 표지판 → 연기

private val BACKDROP = Color(0xFF86CC63)

@Composable
fun TrainScreen(start: MinigameStart, onExit: () -> Unit) {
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
    val initialOrder = remember(orders, start) { orders.initialOrder(PlayGame.TRAIN, start) }
    val autoplay = remember { debugAutoplayCount() }
    val engine = remember {
        TrainEngine(start, initialOrder, prefs.maxMultiplier, rewards, strings, commit, autoplayLeft = autoplay)
    }
    val images = rememberGameImages()
    remember(images) { images.preload(IMAGES) }

    val exit: () -> Unit = {
        engine.abandon()
        onExit()
    }
    val onCallGuardian: () -> Unit = {
        if (router.guardian == GuardianStep.Idle) {
            AppAnalytics.log(AnalyticsEvent.PaywallRequest(PaywallSource.TrialEnd(Minigame.TRAIN)))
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

    // DEBUG 자동 진행이면 시작 창을 건너뛴다(iOS debugAutoStart)
    LaunchedEffect(engine) {
        if (autoplay > 0 && engine.phase == TrainEngine.Phase.READY) engine.start(MinigameTrial.limit(premium.isPremium))
    }

    val running = engine.running
    LaunchedEffect(engine, running) {
        if (!running) return@LaunchedEffect
        var last = -1L
        while (true) {
            withFrameNanos { now ->
                if (last >= 0) engine.advance(min((now - last) / 1_000_000_000.0, TrainEngine.MAX_FRAME_SEC))
                last = now
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(BACKDROP)) {
        val density = LocalDensity.current
        val size = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        val insets = rememberGameInsets()
        val viewport = remember(size, insets) { GameViewport(size, insets) }
        SideEffect { engine.setViewport(viewport) }

        CompositionLocalProvider(LocalGameImages provides images) {
            TrainPlayfield(
                engine = engine,
                viewport = viewport,
                images = images,
                isPremium = premium.isPremium,
                wearing = rewards.equipped,
                bodyItem = rewards.equippedBody,
                onOrder = { next ->
                    if (engine.phase == TrainEngine.Phase.READY) {
                        engine.setOrder(next)
                        orders.setOrder(next, PlayGame.TRAIN)
                    }
                },
                onExit = exit,
                onCallGuardian = onCallGuardian,
            )
        }
    }
}

@Composable
private fun TrainPlayfield(
    engine: TrainEngine,
    viewport: GameViewport,
    images: GameImages,
    isPremium: Boolean,
    wearing: Accessory?,
    bodyItem: BodyAccessory?,
    onOrder: (ProblemOrder) -> Unit,
    onExit: () -> Unit,
    onCallGuardian: () -> Unit,
) {
    val measurer = rememberGameTextMeasurer()
    val u = viewport.unit
    val hint = stringResource(R.string.train_tap_hint)
    val timeUp = stringResource(R.string.game_time_up)

    Box(Modifier.fillMaxSize()) {
        // 장면
        Canvas(Modifier.fillMaxSize()) {
            engine.frame
            drawTrainScene(engine, viewport, images, measurer, wearing, bodyItem)
        }

        // 문제 판·푼 식·안내
        Canvas(Modifier.fillMaxSize()) {
            engine.frame
            drawGameImage(images[R.drawable.game_board_star], viewport.safeTop(0f, -320f), viewport.px(980f, 256f))
            drawGameText(
                measurer, engine.problemText, viewport.safeTop(0f, -298f), 120f * u,
                if (engine.problemRevealing) GamePalette.correct else GamePalette.text,
                pop = (1.0 + 0.12 * engine.problemPulse).toFloat(),
            )
            val sub = engine.subText
            if (sub.isNotEmpty()) {
                drawOutlinedText(
                    measurer, sub, viewport.safeTop(0f, -500f), 52f * u,
                    if (engine.problemRevealing) GamePalette.wrong else GamePalette.gold, outlineWidth = 4f * u,
                )
            }
            if (engine.hintVisible) {
                drawOutlinedText(
                    measurer, hint, viewport.safeTop(0f, -500f), 52f * u, Color.White, outlineWidth = 4f * u,
                    alpha = (0.55 + 0.45 * abs(sin(engine.time * 3))).toFloat(), maxWidth = size.width * 0.92f,
                )
            }
        }

        LaneButtons(engine, viewport)

        // 위 HUD·알림·불꽃·코인
        Canvas(Modifier.fillMaxSize()) {
            engine.frame
            drawHudBadge(engine.carsBadge, images, measurer, R.drawable.game_icon_train, viewport.safeTop(TrainEngine.HUD_CARS_X, PauseLayout.HUD_ROW_Y), TrainEngine.HUD_W, u)
            drawHudBadge(engine.timeBadge, images, measurer, R.drawable.game_icon_hourglass, viewport.safeTop(TrainEngine.HUD_TIME_X, PauseLayout.HUD_ROW_Y), TrainEngine.HUD_W, u)
            drawHudBadge(engine.reward.coins, images, measurer, R.drawable.game_icon_coin, viewport.safeTop(TrainEngine.HUD_COIN_X, PauseLayout.HUD_ROW_Y), TrainEngine.HUD_W, u)
            // 푼 식 줄(문제 판 아래)과 같은 자리 — 선로·표지판을 가리지 않는다
            drawBanner(engine.banner, measurer, viewport.safeTop(0f, -500f), u, 64f)
            if (engine.timeUpVisible) {
                drawOutlinedText(measurer, timeUp, viewport.safeCenter(0f, 200f), 170f * u, GamePalette.gold, outlineWidth = 7f * u)
            }
            drawComboBadge(engine.reward.combo, images, measurer, u)
            drawCoinFlight(engine.reward.flight, images, u)
        }

        val left = engine.trialLeft
        if (left != null && engine.phase == TrainEngine.Phase.PLAYING && !engine.roundOver) {
            Box(Modifier.centeredAt(viewport.safeBottom(0f, 100f))) { TrialProgressPill(left) }
        }
        if (engine.pauseButtonVisible) PauseButton(viewport) { engine.openPause() }

        // 오버레이 창
        val res = engine.result
        if (engine.phase == TrainEngine.Phase.READY) {
            val table = engine.playedTable
            GameStartPanel(
                title = if (table == null) stringResource(R.string.train_title) else stringResource(R.string.train_title_table, table),
                summary = stringResource(R.string.train_card_desc),
                art = R.drawable.game_icon_train,
                isPremium = isPremium,
                order = engine.order,
                onOrder = onOrder,
                onStart = {
                    if (engine.phase == TrainEngine.Phase.READY) engine.start(MinigameTrial.limit(isPremium))
                },
                onExit = onExit,
            )
        } else if (res != null) {
            if (engine.trialFinished && !isPremium) {
                TrialEndPanel(
                    correct = engine.session.cars,
                    onCallGuardian = onCallGuardian,
                    onExit = onExit,
                    lead = { pluralStringResource(R.plurals.train_trial_cars, it, it) },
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

/** 선로마다 가로 띠 단추 — 선로와 그 위 표지판을 덮는다. 표지판을 정확히 누르지 않아도 그 갈래로 간다 */
@Composable
private fun LaneButtons(engine: TrainEngine, viewport: GameViewport) {
    engine.frame
    val camera = TrainCamera(viewport, engine.cameraX)
    val current = engine.junctions[engine.junction]
    val enabled = engine.phase == TrainEngine.Phase.PLAYING && !engine.roundOver
    for (lane in 0 until TrainSession.LANES) {
        val band = camera.point(0.0, TrainTrack.laneY(lane) + TrainTrack.LANE_GAP * 0.42)
        val label = current?.let { stringResource(R.string.train_lane_a11y, it.choices[lane]) } ?: ""
        Box(
            Modifier
                .placed(Offset(viewport.size.width / 2f, band.y), Size(viewport.size.width, (TrainTrack.LANE_GAP * viewport.unit).toFloat()))
                .semantics {
                    contentDescription = label
                    testTag = "train.lane.$lane"
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                ) {
                    val sign = camera.point(TrainTrack.stationX(engine.junction), TrainTrack.laneY(lane) + 140)
                    engine.tapLane(lane, from = sign)
                },
        )
    }
}

// MARK: 카메라·자리

/** 세계 좌표 → 화면 좌표. 카메라 x 가 머리를 따라가고, 기다리는 머리는 화면 가운데에서 REST_SCREEN_X 만큼 왼쪽에 선다 */
class TrainCamera(val viewport: GameViewport, val cameraX: Double) {
    val unit: Float get() = viewport.unit

    /** 장면 원점(가운데 선로 높이) — 내용 전체가 칸 가운데에 오게 놓는다(화면 비율이 달라도 겹치지 않게) */
    val origin: Offset = run {
        val top = viewport.safeTop(0f, -ROOM_TOP).y
        val bottom = viewport.safeBottom(0f, ROOM_BOTTOM).y
        val mid = (top + bottom) / 2
        Offset(viewport.safeRect.center.x, mid + ((CONTENT_TOP - CONTENT_BOTTOM) / 2 * viewport.unit).toFloat())
    }

    fun point(x: Double, y: Double): Offset =
        Offset(origin.x + ((x - cameraX + REST_SCREEN_X) * unit).toFloat(), origin.y - (y * unit).toFloat())

    /** 화면 왼쪽·오른쪽 끝의 세계 x (여유 margin 포함) */
    fun visibleX(margin: Double): ClosedFloatingPointRange<Double> {
        val half = viewport.size.width / unit / 2.0
        val left = cameraX - REST_SCREEN_X - half - margin
        return left..(left + 2 * half + 2 * margin)
    }

    companion object {
        /** 기다리는 머리의 화면 x(설계 px, 가운데 기준) */
        const val REST_SCREEN_X = -80.0
        /** 장면이 들어갈 칸 — 위는 문제 판 아래 글줄 밑(안전 영역 위에서), 아래는 체험 알약 위(안전 영역 아래에서) */
        const val ROOM_TOP = 560f
        const val ROOM_BOTTOM = 170f
        /** 장면 내용의 위·아래 끝(원점 기준 설계 px) — 위 선로 표지판 별 꼭대기, 아래 선로 표지판 받침 */
        val CONTENT_TOP = TrainTrack.LANE_GAP + (TrainScene.SIGN_BASE - 0.02) * TrainScene.SIGN_HEIGHT - TrainScene.SIGN_DROP
        val CONTENT_BOTTOM = TrainTrack.LANE_GAP + TrainScene.SIGN_DROP
    }
}

/** 이번 프레임 기차 그림 자리 — 기관차와 칸들의 기준점(세계 좌표)과 기울기 */
class TrainPose(engine: TrainEngine, route: TrainRoute) {
    data class Part(val x: Double, val y: Double, val tilt: Double)

    val engine: Part
    val cars: List<Part>

    init {
        val count = min(engine.shownCars, TrainEngine.MAX_DRAWN_CARS)
        val distances = listOf(TrainArtGeometry.ENGINE_CENTER_BEHIND) +
            (0 until count).map { TrainArtGeometry.FIRST_CAR_BEHIND + it * TrainArtGeometry.CAR_SPACING }
        val parts = route.pointsBehind(engine.headX, distances).map { Part(it, route.y(it), route.tilt(it)) }
        this.engine = parts[0]
        cars = parts.drop(1)
    }

    /** 운전석 창 가운데(화면 px) */
    fun driverPoint(camera: TrainCamera): Offset {
        val o = TrainArtGeometry.rotate(TrainArtGeometry.WINDOW_OFFSET, engine.tilt)
        return camera.point(engine.x + o.x, engine.y + o.y)
    }
}

/** 장면 그림 크기(설계 px) */
object TrainScene {
    const val SIGN_WIDTH = 230.0
    const val SIGN_HEIGHT = 230.0 * 512 / 345
    /** 표지판 그림 밑(구름 받침) 위치(위에서 비율)와 판 가운데 */
    const val SIGN_BASE = 0.92
    const val SIGN_BOARD = 0.43
    /** 표지판 밑을 레일보다 이만큼 아래(앞쪽)에 세운다 */
    const val SIGN_DROP = 30.0
    const val STATION_WIDTH = 210.0
    const val STATION_AHEAD = 230.0
    /** 운전석 구구 크기 — 얼굴(그림 위에서 GUGU_FACE)이 창 가운데에 오게 놓고 창 모양으로 자른다 */
    const val GUGU_SIZE = 96f
    const val GUGU_FACE = 0.33f
}

// MARK: 장면 그리기 — 엔진 상태를 읽기만 한다

private fun DrawScope.drawTrainScene(
    engine: TrainEngine,
    viewport: GameViewport,
    images: GameImages,
    measurer: TextMeasurer,
    wearing: Accessory?,
    bodyItem: BodyAccessory?,
) {
    val camera = TrainCamera(viewport, engine.cameraX)
    val route = engine.route
    val train = TrainPose(engine, route)
    drawBackdrop(engine, camera, images)
    drawTracks(camera)
    drawStations(engine, camera, images)
    drawSignal(engine, camera)
    drawCars(engine, camera, train, images)
    drawDriver(engine, camera, train, images, wearing, bodyItem)
    drawAnchored(
        images[R.drawable.game_train_engine], camera, train.engine.x, train.engine.y,
        TrainArtGeometry.ENGINE_WIDTH, TrainArtGeometry.ENGINE_HEIGHT, TrainArtGeometry.ENGINE_RAIL, train.engine.tilt,
    )
    drawSigns(engine, camera, images, measurer)
    drawPuffs(engine, camera, images)
}

private fun DrawScope.drawBackdrop(engine: TrainEngine, camera: TrainCamera, images: GameImages) {
    val u = camera.unit
    drawRect(Brush.verticalGradient(listOf(Color(0xFF9ED8FF), Color(0xFFE4F5FF)), startY = 0f, endY = size.height * 0.5f))

    // 구름 — 아주 느리게 흐른다(카메라의 0.1배)
    val cloud = images[R.drawable.game_sky_cloud_puff]
    for (i in 0 until 5) {
        val span = size.width / u + 400.0
        val raw = i * 310.0 - camera.cameraX * 0.1 + engine.time * 8
        val x = raw.rem(span) + (if (raw < 0) span else 0.0) - 200
        val y = TrainTrack.LANE_GAP + 420 + (i * 137) % 260
        val w = 200.0 + (i * 53) % 90
        val h = w * 162 / 292
        val topLeft = Offset((x * u).toFloat(), camera.origin.y - (y * u).toFloat())
        drawGameImage(cloud, Rect(topLeft, Size((w * u).toFloat(), (h * u).toFloat())), alpha = 0.9f)
    }

    // 먼 언덕 — 카메라의 0.3배로 흘러 깊이가 보인다
    val horizon = camera.origin.y - ((TrainTrack.LANE_GAP + 150) * u).toFloat()
    val hill = images[R.drawable.game_grass_hill]
    val hillW = 290.0 * 1.6
    val hillH = 71.0 * 1.6
    val shift = (camera.cameraX * 0.3).rem(hillW)
    var hx = -shift - hillW
    while (hx * u < size.width) {
        val top = horizon - (hillH * u * 0.8).toFloat()
        drawGameImage(hill, Rect(Offset((hx * u).toFloat(), top), Size((hillW * u).toFloat() + 1f, (hillH * u).toFloat())))
        hx += hillW
    }

    // 땅
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFFB5E68A), Color(0xFF86CC63)), startY = horizon, endY = size.height),
        topLeft = Offset(0f, horizon),
        size = Size(size.width, size.height - horizon),
    )
}

private fun DrawScope.drawTracks(camera: TrainCamera) {
    val u = camera.unit
    val visible = camera.visibleX(200.0)
    val first = TrainTrack.split(visible.start).first
    val last = TrainTrack.split(visible.endInclusive).first
    val ties = Stroke(width = 22f * u, cap = StrokeCap.Butt, pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f * u, 20f * u)))
    val rail = Stroke(width = 11f * u, cap = StrokeCap.Round)
    val shine = Stroke(width = 3f * u, cap = StrokeCap.Round)
    for (j in first..last) {
        for (lane in 0 until TrainSession.LANES) {
            val path = Path()
            var local = 0.0
            while (local <= TrainTrack.SEGMENT) {
                val p = camera.point(j * TrainTrack.SEGMENT + local, TrainTrack.y(local, lane))
                if (local == 0.0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                local += 20
            }
            // 침목(옆에서 본 나무 토막) → 레일 → 윤기
            translate(0f, 9f * u) { drawPath(path, Color(0xFF8A5A3B), style = ties) }
            drawPath(path, Color(0xFF5D6B80), style = rail)
            translate(0f, -2f * u) { drawPath(path, Color.White.copy(alpha = 0.55f), style = shine) }
        }
    }
}

private fun DrawScope.drawStations(engine: TrainEngine, camera: TrainCamera, images: GameImages) {
    val u = camera.unit
    val station = images[R.drawable.game_train_station]
    val w = TrainScene.STATION_WIDTH
    val h = w * 510 / 768
    val visible = camera.visibleX(w)
    for (j in engine.junctions.keys.sorted()) {
        val x = TrainTrack.stationX(j) + TrainScene.STATION_AHEAD
        if (x !in visible) continue
        for (lane in 0 until TrainSession.LANES) {
            val p = camera.point(x, TrainTrack.laneY(lane))
            drawGameImage(station, Offset(p.x, p.y + ((0.5 - 0.8) * h * u).toFloat()), Size((w * u).toFloat(), (h * u).toFloat()))
        }
    }
}

private fun DrawScope.drawSignal(engine: TrainEngine, camera: TrainCamera) {
    val u = camera.unit
    val base = camera.point(engine.junction * TrainTrack.SEGMENT + TrainTrack.BRANCH_START + 30, 40.0)
    val top = Offset(base.x, base.y - 150f * u)
    drawLine(Color(0xFF2A2350), base, top, strokeWidth = 16f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFB7C3D6), base, top, strokeWidth = 9f * u, cap = StrokeCap.Round)
    val r = 30f * u
    val color = if (engine.signalGreen) Color(0xFF3BD16F) else Color(0xFFFF5A5A)
    drawCircle(Color(0xFF2A2350), radius = r + 8f * u, center = top)
    if (engine.signalGreen) {
        // 고를 수 있을 때 숨 쉬듯 빛난다
        val glow = (0.35 + 0.25 * sin(engine.time * 6)).toFloat()
        drawCircle(color.copy(alpha = glow), radius = r + 22f * u, center = top)
    }
    drawCircle(color, radius = r, center = top)
    drawOval(
        Color.White.copy(alpha = 0.7f),
        topLeft = Offset(top.x - r + r * 0.45f, top.y - r + r * 0.35f),
        size = Size(r * 0.6f, r * 0.45f),
    )
}

private fun DrawScope.drawCars(engine: TrainEngine, camera: TrainCamera, train: TrainPose, images: GameImages) {
    val car = images[R.drawable.game_train_car]
    // 뒤 칸부터 그려 앞 칸이 위에 온다
    for (position in train.cars.indices.reversed()) {
        val pose = train.cars[position]
        val kind = engine.passenger(position)
        val pop = if (position == 0) 1 + 0.35 * sin(engine.boardPop * PI) else 1.0
        val monsterW = 118.0 * pop
        val px = MonsterArt.pixels(kind)
        val seat = TrainArtGeometry.rotate(TrainVec(0.0, TrainArtGeometry.CAR_RIM_Y + monsterW * 0.18), pose.tilt)
        drawAnchored(
            images[MonsterArt.res(kind)], camera, pose.x + seat.x, pose.y + seat.y,
            monsterW * px.width / px.height, monsterW, 0.5, pose.tilt,
        )
        drawAnchored(
            car, camera, pose.x, pose.y,
            TrainArtGeometry.CAR_WIDTH, TrainArtGeometry.CAR_HEIGHT, TrainArtGeometry.CAR_RAIL, pose.tilt,
        )
    }
}

/** 운전석 — 기관차 그림보다 먼저 그리고 창 크기로 잘라, 구구가 창 안에서만 보인다(옷장 장신구를 입은 모습) */
private fun DrawScope.drawDriver(
    engine: TrainEngine,
    camera: TrainCamera,
    train: TrainPose,
    images: GameImages,
    wearing: Accessory?,
    bodyItem: BodyAccessory?,
) {
    val u = camera.unit
    val center = train.driverPoint(camera)
    val window = Size(
        ((TrainArtGeometry.WINDOW_SIZE.x + 8) * u).toFloat(),
        ((TrainArtGeometry.WINDOW_SIZE.y + 8) * u).toFloat(),
    )
    val rect = Rect(Offset(center.x - window.width / 2, center.y - window.height / 2), window)
    val clip = Path().apply { addRoundRect(RoundRect(rect, CornerRadius(10f * u))) }
    val side = TrainScene.GUGU_SIZE * u
    rotate(degrees = (-train.engine.tilt * 180 / PI).toFloat(), pivot = center) {
        clipPath(clip) {
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFFFF6DD), Color(0xFFF3D9A6)), startY = rect.top, endY = rect.bottom),
                topLeft = rect.topLeft,
                size = rect.size,
            )
            drawGugu(
                images, engine.guguPose, wearing,
                Offset(center.x, center.y + (0.5f - TrainScene.GUGU_FACE) * side), side, bodyItem = bodyItem,
            )
        }
    }
}

/** 그림을 기준점(세계 x, y)에 anchorY(위에서 비율) 높이를 맞춰 세우고 기울기만큼 돌린다 */
private fun DrawScope.drawAnchored(
    image: ImageBitmap,
    camera: TrainCamera,
    x: Double,
    y: Double,
    width: Double,
    height: Double,
    anchorY: Double,
    tilt: Double,
) {
    val u = camera.unit
    val p = camera.point(x, y)
    rotate(degrees = (-tilt * 180 / PI).toFloat(), pivot = p) {
        drawGameImage(image, Offset(p.x, p.y + ((0.5 - anchorY) * height * u).toFloat()), Size((width * u).toFloat(), (height * u).toFloat()))
    }
}

private fun DrawScope.drawSigns(engine: TrainEngine, camera: TrainCamera, images: GameImages, measurer: TextMeasurer) {
    val u = camera.unit
    val sign = images[R.drawable.game_train_sign]
    val w = TrainScene.SIGN_WIDTH
    val h = TrainScene.SIGN_HEIGHT
    val visible = camera.visibleX(w)
    val reveal = engine.revealLanes
    for ((j, junction) in engine.junctions.entries.sortedBy { it.key }) {
        val x = TrainTrack.stationX(j)
        if (x !in visible) continue
        val alpha = if (j < engine.junction) 0.6f else 1f
        for (lane in 0 until TrainSession.LANES) {
            val base = camera.point(x, TrainTrack.laneY(lane) - TrainScene.SIGN_DROP)
            val board = Offset(base.x, base.y - ((TrainScene.SIGN_BASE - TrainScene.SIGN_BOARD) * h * u).toFloat())
            var tint: Color? = null
            if (j == engine.junction && reveal != null) {
                if (lane == reveal.first) tint = GamePalette.correct
                if (lane == reveal.second) tint = GamePalette.wrong
            }
            if (tint != null) {
                drawRoundRect(
                    tint.copy(alpha = 0.85f * alpha),
                    topLeft = Offset(board.x - 132f * u, board.y - 112f * u),
                    size = Size(264f * u, 224f * u),
                    cornerRadius = CornerRadius(50f * u),
                )
            }
            drawGameImage(
                sign, Offset(base.x, base.y + ((0.5 - TrainScene.SIGN_BASE) * h * u).toFloat()),
                Size((w * u).toFloat(), (h * u).toFloat()), alpha = alpha,
            )
            val value = junction.choices[lane]
            val flip = if (j == engine.junction) (1 - 0.6 * sin(engine.signFlip * PI)).toFloat() else 1f
            scale(1f, flip, pivot = board) {
                drawGameText(
                    measurer, "$value", board, (if (value >= 100) 78f else 96f) * u, tint ?: GamePalette.ink, alpha = alpha,
                )
            }
        }
    }
}

private fun DrawScope.drawPuffs(engine: TrainEngine, camera: TrainCamera, images: GameImages) {
    val u = camera.unit
    val puff = images[R.drawable.game_sky_cloud_puff]
    for (p in engine.puffs) {
        val life = p.age / TrainEngine.PUFF_LIFE_SEC
        val w = (70 + 90 * life) * p.size
        val c = camera.point(p.x, p.y)
        val topLeft = Offset(c.x - (w / 2 * u).toFloat(), c.y - (w * 0.28 * u).toFloat())
        drawGameImage(puff, Rect(topLeft, Size((w * u).toFloat(), (w * 0.55 * u).toFloat())), alpha = (0.85 * (1 - life)).toFloat())
    }
}

/** DEBUG debug.gugu.train_autoplay=N (없으면 0). 잘못된 값은 조용히 넘기지 않고 멈춘다 */
private fun debugAutoplayCount(): Int {
    val raw = DevProps.get("debug.gugu.train_autoplay") ?: return 0
    val n = raw.toIntOrNull()
    require(n != null && n >= 0) { "debug.gugu.train_autoplay 는 0 이상 정수: $raw" }
    return n
}

private val IMAGES: List<Int> = listOf(
    R.drawable.game_board_star,
    R.drawable.game_badge_pill,
    R.drawable.game_icon_train,
    R.drawable.game_icon_hourglass,
    R.drawable.game_icon_coin,
    R.drawable.game_combo_flame,
    R.drawable.game_sky_cloud_puff,
    R.drawable.game_grass_hill,
    R.drawable.game_train_engine,
    R.drawable.game_train_car,
    R.drawable.game_train_sign,
    R.drawable.game_train_station,
    GameArt.GuguPose.IDLE.res,
    GameArt.GuguPose.HAPPY.res,
    GameArt.GuguPose.OOPS.res,
) + MonsterKind.entries.map { MonsterArt.res(it) } +
    Accessory.entries.map { GameArt.res(it) } + BodyAccessory.entries.map { GameArt.res(it) }
