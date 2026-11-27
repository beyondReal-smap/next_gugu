package site.smap.gugudan.features.games.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import site.smap.gugudan.R
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Strings
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.store.PlayRoundRecord
import kotlin.math.max

// 판이 끝난 뒤 결과 창 (Unity 시험판 ResultPanel.cs 이식, iOS GameResultPanel.swift 대응): 젤리 카드 — 메모·오늘의 미션 한 줄 / 주 점수 /
// 보조 점수·받은 별(좌우 두 칸)·받은 XP·모은 별 / 다시 볼 식 하나 / [다시 하기](0.6초 뒤 활성 — 화면을 끌던 손가락이 바로 누르지 않게) /
// 카드 밖 아래 작은 [나가기].

data class GameResultContent(
    /** 예: "새 기록!", "최고 기록 23" (없으면 빈 문자열) */
    val note: String,
    /** 오늘의 미션 한 줄 — "미션 완료! 계단 15칸 오르기" 등 (MissionText.resultNote, 없으면 빈 문자열) */
    val missionNote: String,
    /** 예: "오른 계단" */
    val mainLabel: String,
    val mainValue: Int,
    /** 예: "보물", "최고 연속" */
    val subLabel: String,
    val subValue: Int,
    /** 다시 볼 식(없으면 null) */
    val miss: Problem?,
    /** 그 아래 아이가 낸 답 한 줄 — 완성된 문구(A "고른 답 7", B "고른 카드 2 × 6 = 12"), 없으면 null */
    val missGiven: String?,
    /** 이번 판에 받은 별 */
    val stars: Int,
    /** 받은 별을 넣은 뒤 모은 별 */
    val starTotal: Int,
    /** 학습 기록으로 받은 XP — 답이 없어 기록하지 않은 판은 null(줄을 그리지 않음) */
    val xpEarned: Int?,
) {
    companion object {
        /** 결과 메모: 새 기록이면 "새 기록!", 지난 기록이 있으면 "최고 기록 N" */
        fun note(record: PlayRoundRecord, strings: Strings): String = when {
            record.isRecord -> strings.get(R.string.new_best)
            record.previousBest > 0 -> strings.get(R.string.game_result_best, record.previousBest)
            else -> ""
        }
    }
}

object GameResultLayout {
    /** 결과 창이 뜬 뒤 [다시 하기]가 눌리기까지(초) */
    const val ARM_DELAY_SEC = 0.6
}

