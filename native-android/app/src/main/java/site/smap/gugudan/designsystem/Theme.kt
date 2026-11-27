package site.smap.gugudan.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.Theme as AppTheme

// 디자인 토큰 — iOS Theme.swift / globals.css 팔레트 이식 (라이트/다크 명시 선택)
// 상태색 묶음(GG) — 보호자·아이 화면 모두 월드 토큰(WorldTheme.kt)으로 옮긴 뒤(U14·U15) 남은 것은 상태색 셋뿐이다.
// 월드에 빨강·노랑 상태 토큰을 새로 만들지 않고 여기 낮·밤 값을 그대로 쓴다(리포트 잘해요·지난주보다 늘었음 = success, 연습 중·경고 = warning, 틀림·위험 동작 = danger).
data class GGColors(
    val success: Color,
    val warning: Color,
    val danger: Color,
) {
    companion object {
        // 모드 틴트 (Tailwind 500) — 공용(축하 색종이 Confetti)
        val sky = Color(0xFF0EA5E9)
        val amber = Color(0xFFF59E0B)
        val rose = Color(0xFFF43F5E)
        val violet = Color(0xFF8B5CF6)
        val emerald = Color(0xFF10B981)
        val indigo = Color(0xFF6366F1)
    }
}

val LightColors = GGColors(
    success = Color(0xFF10B981), warning = Color(0xFFF59E0B), danger = Color(0xFFF43F5E),
)

val DarkColors = GGColors(
    success = Color(0xFF34D399), warning = Color(0xFFFBBF24), danger = Color(0xFFFB7185),
)

val LocalGG = staticCompositionLocalOf { DarkColors }

// SUITE 폰트
val Suite = FontFamily(
    Font(R.font.suite_light, FontWeight.Light),
    Font(R.font.suite_regular, FontWeight.Normal),
    Font(R.font.suite_medium, FontWeight.Medium),
    Font(R.font.suite_semibold, FontWeight.SemiBold),
    Font(R.font.suite_bold, FontWeight.Bold),
    Font(R.font.suite_extrabold, FontWeight.ExtraBold),
    Font(R.font.suite_heavy, FontWeight.Black),
)

// 일본어 폰트(M PLUS Rounded 1c, OFL 서브셋 — tools/i18n/subset_ja_font.py) — SUITE 에는 가나·한자 글리프가 없다.
// 둥근 글꼴이라 브랜드 톤에 맞고 iOS 와 같은 서브셋이다. M+ 에 SemiBold 가 없어 Bold 로 맞춘다 (Theme.swift 와 같음)
val MPlusRounded = FontFamily(
    Font(R.font.mplusrounded1c_light, FontWeight.Light),
    Font(R.font.mplusrounded1c_regular, FontWeight.Normal),
    Font(R.font.mplusrounded1c_medium, FontWeight.Medium),
    Font(R.font.mplusrounded1c_bold, FontWeight.SemiBold),
    Font(R.font.mplusrounded1c_bold, FontWeight.Bold),
    Font(R.font.mplusrounded1c_extrabold, FontWeight.ExtraBold),
    Font(R.font.mplusrounded1c_black, FontWeight.Black),
)

/** 앱 언어에 맞는 글꼴 — 화면은 언어가 바뀌면 Activity 째 다시 그려지므로 그때 다시 고른다 */
fun suite(weight: FontWeight, size: Int) = TextStyle(
    fontFamily = when (AppLanguage.current) {
        AppLanguage.JA -> MPlusRounded
        AppLanguage.HI, AppLanguage.VI, AppLanguage.ID -> FontFamily.Default
        AppLanguage.KO, AppLanguage.EN -> Suite
    },
    fontWeight = weight, fontSize = size.sp,
)

/**
 * 여러 줄 문구를 낱말(한국어 어절·일본어 문절) 단위로 줄바꿈한다 — 기본 줄바꿈은 CJK 를 글자마다 끊어
 * "몬스터/를"·"たんけんし/て" 처럼 낱말 중간에서 줄이 바뀐다. Phrase 방식을 공용으로 (CJK 에만 적용).
 * 일본어 띄어쓴 덩어리(わかち書き)는 [keepJapaneseChunks]·[PhraseText]와 함께 써서 "も/どる" 같은 오분할을 막는다.
 */
fun TextStyle.phraseBreak(): TextStyle = copy(lineBreak = LineBreak.Simple.copy(wordBreak = LineBreak.WordBreak.Phrase))

private const val WORD_JOINER = '\u2060'
private val JA_BREAK_AFTER = setOf('・', '、', '。', '！', '？', '：', '—')
private val JA_BREAK_BEFORE = setOf('（', '「', '『')
// 아이용 わかち書き 덩어리(최대 11자, 예: "アカウントさくじょは"·"60びょうチャレンジ")는 끝까지 한 덩어리로 묶고,
// 띄어쓰기가 없는 긴 어른용 일본어 절(예: 결제 안내 "お子さまの九九の力を育てる")은 WordBreak.Phrase 문절 줄바꿈에 맡긴다.
private const val JA_SPACED_CHUNK_MAX_CP = 11
private const val JA_UNSPACED_CHUNK_MAX_CP = 9

