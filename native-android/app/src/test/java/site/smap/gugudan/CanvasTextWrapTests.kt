package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.Problem
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.Statement
import site.smap.gugudan.features.games.shared.wrapGameTextLines
import site.smap.gugudan.features.session.SESSION_EQUATION_FONT_SIZE
import site.smap.gugudan.features.session.sessionEquationParts
import site.smap.gugudan.features.session.sessionWorstEquation
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * U13 캔버스 여러 줄 감싸기(wrapGameTextLines) 및 세션 최장 식(sessionWorstEquation) 순수 단위 테스트.
 * 글자를 줄이지 않고 낱말·일본어 덩어리 경계에서만 줄을 나누는지, 전 모드 최장 식이 360dp 1줄 / 좁은 폭 '=' 뒤 2줄 규칙을 지키는지 검증한다.
 */
class CanvasTextWrapTests {

    /** 고정폭 근사(글자당 10f)로 줄바꿈 경계만 순수하게 검증 */
    private val charWidth: (String) -> Float = { it.length * 10f }

    @Test fun singleLineStaysSingleLine() {
        val lines = wrapGameTextLines("다시 하기", maxWidth = 100f, language = AppLanguage.KO, measureWidth = charWidth)
        assertEquals(listOf("다시 하기"), lines)
    }

    @Test fun wrapsAtWordBoundaryWithoutBreakingInsideWord() {
        val text = "Chọn một món phụ kiện nhé"
        val lines = wrapGameTextLines(text, maxWidth = 130f, language = AppLanguage.VI, measureWidth = charWidth)
        assertEquals(listOf("Chọn một món", "phụ kiện nhé"), lines)
        // 모든 낱말이 온전히 보존된다(낱말 중간 끊김 없음)
        assertEquals(text.split(" "), lines.flatMap { it.split(" ") })
    }

    @Test fun oversizedSingleWordIsNotSplitMidWord() {
        val longWord = "Tertangkap!"
        val lines = wrapGameTextLines(longWord, maxWidth = 60f, language = AppLanguage.ID, measureWidth = charWidth)
        assertEquals(listOf("Tertangkap!"), lines)
    }

    @Test fun japaneseWrapsOnlyAtSpaceOrPunctuationBoundary() {
        // わかち書き 공백 경계
        val btn = "コインを あと 200こ あつめよう"
        val btnLines = wrapGameTextLines(btn, maxWidth = 110f, language = AppLanguage.JA, measureWidth = charWidth)
        assertEquals(listOf("コインを あと", "200こ あつめよう"), btnLines)
        // 일본어 덩어리 안에서는 절대 끊지 않는다
        assertTrue(btnLines.all { line ->
            !line.endsWith("コイ") && !line.endsWith("200") && !line.startsWith("こ")
        })

        // 구두점('！') 뒤 경계 — 문장 앞뒤에 공백이 없어도 '！' 뒤에서만 나눈다
        val mission = "きょうの ミッション クリア！ホームで たからばこを あけてね"
        val missionLines = wrapGameTextLines(mission, maxWidth = 160f, language = AppLanguage.JA, measureWidth = charWidth)
        assertEquals(listOf("きょうの ミッション クリア！", "ホームで たからばこを あけてね"), missionLines)
    }

    @Test fun preservesExplicitNewlinesAndWrapsLongParagraphs() {
        val text = "지금 나가면 이번 판 코인 12개와\n기록이 사라져요"
        val lines = wrapGameTextLines(text, maxWidth = 130f, language = AppLanguage.KO, measureWidth = charWidth)
        assertEquals(listOf("지금 나가면 이번 판", "코인 12개와", "기록이 사라져요"), lines)
    }

    @Test fun emptyStringReturnsEmptyList() {
        assertEquals(emptyList(), wrapGameTextLines("", maxWidth = 100f, language = AppLanguage.KO, measureWidth = charWidth))
    }

    // MARK: 세션 최장 식 (전 모드: 빈칸·OX·19단 포함)

    @Test fun sessionWorstEquationCoversAllModesAndWrapsAfterEquals() {
        assertEquals(46, SESSION_EQUATION_FONT_SIZE)
        for (mode in GameMode.entries) {
            val worst = sessionWorstEquation(mode)
            assertTrue(worst.left.endsWith("="), "$mode 좌변이 '=' 로 끝나야 함: ${worst.left}")
            assertEquals("${worst.left}\n${worst.right}", worst.twoLines)
            assertFalse(worst.singleLine.contains("\n"))
            if (mode == GameMode.TRUEFALSE) {
                assertEquals("19 × 19 = 380", worst.singleLine)
                assertEquals("19 × 19 =\n380", worst.twoLines)
            } else {
                assertEquals("19 × 19 = 361", worst.singleLine)
                assertEquals("19 × 19 =\n361", worst.twoLines)
            }
        }

        // 2~19단 × 1~19 모든 문제·오답·빈칸·OX 식이 최장 길이를 넘지 않는다
        for (a in Problems.MIN_TABLE..Problems.MAX_TABLE) {
            for (b in 1..Problems.SUPPORTED_MAX_B) {
                val p = Problem(a, b)
                val normal = sessionEquationParts(p, GameMode.PRACTICE, slot = "${a * b}", showAnswer = true, statement = null)
                assertTrue(normal.singleLine.length <= sessionWorstEquation(GameMode.PRACTICE).singleLine.length)

                val missing = sessionEquationParts(p, GameMode.MISSING, slot = "$b", showAnswer = true, statement = null)
                assertTrue(missing.singleLine.length <= sessionWorstEquation(GameMode.MISSING).singleLine.length)

                for (shown in Problems.statementCandidates(p)) {
                    val ox = sessionEquationParts(p, GameMode.TRUEFALSE, slot = "", showAnswer = false, statement = Statement(shown, shown == a * b))
                    assertTrue(ox.singleLine.length <= sessionWorstEquation(GameMode.TRUEFALSE).singleLine.length)
                }
            }
        }
    }
}
