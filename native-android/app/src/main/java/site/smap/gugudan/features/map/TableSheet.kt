package site.smap.gugudan.features.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.Hints
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.SpokenMath
import site.smap.gugudan.core.VoiceLines
import site.smap.gugudan.designsystem.HorizontalFitChoice
import site.smap.gugudan.designsystem.HorizontalViewThatFits
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.StarsView
import site.smap.gugudan.designsystem.WorldPrimaryButton
import site.smap.gugudan.designsystem.WorldRoundButton
import site.smap.gugudan.designsystem.WorldSecondaryButton
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.services.Speech
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.LocalGame
import kotlinx.coroutines.launch

// 구구단 표 보기 (iOS Features/Map/TableSheet.swift 이식) — 연습 전에 한 단 전체를 눈과 귀로 익힌다.
// "소리로 외우기"는 전통 구구단 읽기("칠 팔은 오십육")로 한 줄씩 읽고, 읽는 줄을 강조한다.
// 섬 시트(IslandSheet) ① 배우기 "표 보고 외우기"는 섬 시트가 닫힌 뒤 따로 올라오는 시트다(U16c, 대표님 11-27 "배우기도 다른 풀기처럼").
// [뒤로]·기기 뒤로 가기는 이 시트가 내려가 닫힌 뒤 그 단 섬 시트를 다시 띄우고(U16d), 아래로 끌기·바깥 누르기는 그냥 닫힌다.
// 넘침 규칙(계획서 redesign-v1 3-0, 3-4): 곱하는 수 19·큰 글꼴·긴 언어에서도 식·읽기 줄과 단추 글을 줄이거나 자르지 않는다.
// 식과 읽기가 한 줄에 안 들어가면 읽기를 식 아래로 내리고, 단추 둘이 나란히 안 들어가면 위아래로 쌓는다.
// 월드 모양(U14): 섬 시트와 같은 paper 바탕·동그란 뒤로 단추, 비법은 크림 쪽지, 표 줄은 paper2 + line 테두리(읽는 줄은 lav),
// [소리로 외우기]는 보조 단추, [N단 연습]은 sun ▶ 주 단추.

