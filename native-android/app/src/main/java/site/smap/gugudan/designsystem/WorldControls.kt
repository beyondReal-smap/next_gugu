package site.smap.gugudan.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.services.Haptics

// 보호자 구역 월드 조작 부품 (U15 2절 — 하루 목표·곱하는 수·테마 칩, 입력칸 색).
// 고른 칩 = lav 젤리 판(게임 시작 창 GameOrderPicker 고른 쪽과 같음), 안 고른 칩 = paper2 + line 2.

private val CHIP_SHAPE = RoundedCornerShape(14.dp)

/**
 * 값 고르기 칩 — 고른 칩만 lav 젤리 판. 큰 글꼴(1.4배 이상)에서는 칩이 내용 폭만큼 차지하고 줄이 모자라면 다음 줄로 감긴다.
 * 보통 글꼴에서는 한 줄에 같은 폭으로 나란히 두고 한 칩만 두 줄이 돼도 줄 높이를 맞춘다(3-0).
 * 고른 판의 아래 그림자(5dp) 자리는 바깥 아래 여백으로 비운다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> WorldChoiceChips(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    val largeFont = LocalDensity.current.fontScale >= 1.4f
    if (largeFont) {
        FlowRow(
            modifier = modifier.fillMaxWidth().padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            options.forEach { option ->
                val on = option == selected
                PressableCard(
                    modifier = Modifier.semantics { this.selected = on },
                    onClick = { Haptics.selection(); onSelect(option) },
                ) {
                    // 여백은 판 안쪽(contentPadding) — 바깥에 주면 판 테두리가 글에 붙어 글끝이 테두리에 가려진다
                    ChoiceChipFace(
                        label(option),
                        on,
                        Modifier,
                        contentPadding = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        return
    }
    Row(
        modifier.height(IntrinsicSize.Min).padding(bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            PressableCard(
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { this.selected = on },
                onClick = { Haptics.selection(); onSelect(option) },
            ) {
                // 높이는 최소 48dp(터치 영역) — 영어 "20 answers" 처럼 두 줄이 되면 칩이 늘어나 글자가 잘리지 않게 한다
                ChoiceChipFace(
                    label(option),
                    on,
                    Modifier.fillMaxWidth().fillMaxHeight(),
                    contentPadding = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ChoiceChipFace(
    text: String,
    on: Boolean,
    modifier: Modifier,
    contentPadding: Modifier = Modifier,
) {
    val world = LocalWorld.current
    val surface = if (on) {
        Modifier.worldCard(radius = 14.dp, fill = world.lav)
    } else {
        Modifier.clip(CHIP_SHAPE).background(world.paper2).border(2.dp, world.line, CHIP_SHAPE)
    }
    Box(
        modifier.heightIn(min = 48.dp).then(surface).then(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = suite(if (on) FontWeight.ExtraBold else FontWeight.Bold, 14),
            // lav 는 낮·밤 같은 밝은 판이라 고정 남색, paper2 위는 밤에 밝아지는 world.text(U14 5절 밤 규칙)
            color = if (on) world.ink else world.text,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 보호자 입력칸 색(이메일·인증 코드·출생연도) — Material 기본값은 앱 색을 몰라 보라 선택 손잡이·검은 글이 나온다.
 * 바탕 paper2, 테두리 line(초점이면 글색), 커서·선택 손잡이 글색, 선택 바탕 lav, 틀림 테두리는 상태색 빨강(gg.danger).
 */
@Composable
fun worldTextFieldColors(): TextFieldColors {
    val world = LocalWorld.current
    val danger = LocalGG.current.danger
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = world.text,
        unfocusedTextColor = world.text,
        errorTextColor = world.text,
        cursorColor = world.text,
        errorCursorColor = danger,
        selectionColors = TextSelectionColors(handleColor = world.text, backgroundColor = world.lav.copy(alpha = 0.5f)),
        focusedBorderColor = world.text,
        unfocusedBorderColor = world.line,
        errorBorderColor = danger,
        focusedPlaceholderColor = world.text3,
        unfocusedPlaceholderColor = world.text3,
        errorPlaceholderColor = world.text3,
        focusedContainerColor = world.paper2,
        unfocusedContainerColor = world.paper2,
        errorContainerColor = world.paper2,
    )
}
