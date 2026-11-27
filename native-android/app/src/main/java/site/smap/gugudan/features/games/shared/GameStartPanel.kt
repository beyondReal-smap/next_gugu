package site.smap.gugudan.features.games.shared

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.games.ProblemOrder
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.WorldButtonSize
import site.smap.gugudan.designsystem.WorldPrimaryButton
import site.smap.gugudan.designsystem.WorldSecondaryButton
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.features.guardian.KidWorldModalCard
import site.smap.gugudan.features.paywall.TrialNotice
import site.smap.gugudan.services.Haptics

// 게임 시작 전 창 (iOS GameStartPanel.swift 대응) — 주인공 그림·이름·한 줄 설명·문제 순서 [순서대로]·[무작위]·무료 체험 안내·[▶ 시작]·[나가기].
// 모양은 체험 끝 창·잠김 카드와 같은 월드 창(KidWorldModalCard) — 홈에서 들어온 아이가 같은 세계의 창을 본다(계획서 redesign-v1 3-0).
// [▶ 시작]은 홈 게임 문의 sun 이름판과 같은 판(WorldPrimaryButton), [나가기]는 WorldSecondaryButton. dp·sp(글꼴 크기 설정 반영)로 그린다.
// 여러 줄 문구는 낱말 단위 줄바꿈(PhraseText).

@Composable
fun GameStartPanel(
    title: String,
    summary: String,
    /** 이름 위 주인공 그림(구구 계단 = 점프하는 구구, 구구 몬스터 = 초록 몬스터) */
    @DrawableRes art: Int,
    isPremium: Boolean,
    /** 지금 고른 문제 순서 — 누르면 onOrder 로 알리고, 엔진이 뒤의 첫 문제를 새 순서로 다시 만든다 */
    order: ProblemOrder,
    onOrder: (ProblemOrder) -> Unit,
    onStart: () -> Unit,
    onExit: () -> Unit,
) {
    val world = LocalWorld.current
    // 밖 누르기로 닫히지 않는다 — 나가는 길은 [나가기]뿐
    KidWorldModalCard(paneLabel = title) {
        Image(
            painter = painterResource(art),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(96.dp),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 낱말 단위 줄바꿈 — 한국어 어절·일본어 띄어쓴 덩어리가 중간에서 끊기지 않게
            PhraseText(
                title,
                style = suite(FontWeight.Black, 22),
                color = world.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            PhraseText(summary, style = suite(FontWeight.Bold, 15), color = world.text2, textAlign = TextAlign.Center)
        }
        GameOrderPicker(order, onOrder, Modifier.padding(top = 4.dp))
        if (!isPremium) TrialNotice()
        // [▶ 시작]은 홈 게임 문 이름판과 같은 sun 젤리 판 + 남색 ▶
        WorldPrimaryButton(
            label = stringResource(R.string.game_start),
            onClick = onStart,
            size = WorldButtonSize.LARGE,
            play = true,
        )
        WorldSecondaryButton(label = stringResource(R.string.exit), onClick = onExit)
    }
}

/**
 * 문제 순서 두 버튼 — 고른 쪽은 lav 젤리 판(테두리+그림자), 다른 쪽은 보조 단추와 같은 paper2 + line 테두리. 아이 손가락으로 누르기 쉽게 높이 52 이상.
 * 글자를 줄이지 않고, 한 줄로 나란히 들어가면 같은 높이 2열로, 긴 언어·큰 글꼴에서 넘치면 1열 세로로 쌓는다(계획서 3-0).
 */
@Composable
private fun GameOrderPicker(order: ProblemOrder, onOrder: (ProblemOrder) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.game_order)
    val seqTitle = stringResource(R.string.game_order_sequential)
    val seqHint = stringResource(R.string.game_order_sequential_hint)
    val rndTitle = stringResource(R.string.game_order_random)
    val rndHint = stringResource(R.string.game_order_random_hint)

    HorizontalViewThatFits(
        modifier = modifier
            .fillMaxWidth()
            // 고른 판의 그림자(아래 5dp)가 다음 줄에 닿지 않게
            .padding(bottom = 5.dp)
            .semantics { contentDescription = label }
            .selectableGroup(),
        choices = listOf(
            // ① 나란히 2열 (같은 높이) — 두 칩이 자연 폭으로 한 줄에 다 들어갈 때
            HorizontalFitChoice(
                probe = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GameOrderOption(ProblemOrder.SEQUENTIAL, order, onOrder, seqTitle, Icons.Filled.FormatListNumbered, seqHint)
                        GameOrderOption(ProblemOrder.RANDOM, order, onOrder, rndTitle, Icons.Filled.Shuffle, rndHint)
                    }
                },
                content = {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GameOrderOption(
                            ProblemOrder.SEQUENTIAL, order, onOrder, seqTitle, Icons.Filled.FormatListNumbered, seqHint,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        GameOrderOption(
                            ProblemOrder.RANDOM, order, onOrder, rndTitle, Icons.Filled.Shuffle, rndHint,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                },
            ),
            // ② 세로 1열 — 큰 글꼴·좁은 화면에서 글자가 낱말 중간에 끊기지 않게 전폭으로
            HorizontalFitChoice(
                probe = {},
                content = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GameOrderOption(
                            ProblemOrder.SEQUENTIAL, order, onOrder, seqTitle, Icons.Filled.FormatListNumbered, seqHint,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GameOrderOption(
                            ProblemOrder.RANDOM, order, onOrder, rndTitle, Icons.Filled.Shuffle, rndHint,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
            ),
        ),
    )
}

@Composable
private fun GameOrderOption(
    value: ProblemOrder,
    order: ProblemOrder,
    onOrder: (ProblemOrder) -> Unit,
    title: String,
    icon: ImageVector,
    /** TalkBack 동작 이름(iOS accessibilityHint 대응) — 고르면 어떤 문제가 나오는지 */
    hint: String,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    val selected = value == order
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.6f), label = "press")
    val fg = if (selected) world.ink else world.text2
    val surface = if (selected) {
        Modifier.worldCard(radius = 18.dp, fill = world.lav)
    } else {
        Modifier.clip(shape).background(world.paper2).border(2.dp, world.line, shape)
    }
    Row(
        modifier
            .heightIn(min = 52.dp)
            .scale(scale)
            .then(surface)
            .clickable(interactionSource = interaction, indication = null, onClickLabel = hint, role = Role.RadioButton) {
                if (selected) return@clickable   // 이미 고른 쪽을 다시 누르면 아무 일 없음(뒤 문제를 새로 만들지 않음)
                Haptics.selection()
                onOrder(value)
            }
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        PhraseText(title, style = suite(FontWeight.Black, 17), color = fg, textAlign = TextAlign.Center)
    }
}
