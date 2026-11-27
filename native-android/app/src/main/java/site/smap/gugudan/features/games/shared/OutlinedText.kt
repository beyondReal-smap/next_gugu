package site.smap.gugudan.features.games.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.designsystem.splitJapaneseBreakChunks
import site.smap.gugudan.designsystem.suite

// 게임 캔버스 글자 (Unity TextMeshPro·iOS Text 대응) — 크기는 설계 px × GameViewport.unit = 화면 px 로 받는다.
// 기기 글꼴 배율(fontScale)과 무관하게 같은 크기로 그린다(Unity 캔버스처럼 배지·판 칸에 맞춘 크기라서).
// U13 넘침 규칙(3-0): 글자를 줄이거나 자르지 않고, maxWidth 를 넘는 번역 문구는 낱말·일본어 덩어리 경계에서 여러 줄로 감싼다.
// 호출부가 줄 수와 높이를 받아 판·단추 높이를 키울 수 있게 MeasuredGameText 를 돌려준다.
// 밝은 하늘·숲 위 글자를 또렷하게: 진한 남보라 테두리 (Unity UiFactory.AddOutline — 네 대각선으로 한 번씩 더 그림, iOS OutlinedText)

/** 캔버스 글자 측정 결과 — 줄 수와 px 크기를 함께 돌려줘 호출부가 판·단추 높이를 맞춘다 */
data class MeasuredGameText(
    val layout: TextLayoutResult,
    val lineCount: Int,
) {
    val width: Float get() = layout.size.width.toFloat()
    val height: Float get() = layout.size.height.toFloat()
}

/** 프레임마다 같은 글자를 다시 재지 않게 넉넉한 캐시(발판 숫자·배지·판 글자 ≈ 30개) */
@Composable
fun rememberGameTextMeasurer(): TextMeasurer = rememberTextMeasurer(cacheSize = 64)

/** 글꼴 배율을 1로 고정한 밀도 — sp 를 px 로 바꿀 때 기기 글꼴 크기 설정을 타지 않게 */
fun fixedGameDensity(density: Density): Density = Density(density.density, 1f)

/** 화면 px 크기의 게임 글자 모양 — 앱 언어 글꼴(SUITE·M PLUS·시스템), 기본 굵기 ExtraBold */
fun gameTextStyle(sizePx: Float, color: Color, density: Density, weight: FontWeight = FontWeight.ExtraBold): TextStyle =
    suite(weight, 1).copy(fontSize = (sizePx / density.density).sp, color = color, textAlign = TextAlign.Center)

/** DrawScope 편의 오버로드 */
fun DrawScope.gameTextStyle(sizePx: Float, color: Color, weight: FontWeight = FontWeight.ExtraBold): TextStyle =
    gameTextStyle(sizePx, color, this, weight)

private data class WrapToken(val text: String, val precededBySpace: Boolean)

/**
 * 한 문단을 줄바꿈 가능한 낱말·일본어 구두점 덩어리 토큰으로 나눈다.
 * 낱말이나 일본어 띄어쓴 덩어리(わかち書き) 안에서는 절대 끊지 않는다.
 */
private fun tokenizeForWrap(paragraph: String, language: AppLanguage): List<WrapToken> {
    val tokens = mutableListOf<WrapToken>()
    var i = 0
    var sawSpace = false
    while (i < paragraph.length) {
        if (paragraph[i].isWhitespace()) {
            sawSpace = tokens.isNotEmpty()
            i += 1
            continue
        }
        val start = i
        while (i < paragraph.length && !paragraph[i].isWhitespace()) i += 1
        val word = paragraph.substring(start, i)
        if (language == AppLanguage.JA) {
            val segments = splitJapaneseBreakChunks(word)
            segments.forEachIndexed { idx, seg ->
                tokens.add(WrapToken(seg, precededBySpace = idx == 0 && sawSpace))
            }
        } else {
            tokens.add(WrapToken(word, precededBySpace = sawSpace))
        }
        sawSpace = false
    }
    return tokens
}

/**
 * 캔버스 여러 줄 글자 줄 나눔 순수 함수 (JVM 단위 테스트 대상).
 * - 명시적 '\n' 을 그대로 존중한다.
 * - 한 줄이 maxWidth 안에 들어가면 1줄 그대로 돌려준다.
 * - 넘으면 낱말(및 일본어 구두점 경계) 단위로만 줄을 나누며, 낱말·일본어 덩어리 안에서는 끊지 않는다.
 */
internal fun wrapGameTextLines(
    text: String,
    maxWidth: Float,
    language: AppLanguage = AppLanguage.current,
    measureWidth: (String) -> Float,
): List<String> {
    if (text.isEmpty()) return emptyList()
    val paragraphs = text.split('\n')
    if (!maxWidth.isFinite()) return paragraphs
    val out = mutableListOf<String>()
    for (paragraph in paragraphs) {
        if (paragraph.isEmpty() || measureWidth(paragraph) <= maxWidth) {
            out.add(paragraph)
            continue
        }
        val tokens = tokenizeForWrap(paragraph, language)
        if (tokens.isEmpty()) {
            out.add("")
            continue
        }
        var current = tokens[0].text
        for (idx in 1 until tokens.size) {
            val tok = tokens[idx]
            val candidate = if (tok.precededBySpace) "$current ${tok.text}" else "$current${tok.text}"
            if (measureWidth(candidate) <= maxWidth) {
                current = candidate
            } else {
                out.add(current)
                current = tok.text
            }
        }
        out.add(current)
    }
    return out
}

