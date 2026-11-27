package site.smap.gugudan.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// 아이 화면 월드 단추 (계획서 redesign-v1 3-0, U14 4절 — iOS DesignSystem/WorldButtons.swift 대응).
// 주 단추 = sun 젤리 판(누르면 진행하는 것: 시작·다시 하기·계속하기·보호자 부르기),
// 보조 단추 = paper2 + line 테두리(닫기·그만하기·나중에), 동그란 단추 = paper2 원 + line 테두리(시트 닫기·뒤로·세션 닫기).
// 그림이 필요한 단추는 호출부가 그림을 넘긴다 — 디자인 시스템은 기능 폴더(GameArt 등)를 참조하지 않는다.
// 글자는 줄이거나 자르지 않는다 — 감기면 단추가 커진다(3-0).

/** 주 단추 크기 — LARGE 는 게임 시작 창 [▶ 시작] */
enum class WorldButtonSize(
    val minHeight: Dp,
    val radius: Dp,
    val textSize: Int,
    val verticalPadding: Dp,
    val spacing: Dp,
    val playWidth: Dp,
    val playHeight: Dp,
) {
    REGULAR(56.dp, 20.dp, 18, 8.dp, 8.dp, 13.dp, 18.dp),
    LARGE(60.dp, 22.dp, 22, 10.dp, 10.dp, 15.dp, 20.dp),
}

/**
 * sun 젤리 주 단추 — 앞에 ▶(play) 또는 호출부 그림(icon) 하나, 글은 고정 남색(sun 은 낮·밤 같은 밝은 색).
 * 바깥 위 4dp·아래 5dp 여백은 젤리 판 그림자 자리다. fillHeight = true 는 같은 줄(Row IntrinsicSize) 높이 맞춤용.
 * enabled = false 면 흐리게 하지 않고 paper2 판 + text3 글로 바꾼다(U14 5절). 그림 색은 호출부가 같이 맞춘다.
 */
