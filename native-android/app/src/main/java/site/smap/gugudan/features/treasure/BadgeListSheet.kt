package site.smap.gugudan.features.treasure

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.AchievementDef
import site.smap.gugudan.core.Achievements
import site.smap.gugudan.designsystem.BadgeMedal
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.store.LocalGame

// 모든 배지 — 보물 탭 배지 판 머리 줄을 누르면 뜬다 (계획서 redesign-v1 3-5, iOS BadgeListSheet.swift 대응).
// 받은 것은 sun 메달, 못 받은 것은 점선 메달 + 얼마나 왔는지 가는 막대. 누르면 업적 상세(무엇을 하면 받는지).
// 이름은 잘리지 않고 감긴다. 큰 글꼴(1.4배 이상)에서는 3열 대신 한 줄에 하나씩(메달 + 이름 + 막대) 놓는다.

private const val BADGE_LIST_COLUMNS = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BadgeListSheet(onDismiss: () -> Unit) {
    val world = LocalWorld.current
    val game = LocalGame.current
    val largeFont = LocalDensity.current.fontScale >= 1.4f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selected by remember { mutableStateOf<AchievementDef?>(null) }

    val unlocked = game.state.unlockedAchievements.toSet()
    val earned = Achievements.all.count { it.id in unlocked }
    val countLabel = stringResource(R.string.badges_of, Achievements.all.size, earned)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = world.cream,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .readableWidth(560.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.badges),
                    style = suite(FontWeight.Black, 24),
                    color = world.text,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Text(
                    "$earned / ${Achievements.all.size}",
                    style = suite(FontWeight.Black, 18).copy(fontFeatureSettings = "tnum"),
                    color = world.text2,
                    modifier = Modifier.semantics { contentDescription = countLabel },
                )
            }

            if (largeFont) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Achievements.all.forEach { achievement ->
                        BadgeListButton(
                            achievement = achievement,
                            earned = achievement.id in unlocked,
                            fraction = Achievements.progress(achievement, game.state).fraction,
                            wide = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selected = achievement },
                        )
                    }
                }
            } else {
                val rows = chunkRows(Achievements.all, BADGE_LIST_COLUMNS)
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rows.forEach { row ->
                        // 같은 줄 칸들은 가장 높은 칸 높이에 맞춘다 (계획서 3-0)
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { achievement ->
                                BadgeListButton(
                                    achievement = achievement,
                                    earned = achievement.id in unlocked,
                                    fraction = Achievements.progress(achievement, game.state).fraction,
                                    wide = false,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    onClick = { selected = achievement },
                                )
                            }
                            repeat(BADGE_LIST_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }

    selected?.let { def ->
        AchievementDetailSheet(def = def, onDismiss = { selected = null })
    }
}

@Composable
private fun BadgeListButton(
    achievement: AchievementDef,
    earned: Boolean,
    fraction: Double,
    wide: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val world = LocalWorld.current
    val name = stringResource(achievement.nameRes)
    val a11yLabel = stringResource(if (earned) R.string.earned else R.string.in_progress, name)
    val shape = RoundedCornerShape(18.dp)
    val borderColor = world.line.copy(alpha = if (earned) 1f else 0.35f)

    PressableCard(
        modifier = modifier.semantics { role = Role.Button },
        onClick = onClick,
    ) {
        if (wide) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(world.paper)
                    .border(2.5.dp, borderColor, shape)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .clearAndSetSemantics { contentDescription = a11yLabel },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BadgeMedal(icon = achievement.icon, earned = earned, diameter = 52.dp)
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        name,
                        style = suite(FontWeight.Bold, 13),
                        color = world.text,
                        textAlign = TextAlign.Start,
                    )
                    if (!earned) {
                        BadgeProgressBar(
                            fraction = fraction,
                            modifier = Modifier.fillMaxWidth().widthIn(max = 160.dp),
                        )
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clip(shape)
                    .background(world.paper)
                    .border(2.5.dp, borderColor, shape)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .clearAndSetSemantics { contentDescription = a11yLabel },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BadgeMedal(icon = achievement.icon, earned = earned, diameter = 52.dp)
                Text(
                    name,
                    style = suite(FontWeight.Bold, 13),
                    color = world.text,
                    textAlign = TextAlign.Center,
                )
                // 못 받은 배지는 얼마나 왔는지 가는 막대로 — 받은 것은 같은 자리를 비워 세로 균형을 맞춘다
                BadgeProgressBar(
                    fraction = fraction,
                    modifier = Modifier.width(44.dp).alpha(if (earned) 0f else 1f),
                )
            }
        }
    }
}

@Composable
private fun BadgeProgressBar(fraction: Double, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Box(
        modifier
            .height(5.dp)
            .clip(CircleShape)
            .background(world.paper2),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0.0, 1.0).toFloat())
                .clip(CircleShape)
                .background(world.lav),
        )
    }
}
