package site.smap.gugudan.features.guardian

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import site.smap.gugudan.R
import site.smap.gugudan.core.GuardianGate
import site.smap.gugudan.designsystem.LocalGG
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.WorldButtonPair
import site.smap.gugudan.designsystem.WorldPairAction
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.designsystem.worldTextFieldColors
import site.smap.gugudan.services.Haptics
import java.time.LocalDate

// 보호자 출생연도 확인 — 4자리를 넣어 어른인지 한 번 더 묻는다(GuardianGate.isValidBirthYear, 값은 남기지 않는다).
// 광고 알림 동의(NotificationSettingsPage ① 단계), 위험 동작(기록 초기화·계정 삭제),
// 보호자 문 카드의 TalkBack 대안이 같이 쓴다 (계획서 redesign-v1 2-3, 3-6 — iOS BirthYearGateView.swift 대응).
// 월드 스타일(U15): 아래 월드 카드(worldCard paper) + 열쇠 그림, [확인] = sun 주 단추, [취소] = paper2 보조 단추.

/** 보호자 출생연도 확인 대화상자 — 별도 Dialog 로 띄워 아래 화면 레이아웃을 흔들지 않는다 */
@Composable
fun BirthYearGateDialog(
    onCancel: () -> Unit,
    onPassed: () -> Unit,
) {
    val title = stringResource(R.string.parent_check)
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onCancel),
        ) {
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .worldCard(radius = 28.dp)
                    // 카드 안 탭이 배경 닫기로 새지 않게 막는다
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .semantics { paneTitle = title }
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                BirthYearGateContent(onCancel = onCancel, onPassed = onPassed)
            }
        }
    }
}

/** 출생연도 4자리 입력 본문 — 값은 확인에만 쓰고 통과 직후 비운다 */
@Composable
fun BirthYearGateContent(
    onCancel: () -> Unit,
    onPassed: () -> Unit,
) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val fieldLabel = stringResource(R.string.parent_s_4_digit_birth_year)

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun confirm() {
        // 입력값은 판단에만 쓰고 저장하지 않는다
        if (GuardianGate.isValidBirthYear(input, LocalDate.now().year)) {
            input = ""
            onPassed()
        } else {
            error = true
            Haptics.warning()
        }
    }

    // 보호자 = 열쇠 (보호자 머리·문 카드와 같은 그림)
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(world.paper2).border(2.dp, world.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = WorldArt.image("icon_key"),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(34.dp),
        )
    }
    PhraseText(
        stringResource(R.string.parent_check),
        style = suite(FontWeight.ExtraBold, 20),
        color = world.text,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    PhraseText(
        stringResource(R.string.enter_the_parent_s_4_digit_birth_year),
        style = suite(FontWeight.Medium, 14),
        color = world.text2,
        textAlign = TextAlign.Center,
    )
    OutlinedTextField(
        value = input,
        onValueChange = { next ->
            input = next.filter { it in '0'..'9' }.take(4)
            error = false
        },
        singleLine = true,
        placeholder = {
            Text(
                stringResource(R.string.e_g_1985),
                style = suite(FontWeight.Medium, 16),
                color = world.text3,
            )
        },
        textStyle = suite(FontWeight.Bold, 18).copy(color = world.text, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { confirm() }),
        isError = error,
        colors = worldTextFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .semantics { contentDescription = fieldLabel },
    )
    if (error) {
        PhraseText(
            stringResource(R.string.please_check_the_birth_year_again),
            style = suite(FontWeight.Bold, 13),
            color = gg.danger,
            textAlign = TextAlign.Center,
        )
    }
    // 큰 글꼴·긴 언어에서 가장 긴 낱말이 반 폭에 안 들어가면 [확인]/[취소] 위아래로 쌓는다 (iOS BirthYearGateView 대응)
    WorldButtonPair(
        leading = WorldPairAction(label = stringResource(R.string.cancel), onClick = onCancel),
        trailing = WorldPairAction(label = stringResource(R.string.ok_2), onClick = ::confirm, primary = true),
    )
}