@Composable
fun WorldPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: WorldButtonSize = WorldButtonSize.REGULAR,
    play: Boolean = false,
    fillHeight: Boolean = false,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    require(!(play && icon != null)) { "WorldPrimaryButton 은 ▶ 와 그림 중 하나만 받는다" }
    val world = LocalWorld.current
    val fg = if (enabled) world.ink else world.text3
    PressableCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 5.dp)
            .semantics { role = Role.Button },
        enabled = enabled,
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .heightIn(min = size.minHeight)
                .worldCard(radius = size.radius, fill = if (enabled) world.sun else world.paper2)
                .padding(horizontal = 12.dp, vertical = size.verticalPadding),
            horizontalArrangement = Arrangement.spacedBy(size.spacing, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (play) PlayTriangle(fg, Modifier.size(width = size.playWidth, height = size.playHeight))
            icon?.invoke()
            PhraseText(
                label,
                style = suite(FontWeight.Black, size.textSize),
                color = fg,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * paper2 보조 단추 — line 2dp 테두리, 그림자 없음. 글·아이콘은 world.text(밤에는 밝은 글).
 * 주 단추와 같은 줄에 둘 때는 호출부가 위 4dp·아래 5dp 여백을 줘 판 높이를 맞춘다([WorldButtonPair] 가 해 준다).
 * labelColor 는 위험 동작(기록 초기화·계정 삭제·로그아웃)의 상태색 빨강(gg.danger)용 — 판은 그대로 paper2(U15 2절).
 * enabled = false 면 흐리게 하지 않고 글·아이콘만 text3 로 바꾼다(U14 5절).
 */
@Composable
fun WorldSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    fillHeight: Boolean = false,
    enabled: Boolean = true,
    labelColor: Color? = null,
) {
    val world = LocalWorld.current
    val shape = RoundedCornerShape(20.dp)
    val fg = if (enabled) labelColor ?: world.text else world.text3
    PressableCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { role = Role.Button },
        enabled = enabled,
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(world.paper2)
                .border(2.dp, world.line, shape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            PhraseText(
                label,
                style = suite(FontWeight.Black, 16),
                color = fg,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 동그란 아이콘 단추 — 누르는 자리 44dp, paper2 원 + line 2.5dp 테두리(섬 시트 닫기·뒤로와 같은 모양).
 * selected = true 면 lav 원 + 고정 남색 아이콘(켜진 상태, 예: 문제 읽어주기).
 */
@Composable
fun WorldRoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val world = LocalWorld.current
    PressableCard(
        modifier = modifier
            .size(44.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
            },
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (selected) world.lav else world.paper2)
                    .border(2.5.dp, world.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (selected) world.ink else world.text, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** 나란한 두 단추의 한 칸 — primary = sun 주 단추, 아니면 paper2 보조 단추(labelColor 는 위험 동작 빨강) */
class WorldPairAction(
    val label: String,
    val onClick: () -> Unit,
    val primary: Boolean = false,
    val enabled: Boolean = true,
    val labelColor: Color? = null,
)

/**
 * 나란한 두 단추 (U14 5절, iOS ViewThatFits/TileGrid 대응) — 두 글의 가장 긴 낱말이 반 폭에 들어가면 같은 높이로 나란히,
 * 안 들어가면(큰 글꼴·긴 언어) 위아래로 쌓는다. 글은 줄이지 않고 낱말 경계에서 감겨 단추가 커진다(3-0).
 * 쌓을 때 trailingFirst = true 면 뒤 단추(확인·동의)를 위로, 위험 동작 쌍은 false 로 [취소]를 위에 둔다.
 */
@Composable
fun WorldButtonPair(
    leading: WorldPairAction,
    trailing: WorldPairAction,
    modifier: Modifier = Modifier,
    trailingFirst: Boolean = true,
) {
    val density = LocalDensity.current
    // 주 단추 글(Black 18)이 보조 단추 글(Black 16)보다 크다 — 큰 쪽으로 재어 둘 다 낱말 중간에서 끊기지 않게 한다
    val longestWordPx = rememberLongestWordWidthPx(listOf(leading.label, trailing.label), suite(FontWeight.Black, 18))
    val gap = 8.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val halfPx = with(density) { ((maxWidth - gap) / 2).toPx() }
        // 보조 단추 안쪽 여백(좌우 16) + 판 테두리 여유
        val needPx = longestWordPx + with(density) { (16.dp * 2 + 6.dp).toPx() }
        val hasPrimary = leading.primary || trailing.primary
        if (needPx <= halfPx) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                PairCell(leading, Modifier.weight(1f), sideBySide = true, alignWithPrimary = hasPrimary)
                PairCell(trailing, Modifier.weight(1f), sideBySide = true, alignWithPrimary = hasPrimary)
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
                val order = if (trailingFirst) listOf(trailing, leading) else listOf(leading, trailing)
                order.forEach { PairCell(it, Modifier.fillMaxWidth(), sideBySide = false, alignWithPrimary = false) }
            }
        }
    }
}

@Composable
private fun PairCell(action: WorldPairAction, modifier: Modifier, sideBySide: Boolean, alignWithPrimary: Boolean) {
    if (action.primary) {
        WorldPrimaryButton(
            label = action.label,
            onClick = action.onClick,
            modifier = modifier,
            fillHeight = sideBySide,
            enabled = action.enabled,
        )
    } else {
        WorldSecondaryButton(
            label = action.label,
            onClick = action.onClick,
            // 주 단추 옆이면 그 그림자 자리(위 4·아래 5)만큼 비워 판 높이를 맞춘다
            modifier = if (alignWithPrimary) modifier.padding(top = 4.dp, bottom = 5.dp) else modifier,
            fillHeight = sideBySide,
            enabled = action.enabled,
            labelColor = action.labelColor,
        )
    }
}

/** ▶ 모양 — 누르면 시작하는 것(주 단추, 홈 말풍선·게임 문 이름판)에 쓴다 */
@Composable
fun PlayTriangle(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, size.height / 2f)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path, color)
    }
}
