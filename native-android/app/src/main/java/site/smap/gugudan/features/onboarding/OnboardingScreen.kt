package site.smap.gugudan.features.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.smap.gugudan.R
import site.smap.gugudan.designsystem.*
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.store.LocalGame

// 온보딩 (iOS OnboardingView 이식) — 월드 모양(U14): 홈·지도와 같은 하늘 바탕, 소개 판은 젤리 판(worldCard),
// [시작하기]는 sun 주 단추. 그림은 게임 그림(불꽃·별)이 있으면 그것, 없으면 Material 기호를 world.text 로.

/** 소개 줄 앞 그림 — 게임 그림(res) 또는 Material 기호(icon) 중 하나 */
private data class Point(val title: String, val desc: String, @DrawableRes val art: Int? = null, val icon: ImageVector? = null)

@Composable
fun OnboardingScreen() {
    val world = LocalWorld.current
    val game = LocalGame.current

    val points = listOf(
        Point(stringResource(R.string.level_up_2),
            stringResource(R.string.earn_xp_for_every_correct_answer_and), icon = Icons.Filled.TrendingUp),
        Point(stringResource(R.string.streak),
            stringResource(R.string.practice_every_day_to_grow_your_streak), art = R.drawable.game_combo_flame),
        Point(stringResource(R.string.mastery),
            stringResource(R.string.collect_stars_on_each_table_to_master), art = R.drawable.game_star),
    )

    Column(
        // 태블릿에서 카드·버튼이 화면 끝까지 늘어나지 않게
        Modifier.fillMaxSize().background(world.skyGradient).systemBarsPadding().readableWidth(560.dp).padding(24.dp),
    ) {
        // 소개는 남는 높이를 위·가운데로 나눠 쓰고(SpaceBetween + 끝 Spacer), 작은 화면·큰 글꼴에서 넘치면 안에서 스크롤한다.
        // [시작하기]는 늘 화면 아래에 보인다 — 글자를 줄이거나 자르지 않는다(3-0)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewport = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Spacer(Modifier.height(24.dp))
                    WorldChip(stringResource(R.string.times_tables_1_minute_a_day)) {
                        Image(painterResource(R.drawable.game_star), null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
                    }
                    Spacer(Modifier.height(12.dp))
                    // 제목 한 문장 — 언어마다 어순이 달라 조각으로 붙이지 않고, ** 로 감싼 부분만 강조한다 (iOS 와 같은 문자열).
                    // 강조는 lav 형광펜(고정 남색 글) — sun 은 누르면 시작하는 것에만(계획서 3-0), iOS OnboardingView 와 같다. 낮·밤 모두 읽힌다
                    Text(
                        emphasized(
                            stringResource(R.string.times_tables_made_fun_like_a_game),
                            SpanStyle(color = world.ink, background = world.lav),
                        ),
                        style = suite(FontWeight.ExtraBold, 38).copy(lineHeight = 46.sp),
                        color = world.text,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.earn_levels_streaks_and_mastery_as_you),
                        style = suite(FontWeight.Medium, 15), color = world.text2,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    points.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 5.dp).worldCard(radius = 20.dp).padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 안쪽 작은 상자 — paper2 + line 2dp
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                    .background(world.paper2).border(2.dp, world.line, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (p.art != null) {
                                    Image(painterResource(p.art), null, Modifier.size(28.dp), contentScale = ContentScale.Fit)
                                } else if (p.icon != null) {
                                    Icon(p.icon, null, tint = world.text, modifier = Modifier.size(22.dp))
                                }
                            }
                            Column {
                                Text(p.title, style = suite(FontWeight.Bold, 16), color = world.text)
                                Text(p.desc, style = suite(FontWeight.Normal, 14), color = world.text2)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        WorldPrimaryButton(label = stringResource(R.string.get_started), onClick = {
            Haptics.impactMedium()
            AppAnalytics.log(AnalyticsEvent.OnboardingComplete)
            game.setOnboarded(true)
        })
    }
}
