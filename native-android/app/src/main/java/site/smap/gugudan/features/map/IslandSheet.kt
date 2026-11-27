package site.smap.gugudan.features.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import site.smap.gugudan.R
import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.IslandMethod
import site.smap.gugudan.core.IslandPlan
import site.smap.gugudan.core.Modes
import site.smap.gugudan.core.PremiumConfig
import site.smap.gugudan.core.TodayIsland
import site.smap.gugudan.core.guardian.GuardianDestination
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianFlow
import site.smap.gugudan.core.guardian.GuardianStep
import site.smap.gugudan.core.guardian.TableSkill
import site.smap.gugudan.core.guardian.TableSkills
import site.smap.gugudan.designsystem.CircleFit
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.WorldRoundButton
import site.smap.gugudan.designsystem.TileGrid
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.features.guardian.GuardianGateCard
import site.smap.gugudan.features.guardian.KidLockedCard
import site.smap.gugudan.features.paywall.PaywallScreen
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.IslandPick
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalRouter
import site.smap.gugudan.store.Minigame
import kotlinx.coroutines.launch

// 섬 시트 — 단 하나(또는 섞어서)를 고른 뒤 ① 배우기 ② 풀기 ③ 놀기 (계획서 redesign-v1 3-4, V1 shots/03-island-sheet.png, iOS IslandSheet.swift 대응).
// 지도 섬(2~19단)·무지개·홈 말풍선·알림 이동이 Router.islandSheet 로 연다. 10~19단도 2~9단과 같은 시트다(U16, 하늘 섬 격자 없음).
// 잠긴 타일은 이 시트 위에 지역 흐름(잠김 카드 → 3초 문 → 결제 화면)을 띄우고, 결제 화면을 닫으면 시트로 돌아온다.
// ① 배우기 "표 보고 외우기"는 풀기처럼 이 시트가 내려가 닫힌 뒤 표 시트(TableSheet)를 새로 띄운다(U16c — 시트 안 단계 전환 없음).

/** 섬 시트에서 고른 다음 행동 — 시트가 닫힌 뒤 지도 탭이 실행한다 */
sealed interface PracticeStart {
    data class Session(val mode: GameMode, val table: Int?) : PracticeStart
    data class Game(val game: Minigame, val table: Int?) : PracticeStart
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IslandSheet(
    pick: IslandPick,
    onDismiss: () -> Unit,
    /** ① 배우기 — 이 시트가 다 내려가 닫힌 뒤 불린다. 받는 쪽이 표 시트를 연다 */
    onStudy: (Int) -> Unit,
    onStart: (PracticeStart) -> Unit,
) {
    val world = LocalWorld.current
    val router = LocalRouter.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    /** 이 시트 위의 보호자 흐름(잠김 카드 → 문 → 결제 화면) — 목적지는 늘 결제 화면 */
    var guardian by remember { mutableStateOf<GuardianStep>(GuardianStep.Idle) }
    val openedResumeSeq = remember { router.lastAppResume?.seq ?: 0L }

    fun sendGuardian(event: GuardianEvent) {
        guardian = GuardianFlow.reduce(guardian, event)
    }

    // 앱이 백그라운드에서 돌아오면 섬 시트 위 보호자 흐름도 탭·게임과 같은 300초 재잠금 규칙을 적용한다
    LaunchedEffect(router.lastAppResume) {
        val signal = router.lastAppResume ?: return@LaunchedEffect
        if (signal.seq > openedResumeSeq) {
            sendGuardian(GuardianEvent.Resumed(signal.awaySeconds))
        }
    }

    LaunchedEffect(Unit) {
        // 캡처용(debug.gugu.screen=locked:<모드>) — 잠김 카드를 띄운 채 연다. 처음 한 번만
        router.debugIslandGuardian?.let { step ->
            router.debugIslandGuardian = null
            guardian = step
        }
    }

    val maxSheetContentHeight = sheetMaxContentHeight()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = world.paper,
    ) {
        Box(Modifier.fillMaxWidth().heightIn(max = maxSheetContentHeight)) {
            IslandSheetPage(
                pick = pick,
                onClose = onDismiss,
                // 풀기처럼 시트가 먼저 내려가 닫힌 뒤 표 시트를 새로 띄운다 — 시트 안에서 내용만 바꾸지 않는다(U16c)
                onStudy = { table ->
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        if (!sheetState.isVisible) onStudy(table)
                    }
                },
                onStart = onStart,
                onLockedTap = { mode -> sendGuardian(GuardianEvent.TapLocked(mode)) },
            )
        }

