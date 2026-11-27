package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.Achievements
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.Problems
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// 다국어 리소스 — 세 언어 키 집합이 같아야 한국어 기기에 영어가 새지 않는다 (iOS LocalizationTests 와 같은 취지)
class LocalizationTests {

    @Test fun newLanguagesHaveCompleteResources() {
        for (folder in listOf("values-hi", "values-vi", "values-in")) {
            assertEquals(names("values"), names(folder), folder)
        }
        for (code in listOf("hi", "vi", "id")) {
            val language = AppLanguage.of(code)
            assertEquals(code, TestStrings(language).get(R.string.app_language_code))
            assertTrue(TestStrings(language).get(R.string.map).isNotBlank())
            assertTrue(TestStrings(language).get(R.string.adventure_map).isNotBlank())
        }
    }


    private fun names(folder: String): Set<String> =
        Regex("""<(?:string|plurals) name="([^"]+)"(?![^>]*translatable="false")""")
            .findAll(File("src/main/res/$folder/strings.xml").readText()).map { it.groupValues[1] }.toSet()

    @Test fun everyLanguageHasTheSameKeys() {
        val en = names("values")
        assertTrue("app_name" in en && "app_language_code" in en)
        assertEquals(en, names("values-ko"), "values-ko 키 차이")
        assertEquals(en, names("values-ja"), "values-ja 키 차이")
    }

    @Test fun resolvesAppNameAndLanguagePerLocale() {
        assertEquals("구구 어드벤처", TestStrings(AppLanguage.KO).get(R.string.app_name))
        assertEquals("Gugu Adventure", TestStrings(AppLanguage.EN).get(R.string.app_name))
        assertEquals("九九アドベンチャー", TestStrings(AppLanguage.JA).get(R.string.app_name))
        for (language in AppLanguage.entries) {
            assertEquals(language.code, TestStrings(language).get(R.string.app_language_code))
        }
    }

    @Test fun defaultResourcesAreEnglish() {
        // 기본 values/ = 영어 — fr 기기 등 미지원 언어는 영어로 보인다 (resources.properties 와 일치)
        assertTrue(File("src/main/res/resources.properties").readText().contains("unqualifiedResLocale=en-US"))
        assertEquals("en", Regex("""name="app_language_code">(\w+)<""")
            .find(File("src/main/res/values/strings.xml").readText())!!.groupValues[1])
    }

    @Test fun appLanguageCodes() {
        assertEquals(AppLanguage.JA, AppLanguage.of("ja"))
        assertFailsWith<IllegalStateException> { AppLanguage.of("fr") }
        AppLanguage.update("ja", "KR")
        assertEquals(java.util.Locale("ja", "KR"), AppLanguage.formatLocale)
        AppLanguage.update("ko", "KR")
    }

    // MARK: 용어 (재디자인 U10, 계획서 4-4) — 별은 단 실력 전용, 옷장 화폐는 코인, 아이 화면의 업적은 배지

    private val coinWord = mapOf(
        AppLanguage.KO to "코인",
        AppLanguage.EN to "coin",
        AppLanguage.JA to "コイン",
        AppLanguage.HI to "सिक्क",
        AppLanguage.VI to "xu",
        AppLanguage.ID to "koin",
    )
    private val starWord = mapOf(
        AppLanguage.KO to "별",
        AppLanguage.EN to "star",
        AppLanguage.JA to "ほし",
        AppLanguage.HI to "तार",
        AppLanguage.VI to "sao",
        AppLanguage.ID to "bintang",
    )

    /**
     * 낱말이 들어 있는지 — 베트남어는 짧은 낱말(xu·sao)이 다른 낱말 안에 섞이지 않게 글자 덩어리 단위로 본다.
     * 나머지는 글자(코드유닛) 단위로 찾는다 — 힌디어 겹자음(क्का)도 "सिक्क" 가 글자 단위로 정확히 잡힌다.
     */
    private fun mentions(text: String, word: String, language: AppLanguage): Boolean {
        val lower = text.lowercase()
        if (language == AppLanguage.VI) {
            return lower.split(Regex("[^\\p{L}]+")).any { it == word }
        }
        return word in lower
    }