/**
 * 표 보고 외우기 시트. 높이는 예전 섬 시트 안쪽 단계와 같다(시트 내용 최대 높이의 92%).
 * [onBack] 은 시트가 다 내려간 뒤 불린다. [onPractice] 는 지금처럼 바로 불려 시트가 닫힌 뒤 세션이 시작된다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableSheet(
    table: Int,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onPractice: () -> Unit,
) {
    val world = LocalWorld.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val maxSheetContentHeight = sheetMaxContentHeight()
    // 섬 시트가 닫힌 것처럼, 이 시트도 다 내려가 닫힌 뒤 섬 시트를 다시 띄운다
    val back: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) onBack()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = world.paper,
        // 기기 뒤로 가기를 시트 창이 닫기로 먼저 가져가지 않게 끄고, 아래 BackHandler 가 [뒤로]와 같은 길로 받는다(U16d)
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        BackHandler(onBack = back)
        Box(Modifier.fillMaxWidth().heightIn(max = maxSheetContentHeight)) {
            TableStudyContent(table = table, onBack = back, onPractice = onPractice)
        }
    }
}

@Composable
private fun TableStudyContent(table: Int, onBack: () -> Unit, onPractice: () -> Unit) {
    val world = LocalWorld.current
    val game = LocalGame.current
    val supportsReadAloud = AppLanguage.current.supportsReadAloud
    val stars = game.state.tableMastery[table]?.stars ?: 0
    val tip = Hints.tableTip(rememberStrings(), table)
    fun rowKey(b: Int) = VoiceLines.chant(table, b).key
    val chanting = Speech.isSpeaking && Speech.speakingKey?.startsWith("c-${table}x") == true
    val headerLabel = stringResource(R.string.times_table_stars, table, stars)
    val hearAction = stringResource(R.string.hear_it_action)

    DisposableEffect(Unit) { onDispose { Speech.stop() } }

    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .background(world.paper)
            .navigationBarsPadding()
            .readableWidth(560.dp),
    ) {
        // 헤더 — 왼쪽은 섬 시트로 돌아가기
        Row(
            Modifier.padding(start = 12.dp, end = 20.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorldRoundButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = stringResource(R.string.back),
                onClick = { Speech.stop(); onBack() },
            )
            Column(
                Modifier.clearAndSetSemantics { contentDescription = headerLabel },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (AppLanguage.current in listOf(AppLanguage.HI, AppLanguage.VI, AppLanguage.ID)) {
                    Text(stringResource(R.string.table, table), style = suite(FontWeight.ExtraBold, 28), color = world.text)
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$table", style = suite(FontWeight.ExtraBold, 34), color = world.text)
                        Text(
                            stringResource(R.string.times_table),
                            style = suite(FontWeight.Bold, 20),
                            color = world.text2,
                            modifier = Modifier.padding(bottom = 5.dp, start = 2.dp),
                        )
                    }
                }
                StarsView(stars, size = 16.dp)
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 비법 — 게임 시작 창 체험 쪽지와 같은 크림 쪽지(cream + line 2dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(world.cream)
                    .border(2.dp, world.line, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Lightbulb, null, tint = world.text, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PhraseText(
                        stringResource(R.string.table_trick, table, tip.title),
                        style = suite(FontWeight.ExtraBold, 14),
                        color = world.text,
                    )
                    PhraseText(tip.full, style = suite(FontWeight.Bold, 14), color = world.text2)
                }
            }

            // 표 — 한 줄을 누르면 그 줄만 다시 듣는다. 식과 읽기가 한 줄에 안 들어가면 읽기가 아래로 내려간다
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (Problems.MIN_B..Problems.maxB).forEach { b ->
                    val speaking = Speech.speakingKey == rowKey(b)
                    // 읽는 줄은 lav 판(고른 칩과 같은 색) — lav 는 낮·밤 같은 밝은 색이라 그 위 글은 고정 남색(ink)
                    val bg by animateColorAsState(if (speaking) world.lav else world.paper2, label = "row")
                    val eqColor = if (speaking) world.ink else world.text
                    val subColor = if (speaking) world.ink else world.text2
                    // 읽기 열 — 한국어 "칠 팔은 오십육", 일본어 九九 "しちは ごじゅうろく", 영어는 식과 같은 내용이라 숨긴다
                    val chant = SpokenMath.chantText(table, b)
                    val eq: @Composable () -> Unit = {
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = subColor, fontSize = 22.sp)) { append("$table × $b = ") }
                                withStyle(
                                    SpanStyle(
                                        color = eqColor,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                ) { append("${table * b}") }
                            },
                            style = suite(FontWeight.Bold, 22),
                        )
                    }
                    val chantView: (@Composable () -> Unit)? = chant?.let { text ->
                        {
                            PhraseText(
                                text,
                                style = suite(FontWeight.Bold, 13),
                                color = subColor,
                            )
                        }
                    }

                    PressableCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics {
                                contentDescription = SpokenMath.equationLabel(table, b)
                                if (supportsReadAloud) {
                                    onClick(hearAction) { Speech.speak(VoiceLines.chant(table, b)); true }
                                }
                            },
                        enabled = supportsReadAloud,
                        onClick = { Speech.speak(VoiceLines.chant(table, b)) },
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .border(2.dp, world.line, RoundedCornerShape(14.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            if (chantView == null) {
                                eq()
                            } else {
                                HorizontalViewThatFits(
                                    choices = listOf(
                                        HorizontalFitChoice(
                                            probe = {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    eq()
                                                    chantView()
                                                }
                                            },
                                            content = {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    eq()
                                                    chantView()
                                                }
                                            },
                                        ),
                                        HorizontalFitChoice(
                                            probe = {
                                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    eq()
                                                    chantView()
                                                }
                                            },
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 소리로 외우기 / 연습 — 나란히 들어가면 같은 높이로, 안 들어가면(큰 글꼴·긴 언어) 위아래로 쌓는다
        val listenText = stringResource(if (chanting) R.string.stop else R.string.listen_learn)
        val practiceText = stringResource(R.string.practice_table, table)
        val onToggleChant = {
            if (chanting) Speech.stop()
            else Speech.speak((Problems.MIN_B..Problems.maxB).map { VoiceLines.chant(table, it) })
        }
        val onStartPractice = {
            Speech.stop()
            onPractice()
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(world.paper)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            if (!supportsReadAloud) {
                WorldPrimaryButton(label = practiceText, onClick = onStartPractice, play = true)
            } else {
                val listenIcon = if (chanting) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp
                HorizontalViewThatFits(
                    choices = listOf(
                        HorizontalFitChoice(
                            probe = {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    WorldSecondaryButton(label = listenText, onClick = {}, icon = listenIcon)
                                    WorldPrimaryButton(label = practiceText, onClick = {}, play = true)
                                }
                            },
                            content = {
                                // 같은 높이 2열 — 보조 단추에 주 단추 그림자 여백(위 4·아래 5)을 줘 판 높이를 맞춘다
                                Row(
                                    Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    WorldSecondaryButton(
                                        label = listenText,
                                        onClick = onToggleChant,
                                        modifier = Modifier.weight(1f).fillMaxHeight().padding(top = 4.dp, bottom = 5.dp),
                                        icon = listenIcon,
                                        fillHeight = true,
                                    )
                                    WorldPrimaryButton(
                                        label = practiceText,
                                        onClick = onStartPractice,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        play = true,
                                        fillHeight = true,
                                    )
                                }
                            },
                        ),
                        HorizontalFitChoice(
                            probe = {
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    WorldSecondaryButton(label = listenText, onClick = onToggleChant, icon = listenIcon)
                                    WorldPrimaryButton(label = practiceText, onClick = onStartPractice, play = true)
                                }
                            },
                        ),
                    ),
                )
            }
        }
    }
}