        // 잠김 카드 → 3초 문 → 결제 화면은 ModalBottomSheet 위에 하나의 전체화면 Dialog 로 띄워
        // 결제 화면을 닫으면 열려 있던 섬 시트로 그대로 돌아온다 (계획서 2-2)
        if (guardian != GuardianStep.Idle) {
            Dialog(
                onDismissRequest = { sendGuardian(GuardianEvent.Dismiss) },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                ),
            ) {
                // Dialog 기본 어둠을 0으로 두어 KidLockedCard·GuardianGateCard 의 지정 어둠만 한 겹으로 보이게 하고,
                // Paywall 등 밝은 전체화면에서도 상태바 아이콘이 묻히지 않게 현재 테마에 맞춘다
                val view = LocalView.current
                val isDark = world.isDark
                SideEffect {
                    (view.parent as? DialogWindowProvider)?.window?.let { win ->
                        win.setDimAmount(0f)
                        WindowCompat.getInsetsController(win, view).apply {
                            isAppearanceLightStatusBars = !isDark
                            isAppearanceLightNavigationBars = !isDark
                        }
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    when (val step = guardian) {
                        is GuardianStep.KidLocked -> KidLockedCard(mode = step.mode, onEvent = ::sendGuardian)
                        is GuardianStep.Holding -> GuardianGateCard(destination = step.destination, onEvent = ::sendGuardian)
                        is GuardianStep.Open -> when (step.destination) {
                            GuardianDestination.Paywall -> PaywallScreen(onDismiss = { sendGuardian(GuardianEvent.Dismiss) })
                            GuardianDestination.Report,
                            is GuardianDestination.Settings,
                            -> Unit
                        }
                        GuardianStep.Idle -> Unit
                    }
                }
            }
        }
    }
}

/** 섬 시트·표 시트 내용 최대 높이 — 내용이 길어져도 드래그 핸들이 상태바와 겹치지 않도록 상태바 아래로 제한한다 */
@Composable
internal fun sheetMaxContentHeight(): Dp {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return (LocalConfiguration.current.screenHeightDp.dp - statusTop - 64.dp).coerceAtLeast(320.dp)
}

