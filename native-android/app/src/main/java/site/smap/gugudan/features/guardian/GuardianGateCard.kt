package site.smap.gugudan.features.guardian

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import site.smap.gugudan.R
import site.smap.gugudan.core.guardian.GuardianDestination
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianFlow
import site.smap.gugudan.designsystem.CircleFit
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.phraseBreak
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.services.Haptics

// 보호자 문 — 3초 꾹 누르기 카드 (계획서 redesign-v1 3-6, V1 shots/05-guardian-gate.png, iOS GuardianGateCard.swift 대응).
// 고리 진행률은 이 화면의 지역 값이고, 흐름(GuardianFlow)에는 끝났다는 사건(HoldCompleted)만 보낸다.
// TalkBack 사용자는 사용자 지정 동작 "출생연도로 열기"로도 열 수 있다.

private val GATE_SCRIM = Color(20, 22, 55).copy(alpha = 0.62f)

@Composable
fun GuardianGateCard(
    destination: GuardianDestination,
    initialProgress: Float = 0f,
    onEvent: (GuardianEvent) -> Unit,
) {
    val world = LocalWorld.current
    val scope = rememberCoroutineScope()
    val latestOnEvent by rememberUpdatedState(onEvent)

    val progress = remember { Animatable(initialProgress.coerceIn(0f, 1f)) }
    var holding by remember { mutableStateOf(initialProgress > 0f) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var askBirthYear by remember { mutableStateOf(false) }

    val paneLabel = stringResource(R.string.grown_ups_only)

    BackHandler { latestOnEvent(GuardianEvent.Dismiss) }
    DisposableEffect(Unit) { onDispose { holdJob?.cancel() } }

    fun startHold() {
        holdJob?.cancel()
        holding = true
        holdJob = scope.launch {
            progress.snapTo(0f)
            val startMs = SystemClock.elapsedRealtime()
            var ticks = 0
            while (isActive) {
                val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000.0
                val ratio = (elapsedSec / GuardianFlow.HOLD_SECONDS).toFloat().coerceIn(0f, 1f)
                progress.snapTo(ratio)
                if (ticks < 2 && elapsedSec >= ticks + 1) {
                    ticks += 1
                    Haptics.impactLight()
                }
                if (elapsedSec >= GuardianFlow.HOLD_SECONDS) {
                    Haptics.success()
                    holdJob = null
                    latestOnEvent(GuardianEvent.HoldCompleted)
                    return@launch
                }
                delay(16L)
            }
        }
    }

    fun releaseHold() {
        val job = holdJob ?: return
        job.cancel()
        holdJob = null
        holding = false
        scope.launch {
            progress.animateTo(0f, animationSpec = tween(durationMillis = 200, easing = LinearEasing))
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(GATE_SCRIM)
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                latestOnEvent(GuardianEvent.Dismiss)
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 큰 글꼴에서 카드가 화면보다 길면 스크롤한다(글자를 줄이지 않는다)
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(world.paper)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .semantics { paneTitle = paneLabel }
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = WorldArt.image("icon_key"),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(64.dp),
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PhraseText(
                    stringResource(R.string.grown_ups_only),
                    style = suite(FontWeight.Black, 24),
                    color = world.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                PhraseText(
                    stringResource(R.string.press_and_hold_the_button_below_for_3),
                    style = suite(FontWeight.SemiBold, 15),
                    color = world.text2,
                    textAlign = TextAlign.Center,
                )
                PhraseText(
                    stringResource(
                        if (destination == GuardianDestination.Paywall) R.string.shows_the_lifetime_pass
                        else R.string.opens_the_report_settings_and_pass,
                    ),
                    style = suite(FontWeight.SemiBold, 15),
                    color = world.text2,
                    textAlign = TextAlign.Center,
                )
            }

            Box(Modifier.padding(vertical = 4.dp)) {
                HoldCircleButton(
                    progress = progress.value,
                    isHolding = holding || progress.value > 0f,
                    onHoldStart = ::startHold,
                    onHoldRelease = ::releaseHold,
                    onOpenWithBirthYear = { askBirthYear = true },
                )
            }

            PhraseText(
                stringResource(R.string.purchases_resets_and_account_deletion),
                style = suite(FontWeight.Medium, 13),
                color = world.text2,
                textAlign = TextAlign.Center,
            )

            PressableCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { latestOnEvent(GuardianEvent.Dismiss) },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(CircleShape)
                        .background(world.paper2)
                        .border(2.dp, world.text3.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PhraseText(
                        stringResource(R.string.back_to_the_kids_screen),
                        style = suite(FontWeight.ExtraBold, 16),
                        color = world.text,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (askBirthYear) {
        BirthYearGateDialog(
            onCancel = { askBirthYear = false },
            onPassed = {
                askBirthYear = false
                latestOnEvent(GuardianEvent.BirthYearPassed)
            },
        )
    }
}

@Composable
private fun HoldCircleButton(
    progress: Float,
    isHolding: Boolean,
    onHoldStart: () -> Unit,
    onHoldRelease: () -> Unit,
    onOpenWithBirthYear: () -> Unit,
) {
    val world = LocalWorld.current
    val doorLabel = stringResource(R.string.open_the_grown_ups_door)
    val holdHint = stringResource(R.string.press_and_hold_for_3_seconds)
    val birthYearAction = stringResource(R.string.open_with_birth_year)
    val latestStart by rememberUpdatedState(onHoldStart)
    val latestRelease by rememberUpdatedState(onHoldRelease)

    val pressHoldText = stringResource(R.string.press_hold)
    val holdingText = stringResource(R.string.holding)
    val holdLabelStyle = suite(FontWeight.ExtraBold, 15).phraseBreak()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 원 안 "꾹 누르기"·"おしています…" 등 띄어쓰기 덩어리가 어느 언어·큰 글꼴에서도 중간에서 끊기지 않게 최소 내부 폭을 보장한다
    val longestTokenPx = remember(pressHoldText, holdingText, holdLabelStyle, density.density, density.fontScale) {
        listOf(pressHoldText, holdingText)
            .flatMap { it.trim().split(Regex("\\s+")).filter(String::isNotEmpty) }
            .maxOfOrNull { token -> measurer.measure(text = token, style = holdLabelStyle).size.width }
            ?: 0
    }
    val minInnerWidthPx = longestTokenPx + with(density) { 4.dp.roundToPx() }

    CircleFit(
        minDiameter = 132.dp,
        padding = 18.dp,
        ringInset = 12.dp,
        breathing = 10.dp,
        wrapContent = true,
        minContentWidthPx = minInnerWidthPx,
        modifier = Modifier
            .clip(CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    latestStart()
                    waitForUpOrCancellation()
                    latestRelease()
                }
            }
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = doorLabel
                stateDescription = holdHint
                customActions = listOf(
                    CustomAccessibilityAction(birthYearAction) {
                        onOpenWithBirthYear()
                        true
                    }
                )
            },
        background = {
            Canvas(Modifier.fillMaxSize()) {
                val strokePx = 12.dp.toPx()
                val inset = strokePx / 2f
                drawCircle(color = world.paper2)
                drawArc(
                    color = world.track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    style = Stroke(width = strokePx),
                )
                if (progress > 0f) {
                    drawArc(
                        color = world.line,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.game_icon_lock),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp),
            )
            PhraseText(
                if (isHolding) holdingText else pressHoldText,
                style = holdLabelStyle,
                color = world.text,
                textAlign = TextAlign.Center,
            )
        }
    }
}
