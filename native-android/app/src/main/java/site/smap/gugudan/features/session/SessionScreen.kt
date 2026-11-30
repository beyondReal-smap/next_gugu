package site.smap.gugudan.features.session

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.SpokenMath
import site.smap.gugudan.core.Statement
import site.smap.gugudan.core.VoiceLines
import site.smap.gugudan.core.ModeKind
import site.smap.gugudan.designsystem.*
import site.smap.gugudan.features.guardian.KidWorldModalCard
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.Speech
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPrefs
import site.smap.gugudan.store.LocalSync

// 세션 화면 (iOS SessionView.swift 이식) — 6개 모드 공용

@Composable
fun SessionScreen(mode: GameMode, table: Int?, review: Boolean = false, onExit: () -> Unit) {
    val game = LocalGame.current
    val world = LocalWorld.current
    val sync = LocalSync.current
    val auth = LocalAuth.current
    val engine = remember(mode, table, review) {
        // 학습 원장에 적재하고 바로 올려 본다.
        // 보호자 검증 전이면 flush 가 요청 없이 큐에 남긴다.
        SessionEngine(mode, table, game, review) { result ->
            sync.record(result)
            sync.flush(auth)
            // 완료·중도 이탈(partial) 모두 여기로 온다. 푼 문제 없이 나가면 오지 않는다
            AppAnalytics.log(
                AnalyticsEvent.LearnEnd(
                    result.mode, result.table, correct = result.answers.count { it.correct }, total = result.answers.size,
                    durationMs = result.durationMs, partial = result.partial,
                ),
            )
        }.also { it.start() }
    }

    DisposableEffect(engine) {
        onDispose {
            engine.teardown()
            Speech.stop()
        }
    }

    // 홈·지도와 같은 하늘 바탕(결과 화면도 이 위에 그린다)
    Box(Modifier.fillMaxSize().background(world.skyGradient)) {
        val done = engine.done
        if (done != null) {
            // 결과 화면에서 뒤로가기 = 닫기
            BackHandler(onBack = onExit)
            ResultView(engine, done, onExit)
        } else {
            SessionPlayView(engine, onExit)
        }
    }
}

// MARK: 플레이 화면

