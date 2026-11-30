package site.smap.gugudan.features.guardian

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.KoreanReading
import site.smap.gugudan.core.Modes
import site.smap.gugudan.core.Strings
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.WorldPrimaryButton
import site.smap.gugudan.designsystem.WorldSecondaryButton
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.services.AnalyticsEvent
import site.smap.gugudan.services.AppAnalytics
import site.smap.gugudan.services.PaywallSource
import site.smap.gugudan.services.rememberStrings

// 잠김 카드 "어른이랑 같이 열어요" (계획서 redesign-v1 2-8, 3-9, V1 shots/08-locked-kid.png, iOS KidLockedCard.swift 대응).
// 아이가 잠긴 모드(PremiumConfig.PREMIUM_MODES)를 누르면 결제 화면 대신 뜬다. 가격·이용권 이름은 없다.
// [보호자 부르기] → CallGuardian → 3초 문(목적지 결제 화면), [다음에 할래요]·카드 밖 누르기 → Dismiss.

private val LOCKED_SCRIM = Color(27, 29, 70).copy(alpha = 0.55f)

/**
 * "빈칸 추리는 잠겨 있어요." — 한국어는 모드 이름에 주제 조사(은/는)를 붙여 넣고,
 * 다른 언어는 이름 그대로 넣는다(번역문이 자리를 정한다).
 */
fun kidLockedLine(
    mode: GameMode,
    strings: Strings,
    language: AppLanguage = AppLanguage.current,
): String {
    val name = strings.get(Modes.def(mode).nameRes)
    val subject = if (language == AppLanguage.KO) KoreanReading.topic(name) else name
    return strings.get(R.string.is_locked, subject)
}

/**
 * 아이 화면용 월드 모달 카드 공용 틀 — 잠김 카드(KidLockedCard, V1 08)와 체험 끝 창(TrialEndPanel)이 같은
 * 바탕·테두리·그림자·스크롤 규칙을 공유한다(계획서 8절 U11a, 새 스타일을 만들지 않음).
 */
@Composable
fun KidWorldModalCard(
    paneLabel: String,
    onOutsideDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrimClick = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
    ) { onOutsideDismiss?.invoke() }

    Box(
        Modifier
            .fillMaxSize()
            .background(LOCKED_SCRIM)
            .then(scrimClick)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 큰 글꼴에서 카드가 화면보다 길면 스크롤한다(글자를 줄이지 않는다). 아래 5dp 그림자 여유를 둔다
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 5.dp)
                .worldCard(radius = 30.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .semantics { paneTitle = paneLabel }
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun KidLockedCard(
    mode: GameMode,
    onEvent: (GuardianEvent) -> Unit,
) {
    val world = LocalWorld.current
    val strings = rememberStrings()
    val title = stringResource(R.string.let_s_open_it_with_a_grown_up)
    val lockedSentence = kidLockedLine(mode, strings)

    BackHandler { onEvent(GuardianEvent.Dismiss) }

    KidWorldModalCard(
        paneLabel = title,
        onOutsideDismiss = { onEvent(GuardianEvent.Dismiss) },
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.game_gugu_idle),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(100.dp),
            )
            Image(
                painter = painterResource(R.drawable.game_icon_lock),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset(x = (-10).dp)
                    .padding(bottom = 8.dp)
                    .size(54.dp),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PhraseText(
                title,
                style = suite(FontWeight.Black, 22),
                color = world.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            PhraseText(
                lockedSentence,
                style = suite(FontWeight.Bold, 15),
                color = world.text2,
                textAlign = TextAlign.Center,
            )
            PhraseText(
                stringResource(R.string.show_this_screen_to_a_grown_up),
                style = suite(FontWeight.Bold, 15),
                color = world.text2,
                textAlign = TextAlign.Center,
            )
        }

        WorldPrimaryButton(
            label = stringResource(R.string.call_a_grown_up),
            onClick = {
                AppAnalytics.log(AnalyticsEvent.PaywallRequest(PaywallSource.LockedMode(mode)))
                onEvent(GuardianEvent.CallGuardian)
            },
            modifier = Modifier.testTag("locked.callGuardian"),
            icon = { GuardianKeyArt() },
        )

        WorldSecondaryButton(
            label = stringResource(R.string.maybe_later_2),
            onClick = { onEvent(GuardianEvent.Dismiss) },
        )
    }
}

/** [보호자 부르기] 앞 열쇠 그림 — 잠김 카드·체험 끝 창이 WorldPrimaryButton 에 넘긴다 */
@Composable
fun GuardianKeyArt() {
    Image(
        painter = WorldArt.image("icon_key"),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(28.dp),
    )
}