@Composable
private fun IslandSheetPage(
    pick: IslandPick,
    onClose: () -> Unit,
    onStudy: (Int) -> Unit,
    onStart: (PracticeStart) -> Unit,
    onLockedTap: (GameMode) -> Unit,
) {
    val game = LocalGame.current
    val premium = LocalPremium.current
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val gameColumnWidth = (150f * fontScale).dp
    val titleColumn = (160f * fontScale).dp

    val skills = remember(game.state.dayLog) {
        TableSkills.build(game.state.dayLog, today = Commit.todayStr())
    }
    val today = remember(game.state.tableMastery, skills) {
        TodayIsland.pick(game.state.tableMastery, skills)
    }
    fun stars(table: Int): Int = game.state.tableMastery[table]?.stars ?: 0
    fun skill(table: Int): TableSkill =
        requireNotNull(skills[table]) { "TableSkills.build 는 2~19단을 모두 만든다: $table" }

    val scrollState = rememberScrollState()
    LaunchedEffect(pick) { scrollState.scrollTo(0) }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .readableWidth(560.dp),
    ) {
        IslandSheetHeader(
            pick = pick,
            stars = if (pick is IslandPick.Table) stars(pick.table) else 0,
            today = today,
            titleColumn = titleColumn,
            onClose = onClose,
        )

        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (pick) {
                is IslandPick.Table -> {
                    val table = pick.table
                    val recommended = IslandPlan.recommended(table, stars(table), skill(table))
                    SheetSectionHeader(1, stringResource(R.string.learn))
                    StudyTile(
                        table = table,
                        recommended = recommended == IslandMethod.TableStudy,
                        onClick = { onStudy(table) },
                    )
                    SheetSectionHeader(2, stringResource(R.string.solve))
                    MethodGrid(
                        table = table,
                        recommended = recommended,
                        isPremium = premium.isPremium,
                        bestScores = game.state.bestScores,
                        onLockedTap = onLockedTap,
                        onStart = onStart,
                    )
                    SheetSectionHeader(3, stringResource(R.string.play))
                    GameGrid(
                        table = table,
                        isPremium = premium.isPremium,
                        minColumnWidth = gameColumnWidth,
                        onStart = onStart,
                    )
                }
                IslandPick.Mixed -> {
                    SheetSectionHeader(1, stringResource(R.string.solve))
                    MethodGrid(
                        table = null,
                        recommended = null,
                        isPremium = premium.isPremium,
                        bestScores = game.state.bestScores,
                        onLockedTap = onLockedTap,
                        onStart = onStart,
                    )
                    SheetSectionHeader(2, stringResource(R.string.play))
                    GameGrid(
                        table = null,
                        isPremium = premium.isPremium,
                        minColumnWidth = gameColumnWidth,
                        onStart = onStart,
                    )
                }
            }
        }
    }
}

/**
 * 머리 — 세 단계로 접는다(글자를 줄이지 않는다, 계획서 3-0).
 * ① 한 줄: 그림 + 제목 한 줄 + 닫기
 * ② 제목 칸 폭을 titleColumn(160dp × fontScale)으로 고정해 낱말 단위로 감기게
 * ③ 그림·단추 줄 아래에 제목 전체 폭
 */
@Composable
private fun IslandSheetHeader(
    pick: IslandPick,
    stars: Int,
    today: TodayIsland,
    titleColumn: androidx.compose.ui.unit.Dp,
    onClose: () -> Unit,
) {
    val world = LocalWorld.current
    val strings = rememberStrings()
    val titleText = when (pick) {
        is IslandPick.Table -> stringResource(R.string.island, pick.table)
        IslandPick.Mixed -> stringResource(R.string.mix_tables)
    }
    val headerLabel = when (pick) {
        is IslandPick.Table -> islandJoinedLabel(
            strings = strings,
            base = stringResource(R.string.island_stars, pick.table, stars),
            today = today.isTable(pick.table),
        )
        IslandPick.Mixed -> islandJoinedLabel(
            strings = strings,
            base = stringResource(R.string.mixed_all_tables_evenly),
            today = today == TodayIsland.Mixed,
        )
    }

    val leading: @Composable () -> Unit = {
        HeaderArt(pick)
    }

    val titleBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod.clearAndSetSemantics {
                contentDescription = headerLabel
                heading()
            },
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            PhraseText(
                titleText,
                style = suite(FontWeight.Black, 26),
                color = world.text,
            )
            if (pick is IslandPick.Table) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) { i ->
                        Image(
                            painter = painterResource(R.drawable.game_star),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(22.dp)
                                .alpha(if (i < stars) 1f else 0.2f),
                        )
                    }
                }
            }
        }
    }

    val closeButton: @Composable () -> Unit = {
        WorldRoundButton(
            icon = Icons.Filled.Close,
            label = stringResource(R.string.close),
            onClick = onClose,
        )
    }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
    ) {
        HorizontalViewThatFits(
            choices = listOf(
                // ① 한 줄: leading + 제목 + 닫기
                HorizontalFitChoice(
                    probe = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading()
                            titleBlock(Modifier)
                            closeButton()
                        }
                    },
                    content = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading()
                            Box(Modifier.weight(1f)) { titleBlock(Modifier) }
                            closeButton()
                        }
                    },
                ),
                // ② 제목 칸 폭 고정(160dp × fontScale)으로 낱말 단위 감기
                HorizontalFitChoice(
                    probe = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading()
                            titleBlock(Modifier.width(titleColumn))
                            closeButton()
                        }
                    },
                    content = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading()
                            titleBlock(Modifier.width(titleColumn))
                            Spacer(Modifier.weight(1f))
                            closeButton()
                        }
                    },
                ),
                // ③ 그림·닫기 아래에 제목 전체 폭
                HorizontalFitChoice(
                    probe = {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                leading()
                                closeButton()
                            }
                            titleBlock(Modifier.fillMaxWidth())
                        }
                    },
                ),
            ),
        )
    }
}