@Composable
private fun SessionPlayView(engine: SessionEngine, onExit: () -> Unit) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val prefs = LocalPrefs.current
    var confirmExit by remember { mutableStateOf(false) }
    /** 마지막으로 소리 내어 읽은 문제 번호 — 확인 시트 동안 넘어간 문제를 재개할 때 읽기 위해서다 */
    var readSerial by remember { mutableStateOf(-1) }

    fun readQuestion() {
        // 확인 시트가 떠 있는 동안 넘어온 문제는 시트 뒤에서 읽지 않는다 — 재개할 때 읽는다
        if (!AppLanguage.current.supportsReadAloud || !prefs.readAloud || engine.pausedAt != null) return
        readSerial = engine.problemSerial
        Speech.speak(VoiceLines.question(engine.problem, engine.mode, engine.statement))
    }
    LaunchedEffect(engine.problemSerial) { readQuestion() }

    // 닫기 — 푼 문제가 있으면 시간을 멈추고 한 번 묻는다. 없으면 잃을 것이 없으니 바로 닫는다.
    fun requestExit() {
        if (engine.answeredCount == 0) {
            engine.abandon()
            onExit()
            return
        }
        engine.pause()
        Speech.stop()
        confirmExit = true
    }
    // 시스템 뒤로가기도 닫기 버튼과 같다 (확인 시트가 떠 있으면 시트가 먼저 받는다)
    BackHandler(enabled = !confirmExit) { requestExit() }

    // 게임 화면은 키패드·식 배치가 고정이라 아주 큰 글꼴에서는 더 키우지 않는다
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, 1.3f))) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize()
                    // 확인 시트가 떠 있는 동안 뒤 화면을 스크린리더에서 비운다 — 초점이 시트 밖으로 새지 않게(모달)
                    .then(if (confirmExit) Modifier.clearAndSetSemantics {} else Modifier)
                    .statusBarsPadding().navigationBarsPadding()
                    .readableWidth(560.dp)
                    .padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp),
            ) {
                // 상단 바 — 모드별 진행 위젯
                Row(
                    Modifier.fillMaxWidth().height(44.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WorldRoundButton(Icons.Filled.Close, stringResource(R.string.quit), onClick = { requestExit() })
                    when (engine.modeKind) {
                        ModeKind.FIXED -> {
                            Box(Modifier.weight(1f).clearAndSetSemantics { }) {
                                GaugeBar(engine.idx.toDouble() / maxOf(1, engine.total))
                            }
                            if (engine.mode == GameMode.TIME_ATTACK) {
                                SpeedTimer(engine)
                            } else {
                                val progressLabel = stringResource(R.string.problem_of, engine.total, engine.idx + 1)
                                Text("${engine.idx + 1}/${engine.total}",
                                    style = suite(FontWeight.Bold, 14), color = world.text2,
                                    modifier = Modifier.semantics {
                                        contentDescription = progressLabel
                                    })
                            }
                        }
                        ModeKind.TIMED -> {
                            engine.timeLimitMs?.let { limit ->
                                CountdownTimer(engine, limit, Modifier.weight(1f))
                            }
                        }
                        ModeKind.LIVES -> {
                            Spacer(Modifier.weight(1f))
                            HeartsView(engine.lives, engine.maxLives)
                        }
                    }
                    // 문제 읽어주기 — 켜면 지금 문제부터 바로 읽는다
                    if (AppLanguage.current.supportsReadAloud) {
                        // 켜져 있으면 lav 원(고른 상태) — 이름은 지금처럼 "읽어주기 끄기/켜기"
                        WorldRoundButton(
                            icon = if (prefs.readAloud) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            label = stringResource(if (prefs.readAloud) R.string.turn_off_read_aloud else R.string.turn_on_read_aloud),
                            selected = prefs.readAloud,
                            onClick = {
                                prefs.updateReadAloud(!prefs.readAloud)
                                readQuestion()
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                // 점수(무제한) + 콤보
                Box(Modifier.fillMaxWidth().height(28.dp)) {
                    if (engine.modeKind != ModeKind.FIXED) {
                        val scoreLabel = pluralStringResource(R.plurals.correct_answers, engine.score, engine.score)
                        SessionChip(Modifier.align(Alignment.CenterStart).clearAndSetSemantics { contentDescription = scoreLabel }) {
                            Icon(Icons.Filled.Check, null, tint = world.ok, modifier = Modifier.size(13.dp))
                            Text("${engine.score}", style = suite(FontWeight.ExtraBold, 14), color = world.text)
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = engine.combo >= 2,
                        modifier = Modifier.align(Alignment.Center),
                        enter = scaleIn() + fadeIn(), exit = fadeOut(),
                    ) {
                        SessionChip {
                            Image(painterResource(R.drawable.game_combo_flame), null, Modifier.size(16.dp), contentScale = ContentScale.Fit)
                            Text(stringResource(R.string.combo, engine.combo), style = suite(FontWeight.ExtraBold, 12), color = world.text)
                        }
                    }
                }

                // 문제 — 식 위(정답/오답 표시)와 아래(오답 설명)에 같은 높이의 자리를 항상 예약해
                // 식이 영역 한가운데에서 움직이지 않게 한다. 코치 힌트는 영역 바닥에 겹쳐 띄운다.
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier.align(Alignment.Center).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(52.dp), contentAlignment = Alignment.BottomCenter) {
                            // 사라지는 동안에도 그 판정을 그린다 — AnimatedVisibility 는 fade-out 중에 지금 값(다음 문제 = null)으로
                            // 다시 그려 정답 ✓ 가 ✗ 로 바뀌어 보였다. AnimatedContent 는 나가는 쪽에 이전 값을 넘긴다
                            AnimatedContent(engine.feedback, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "feedback") { fb ->
                                if (fb != null) {
                                    val correct = fb == AnswerFeedback.CORRECT
                                    Icon(
                                        if (correct) Icons.Filled.CheckCircle else Icons.Filled.Cancel, null,
                                        tint = if (correct) world.ok else gg.danger,
                                        modifier = Modifier.padding(bottom = 12.dp).size(32.dp),
                                    )
                                }
                            }
                        }
                        Equation(engine)
                        Box(Modifier.height(52.dp).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            if (engine.feedback == AnswerFeedback.WRONG) {
                                Text(
                                    wrongExplanation(engine),
                                    style = suite(FontWeight.Bold, 15),
                                    color = world.text2,
                                    textAlign = TextAlign.Center,
                                    // 식의 상태 설명("오답. …")에 이미 들어 있다 — 두 번 읽히지 않게 숨긴다
                                    modifier = Modifier.padding(top = 10.dp, start = 16.dp, end = 16.dp)
                                        .clearAndSetSemantics {},
                                )
                            }
                        }
                    }
                    val hint = engine.coachHint(rememberStrings())
                    if (hint != null && engine.feedback == null) {
                        val hintLabel = stringResource(R.string.hint, hint.title, hint.scaffold)
                        Row(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 4.dp)
                                .worldCard(radius = 16.dp, borderWidth = 2.dp, shadowOffset = 3.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .clearAndSetSemantics { contentDescription = hintLabel },
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Lightbulb, null, tint = world.text, modifier = Modifier.size(18.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(hint.title, style = suite(FontWeight.ExtraBold, 13), color = world.text)
                                Text(hint.scaffold, style = suite(FontWeight.Bold, 15), color = world.text2)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                // 입력 패드
                if (engine.mode == GameMode.TRUEFALSE) {
                    OxPad { engine.handleOX(it) }
                } else {
                    Keypad(
                        onInput = { engine.handleInput(it) },
                        onDelete = { engine.handleDelete() },
                        onSubmit = { engine.handleManualSubmit() },
                        canSubmit = engine.input.isNotEmpty(),
                    )
                }
            }

            SessionQuitPanel(
                visible = confirmExit,
                answeredCount = engine.answeredCount,
                onCancel = {
                    confirmExit = false
                    engine.resume()
                    // 확인하는 사이에 다음 문제로 넘어갔으면 그 문제를 이제 읽어 준다
                    if (readSerial != engine.problemSerial) readQuestion()
                },
                onConfirm = {
                    engine.abandon()
                    onExit()
                },
            )
        }
    }
}

/** 세션 위 작은 칩(맞힌 수·콤보) — paper 알약 + line 2dp 테두리. 놓인 줄 높이(28dp)를 넘지 않게 그림자는 두지 않는다 */
@Composable
private fun SessionChip(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val world = LocalWorld.current
    Row(
        modifier.clip(CircleShape).background(world.paper).border(2.dp, world.line, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * 그만하기 확인 — 공용 ConfirmSheet(보호자 쪽 모양) 대신 세션 전용 월드 창(잠김 카드·게임 시작 창과 같은 KidWorldModalCard).
 * 아이가 실수로 닫기를 눌러도 쉽게 돌아가도록 [계속하기]를 sun 주 단추로, [그만하기]를 보조 단추로 둔다.
 * 떠 있는 동안 시스템 뒤로가기와 창 밖 누르기는 [계속하기]와 같다.
 */
@Composable
private fun SessionQuitPanel(
    visible: Boolean,
    answeredCount: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val world = LocalWorld.current
    val title = stringResource(R.string.want_to_stop)

    BackHandler(enabled = visible, onBack = onCancel)
    LaunchedEffect(visible) { if (visible) Haptics.warning() }

    androidx.compose.animation.AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        KidWorldModalCard(paneLabel = title, onOutsideDismiss = onCancel) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(world.paper2).border(2.5.dp, world.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Pause, null, tint = world.text, modifier = Modifier.size(26.dp))
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PhraseText(
                    title,
                    style = suite(FontWeight.Black, 22),
                    color = world.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                PhraseText(
                    pluralStringResource(R.plurals.the_problems_you_ve_solved_so_far_will, answeredCount, answeredCount),
                    style = suite(FontWeight.Bold, 15),
                    color = world.text2,
                    textAlign = TextAlign.Center,
                )
            }
            WorldPrimaryButton(label = stringResource(R.string.keep_going), onClick = onCancel)
            WorldSecondaryButton(label = stringResource(R.string.quit), onClick = onConfirm)
        }
    }
}

/** 세션 식 고정 설계 크기(fontScale=1 고정) — 360dp 좁은 화면에서도 최장 식("19 × 19 = 380")이 한 줄에 들어가며, 더 좁으면 '=' 뒤 두 줄 */
internal const val SESSION_EQUATION_FONT_SIZE = 46

/** 세션 식을 '=' 기준 좌변("a × b =")과 우변("ans")으로 나눈 순수 모델 (단위 테스트·두 줄 감싸기 공용) */
internal data class SessionEquationParts(
    val left: String,
    val right: String,
) {
    val singleLine: String get() = "$left $right"
    val twoLines: String get() = "$left\n$right"
}

internal fun sessionEquationParts(
    problem: Problem,
    mode: GameMode,
    slot: String,
    showAnswer: Boolean,
    statement: Statement?,
): SessionEquationParts {
    val answer = problem.a * problem.b
    return when {
        mode == GameMode.TRUEFALSE && statement != null ->
            SessionEquationParts("${problem.a} × ${problem.b} =", "${statement.shown}")
        mode == GameMode.MISSING ->
            SessionEquationParts("${problem.a} × ${if (showAnswer) "${problem.b}" else slot} =", "$answer")
        else ->
            SessionEquationParts("${problem.a} × ${problem.b} =", if (showAnswer) "$answer" else slot)
    }
}

/** 전 모드(빈칸·OX·19단 포함) 중 세션에 나올 수 있는 가장 긴 식 (spec-u13-no-shrink-all.md 2·4절) */
internal fun sessionWorstEquation(mode: GameMode): SessionEquationParts {
    val p = Problem(Problems.MAX_TABLE, Problems.SUPPORTED_MAX_B)
    val maxOx = Problems.statementCandidates(p).maxOrNull() ?: (p.a * p.b)
    return when (mode) {
        GameMode.TRUEFALSE -> sessionEquationParts(p, mode, slot = "", showAnswer = false, statement = Statement(maxOx, isTrue = false))
        GameMode.MISSING -> sessionEquationParts(p, mode, slot = "${p.b}", showAnswer = true, statement = null)
        else -> sessionEquationParts(p, mode, slot = "${p.a * p.b}", showAnswer = true, statement = null)
    }
}

/** 식 — 게임 판처럼 고정 크기(fontScale 미적용). 360dp 에서도 한 줄에 들어가고, 안 들어가면 '=' 뒤에서 두 줄로 감싼다 */
@Composable
private fun Equation(engine: SessionEngine) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val density = LocalDensity.current
    val fixedDensity = remember(density.density) { Density(density.density, 1f) }
    val measurer = rememberTextMeasurer()
    val p = engine.problem
    val answer = p.a * p.b
    val showAnswer = engine.feedback == AnswerFeedback.WRONG
    // 정답이면 입력한 수를 초록으로 — 위치는 그대로 두고 색으로만 알린다
    val inputColor = when {
        engine.feedback == AnswerFeedback.CORRECT -> world.ok
        engine.input.isEmpty() -> world.text3
        else -> world.text
    }
    val slot = engine.input.ifEmpty { "?" }
    val st = engine.statement

    fun buildText(wrapAfterEquals: Boolean) = buildAnnotatedString {
        fun num(s: String, c: Color) = withStyle(SpanStyle(color = c)) { append(s) }
        fun op(s: String) = withStyle(SpanStyle(color = world.text2)) { append(s) }
        val eqSep = if (wrapAfterEquals) " =\n" else " = "
        when {
            engine.mode == GameMode.TRUEFALSE && st != null -> {
                num("${p.a}", world.text); op(" × "); num("${p.b}", world.text); op(eqSep)
                num("${st.shown}", when (engine.feedback) {
                    AnswerFeedback.CORRECT -> world.ok
                    AnswerFeedback.WRONG -> gg.danger
                    null -> world.text
                })
            }
            engine.mode == GameMode.MISSING -> {
                num("${p.a}", world.text); op(" × ")
                num(if (showAnswer) "${p.b}" else slot, if (showAnswer) world.ok else inputColor)
                op(eqSep); num("$answer", world.text)
            }
            else -> {
                num("${p.a}", world.text); op(" × "); num("${p.b}", world.text); op(eqSep)
                num(if (showAnswer) "$answer" else slot, if (showAnswer) world.ok else inputColor)
            }
        }
    }

    val stateText = when (engine.feedback) {
        AnswerFeedback.CORRECT -> stringResource(R.string.correct)
        AnswerFeedback.WRONG -> stringResource(R.string.wrong, wrongExplanation(engine))
        null -> if (engine.input.isEmpty()) "" else stringResource(R.string.entered, engine.input)
    }
    val style = suite(FontWeight.ExtraBold, SESSION_EQUATION_FONT_SIZE).copy(textAlign = TextAlign.Center)
    val oneLine = buildText(wrapAfterEquals = false)

    CompositionLocalProvider(LocalDensity provides fixedDensity) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val singleWidth = measurer.measure(oneLine, style, density = fixedDensity).size.width
            val display = if (singleWidth <= constraints.maxWidth) oneLine else buildText(wrapAfterEquals = true)
            Text(
                display,
                style = style,
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = SpokenMath.question(p, engine.mode, st)
                    stateDescription = stateText
                },
            )
        }
    }
}

@Composable
private fun wrongExplanation(engine: SessionEngine): String {
    val p = engine.problem
    val answer = p.a * p.b
    val st = engine.statement
    if (engine.mode == GameMode.TRUEFALSE && st != null) {
        return if (st.isTrue) stringResource(R.string.it_was_true, p.a, p.b, answer)
        else stringResource(R.string.that_s_wrong, p.a, p.b, answer)
    }
    val expected = if (engine.mode == GameMode.MISSING) p.b else answer
    return engine.lastGiven?.let { SpokenMath.notButIs(it, expected) } ?: SpokenMath.answerIs(expected)
}

// MARK: 진행 위젯

@Composable
private fun SpeedTimer(engine: SessionEngine) {
    val world = LocalWorld.current
    var elapsed by remember { mutableStateOf(0L) }
    LaunchedEffect(engine) {
        while (true) { elapsed = engine.elapsedMs(); delay(100) }
    }
    Text("%.1fs".format(elapsed / 1000.0), style = suite(FontWeight.Bold, 14), color = world.text2)
}

@Composable
private fun CountdownTimer(engine: SessionEngine, limitMs: Int, modifier: Modifier = Modifier) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    var left by remember { mutableStateOf(limitMs.toLong()) }
    LaunchedEffect(engine) {
        // 만료 판정은 엔진이 한다 (일시정지 중에는 표시만 멈춘다)
        while (true) {
            left = maxOf(0L, limitMs - engine.elapsedMs())
            delay(100)
        }
    }
    val sec = ((left + 999) / 1000).toInt()
    val urgent = sec <= 10
    val secondsLabel = pluralStringResource(R.plurals.seconds_left, sec, sec)
    Row(
        modifier.clearAndSetSemantics { contentDescription = secondsLabel },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            // 채움은 world.ok, 10초 이하로 급할 때만 빨강 그대로
            GaugeBar(left.toDouble() / limitMs, color = if (urgent) gg.danger else world.ok)
        }
        Text("${sec}s", style = suite(FontWeight.Bold, 14), color = if (urgent) gg.danger else world.text2)
    }
}