/** restartArmed = [다시 하기]를 누를 수 있는지(결과가 뜬 뒤 0.6초) */
@Composable
fun GameResultPanel(
    viewport: GameViewport,
    content: GameResultContent,
    restartArmed: Boolean,
    onRestart: () -> Unit,
    onExit: () -> Unit,
) {
    val images = LocalGameImages.current
    val measurer = rememberGameTextMeasurer()
    val density = LocalDensity.current
    val u = viewport.unit
    val starsEarned = stringResource(R.string.coins_earned)
    val starTotal = stringResource(R.string.total_coins, content.starTotal)
    val review = stringResource(R.string.game_result_review)
    val missText = content.miss?.let { "${it.a} × ${it.b} = ${it.a * it.b}" }
    val picked = content.missGiven
    val noMiss = stringResource(R.string.game_result_no_miss)
    val playAgain = stringResource(R.string.game_play_again)
    val exit = stringResource(R.string.exit)
    // 숫자와 XP 단위는 번역하지 않는다(iOS 결과 창 "+N XP" 와 같음)
    val xpText = content.xpEarned?.let { "+$it XP" }
    val summary = listOfNotNull(
        content.note.ifEmpty { null }, content.missionNote.ifEmpty { null }, "${content.mainLabel} ${content.mainValue}", "${content.subLabel} ${content.subValue}",
        "$starsEarned +${content.stars}", starTotal, xpText, review, missText ?: noMiss, picked,
    ).joinToString(". ")

    val cardW = 920f * u
    val fullMaxW = 820f * u
    val colMaxW = 400f * u
    val btnW = 760f * u

    // 모든 글자를 축소 없이 낱말 단위로 미리 잰다 — 줄이 늘면 카드 높이를 키워 아래 요소를 민다
    val noteLayout = measureGameTextBlock(measurer, content.note, 48f * u, GamePalette.gold, density, maxWidth = fullMaxW)
    val missionLayout = if (content.missionNote.isNotEmpty()) {
        measureGameTextBlock(measurer, content.missionNote, 40f * u, GamePalette.correct, density, maxWidth = fullMaxW)
    } else null
    val mainLabelLayout = measureGameTextBlock(measurer, content.mainLabel, 56f * u, GamePalette.textDim, density, maxWidth = fullMaxW)
    val mainValueLayout = measureGameTextBlock(measurer, "${content.mainValue}", 190f * u, GamePalette.text, density)
    val subLabelLayout = measureGameTextBlock(measurer, content.subLabel, 48f * u, GamePalette.textDim, density, maxWidth = colMaxW)
    val starsEarnedLayout = measureGameTextBlock(measurer, starsEarned, 48f * u, GamePalette.textDim, density, maxWidth = colMaxW)
    val subValueLayout = measureGameTextBlock(measurer, "${content.subValue}", 96f * u, GamePalette.gold, density)
    // 오른쪽 칸 코인(+N): 아이콘(88u) + 간격(10u) + "+N"(96u 고정) 묶음을 오른쪽 칸 가운데에 둔다(+9999 까지 여유)
    val starsPlusLayout = measureGameTextBlock(measurer, "+${content.stars}", 96f * u, GamePalette.gold, density)
    val starTotalLayout = measureGameTextBlock(measurer, starTotal, 38f * u, GamePalette.textDim, density, maxWidth = colMaxW)
    val xpLayout = xpText?.let { measureGameTextBlock(measurer, it, 38f * u, GamePalette.textDim, density, maxWidth = colMaxW) }
    val reviewLayout = measureGameTextBlock(measurer, review, 44f * u, GamePalette.textDim, density, maxWidth = fullMaxW)
    val missLayout = missText?.let { measureGameTextBlock(measurer, it, 92f * u, GamePalette.correct, density) }
    val pickedLayout = if (missText != null && picked != null) {
        measureGameTextBlock(measurer, picked, 44f * u, GamePalette.wrong, density, maxWidth = fullMaxW)
    } else null
    val noMissLayout = if (missText == null) {
        measureGameTextBlock(measurer, noMiss, 92f * u, GamePalette.correct, density, maxWidth = fullMaxW)
    } else null

    val againH = jellyButtonHeight(measurer, playAgain, btnW, 200f * u, 84f * u, 0.9f, u, density)
    val exitLayout = measureGameTextBlock(measurer, exit, 46f * u, GamePalette.text, density, maxWidth = 420f * u)
    val exitW = max(420f * u, exitLayout.width + 80f * u)
    val exitH = max(110f * u, exitLayout.height + 44f * u)

    val fitsOriginal = noteLayout.lineCount <= 1 &&
        (missionLayout == null || missionLayout.lineCount <= 1) &&
        mainLabelLayout.lineCount <= 1 &&
        subLabelLayout.lineCount <= 1 &&
        starsEarnedLayout.lineCount <= 1 &&
        starTotalLayout.lineCount <= 1 &&
        (xpLayout == null || xpLayout.lineCount <= 1) &&
        reviewLayout.lineCount <= 1 &&
        (pickedLayout == null || pickedLayout.lineCount <= 1) &&
        (noMissLayout == null || noMissLayout.lineCount <= 1) &&
        againH <= 200f * u + 1f

    val cardH: Float
    val noteY: Float
    val missionY: Float
    val mainLabelY: Float
    val mainValueY: Float
    val colHeaderY: Float
    val colValueY: Float
    val colFooterY: Float
    val dividerY: Float
    val reviewY: Float
    val missOrNoMissY: Float
    val pickedY: Float
    val againYFromTop: Float
    val cardCenter: Offset
    val exitCenter: Offset

    if (fitsOriginal) {
        cardH = 1260f * u
        val cy = cardH / 2f
        if (missionLayout == null) {
            noteY = cy - 545f * u
            missionY = 0f
            mainLabelY = cy - 450f * u
        } else {
            noteY = cy - 570f * u
            missionY = cy - 512f * u
            mainLabelY = cy - 445f * u
        }
        mainValueY = cy - 310f * u
        colHeaderY = cy - 175f * u
        colValueY = cy - 80f * u
        colFooterY = cy - 5f * u
        dividerY = cy + 50f * u
        reviewY = cy + 120f * u
        missOrNoMissY = cy + 215f * u
        pickedY = cy + 300f * u
        againYFromTop = cy + 455f * u
        cardCenter = viewport.screenCenter(0f, 60f)
        exitCenter = viewport.screenCenter(0f, -640f)
    } else {
        var cur = 56f * u
        if (noteLayout.lineCount > 0) {
            noteY = cur + noteLayout.height / 2f
            cur += noteLayout.height + 12f * u
        } else {
            noteY = cur
        }
        if (missionLayout != null) {
            missionY = cur + missionLayout.height / 2f
            cur += missionLayout.height + 14f * u
        } else {
            missionY = cur
        }
        mainLabelY = cur + mainLabelLayout.height / 2f
        cur += mainLabelLayout.height + 6f * u
        mainValueY = cur + mainValueLayout.height / 2f
        cur += mainValueLayout.height + 14f * u

        val colHeaderH = max(subLabelLayout.height, starsEarnedLayout.height)
        colHeaderY = cur + colHeaderH / 2f
        cur += colHeaderH + 12f * u

        val colValueH = max(max(subValueLayout.height, starsPlusLayout.height), 88f * u)
        colValueY = cur + colValueH / 2f
        cur += colValueH + 10f * u

        val colFooterH = max(starTotalLayout.height, xpLayout?.height ?: 0f)
        colFooterY = cur + colFooterH / 2f
        cur += colFooterH + 22f * u

        dividerY = cur
        cur += 28f * u

        reviewY = cur + reviewLayout.height / 2f
        cur += reviewLayout.height + 14f * u

        val centerBlockH = missLayout?.height ?: noMissLayout!!.height
        missOrNoMissY = cur + centerBlockH / 2f
        cur += centerBlockH + 12f * u

        if (pickedLayout != null) {
            pickedY = cur + pickedLayout.height / 2f
            cur += pickedLayout.height + 24f * u
        } else {
            pickedY = cur
            cur += 16f * u
        }

        againYFromTop = cur + againH / 2f
        cur += againH + 80f * u   // 아래 입술(72u)에 걸리지 않게
        cardH = max(1260f * u, cur)

        val exitGap = 24f * u
        val groupH = cardH + exitGap + exitH
        val safe = viewport.safeRect
        val groupTop = (safe.center.y - groupH / 2f).coerceIn(safe.top + 8f * u, max(safe.top + 8f * u, safe.bottom - groupH - 8f * u))
        cardCenter = Offset(viewport.size.width / 2f, groupTop + cardH / 2f)
        exitCenter = Offset(viewport.size.width / 2f, groupTop + cardH + exitGap + exitH / 2f)
    }

    val cardTop = cardCenter.y - cardH / 2f
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).blockTouches())
        Box(
            Modifier
                .placed(cardCenter, Size(cardW, cardH))
                .semantics { contentDescription = summary }
                .drawBehind {
                    drawJelly(images, Rect(Offset.Zero, size), GamePalette.card, u)
                    val cx = size.width / 2f
                    val leftColX = cx - 220f * u
                    val rightColX = cx + 220f * u

                    drawGameText(noteLayout, Offset(cx, noteY))
                    if (missionLayout != null) drawGameText(missionLayout, Offset(cx, missionY))
                    drawGameText(mainLabelLayout, Offset(cx, mainLabelY))
                    drawGameText(mainValueLayout, Offset(cx, mainValueY))

                    // 왼쪽 칸: 보조 점수 / 오른쪽 칸: 받은 코인(아이콘 + "+N")과 모은 코인
                    drawGameText(subLabelLayout, Offset(leftColX, colHeaderY))
                    drawGameText(subValueLayout, Offset(leftColX, colValueY))
                    drawGameText(starsEarnedLayout, Offset(rightColX, colHeaderY))

                    val coinSide = 88f * u
                    val coinGap = 10f * u
                    val groupW = coinSide + coinGap + starsPlusLayout.width
                    val groupLeft = rightColX - groupW / 2f
                    drawGameImageFit(
                        images[R.drawable.game_icon_coin],
                        Offset(groupLeft + coinSide / 2f, colValueY),
                        Size(coinSide, coinSide),
                    )
                    drawGameText(
                        starsPlusLayout,
                        Offset(groupLeft + coinSide + coinGap + starsPlusLayout.width / 2f, colValueY),
                    )

                    drawGameText(starTotalLayout, Offset(rightColX, colFooterY))
                    if (xpLayout != null) drawGameText(xpLayout, Offset(leftColX, colFooterY))

                    drawRect(GamePalette.wall, Offset(cx - 380f * u, dividerY - 2f * u), Size(760f * u, 4f * u))

                    drawGameText(reviewLayout, Offset(cx, reviewY))
                    if (missLayout != null) {
                        drawGameText(missLayout, Offset(cx, missOrNoMissY))
                        if (pickedLayout != null) drawGameText(pickedLayout, Offset(cx, pickedY))
                    } else if (noMissLayout != null) {
                        drawGameText(noMissLayout, Offset(cx, missOrNoMissY))
                    }
                },
        )
        JellyButton(
            playAgain, GamePalette.correct, GamePalette.background,
            fontSize = 84f, jellyScale = 0.9f, unit = u, enabled = restartArmed,
            modifier = Modifier.placed(Offset(cardCenter.x, cardTop + againYFromTop), Size(btnW, againH)),
            onClick = onRestart,
        )
        // 카드 밖 아래 작은 버튼 — 아이 손이 닿는 [다시 하기]와 떨어뜨려 둔다
        Box(
            Modifier
                .placed(exitCenter, Size(exitW, exitH))
                .semantics { contentDescription = exit }
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    Haptics.impactLight()
                    onExit()
                }
                .drawBehind {
                    // 진한 둥근 받침 — 뒤에 깔린 답 카드 위에서도 글자가 겹쳐 보이지 않게
                    val pill = CornerRadius(size.height / 2)
                    drawRoundRect(GamePalette.background.copy(alpha = 0.95f), cornerRadius = pill)
                    val line = 4 * u
                    drawRoundRect(
                        GamePalette.wall, topLeft = Offset(line / 2, line / 2), size = Size(size.width - line, size.height - line),
                        cornerRadius = CornerRadius((size.height - line) / 2), style = Stroke(line),
                    )
                    drawGameText(exitLayout, Offset(size.width / 2, size.height / 2))
                },
        )
    }
}
