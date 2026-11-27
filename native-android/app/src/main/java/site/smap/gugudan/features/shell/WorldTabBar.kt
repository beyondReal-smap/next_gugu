package site.smap.gugudan.features.shell

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.store.AppTab

// 아래 탭 바 — 홈·지도·보물 (계획서 redesign-v1 3-0 탭 바, 3-1, iOS WorldTabBar.swift 대응).
// 세 칸은 같은 폭·같은 높이(Row IntrinsicSize.Min + fillMaxHeight). 그림 위, 이름 아래.
// 켜진 탭은 sun 둥근 판 + line 테두리 + 아래 3dp 그림자, 이름 굵게. 누르면 PressableCard 가 가벼운 진동을 울린다.
// 이름 글꼴 배율은 1.3배에서 상한을 둔다(iOS xxxLarge 상한 대응) — 끝까지 키우면 한 칸에서 "Treasures" 등이 낱말 중간에 끊긴다.

/** 탭 바 이름 글꼴 배율 상한 (iOS DynamicTypeSize.xxxLarge 대응) */
internal const val WORLD_TAB_MAX_FONT_SCALE = 1.3f

@Composable
fun WorldTabBar(
    selection: AppTab,
    modifier: Modifier = Modifier,
    onSelect: (AppTab) -> Unit,
) {
    val world = LocalWorld.current
    val density = LocalDensity.current
    val cappedDensity = remember(density) {
        Density(density = density.density, fontScale = density.fontScale.coerceAtMost(WORLD_TAB_MAX_FONT_SCALE))
    }

    Column(
        modifier
            .fillMaxWidth()
            .background(world.paper),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(world.line),
        )
        CompositionLocalProvider(LocalDensity provides cappedDensity) {
            Row(
                Modifier
                    .navigationBarsPadding()
                    .readableWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp, bottom = 4.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                AppTab.entries.forEach { tab ->
                    WorldTabButton(
                        tab = tab,
                        on = tab == selection,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onClick = { onSelect(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WorldTabButton(
    tab: AppTab,
    on: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val title = stringResource(tab.titleRes())

    PressableCard(
        modifier = modifier.semantics {
            role = Role.Tab
            selected = on
        },
        onClick = onClick,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            WorldTabIcon(tab = tab, on = on)
            Text(
                title,
                style = suite(if (on) FontWeight.Black else FontWeight.Bold, 13),
                color = if (on) world.text else world.text3,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 그림 자리(64×42dp)는 그림이라 고정한다. 켜진 탭은 sun 판 위로 그림이 살짝 솟는다 */
@Composable
private fun WorldTabIcon(tab: AppTab, on: Boolean) {
    val world = LocalWorld.current
    val lineColor = world.line
    val sunColor = world.sun

    Box(Modifier.size(width = 64.dp, height = 42.dp), contentAlignment = Alignment.Center) {
        if (on) {
            Box(
                Modifier
                    .size(width = 64.dp, height = 42.dp)
                    .drawBehind {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(0f, 3.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                    .clip(CircleShape)
                    .background(sunColor)
                    .border(2.5.dp, lineColor, CircleShape),
            )
        }
        Image(
            painter = WorldArt.image(tab.artName()),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset(y = if (on) (-4).dp else 0.dp)
                .height(if (on) 38.dp else 34.dp)
                .alpha(if (on) 1f else 0.62f),
        )
    }
}

@StringRes
private fun AppTab.titleRes(): Int = when (this) {
    AppTab.HOME -> R.string.home
    AppTab.MAP -> R.string.map
    AppTab.TREASURE -> R.string.game_result_treasures
}

private fun AppTab.artName(): String = when (this) {
    AppTab.HOME -> "tab_home"
    AppTab.MAP -> "tab_map"
    AppTab.TREASURE -> "tab_treasure"
}