@Composable
private fun HeartsView(lives: Int, max: Int) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val heartsLabel = pluralStringResource(R.plurals.hearts_left, lives, lives)
    Row(
        Modifier.clearAndSetSemantics { contentDescription = heartsLabel },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(max) { i ->
            val alive = i < lives
            Icon(
                if (alive) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                null,
                tint = if (alive) gg.danger else world.text3,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// MARK: 키패드 (iOS Keypad.swift 이식)

/**
 * 월드 키패드 — 숫자 키는 paper 젤리 판(모서리 16, line 2.5dp 테두리, 아래 4dp 그림자), [지우기]는 paper2, [확인]은 sun.
 * 판 위 글은 world.text(밤에는 밝은 글) — 고정 남색(ink)은 sun 위에만 쓴다(U14 5절).
 */
@Composable
fun Keypad(onInput: (Int) -> Unit, onDelete: () -> Unit, onSubmit: () -> Unit, canSubmit: Boolean) {
    val world = LocalWorld.current

    @Composable
    fun key(modifier: Modifier, fill: Color, enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
        // PressableCard 가 가벼운 탭 진동을 내장한다
        PressableCard(modifier = modifier, enabled = enabled, onClick = onClick) {
            Box(
                Modifier.fillMaxWidth().height(64.dp)
                    .worldCard(radius = 16.dp, fill = fill, borderWidth = 2.5.dp, shadowOffset = 4.dp),
                contentAlignment = Alignment.Center,
            ) { content() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { n ->
                    key(Modifier.weight(1f), world.paper, onClick = { onInput(n) }) {
                        Text("$n", style = suite(FontWeight.Bold, 24), color = world.text)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            key(Modifier.weight(1f), world.paper2, onClick = onDelete) {
                Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.delete), tint = world.text2, modifier = Modifier.size(22.dp))
            }
            key(Modifier.weight(1f), world.paper, onClick = { onInput(0) }) {
                Text("0", style = suite(FontWeight.Bold, 24), color = world.text)
            }
            // 입력이 없으면 꺼진 [확인] — 반투명 sun 은 젤리 그림자가 비쳐 보여 paper2 + 흐린 글로 둔다
            key(
                Modifier.weight(1f),
                if (canSubmit) world.sun else world.paper2,
                enabled = canSubmit,
                onClick = { Haptics.impactMedium(); onSubmit() },
            ) {
                Text(stringResource(R.string.ok_2), style = suite(FontWeight.Bold, 18), color = if (canSubmit) world.ink else world.text3)
            }
        }
    }
}

// MARK: OX 패드 (iOS OxPad.swift 이식)

/** 고른 쪽 기호 — 한국어 O/X, 일본어 ○/×, 영어 ✓/✗ (iOS OxPad.mark) */
fun oxMark(isTrue: Boolean): String = when (AppLanguage.current) {
    AppLanguage.KO -> if (isTrue) "O" else "X"
    AppLanguage.JA -> if (isTrue) "○" else "×"
    AppLanguage.EN, AppLanguage.HI, AppLanguage.VI, AppLanguage.ID -> if (isTrue) "✓" else "✗"
}

/** OX 패드 ✕ 판 색 — 섬 시트 OX 원(MethodTile OX_ROSE)과 같은 빨강. 월드 토큰에 빨강이 없어 새 토큰을 만들지 않는다(U14 3절) */
private val OX_FALSE_FILL = Color(0xFFF0506E)

/** OX 패드 — O 는 world.ok 젤리 판, ✕ 는 섬 시트 OX 원과 같은 빨강 젤리 판, 기호·글은 흰색 */
@Composable
fun OxPad(onAnswer: (Boolean) -> Unit) {
    val world = LocalWorld.current
    val trueLabel = stringResource(R.string.true_the_equation_is_right)
    val falseLabel = stringResource(R.string.false_the_equation_is_wrong)

    // 젤리 판 아래 5dp 그림자 자리
    Row(Modifier.padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PressableCard(
            modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = trueLabel },
            onClick = { onAnswer(true) },
        ) {
            Column(
                Modifier.fillMaxWidth().height(128.dp).worldCard(radius = 22.dp, fill = world.ok),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 영어권은 O/X 관습이 없어 ✓/✗ 로 보인다 (iOS 와 같음)
                if (AppLanguage.current !in listOf(AppLanguage.KO, AppLanguage.JA)) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(48.dp))
                } else {
                    Box(Modifier.size(44.dp).border(5.dp, Color.White, CircleShape))
                }
                Text(stringResource(R.string.true_label), style = suite(FontWeight.ExtraBold, 14), color = Color.White)
            }
        }
        PressableCard(
            modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = falseLabel },
            onClick = { onAnswer(false) },
        ) {
            Column(
                Modifier.fillMaxWidth().height(128.dp).worldCard(radius = 22.dp, fill = OX_FALSE_FILL),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(48.dp))
                Text(stringResource(R.string.false_label), style = suite(FontWeight.ExtraBold, 14), color = Color.White)
            }
        }
    }
}
