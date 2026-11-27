package site.smap.gugudan.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import site.smap.gugudan.R
import site.smap.gugudan.designsystem.*
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.store.AuthStore
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalPush
import site.smap.gugudan.store.LocalSync
import site.smap.gugudan.store.SyncStore
import kotlin.math.ceil

// 계정 — 보호자 이메일로 로그인해 이용권과 학습 기록을 지킨다 (보호자 공간 → 설정 화면).
// 처음 쓰는 주소는 지금 계정에 연결하고, 이미 있는 주소는 그 계정으로 로그인한다.
// 로그아웃·계정 삭제(App Store 5.1.1(v) / Play 데이터 삭제 요건)도 여기서 제공한다.
// 월드 스타일(U15): 판 = worldCard(paper), 주 단추 = sun, 로그아웃 확인은 paper2 판 + 상태색 빨강 글, 경고는 GG warning 그대로.

/** showsAccountManagement=false 면 로그아웃·계정 삭제를 숨긴다 — 결제 직후 로그인 권유(페이월)에서 쓴다 */
@Composable
fun AccountSettingsCard(showsAccountManagement: Boolean = true) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val auth = LocalAuth.current
    val sync = LocalSync.current
    val premium = LocalPremium.current
    val push = LocalPush.current
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var confirmSignOut by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }

    if (auth.state is AuthStore.State.Disabled) return

    // 계정이 바뀔 때(삭제·로그아웃·다른 계정 로그인) 예전 계정에 묶인 기기 귀속·큐·서버 부여 이용권을 버린다
    val clearAccountLocalState: () -> Unit = {
        sync.resetForAccountChange()
        premium.clearServerGrant()
    }

    val requestCode: () -> Unit = { scope.launch { auth.requestEmailCode(email) } }

    // 로그아웃 — 되돌리기 쉬운 동작이지만 서버 사본이 사라질 수 있어 한 번 확인한다
    val signOutControl: @Composable (String) -> Unit = { label ->
        SignOutControl(
            label = label,
            confirming = confirmSignOut,
            signingOut = signingOut,
            pendingCount = sync.pendingCount,
            onAsk = {
                confirmSignOut = true
                // 확인하는 동안 남은 기록을 올려 본다 — 다 올라가면 경고가 사라진다
                scope.launch { sync.flushNow(auth) }
            },
            onCancel = { confirmSignOut = false },
            onConfirm = {
                if (!signingOut) {
                    signingOut = true
                    scope.launch {
                        // 세션을 지우기 전에 기존 JWT 로 알림 기기 등록을 해제한다 (5초 제한, 실패하면 새 계정으로 재등록)
                        push.unregisterBeforeSignOut()
                        auth.signOut(onLocalSessionCleared = clearAccountLocalState)
                        signingOut = false
                        confirmSignOut = false
                        email = ""
                        code = ""
                    }
                }
            },
        )
    }

    Column(
        Modifier.fillMaxWidth().worldCard(radius = 20.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Shield, null, tint = world.text, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.protect_your_records), style = suite(FontWeight.ExtraBold, 15), color = world.text)
        }
        val promotion = auth.promotion
        val authState = auth.state
        // 코드 입력 중인 주소와 목적 (보낸 뒤·확인 중 모두 같은 화면)
        val codeTarget: Pair<String, AuthStore.CodePurpose>? = when (promotion) {
            is AuthStore.Promotion.CodeSent -> promotion.email to promotion.purpose
            is AuthStore.Promotion.Verifying -> promotion.email to promotion.purpose
            else -> null
        }
        when {
            codeTarget != null -> {
                CodeEntry(
                    email = codeTarget.first,
                    purpose = codeTarget.second,
                    error = (promotion as? AuthStore.Promotion.CodeSent)?.error,
                    verifying = promotion is AuthStore.Promotion.Verifying,
                    pendingCount = sync.pendingCount,
                    code = code,
                    onCodeChange = { code = it },
                    onConfirm = {
                        scope.launch {
                            auth.confirmEmailCode(code, onAccountSwitch = clearAccountLocalState)
                            if (auth.promotion is AuthStore.Promotion.Done) code = ""
                        }
                    },
                    onReset = { auth.resetPromotion(); code = "" },
                    lastCodeSentAt = auth.lastCodeSentAt,
                    onResend = { scope.launch { auth.resendCode() } },
                )
            }
            authState is AuthStore.State.NeedsReauth -> {
                // 기억해 둔 이메일을 미리 채운다
                LaunchedEffect(authState.email) {
                    val remembered = authState.email
                    if (email.isEmpty() && remembered != null) email = remembered
                }
                AccountRow(
                    Icons.Filled.Error, gg.warning,
                    stringResource(R.string.please_sign_in_again),
                    stringResource(R.string.your_sign_in_has_expired_practice),
                )
                EmailEntry(
                    intro = stringResource(R.string.enter_the_6_digit_code_sent_to_the),
                    hint = null,
                    email = email,
                    onEmailChange = { email = it },
                    sending = promotion is AuthStore.Promotion.Sending,
                    onSubmit = requestCode,
                )
                if (showsAccountManagement) signOutControl(stringResource(R.string.sign_out_on_this_device))
            }
            auth.isPermanent -> {
                AccountRow(
                    Icons.Filled.VerifiedUser, world.ok,
                    auth.email?.let { stringResource(R.string.signed_in_as, it) } ?: stringResource(R.string.account_linked),
                    if (premium.isPremium) {
                        stringResource(R.string.sign_in_with_this_email_on_another)
                    } else {
                        stringResource(R.string.you_can_sign_in_with_this_email_on_other)
                    },
                )
                Text(stringResource(R.string.stars_levels_and_coins_are_saved_only_on), style = suite(FontWeight.Medium, 12), color = world.text2)
                if (showsAccountManagement) signOutControl(stringResource(R.string.sign_out))
            }
            else -> EmailEntry(
                intro = stringResource(R.string.keep_your_lifetime_pass_and_records_safe),
                hint = stringResource(R.string.if_you_ve_used_an_email_before_please),
                email = email,
                onEmailChange = { email = it },
                sending = promotion is AuthStore.Promotion.Sending,
                onSubmit = requestCode,
            )
        }
        // 귀속 후보가 여럿이면 어느 기록에 이어 붙일지 고르게 한다
        (sync.state as? SyncStore.State.NeedsLearnerChoice)?.let { choice ->
            if (choice.candidates.isNotEmpty()) {
                Text(stringResource(R.string.choose_which_records_to_continue_with), style = suite(FontWeight.ExtraBold, 13), color = world.text)
                choice.candidates.forEach { candidate ->
                    PressableCard(onClick = { scope.launch { sync.chooseLearner(candidate, auth) } }) {
                        Row(
                            Modifier.fillMaxWidth().height(48.dp)
                                .clip(RoundedCornerShape(12.dp)).background(world.paper2)
                                .border(2.dp, world.line, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.History, null, tint = world.text, modifier = Modifier.size(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(candidate.displayName, style = suite(FontWeight.ExtraBold, 13), color = world.text)
                                Text(stringResource(R.string.last_practiced, candidate.updatedAt.take(10)),
                                    style = suite(FontWeight.Medium, 11), color = world.text2)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                                tint = world.text2, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 보호자 검증 전이면 왜 보관이 꺼져 있는지 알려 준다
        (sync.state as? SyncStore.State.WaitingForGuardian)?.let {
            Text(stringResource(it.messageRes), style = suite(FontWeight.Medium, 12), color = world.text2)
        }

        (promotion as? AuthStore.Promotion.Failed)?.let { WarningText(it.message) }

        if (sync.restoreFailed) WarningText(stringResource(R.string.couldn_t_load_learning_records_we_ll_try))
    }
}

@Composable
private fun AccountRow(icon: ImageVector, tint: Color, title: String, desc: String) {
    val world = LocalWorld.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = suite(FontWeight.ExtraBold, 14), color = world.text)
            Text(desc, style = suite(FontWeight.Medium, 12), color = world.text2)
        }
    }
}

/** 이메일 입력 — 익명 계정(연결 또는 로그인)과 재로그인에서 함께 쓴다 */
@Composable
private fun EmailEntry(
    intro: String,
    hint: String?,
    email: String,
    onEmailChange: (String) -> Unit,
    sending: Boolean,
    onSubmit: () -> Unit,
) {
    val world = LocalWorld.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(intro, style = suite(FontWeight.Medium, 13), color = world.text2)
        hint?.let { Text(it, style = suite(FontWeight.Medium, 12), color = world.text2) }
        OutlinedTextField(
            value = email, onValueChange = onEmailChange,
            textStyle = suite(FontWeight.Medium, 15),
            placeholder = { Text(stringResource(R.string.parent_s_email), style = suite(FontWeight.Medium, 15)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true, colors = worldTextFieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        WorldPrimaryButton(
            label = if (sending) stringResource(R.string.sending) else stringResource(R.string.get_code),
            onClick = onSubmit,
        )
    }
}

@Composable
private fun CodeEntry(
    email: String,
    purpose: AuthStore.CodePurpose,
    error: String?,
    verifying: Boolean,
    pendingCount: Int,
    code: String,
    onCodeChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onReset: () -> Unit,
    lastCodeSentAt: Long?,
    onResend: () -> Unit,
) {
    val world = LocalWorld.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (purpose) {
            AuthStore.CodePurpose.LINK ->
                Text(stringResource(R.string.we_sent_a_6_digit_code_to, email), style = suite(FontWeight.Medium, 13), color = world.text2)
            AuthStore.CodePurpose.SIGN_IN -> {
                Text(
                    stringResource(R.string.already_has_an_account_enter_the_6_digit, email),
                    style = suite(FontWeight.Medium, 13), color = world.text2,
                )
                Text(
                    stringResource(R.string.stars_levels_and_coins_on_this_device),
                    style = suite(FontWeight.Medium, 12), color = world.text2,
                )
                if (pendingCount > 0) {
                    WarningText(pluralStringResource(R.plurals.if_you_sign_in_to_a_different_account, pendingCount, pendingCount))
                }
            }
        }
        OutlinedTextField(
            value = code, onValueChange = onCodeChange,
            textStyle = suite(FontWeight.ExtraBold, 20),
            placeholder = { Text(stringResource(R.string.verification_code), style = suite(FontWeight.ExtraBold, 20)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true, colors = worldTextFieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        error?.let { WarningText(it) }
        WorldPrimaryButton(
            label = when {
                verifying -> stringResource(R.string.checking)
                purpose == AuthStore.CodePurpose.SIGN_IN -> stringResource(R.string.sign_in)
                else -> stringResource(R.string.finish_linking)
            },
            onClick = onConfirm,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            PressableCard(onClick = onReset) {
                Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.re_enter_address), style = suite(FontWeight.Bold, 12), color = world.text2)
                }
            }
            ResendButton(lastCodeSentAt, onResend)
        }
    }
}

/** 코드 재발송 — 서버 제한(같은 주소 60초)에 맞춰 남은 시간을 보여 준다 */
@Composable
private fun ResendButton(lastCodeSentAt: Long?, onResend: () -> Unit) {
    val world = LocalWorld.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastCodeSentAt) {
        while (true) {
            now = System.currentTimeMillis()
            val sentAt = lastCodeSentAt ?: break
            if (now - sentAt >= AuthStore.RESEND_INTERVAL_MILLIS) break
            delay(1_000)
        }
    }
    val remaining = lastCodeSentAt
        ?.let { ceil((AuthStore.RESEND_INTERVAL_MILLIS - (now - it)) / 1000.0).toInt() }
        ?: 0
    PressableCard(enabled = remaining <= 0, onClick = onResend) {
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            Text(
                if (remaining > 0) pluralStringResource(R.plurals.resend_code_s, remaining, remaining)
                else stringResource(R.string.resend_code),
                // 기다리는 동안(누를 수 없음)은 흐리게 하지 않고 text3 로(U14 5절)
                style = suite(FontWeight.Bold, 12), color = if (remaining > 0) world.text3 else world.text2,
            )
        }
    }
}

/** 로그아웃 — 누르면 확인 화면을 펼치고, 미업로드 기록이 남아 있으면 경고한다 */
@Composable
private fun SignOutControl(
    label: String,
    confirming: Boolean,
    signingOut: Boolean,
    pendingCount: Int,
    onAsk: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    if (confirming) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sign_out_2), style = suite(FontWeight.Bold, 13), color = world.text)
            Text(
                stringResource(R.string.stars_levels_coins_and_passes_bought_on),
                style = suite(FontWeight.Medium, 12), color = world.text2,
            )
            if (pendingCount > 0) {
                WarningText(pluralStringResource(R.plurals.practice_records_not_yet_uploaded_won_t, pendingCount, pendingCount))
            }
            // [취소] [로그아웃] — 둘 다 paper2 판, 실행 쪽만 글이 상태색 빨강. 쌓일 때는 [취소]가 위
            WorldButtonPair(
                leading = WorldPairAction(label = stringResource(R.string.cancel), onClick = onCancel),
                trailing = WorldPairAction(
                    label = if (signingOut) stringResource(R.string.signing_out) else stringResource(R.string.sign_out),
                    onClick = onConfirm,
                    labelColor = gg.danger,
                ),
                trailingFirst = false,
            )
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable {
                    Haptics.impactLight()
                    onAsk()
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, null, tint = world.text2, modifier = Modifier.size(18.dp))
            Text(label, style = suite(FontWeight.Bold, 13), color = world.text2)
        }
    }
}

@Composable
private fun WarningText(message: String) {
    Text(message, style = suite(FontWeight.Bold, 12), color = LocalGG.current.warning)
}
