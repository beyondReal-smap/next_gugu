package site.smap.gugudan.features.guardian

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.guardian.GuardianDestination
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianReport
import site.smap.gugudan.core.guardian.SettingsFocus
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.features.paywall.PaywallScreen
import site.smap.gugudan.features.settings.SettingsPage
import site.smap.gugudan.features.settings.SettingsRoute
import site.smap.gugudan.features.settings.SettingsSubpage
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.store.LocalGame

// 보호자 화면 — 3초 문을 지나면 열린다. 머리(열쇠 + "보호자", "✕ 아이 화면으로") + 쪽 고르기 [리포트 | 설정·계정]
// (계획서 redesign-v1 3-7·3-8, V1 shots/06·07, iOS GuardianView.swift 대응).
// 보호자 구역도 아이 화면과 같은 월드 스타일이다(U15, 대표님 결정 11-27) — 바탕 paper2 한 색, 글·숫자가 많아 하늘 그림은 쓰지 않는다.

private enum class GuardianPage { REPORT, SETTINGS }

private fun startRoute(destination: GuardianDestination): Pair<GuardianPage, SettingsRoute?> = when (destination) {
    GuardianDestination.Report,
    GuardianDestination.Paywall,
    -> GuardianPage.REPORT to null
    is GuardianDestination.Settings ->
        GuardianPage.SETTINGS to if (destination.focus == SettingsFocus.NOTIFICATIONS) SettingsRoute.NOTIFICATIONS else null
}

@Composable
fun GuardianScreen(
    destination: GuardianDestination,
    onEvent: (GuardianEvent) -> Unit,
) {
    val world = LocalWorld.current
    val game = LocalGame.current
    val initial = remember(destination) { startRoute(destination) }
    var page by remember { mutableStateOf(initial.first) }
    var subpage by remember { mutableStateOf(initial.second) }
    var showPaywall by remember { mutableStateOf(false) }
    val reportScroll = rememberScrollState()
    val settingsScroll = rememberScrollState()

    // 열린 채로 알림 이동이 오면(설정 › 알림 등) 그 쪽으로 옮긴다
    LaunchedEffect(destination) {
        val next = startRoute(destination)
        page = next.first
        subpage = next.second
        showPaywall = false
    }

    val paneLabel = stringResource(R.string.grown_ups)

    BackHandler {
        when {
            showPaywall -> showPaywall = false
            subpage != null -> subpage = null
            else -> onEvent(GuardianEvent.Dismiss)
        }
    }

    Box(Modifier.fillMaxSize().background(world.paper2).semantics { paneTitle = paneLabel }) {
        val activeSubpage = subpage
        if (activeSubpage != null) {
            SettingsSubpage(
                route = activeSubpage,
                onBack = { subpage = null },
                onOpenPaywall = { showPaywall = true },
            )
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Column(
                    Modifier
                        .readableWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    GuardianHeader(onDismiss = { onEvent(GuardianEvent.Dismiss) })
                    GuardianPagePicker(
                        selected = page,
                        onSelect = { target ->
                            if (page != target) {
                                Haptics.selection()
                                page = target
                                subpage = null
                            }
                        },
                    )
                }

                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(if (page == GuardianPage.REPORT) reportScroll else settingsScroll)
                        .navigationBarsPadding()
                        .readableWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 32.dp),
                ) {
                    when (page) {
                        GuardianPage.REPORT -> ReportPage(
                            report = GuardianReport.build(game.state, Commit.todayStr()),
                            dailyGoal = game.state.dailyGoal,
                            recentAccuracy = game.state.recentAccuracy,
                        )
                        GuardianPage.SETTINGS -> SettingsPage(onNavigate = { subpage = it })
                    }
                }
            }
        }

        // 설정 › 평생 이용권에서 연 결제 화면 — 닫으면 평생 이용권 안쪽 쪽으로 돌아온다
        if (showPaywall) {
            PaywallScreen(onDismiss = { showPaywall = false })
        }
    }
}

/**
 * 한 줄에 다 들어가면 [열쇠 보호자 … ✕ 아이 화면으로], 아니면(큰 글꼴·긴 언어) 닫기 단추를 제목 아래 줄로 내린다 —
 * 한 줄에 우겨 넣으면 "보호자"가 글자 단위로 끊긴다 (iOS GuardianView.header ViewThatFits 대응).
 */
@Composable
private fun GuardianHeader(onDismiss: () -> Unit) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val titleW = subcompose("hdrTitle") { GuardianHeaderTitle() }.first().measure(loose).width
        val closeW = subcompose("hdrClose") { GuardianCloseButton(onDismiss) }.first().measure(loose).width

        val content = subcompose("hdrBody") {
            if (titleW + gap + closeW <= maxW) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GuardianHeaderTitle()
                    GuardianCloseButton(onDismiss)
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GuardianHeaderTitle()
                    GuardianCloseButton(onDismiss)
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
private fun GuardianHeaderTitle() {
    val world = LocalWorld.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = WorldArt.image("icon_key"),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(36.dp),
        )
        Text(
            stringResource(R.string.grown_ups),
            style = suite(FontWeight.Black, 26),
            color = world.text,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun GuardianCloseButton(onDismiss: () -> Unit) {
    val world = LocalWorld.current
    // 보조 단추 모양(line 2 테두리) — 바탕이 paper2 라 판은 paper 로 띄운다
    PressableCard(onClick = onDismiss) {
        Row(
            Modifier
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .background(world.paper)
                .border(2.dp, world.line, CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = world.text, modifier = Modifier.size(16.dp))
            Text(
                stringResource(R.string.back_to_kids),
                style = suite(FontWeight.Bold, 15),
                color = world.text,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * [리포트 | 설정·계정] — 시스템 분할 단추는 긴 언어에서 글을 자르므로 직접 그린다(두 줄로 감긴다).
 * 고른 쪽 lav 젤리 판, 안 고른 쪽 paper2 + line 2(U15 2절, 게임 시작 창 GameOrderPicker 와 같음). 아래 5dp 는 젤리 그림자 자리.
 */
@Composable
private fun GuardianPagePicker(
    selected: GuardianPage,
    onSelect: (GuardianPage) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PickerTab(
            title = stringResource(R.string.report),
            active = selected == GuardianPage.REPORT,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onClick = { onSelect(GuardianPage.REPORT) },
        )
        PickerTab(
            title = stringResource(R.string.settings_account),
            active = selected == GuardianPage.SETTINGS,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onClick = { onSelect(GuardianPage.SETTINGS) },
        )
    }
}

@Composable
private fun PickerTab(
    title: String,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val shape = RoundedCornerShape(16.dp)
    PressableCard(
        modifier = modifier.semantics {
            role = Role.Tab
            selected = active
        },
        onClick = onClick,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .heightIn(min = 44.dp)
                .then(
                    if (active) Modifier.worldCard(radius = 16.dp, fill = world.lav)
                    else Modifier.clip(shape).background(world.paper2).border(2.dp, world.line, shape)
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                title,
                style = suite(if (active) FontWeight.ExtraBold else FontWeight.Bold, 16),
                // lav 는 낮·밤 같은 밝은 판이라 고정 남색, paper2 위는 밤에 밝아지는 text2(U14 5절)
                color = if (active) world.ink else world.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
}