/**
 * 캔버스 글자를 maxWidth 안에서 낱말 단위로 감싸 측정한다(축소 없음).
 * Composable 배치 단계와 DrawScope 그리기 단계 모두에서 같은 결과를 얻는다.
 */
fun measureGameTextBlock(
    measurer: TextMeasurer,
    text: String,
    sizePx: Float,
    color: Color,
    density: Density,
    maxWidth: Float = Float.POSITIVE_INFINITY,
    weight: FontWeight = FontWeight.ExtraBold,
    language: AppLanguage = AppLanguage.current,
): MeasuredGameText {
    val fixed = fixedGameDensity(density)
    val style = gameTextStyle(sizePx, color, density, weight)
    if (text.isEmpty()) {
        return MeasuredGameText(measurer.measure("", style, density = fixed), lineCount = 0)
    }
    val lines = wrapGameTextLines(text, maxWidth, language) { piece ->
        measurer.measure(piece, style, density = fixed).size.width.toFloat()
    }
    val joined = lines.joinToString("\n")
    val layout = measurer.measure(joined, style, density = fixed)
    return MeasuredGameText(layout = layout, lineCount = lines.size)
}

/** DrawScope 에서 캔버스 글자 측정 */
fun DrawScope.measureGameText(
    measurer: TextMeasurer,
    text: String,
    sizePx: Float,
    color: Color,
    maxWidth: Float = Float.POSITIVE_INFINITY,
    weight: FontWeight = FontWeight.ExtraBold,
): MeasuredGameText = measureGameTextBlock(measurer, text, sizePx, color, this, maxWidth, weight)

/** 미리 잰 캔버스 글자를 center 에 가운데 맞춰 그린다(축소 없음). pop = 통통 튀는 배율 */
fun DrawScope.drawGameText(
    measured: MeasuredGameText,
    center: Offset,
    pop: Float = 1f,
    alpha: Float = 1f,
): MeasuredGameText {
    if (measured.lineCount == 0 || alpha <= 0f) return measured
    val topLeft = Offset(center.x - measured.width / 2f, center.y - measured.height / 2f)
    if (pop == 1f) {
        drawText(measured.layout, topLeft = topLeft, alpha = alpha)
    } else {
        scale(pop, pivot = center) {
            drawText(measured.layout, topLeft = topLeft, alpha = alpha)
        }
    }
    return measured
}

/**
 * 캔버스 글자를 center 에 가운데 맞춰 그린다(축소 없음).
 * maxWidth 를 넘으면 낱말·일본어 덩어리 경계에서 여러 줄로 감싸며, 줄 수·높이를 담은 MeasuredGameText 를 돌려준다.
 */
fun DrawScope.drawGameText(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    sizePx: Float,
    color: Color,
    maxWidth: Float = Float.POSITIVE_INFINITY,
    pop: Float = 1f,
    alpha: Float = 1f,
    weight: FontWeight = FontWeight.ExtraBold,
): MeasuredGameText {
    val measured = measureGameText(measurer, text, sizePx, color, maxWidth, weight)
    return drawGameText(measured, center, pop = pop, alpha = alpha)
}

/**
 * 테두리 글자(축소 없음). maxWidth 를 넘으면 낱말 단위로 여러 줄 감싼다.
 * 투명도를 주면(깜빡이는 안내) 테두리·글자가 한 장처럼 함께 옅어지게 레이어로 묶는다 — 겹친 자리가 탁해지지 않음(iOS compositingGroup)
 */
fun DrawScope.drawOutlinedText(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    sizePx: Float,
    color: Color = GamePalette.gold,
    outline: Color = GamePalette.ink,
    outlineWidth: Float,
    alpha: Float = 1f,
    maxWidth: Float = Float.POSITIVE_INFINITY,
): MeasuredGameText {
    val innerMax = if (maxWidth.isFinite()) (maxWidth - outlineWidth * 2f).coerceAtLeast(1f) else Float.POSITIVE_INFINITY
    val fill = measureGameText(measurer, text, sizePx, color, maxWidth = innerMax)
    if (fill.lineCount == 0 || alpha <= 0f) return fill
    val edge = measureGameText(measurer, text, sizePx, outline, maxWidth = innerMax)
    val w = fill.width
    val h = fill.height
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    val draw = {
        for (i in 0 until 4) {
            val dx = if (i % 2 == 0) outlineWidth else -outlineWidth
            val dy = if (i < 2) outlineWidth else -outlineWidth
            drawText(edge.layout, topLeft = topLeft + Offset(dx, dy))
        }
        drawText(fill.layout, topLeft = topLeft)
    }
    if (alpha >= 1f) {
        draw()
        return fill
    }
    val pad = outlineWidth * 2f
    val bounds = Rect(topLeft.x - pad, topLeft.y - pad, topLeft.x + w + pad, topLeft.y + h + pad)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(bounds, Paint().apply { this.alpha = alpha })
        draw()
        canvas.restore()
    }
    return fill
}
