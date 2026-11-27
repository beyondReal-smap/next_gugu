package site.smap.gugudan.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import site.smap.gugudan.R
import site.smap.gugudan.designsystem.*

// 이벤트·혜택(광고) 수신 동의 흐름 — 켤 때만 거친다 (끌 때는 즉시).
// 1) 보호자 출생연도 확인(features/guardian/BirthYearGate.kt) → 2) 동의 시트 → 3) 서버 기록 후 처리 결과 알림창.
// 문구는 iOS 와 글자 단위로 같다 (.claude/plans/native-push-app-spec.md).
// 월드 스타일(U15): 시트 = worldCard(paper) 아래 창, 아이콘 원 = paper2 + line, [동의하고 켜기] = sun 주 단추, [취소] = paper2 보조 단추.

/** 광고 수신 동의 시트 (선택 동의) */
@Composable
fun MarketingConsentSheet(busy: Boolean, onCancel: () -> Unit, onAgree: () -> Unit) {
    val world = LocalWorld.current
    PushSheet(
        title = stringResource(R.string.consent_to_event_offer_notifications),
        icon = Icons.Filled.CardGiftcard,
        onDismiss = { if (!busy) onCancel() },
    ) {
        Text(
            stringResource(R.string.we_ll_send_news_about_gugu_adventure_s),
            style = suite(FontWeight.Medium, 14), color = world.text,
            modifier = Modifier.fillMaxWidth(),
        )
        SheetButtons(
            confirmLabel = if (busy) stringResource(R.string.processing) else stringResource(R.string.agree_and_turn_on),
            busy = busy,
            onCancel = onCancel,
            onConfirm = onAgree,
        )
    }
}

/** 처리 결과 알림창 (정보통신망법 제50조 ⑦ 처리 결과 통지) */
@Composable
fun PushResultDialog(title: String?, message: String, onDismiss: () -> Unit) {
    val world = LocalWorld.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            // Material 기본 글·물결 색(보라 primary) 대신 월드 글색
            TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = world.text)) {
                Text(stringResource(R.string.ok_2), style = suite(FontWeight.ExtraBold, 15), color = world.text)
            }
        },
        title = title?.let { { Text(it, style = suite(FontWeight.ExtraBold, 18), color = world.text) } },
        text = { Text(message, style = suite(FontWeight.Medium, 14), color = world.text) },
        containerColor = world.paper,
    )
}

// MARK: 공통 시트 (출생연도 확인과 같은 아래 월드 카드 — 설정 화면 구조를 바꾸지 않도록 별도 창에 띄운다)

@Composable
private fun PushSheet(
    title: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val world = LocalWorld.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        ) {
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .worldCard(radius = 28.dp)
                    // 카드 안을 눌러도 배경 탭(취소)으로 새지 않게 막는다
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .semantics { paneTitle = title }
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(world.paper2).border(2.dp, world.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = world.text, modifier = Modifier.size(26.dp))
                }
                Text(title, style = suite(FontWeight.ExtraBold, 20), color = world.text, textAlign = TextAlign.Center)
                content()
            }
        }
    }
}

@Composable
private fun SheetButtons(confirmLabel: String, busy: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    WorldButtonPair(
        leading = WorldPairAction(label = stringResource(R.string.cancel), onClick = onCancel, enabled = !busy),
        trailing = WorldPairAction(label = confirmLabel, onClick = onConfirm, primary = true, enabled = !busy),
    )
}