    /** 게임 결과 창·옷장·일시정지 창·미션의 화폐 문구는 6개 언어 모두 코인이라 부르고 별이라 부르지 않는다(단수·복수 둘 다) */
    @Test fun currencyTextSaysCoinInEveryLanguage() {
        val pluralKeys = listOf(
            R.plurals.collect_coins_in_games,
            R.plurals.coins_collected,
            R.plurals.collect_more_coins,
            R.plurals.buy_for_coins,
            R.plurals.leaving_now_loses_coins_and_this_round_s,
        )
        for (lang in AppLanguage.entries) {
            val s = TestStrings(lang)
            val coin = coinWord.getValue(lang)
            val star = starWord.getValue(lang)
            for (count in listOf(1, 3)) {
                val texts = pluralKeys.map { s.plural(it, count, count) } + s.get(R.string.total_coins, count)
                for (text in texts) {
                    assertTrue(count.toString() in text, "$lang 수가 안 들어감: $text")
                    assertTrue(mentions(text, coin, lang), "$lang 코인이 아님: $text")
                    assertFalse(mentions(text, star, lang), "$lang 화폐를 별로 부름: $text")
                }
            }
            val earned = s.get(R.string.coins_earned)
            assertTrue(mentions(earned, coin, lang), "$lang 받은 코인: $earned")
            assertFalse(mentions(earned, star, lang), "$lang 받은 코인에 별이 남음: $earned")
        }
    }

    /** 화폐를 별이라 부르던 옛 문구와 옛 업적/2~9단 키는 어느 언어 리소스에도 남지 않는다 */
    @Test fun oldStarCurrencyTextIsGone() {
        val retired = setOf(
            "mastered_every_table_from_2_to_9",
            "mission_stars_earned",
            "game_result_star_total",
            "wardrobe_card_stars",
            "game_result_stars_earned",
            "wardrobe_need_more_stars",
            "wardrobe_buy_for_stars",
            "achievement_unlocked",
            "game_pause_lose_stars",
        )
        val folders = listOf("values", "values-ko", "values-ja", "values-hi", "values-vi", "values-in")
        for (folder in folders) {
            val keys = names(folder)
            val leftover = retired.intersect(keys)
            assertTrue(leftover.isEmpty(), "$folder 에 옛 U10 키가 남음: $leftover")
        }
    }

    /** 배지 받음 알림 — 6개 언어 모두 배지라 부르고 업적이라 부르지 않는다 */
    @Test fun badgeToastSaysBadgeInEveryLanguage() {
        val badge = mapOf(
            AppLanguage.KO to "배지",
            AppLanguage.EN to "badge",
            AppLanguage.JA to "バッジ",
            AppLanguage.HI to "बैज",
            AppLanguage.VI to "huy hiệu",
            AppLanguage.ID to "lencana",
        )
        val achievement = mapOf(
            AppLanguage.KO to "업적",
            AppLanguage.EN to "achievement",
            AppLanguage.JA to "じっせき",
            AppLanguage.HI to "उपलब्धि",
            AppLanguage.VI to "thành tích",
            AppLanguage.ID to "pencapaian",
        )
        for (lang in AppLanguage.entries) {
            val text = TestStrings(lang).get(R.string.you_got_a_badge).lowercase()
            assertTrue(badge.getValue(lang) in text, "$lang 배지가 아님: $text")
            assertFalse(achievement.getValue(lang) in text, "$lang 업적이라 부름: $text")
        }
    }

    /** 「구구단 완전정복」 설명은 판정 범위(Problems.MIN_TABLE~MAX_TABLE, 18단)를 6개 언어 모두 그대로 말한다 */
    @Test fun masterAllDescriptionNamesTheJudgedRange() {
        val def = assertNotNull(Achievements.get("master_all"))
        assertEquals(Problems.MAX_TABLE - Problems.MIN_TABLE + 1, def.target)
        assertEquals(2 to 19, Problems.MIN_TABLE to Problems.MAX_TABLE)
        for (lang in AppLanguage.entries) {
            val text = TestStrings(lang).get(def.descriptionRes)
            assertTrue(
                Problems.MIN_TABLE.toString() in text && Problems.MAX_TABLE.toString() in text,
                "$lang 완전정복 설명에 2~19 범위 없음: $text",
            )
        }
        assertEquals("2~19단 모두 마스터", TestStrings(AppLanguage.KO).get(def.descriptionRes))
    }
}
