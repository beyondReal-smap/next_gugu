package site.smap.gugudan.features.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import site.smap.gugudan.R
import site.smap.gugudan.core.PremiumConfig
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalSync

// 보호자 설정 › 평생 이용권 — 결제 화면 열기(무료), 구매 복원, 이용약관, 개인정보처리방침
// (계획서 redesign-v1 3-8, iOS PremiumSettingsPage.swift 대응).
// 결제 화면은 보호자 화면 안에서 덮고, 닫으면 이 쪽으로 돌아온다.
// 월드 스타일(U15): "이용 중" 칩은 상태 칩 규칙(바탕 ok 15% + world.text 글).

@Composable
fun PremiumSettingsPage(onOpenPaywall: () -> Unit) {
    val world = LocalWorld.current
    val premium = LocalPremium.current
    val auth = LocalAuth.current
    val sync = LocalSync.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var restoring by remember { mutableStateOf(false) }
    var restoreNotice by remember { mutableStateOf<Int?>(null) }

    fun openUrl(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroup(stringResource(R.string.lifetime_pass)) {
            if (premium.isPremium) {
                BoxRowFitOrStack(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    leading = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.AutoAwesome, null, tint = world.text2, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.lifetime_pass), style = suite(FontWeight.Bold, 15), color = world.text)
                        }
                    },
                    trailing = {
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(world.ok.copy(alpha = 0.15f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(stringResource(R.string.active), style = suite(FontWeight.ExtraBold, 12), color = world.text)
                        }
                    },
                )
            } else {
                LinkRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = stringResource(
                        if (premium.isOneCoinPrice) R.string.lifetime_pass_just_one_500_yen_coin
                        else R.string.lifetime_pass_the_price_of_a_coffee,
                    ),
                    value = premium.price,
                    onTap = onOpenPaywall,
                )
            }
            SettingsDivider()
            LinkRow(
                icon = Icons.Filled.Refresh,
                title = stringResource(R.string.restore_purchases),
                value = if (restoring) stringResource(R.string.checking) else null,
            ) {
                if (!restoring) {
                    restoring = true
                    restoreNotice = null
                    premium.restore { ok ->
                        restoring = false
                        restoreNotice = if (ok) R.string.purchase_confirmed_turning_on_record
                        else R.string.no_purchases_to_restore
                        // 이미 보유한 상품은 새 구매 플로우가 뜨지 않으므로, 복원 경로에서도
                        // 서버 구매 등록과 보호자 권한을 함께 시도한다 (PaywallScreen 과 동일).
                        if (ok) scope.launch { sync.enableGuardianSync(auth, premium.lastPurchaseToken) }
                    }
                }
            }
            SettingsDivider()
            LinkRow(Icons.Filled.Description, stringResource(R.string.terms_of_use), null) {
                openUrl(PremiumConfig.Legal.TERMS)
            }
            SettingsDivider()
            LinkRow(Icons.Filled.VerifiedUser, stringResource(R.string.privacy_policy), null) {
                openUrl(PremiumConfig.Legal.PRIVACY)
            }
        }
        restoreNotice?.let { res ->
            Text(stringResource(res), style = suite(FontWeight.Medium, 12), color = world.text2)
        }
    }
}