/** 공백 없는 일본어 조각을 자연스러운 구두점 경계(・、。！？：— 뒤, （「『 앞)로 나눈다 */
internal fun splitJapaneseBreakChunks(token: String): List<String> {
    if (token.isEmpty()) return emptyList()
    val chunks = mutableListOf<String>()
    val cur = StringBuilder()
    var i = 0
    while (i < token.length) {
        val cp = token.codePointAt(i)
        val count = Character.charCount(cp)
        val ch = if (count == 1) cp.toChar() else '\u0000'
        if (ch in JA_BREAK_BEFORE && cur.isNotEmpty()) {
            chunks.add(cur.toString())
            cur.setLength(0)
        }
        cur.appendCodePoint(cp)
        if (ch in JA_BREAK_AFTER) {
            chunks.add(cur.toString())
            cur.setLength(0)
        }
        i += count
    }
    if (cur.isNotEmpty()) chunks.add(cur.toString())
    return chunks
}

private fun isCombiningOrJoiner(cp: Int): Boolean {
    if (cp == WORD_JOINER.code || cp == 0x200D || cp == 0xFE0E || cp == 0xFE0F) return true
    return when (Character.getType(cp).toByte()) {
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
        else -> false
    }
}

/** 한 덩어리의 코드 포인트 사이에 Word Joiner(U+2060)를 넣어 줄바꿈이 덩어리 안에서 일어나지 않게 한다(서로게이트·이모지 보존) */
private fun joinChunkWithWordJoiner(segment: String): String {
    val out = StringBuilder(segment.length * 2)
    var i = 0
    var prevCp = -1
    while (i < segment.length) {
        val cp = segment.codePointAt(i)
        val count = Character.charCount(cp)
        if (prevCp != -1 && prevCp != 0x200D && !isCombiningOrJoiner(cp)) {
            out.append(WORD_JOINER)
        }
        out.appendCodePoint(cp)
        prevCp = cp
        i += count
    }
    return out.toString()
}

/**
 * 일본어 띄어쓴 덩어리(わかち書き) 안에서 글자 사이 줄바꿈이 일어나지 않게 보호한다(A1).
 * Compose [LineBreak.WordBreak.Phrase]는 일본어 "もどる"의 "も"를 조사 경계로 잘못 끊을 수 있으므로,
 * 일본어에서는 공백·구두점 경계 사이의 덩어리에 Word Joiner(U+2060)를 넣어 공백에서만 줄이 바뀌도록 한다.
 * 일본어 외 언어는 원문을 그대로 돌려준다.
 */
fun keepJapaneseChunks(text: String, language: AppLanguage = AppLanguage.current): String {
    if (language != AppLanguage.JA || text.length < 2) return text
    val out = StringBuilder(text.length * 2)
    val lines = text.split('\n')
    lines.forEachIndexed { lineIndex, line ->
        if (lineIndex > 0) out.append('\n')
        val hasSpace = line.trim().any { it.isWhitespace() }
        val maxProtectedCp = if (hasSpace) JA_SPACED_CHUNK_MAX_CP else JA_UNSPACED_CHUNK_MAX_CP
        var i = 0
        while (i < line.length) {
            if (line[i].isWhitespace()) {
                out.append(line[i])
                i += 1
                continue
            }
            val start = i
            while (i < line.length && !line[i].isWhitespace()) i += 1
            val token = line.substring(start, i)
            for (seg in splitJapaneseBreakChunks(token)) {
                val cpCount = seg.codePointCount(0, seg.length)
                if (cpCount in 2..maxProtectedCp) {
                    out.append(joinChunkWithWordJoiner(seg))
                } else {
                    out.append(seg)
                }
            }
        }
    }
    return out.toString()
}

/**
 * 여러 줄 문구 공용 Text — [TextStyle.phraseBreak]와 일본어 덩어리 보호([keepJapaneseChunks])를 한 곳에서 적용한다.
 * 화면마다 줄바꿈 규칙을 따로 두지 않고 이 경로로 통일한다.
 */
@Composable
fun PhraseText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    textAlign: TextAlign? = null,
) {
    Text(
        text = keepJapaneseChunks(text),
        modifier = modifier,
        color = color,
        style = style.phraseBreak(),
        textAlign = textAlign,
    )
}

/** 테마 설정을 실제 다크 여부로 — SYSTEM 은 기기 설정을 따른다 */
@Composable
fun resolvedDark(theme: AppTheme): Boolean = when (theme) {
    AppTheme.SYSTEM -> isSystemInDarkTheme()
    AppTheme.DARK -> true
    AppTheme.LIGHT -> false
}

@Composable
fun GuguTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val dark = resolvedDark(theme)
    val colors = if (dark) DarkColors else LightColors
    val world = if (dark) NightWorldColors else DayWorldColors
    CompositionLocalProvider(LocalGG provides colors, LocalWorld provides world, content = content)
}
