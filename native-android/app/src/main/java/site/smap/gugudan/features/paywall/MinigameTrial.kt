package site.smap.gugudan.features.paywall

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.PremiumConfig
import site.smap.gugudan.core.Strings
import site.smap.gugudan.designsystem.*
import site.smap.gugudan.features.guardian.GuardianKeyArt
import site.smap.gugudan.features.guardian.KidWorldModalCard

// 게임(구구 계단·구구 몬스터) 무료 체험 — 시작 전 안내, 진행 표시, 체험 종료 패널 (iOS MinigameTrial.swift 대응).
// 체험 규칙(몇 문제, 언제 끝나는지)은 게임 엔진의 trialLeft 가 맡고, 여기서는 보여 주기만 한다.
// 여러 줄 문구는 낱말 단위 줄바꿈(phraseBreak) — 한국어가 "몬스터/를" 처럼 낱말 중간에서 끊기지 않게.

object MinigameTrial {
    val questions: Int get() = PremiumConfig.MINIGAME_TRIAL_QUESTIONS

    /** 새 판의 체험 문제 수 — 이용권이 있으면 제한 없음(null) */
    fun limit(isPremium: Boolean): Int? = if (isPremium) null else questions

    /** 홈·학습 탭 카드 배지 "N문제 체험" — 무료 사용자에게만 (앱 언어로 그릴 때마다 읽는다) */
    fun badge(strings: Strings, isPremium: Boolean): String? =
        if (isPremium) null else strings.plural(R.plurals.free_problems, questions, questions)
}

/** 시작 전 안내 — 체험이 몇 문제인지 먼저 알려 끝이 갑작스럽지 않게 한다 */
@Composable
fun TrialNotice() {
    // 월드 창(게임 시작 창) 안의 크림 쪽지 — cream 바탕 + line 테두리 2dp
    val world = LocalWorld.current
    val title = pluralStringResource(R.plurals.free_trial_problems, MinigameTrial.questions, MinigameTrial.questions)
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(world.cream).border(2.dp, world.line, shape)
            .padding(12.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.ConfirmationNumber, null, tint = world.text, modifier = Modifier.size(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PhraseText(title, style = suite(FontWeight.Black, 14), color = world.text)
            PhraseText(stringResource(R.string.when_the_trial_ends_you_can_open_it_with), style = suite(FontWeight.Bold, 13), color = world.text2)
        }
    }
}

/**
 * 진행 중 "체험 2/10" — 지금 문제가 체험의 몇 번째인지. 큰 글꼴에서도 잘리지 않고 글 크기만큼 커지며 필요 시 줄바꿈한다.
 * 게임 화면 위에 뜨는 작은 월드 칩 — paper 판 + line 2dp 테두리 + 아래 3dp 그림자, 글·아이콘은 world.text(밤에는 밝은 글).
 */
@Composable
fun TrialProgressPill(left: Int) {
    val world = LocalWorld.current
    val total = MinigameTrial.questions
    val current = (total - left + 1).coerceIn(1, total)
    val description = stringResource(R.string.free_trial_problem_of, total, current)
    Row(
        Modifier
            .padding(horizontal = 24.dp)
            .worldCard(radius = 14.dp, borderWidth = 2.dp, shadowOffset = 3.dp)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.ConfirmationNumber, null, tint = world.text, modifier = Modifier.size(13.dp))
        PhraseText(
            stringResource(R.string.trial, current, total),
            style = suite(FontWeight.ExtraBold, 11),
            color = world.text,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 체험 문제 수를 다 채워 판이 끝났을 때의 패널 — 잠김 카드(KidLockedCard, V1 08)와 같은 월드 카드·단추를 재사용해
 * [보호자 부르기]로 3초 문을 거쳐 결제 화면으로 안내한다(계획서 8절 U11a).
 * "다시 하기"는 두지 않는다: 체험을 이어 붙여 계속 노는 흐름을 막기 위해서다(대표님 결정).
 * 체험 수 전에 잡히거나 시간이 다 된 판은 이 패널이 아니라 일반 결과 창([다시 하기])을 쓴다(2026-11-24 대표님 결정).
 */
@Composable
fun TrialEndPanel(
    correct: Int,
    onCallGuardian: () -> Unit,
    onExit: () -> Unit,
    /** 앞 문장 — 체험 단위가 다른 게임(구구 몬스터 = 물리친 몬스터)이 바꿔 넣는다. correct 가 0 이면 쓰지 않는다 */
    lead: @Composable (Int) -> String = { pluralStringResource(R.plurals.you_got_problems_right, it, it) },
    /** 학습 기록으로 받은 XP(구구 계단·구구 몬스터) — null 이면 줄을 그리지 않음 */
    xpEarned: Int? = null,
    /** 오늘의 미션 한 줄(게임 결과 창과 같은 문구) — 빈 문자열이면 그리지 않음 */
    missionNote: String = "",
) {
    val world = LocalWorld.current
    val title = stringResource(R.string.that_s_the_end_of_the_free_trial)
    val leadText = if (correct > 0) lead(correct) else ""

    KidWorldModalCard(paneLabel = title) {
        Image(
            painter = painterResource(R.drawable.game_gugu_happy),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(96.dp),
        )
        Column(
            Modifier.semantics(mergeDescendants = true) {},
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
                leadText + stringResource(R.string.want_to_play_more_let_s_open_it_with_a),
                style = suite(FontWeight.Bold, 15),
                color = world.text2,
                textAlign = TextAlign.Center,
            )
            if (missionNote.isNotEmpty()) {
                PhraseText(
                    missionNote,
                    style = suite(FontWeight.ExtraBold, 14),
                    color = world.ok,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (xpEarned != null) {
            // 숫자와 XP 단위는 번역하지 않는다(iOS Text(verbatim:) 과 같음)
            Text(
                "+$xpEarned XP",
                style = suite(FontWeight.Black, 14),
                color = world.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(world.lav)
                    .border(2.dp, world.line, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        WorldPrimaryButton(
            label = stringResource(R.string.call_a_grown_up),
            onClick = onCallGuardian,
            icon = { GuardianKeyArt() },
        )
        WorldSecondaryButton(
            label = stringResource(R.string.exit),
            onClick = onExit,
        )
    }
}
