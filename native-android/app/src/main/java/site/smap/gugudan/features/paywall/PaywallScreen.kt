package site.smap.gugudan.features.paywall

import androidx.activity.compose.BackHandler
import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.CurrencyYen
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import site.smap.gugudan.R
import site.smap.gugudan.core.PremiumConfig
import site.smap.gugudan.designsystem.*
import androidx.compose.material.icons.filled.Verified
import site.smap.gugudan.features.guardian.BirthYearGateDialog
import site.smap.gugudan.features.settings.AccountSettingsCard
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.store.AuthStore
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalSync
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import site.smap.gugudan.store.PurchaseResult

// 페이월 (iOS PaywallView 이식) — Play Billing 단일 인앱 상품
// 월드 스타일(U15): 바탕 paper2, 혜택·가격 = worldCard(paper), 구매 = sun 주 단추, 머리 커피 그림 칸은 젤리 판(기존 따뜻한 그라데이션 유지).

private val STORE_NOT_READY_NOTICE = R.string.connecting_to_the_store_please_try_again

private data class Benefit(val icon: ImageVector, val title: String, val desc: String)

/** 가격 문자열의 공백을 non-breaking space 로 바꿔 "79.000 ₫"·"$2.99" 등이 두 줄로 쪼개지지 않게 한 덩어리로 유지한다 */
internal fun formatPriceChunk(price: String): String =
    price.trim().replace(Regex("\\s+"), "\u00A0")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaywallScreen(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val gg = LocalGG.current
    val world = LocalWorld.current
    val premium = LocalPremium.current
    val auth = LocalAuth.current
    val sync = LocalSync.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Int?>(null) }   // @StringRes
    // 결제·복원은 됐지만 아직 이메일 로그인 전 — 닫기 전에 로그인을 권한다
    var showLinkPrompt by remember { mutableStateOf(false) }
    // 결제 직전 출생연도 확인 대화상자 — 통과 값은 남기지 않고 매번 다시 묻는다 (계획서 2-3, iOS PaywallView 대응)
    var askBirthYear by remember { mutableStateOf(false) }

    // 구매는 출생연도 확인(BirthYearGateDialog) 통과 뒤에만 부른다
    fun startPurchase() {
        val activity = context as? Activity ?: return
        busy = true
        notice = null
        premium.purchase(activity) { result ->
            busy = false
            AppAnalytics.log(AnalyticsEvent.Purchase(result))
            notice = when (result) {
                PurchaseResult.OK, PurchaseResult.CANCELLED -> null
                PurchaseResult.PENDING -> R.string.your_purchase_is_pending_approval_needed
                PurchaseResult.ERROR -> R.string.purchase_failed_please_try_again_in_a
            }
        }
    }

    // 이용권 혜택 (iOS PaywallView.benefits 와 같은 순서) — 게임 무제한 · 모드 전부 · 평생 소장
    val benefits = listOf(
        Benefit(Icons.Filled.SportsEsports, stringResource(R.string.paywall_games_unlimited),
            pluralStringResource(R.plurals.paywall_games_desc,
                PremiumConfig.MINIGAME_TRIAL_QUESTIONS, PremiumConfig.MINIGAME_TRIAL_QUESTIONS)),
        Benefit(Icons.Filled.Bolt, stringResource(R.string.unlock_all_game_modes),
            stringResource(R.string.s_60_second_challenge_survival_missing)),
        Benefit(Icons.Filled.AllInclusive, stringResource(R.string.pay_once_keep_forever),
            stringResource(R.string.no_extra_charges_all_updates_included)),
    )

    fun open(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))

    // 구매 완료 시 — 이미 이메일 계정이거나 인증이 꺼진 빌드면 바로 닫고, 아니면 로그인을 권한다
    LaunchedEffect(premium.isPremium) {
        if (!premium.isPremium) return@LaunchedEffect
        if (auth.isPermanent || auth.state is AuthStore.State.Disabled) onDismiss() else showLinkPrompt = true
    }

    // 오프라인으로 시작했거나 연결이 끊겼어도, 페이월을 열 때 스토어를 다시 준비시킨다 (이미 준비됐으면 건너뜀)
    LaunchedEffect(Unit) { premium.ensureStoreReady() }
    // 보호자 확인을 거쳐 실제로 결제 화면을 본 횟수 — paywall_request 와 비교하면 보호자 단계 이탈이 보인다
    LaunchedEffect(Unit) { AppAnalytics.log(AnalyticsEvent.PaywallView) }
    // 재연결이 끝나면 "준비 중" 안내는 더 이상 맞지 않는다
    LaunchedEffect(premium.storeReady) {
        if (premium.storeReady && notice == STORE_NOT_READY_NOTICE) notice = null
    }

    if (showLinkPrompt) {
        PaywallLinkPrompt(isPermanent = auth.isPermanent, onDismiss = onDismiss)
        return
    }

    Column(
        Modifier.fillMaxSize().background(world.paper2)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 닫기 — 섬 시트·표 시트와 같은 동그란 월드 단추
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            WorldRoundButton(icon = Icons.Filled.Close, label = stringResource(R.string.close), onClick = onDismiss)
        }

        // 히어로 — 젤리 판(line 테두리 + 아래 그림자), 커피 비유 색은 그대로
        Box(
            Modifier.padding(bottom = 5.dp).size(64.dp)
                .worldCard(radius = 22.dp, brush = Brush.linearGradient(listOf(Color(0xFFFBBF24), Color(0xFFF97316)))),
            contentAlignment = Alignment.Center,
        ) {
            // 일본 ¥500 이면 "ワンコイン"(500엔 동전 하나) 비유로 바꾼다 — 일본에서 커피 비유보다 바로 와닿는 가격 표현 (iOS 와 같다)
            Icon(if (premium.isOneCoinPrice) Icons.Filled.CurrencyYen else Icons.Filled.Coffee, null,
                tint = Color.White, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(12.dp))
        PhraseText(stringResource(if (premium.isOneCoinPrice) R.string.for_a_single_500_yen_coin_build_your
                            else R.string.for_about_the_price_of_a_coffee_build),
            style = suite(FontWeight.ExtraBold, 24).copy(lineHeight = 32.sp),
            color = world.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        // 스토어 가격을 받기 전에는 금액 없는 문구 (고정 원화 폴백 없음 — iOS 와 같다)
        PhraseText(premium.price?.let { stringResource(R.string.just_once_every_feature_for_life, formatPriceChunk(it)) }
            ?: stringResource(R.string.one_payment_unlocks_every_feature_for),
            style = suite(FontWeight.Bold, 14), color = world.text2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))

        // 혜택
        // 카드 사이는 젤리 판 아래 그림자(5dp)를 빼고도 띄운다
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            benefits.forEach { b ->
                Row(
                    Modifier.fillMaxWidth().worldCard(radius = 18.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(world.paper2)
                            .border(2.dp, world.line, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(b.icon, null, tint = world.text, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        PhraseText(b.title, style = suite(FontWeight.ExtraBold, 14), color = world.text)
                        PhraseText(b.desc, style = suite(FontWeight.Normal, 12), color = world.text2)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))

        // 가격 카드 — 위 칩 높이를 먼저 재서 큰 글꼴(2.0x)에서도 칩이 가격 숫자를 가리지 않고,
        // 가격 + "· 딱 한 번" 은 한 줄에 안 들어가면 가격이 한 덩어리로 위에 남고 보조 문구가 아래 줄로 내려간다
        PaywallPriceCard(
            price = premium.price,
            badgeText = stringResource(if (premium.isOneCoinPrice) R.string.just_one_500_yen_coin else R.string.price_of_a_coffee),
            oneTimeText = stringResource(R.string.one_time),
            subText = stringResource(R.string.not_a_subscription_buy_once_and_you_re),
        )
        Spacer(Modifier.height(16.dp))

        WorldPrimaryButton(
            label = if (busy) stringResource(R.string.processing) else stringResource(R.string.get_lifetime_pass),
            enabled = !busy,
            onClick = {
                if (!premium.storeReady) {
                    notice = STORE_NOT_READY_NOTICE
                    premium.ensureStoreReady()   // 안내한 대로 실제로 다시 시도한다
                    return@WorldPrimaryButton
                }
                notice = null
                askBirthYear = true
            },
            icon = {
                Icon(Icons.Filled.AutoAwesome, null, tint = if (busy) world.text3 else world.ink, modifier = Modifier.size(20.dp))
            },
        )

        if (!premium.storeReady) {
            Spacer(Modifier.height(8.dp))
            PhraseText(stringResource(R.string.connecting_to_the_store_the_final_price),
                style = suite(FontWeight.Bold, 11), color = gg.warning, textAlign = TextAlign.Center)
        }
        notice?.let {
            Spacer(Modifier.height(8.dp))
            PhraseText(stringResource(it), style = suite(FontWeight.Bold, 12), color = world.text, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(16.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val linkStyle = suite(FontWeight.Bold, 11).copy(textDecoration = TextDecoration.Underline)
            FooterLink(stringResource(R.string.restore_purchases), linkStyle) {
                premium.restore { ok ->
                    notice = if (ok) R.string.purchase_restored else R.string.no_purchases_to_restore
                    // 이미 보유한 상품은 새 구매 플로우가 뜨지 않으므로, 복원 경로에서도
                    // 서버 구매 등록과 보호자 권한을 시도한다.
                    if (ok) scope.launch { sync.enableGuardianSync(auth, premium.lastPurchaseToken) }
                }
            }
            FooterLink(stringResource(R.string.terms_of_use), linkStyle) { open(PremiumConfig.Legal.TERMS) }
            FooterLink(stringResource(R.string.privacy_policy), linkStyle) { open(PremiumConfig.Legal.PRIVACY) }
        }
    }

    if (askBirthYear) {
        BirthYearGateDialog(
            onCancel = { askBirthYear = false },
            onPassed = {
                askBirthYear = false
                startPurchase()
            },
        )
    }
}

@Composable
private fun PaywallPriceCard(
    price: String?,
    badgeText: String,
    oneTimeText: String,
    subText: String,
) {
    val world = LocalWorld.current
    val chunkedPrice = price?.let(::formatPriceChunk)

    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val badgeMaxW = (maxW - 32.dp.roundToPx()).coerceAtLeast(1)
        val badgePlaceables = subcompose("badge") {
            // lav 알약 + line 테두리 — sun 은 누르면 시작하는 것에만 쓴다(계획서 3-0)
            Box(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(world.lav)
                    .border(2.dp, world.line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                PhraseText(
                    badgeText,
                    style = suite(FontWeight.ExtraBold, 11),
                    color = world.ink,
                    textAlign = TextAlign.Center,
                )
            }
        }.map { it.measure(Constraints(minWidth = 0, maxWidth = badgeMaxW, minHeight = 0, maxHeight = Constraints.Infinity)) }
        val badgeW = badgePlaceables.maxOfOrNull { it.width } ?: 0
        val badgeH = badgePlaceables.maxOfOrNull { it.height } ?: 0
        val overlapY = badgeH / 2
        val topCardPaddingDp = maxOf(20.dp, overlapY.toDp() + 12.dp)

        val cardPlaceables = subcompose("card") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .worldCard(radius = 24.dp)
                    .padding(start = 20.dp, end = 20.dp, top = topCardPaddingDp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HorizontalViewThatFits(
                    modifier = Modifier.fillMaxWidth(),
                    choices = listOf(
                        HorizontalFitChoice(
                            probe = {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    PriceValue(chunkedPrice)
                                    PhraseText(
                                        " $oneTimeText",
                                        style = suite(FontWeight.Bold, 14),
                                        color = world.text2,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            },
                            content = {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    PriceValue(chunkedPrice)
                                    PhraseText(
                                        " $oneTimeText",
                                        style = suite(FontWeight.Bold, 14),
                                        color = world.text2,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            },
                        ),
                        HorizontalFitChoice(
                            probe = {},
                            content = {
                                Column(
                                    Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    PriceValue(chunkedPrice)
                                    PhraseText(
                                        oneTimeText,
                                        style = suite(FontWeight.Bold, 14),
                                        color = world.text2,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            },
                        ),
                    ),
                )
                PhraseText(
                    subText,
                    style = suite(FontWeight.Bold, 12),
                    color = world.text2,
                    textAlign = TextAlign.Center,
                )
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val cardH = cardPlaceables.maxOfOrNull { it.height } ?: 0
        val totalH = maxOf(badgeH, overlapY + cardH)
        layout(maxW, totalH) {
            cardPlaceables.forEach { it.place(0, overlapY) }
            badgePlaceables.forEach { it.place((maxW - badgeW) / 2, 0) }
        }
    }
}

@Composable
private fun PriceValue(chunkedPrice: String?) {
    val world = LocalWorld.current
    if (chunkedPrice != null) {
        PhraseText(
            chunkedPrice,
            style = suite(FontWeight.ExtraBold, 36),
            color = world.text,
            textAlign = TextAlign.Center,
        )
    } else {
        // 스토어 가격을 받기 전 — 금액 자리를 같은 높이로 비워 둔다 (iOS ProgressView 와 같다)
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = world.text2, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun FooterLink(label: String, style: androidx.compose.ui.text.TextStyle, onClick: () -> Unit) {
    val world = LocalWorld.current
    PressableCard(onClick = onClick) {
        PhraseText(label, style = style, color = world.text2, textAlign = TextAlign.Center)
    }
}

/**
 * 결제 직후 로그인 권유.
 * 스토어 구매는 Google 계정에 묶이고 앱 계정은 그 이메일을 알 수 없다 — 익명인 채로 두면
 * 구매가 서버 계정에 등록되지 않아 기기를 바꿀 때 「구매 복원」 말고는 되살릴 길이 없다.
 * 강제하지 않는다 — 언제든 "나중에 할게요"로 닫을 수 있다.
 */
@Composable
private fun PaywallLinkPrompt(isPermanent: Boolean, onDismiss: () -> Unit) {
    val world = LocalWorld.current
    Column(
        Modifier.fillMaxSize().background(world.paper2)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp).padding(top = 24.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Verified, null, tint = world.ok, modifier = Modifier.size(44.dp))
            Text(stringResource(R.string.lifetime_pass_unlocked), style = suite(FontWeight.ExtraBold, 22), color = world.text, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.sign_in_with_a_parent_s_email_and_your),
                style = suite(FontWeight.Medium, 14), color = world.text2, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.restore_on_same_google_account),
                style = suite(FontWeight.Medium, 12), color = world.text2, textAlign = TextAlign.Center,
            )
        }

        AccountSettingsCard(showsAccountManagement = false)

        if (isPermanent) {
            WorldPrimaryButton(label = stringResource(R.string.get_started), onClick = onDismiss)
        } else {
            WorldSecondaryButton(label = stringResource(R.string.maybe_later), onClick = onDismiss)
        }
    }
}