@Composable
private fun HeaderArt(pick: IslandPick) {
    val world = LocalWorld.current
    when (pick) {
        is IslandPick.Table -> {
            Box(contentAlignment = Alignment.TopCenter) {
                Image(
                    painter = painterResource(WorldArt.isle(pick.table)),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.padding(top = 18.dp).width(76.dp),
                )
                CircleFit(
                    minDiameter = 40.dp,
                    padding = 4.dp,
                    background = {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(world.sun)
                                .border(2.5.dp, world.line, CircleShape),
                        )
                    },
                ) {
                    Text("${pick.table}", style = suite(FontWeight.Black, 21), color = world.ink)
                }
            }
        }
        IslandPick.Mixed -> Image(
            painter = painterResource(R.drawable.game_sky_rainbow),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.width(76.dp),
        )
    }
}

@Composable
private fun SheetSectionHeader(number: Int, title: String) {
    val world = LocalWorld.current
    Row(
        Modifier
            .padding(top = 8.dp)
            .clearAndSetSemantics {
                contentDescription = title
                heading()
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleFit(
            minDiameter = 22.dp,
            padding = 2.dp,
            background = {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(world.text))
            },
        ) {
            Text("$number", style = suite(FontWeight.Black, 12), color = world.paper)
        }
        PhraseText(
            title,
            style = suite(FontWeight.Black, 14),
            color = world.text2,
        )
    }
}

@Composable
private fun MethodGrid(
    table: Int?,
    recommended: IslandMethod?,
    isPremium: Boolean,
    bestScores: Map<GameMode, Int>,
    onLockedTap: (GameMode) -> Unit,
    onStart: (PracticeStart) -> Unit,
) {
    val sample = IslandPlan.sample(table)
    TileGrid(maxColumns = 2, spacing = 10.dp) {
        Modes.options(table).forEach { def ->
            val mode = def.id
            val locked = PremiumConfig.isPremiumMode(mode) && !isPremium
            MethodTile(
                mode = mode,
                sample = sample,
                recommended = recommended == IslandMethod.Mode(mode),
                locked = locked,
                best = if (def.scored) bestScores[mode] ?: 0 else 0,
                onClick = {
                    if (locked) onLockedTap(mode)
                    else onStart(PracticeStart.Session(mode, table))
                },
            )
        }
    }
}

@Composable
private fun GameGrid(
    table: Int?,
    isPremium: Boolean,
    minColumnWidth: androidx.compose.ui.unit.Dp,
    onStart: (PracticeStart) -> Unit,
) {
    TileGrid(minColumnWidth = minColumnWidth, maxColumns = 2, spacing = 10.dp) {
        Minigame.entries.forEach { g ->
            GameTile(
                game = g,
                table = table,
                isPremium = isPremium,
                onClick = { onStart(PracticeStart.Game(g, table)) },
            )
        }
    }
}
