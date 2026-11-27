package site.smap.gugudan.features.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import site.smap.gugudan.R
import site.smap.gugudan.core.guardian.GuardedAction
import site.smap.gugudan.designsystem.LocalGG
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.WorldButtonPair
import site.smap.gugudan.designsystem.WorldPairAction
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.features.guardian.BirthYearGateDialog
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalPush
import site.smap.gugudan.store.LocalSync

// 되돌릴 수 없는 일 — 보호자 구역 안에서도 실행 직전에 출생연도를 한 번 더 묻는다(계획서 redesign-v1 2-3, iOS GuardedActionRow.swift 대응).
// 출생연도는 "누가", 그 뒤의 확인 단계는 "무엇을"을 묻는다. 통과 값은 기억하지 않고 누를 때마다 묻는다.
// 월드 스타일(U15): 위험 동작 글은 상태색 빨강(GG danger) 그대로, 판·칩은 paper2 + line(빨강 토큰을 새로 만들지 않음).

@StringRes
private fun GuardedAction.titleRes(): Int = when (this) {
    GuardedAction.PURCHASE -> R.string.lifetime_pass
    GuardedAction.RESET_PROGRESS -> R.string.reset_learning_records
    GuardedAction.DELETE_ACCOUNT -> R.string.delete_account
}

/** 줄 하나 — 제목 + 오른쪽 "보호자 확인" 칩. 누르면 출생연도 → 통과하면 확인 단계(confirm)를 그 자리에 보인다 */
@Composable
fun GuardedActionRow(
    action: GuardedAction,
    confirming: Boolean,
    onConfirmingChange: (Boolean) -> Unit,
    confirm: @Composable ColumnScope.() -> Unit,
) {
    val gg = LocalGG.current
    var askBirthYear by remember { mutableStateOf(false) }
    val title = stringResource(action.titleRes())

    if (confirming) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = confirm,
        )
    } else {
        BoxRowFitOrStack(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) {
                    Haptics.impactLight()
                    askBirthYear = true
                }
                .padding(vertical = 14.dp),
            leading = {
                Text(title, style = suite(FontWeight.ExtraBold, 16), color = gg.danger)
            },
            trailing = { GuardianCheckChip() },
        )
    }

    if (askBirthYear) {
        BirthYearGateDialog(
            onCancel = { askBirthYear = false },
            onPassed = {
                askBirthYear = false
                onConfirmingChange(true)
            },
        )
    }
}

/** 자물쇠 + "보호자 확인" — 누르면 출생연도를 묻는다는 표시 */
@Composable
private fun GuardianCheckChip() {
    val gg = LocalGG.current
    val world = LocalWorld.current
    Row(
        Modifier
            .clip(CircleShape)
            .background(world.paper2)
            .border(2.dp, world.line, CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.game_icon_lock),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.parent_check),
            style = suite(FontWeight.Bold, 13),
            color = gg.danger,
        )
    }
}

/**
 * 계정 삭제 (Play 데이터 삭제 요건) — AccountSettingsCard 에서 옮겼다.
 * 출생연도 확인 → 기존 확인 단계 → 삭제.
 * 결과 문구(noticeRes)는 부르는 쪽이 든다 — 삭제하면 이메일 계정이 아니게 되어 이 줄의 단추가 사라지기 때문.
 */
@Composable
fun DeleteAccountRow(
    noticeRes: Int?,
    onNoticeChange: (Int?) -> Unit,
    showsAction: Boolean,
) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val auth = LocalAuth.current
    val sync = LocalSync.current
    val premium = LocalPremium.current
    val push = LocalPush.current
    val scope = rememberCoroutineScope()

    var confirming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(confirming) {
        if (confirming) onNoticeChange(null)
    }

    Column(Modifier.fillMaxWidth()) {
        noticeRes?.let { res ->
            Text(
                stringResource(res),
                style = suite(FontWeight.Medium, 12),
                color = world.text2,
                modifier = Modifier.padding(top = 12.dp, bottom = if (showsAction) 0.dp else 12.dp),
            )
        }
        if (!showsAction) return@Column
        if (auth.needsReauth) {
            // 삭제 요청엔 유효한 로그인이 필요하다
            Text(
                stringResource(R.string.you_can_delete_your_account_after),
                style = suite(FontWeight.Medium, 12),
                color = world.text2,
                modifier = Modifier.padding(vertical = 14.dp),
            )
        } else {
            GuardedActionRow(
                action = GuardedAction.DELETE_ACCOUNT,
                confirming = confirming,
                onConfirmingChange = { confirming = it },
            ) {
                Text(
                    stringResource(R.string.this_deletes_your_account_and_the),
                    style = suite(FontWeight.Bold, 13),
                    color = world.text,
                )
                Text(
                    stringResource(R.string.records_and_your_lifetime_pass_on_this),
                    style = suite(FontWeight.Medium, 12),
                    color = world.text2,
                )
                // [취소] [삭제 확인] — 둘 다 paper2 판, 실행 쪽만 글이 상태색 빨강. 쌓일 때는 [취소]가 위
                WorldButtonPair(
                    leading = WorldPairAction(
                        label = stringResource(R.string.cancel),
                        onClick = { confirming = false },
                    ),
                    trailing = WorldPairAction(
                        label = stringResource(if (deleting) R.string.deleting else R.string.confirm_delete),
                        labelColor = gg.danger,
                        onClick = {
                            if (!deleting) {
                                deleting = true
                                onNoticeChange(null)
                                scope.launch {
                                    // 기기에 남은 신원·아웃박스·서버 부여 이용권은 서버 삭제 직후에 정리한다
                                    val ok = auth.deleteAccount(onLocalSessionCleared = {
                                        sync.resetForAccountChange()
                                        premium.clearServerGrant()
                                        push.onAccountDeleted()
                                    })
                                    deleting = false
                                    confirming = false
                                    onNoticeChange(
                                        if (ok) R.string.your_account_and_the_learning_records
                                        else R.string.couldn_t_delete_your_account_please_try,
                                    )
                                }
                            }
                        },
                    ),
                    trailingFirst = false,
                )
            }
        }
    }
}

/** 한 줄에 들어가면 [leading … trailing], 아니면 [leading / trailing] 두 줄로 쌓는다 */
@Composable
internal fun BoxRowFitOrStack(
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val leadW = subcompose("fitLead", leading).first().measure(loose).width
        val trailW = subcompose("fitTrail", trailing).first().measure(loose).width

        val content = subcompose("fitBody") {
            if (leadW + gap + trailW <= maxW) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leading()
                    trailing()
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    leading()
                    trailing()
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
