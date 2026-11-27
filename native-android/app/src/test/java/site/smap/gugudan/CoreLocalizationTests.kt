package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.*
import site.smap.gugudan.core.games.Mission
import site.smap.gugudan.core.games.MissionKind
import site.smap.gugudan.core.games.MissionText
import site.smap.gugudan.core.guardian.ReportHeadline
import site.smap.gugudan.features.games.shared.PauseLayout
import site.smap.gugudan.services.GuardianDenial
import site.smap.gugudan.services.PermissionDenial
import site.smap.gugudan.services.PushApi
import site.smap.gugudan.store.ThemeStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Core 문구가 언어별로 바뀌는지 (iOS GuguTests/CoreLocalizationTests.swift 미러링).
 * iOS 는 실행 언어를 바꿔 같은 테스트를 세 번 돌리지만, Android 는 언어별 TestStrings·language 인자를 넘겨 한 번에 확인한다.
 */
class CoreLocalizationTests {
    private val ko = TestStrings(AppLanguage.KO)
    private val en = TestStrings(AppLanguage.EN)
    private val ja = TestStrings(AppLanguage.JA)
    private val hangul = Regex("[가-힣]")

    private fun all(id: Int, vararg args: Any) = Triple(ko.get(id, *args), en.get(id, *args), ja.get(id, *args))

    @Test fun modeNames() {
        // 2.7.0 모드 이름 "학습" → "차근차근" (탭 이름과 겹침 해소, 내부 id practice 유지 — iOS CoreLocalizationTests 와 같음)
        assertEquals(Triple("차근차근", "Step by step", "じっくり"), all(Modes.def(GameMode.PRACTICE).nameRes))
        assertEquals(Triple("OX 퀴즈", "True or False", "○×クイズ"), all(Modes.def(GameMode.TRUEFALSE).nameRes))
    }

    @Test fun achievementAndLevelText() {
        assertEquals(Triple("첫 정답", "First Correct", "はじめての 正かい"), all(Achievements.get("first_correct")!!.nameRes))
        assertEquals(Triple("구구단 입문자", "Times Table Beginner", "九九ビギナー"), all(Level.titleRes(1)))
    }

    /** 정적 데이터는 문자열 대신 리소스 ID 만 든다 — 모든 이름이 세 언어로 읽히고, 영어·일본어에 한국어가 새지 않는다 */
    @Test fun everyCoreNameResolvesPerLanguage() {
        val ids = buildList {
            Modes.all.values.forEach { addAll(listOf(it.nameRes, it.taglineRes, it.detailRes)) }
            Achievements.all.forEach { addAll(listOf(it.nameRes, it.descriptionRes)) }
            (1..40).forEach { add(Level.titleRes(it)) }
            Theme.entries.forEach { add(ThemeStore.labelRes(it)) }
            GuardianDenial.entries.forEach { add(it.messageRes) }
            PermissionDenial.entries.forEach { add(it.messageRes) }
        }
        for (id in ids) {
            val (k, e, j) = all(id, 2)
            assertTrue(hangul.containsMatchIn(k), "ko 에 한국어가 없음: $k")
            assertFalse(hangul.containsMatchIn(e), "en 에 한국어가 남음: $e")
            assertFalse(hangul.containsMatchIn(j), "ja 에 한국어가 남음: $j")
        }
    }

    /** 힌트 제목은 번역되고, 식 부분은 언어와 무관하게 같다 */
    @Test fun hintTitleTranslatesButMathStays() {
        for ((strings, title) in listOf(ko to "10단에서 한 번 빼기", en to "Times 10, take one away", ja to "10のだんから 1回分 ひく")) {
            val hint = Hints.coach(strings, 9, 7)
            assertEquals(title, hint.title)
            assertEquals("70 − 7 = ?", hint.scaffold)
            assertEquals("9 × 7 = 70 − 7 = 63", hint.full)
        }
        assertEquals("Double the 2s", Hints.coach(en, 4, 3).title)
        assertEquals("2のだんを 2ばいに", Hints.coach(ja, 4, 3).title)
    }

    @Test fun reorderedArgumentsKeepMeaning() {
        // 기본 전략(1~9 밖) 은 화면에 나오지 않지만 서식 순서는 같아야 한다 — 위치 지정 인자 확인
        assertEquals(Triple("7씩 3번 더해 봐요", "Try adding 7, 3 times", "7を 3回 たしてみよう"),
            all(R.string.try_adding_times, 7, 3))
    }

    @Test fun weekdayAndHourLabels() {
        // 2026-09-29 는 화요일. 영어 시각은 숫자와 AM/PM 사이에 좁은 줄바꿈 없는 공백(U+202F) — iOS 와 같다
        assertEquals("화", WeeklyReport.weekdayLabel("2026-09-29", AppLanguage.KO, Locale.KOREA))
        assertEquals("T", WeeklyReport.weekdayLabel("2026-09-29", AppLanguage.EN, Locale.US))
        assertEquals("火", WeeklyReport.weekdayLabel("2026-09-29", AppLanguage.JA, Locale.JAPAN))
        assertEquals("화요일", WeeklyReport.weekdayName("2026-09-29", Locale.KOREA))
        assertEquals("Tuesday", WeeklyReport.weekdayName("2026-09-29", Locale.US))
        assertEquals("火曜日", WeeklyReport.weekdayName("2026-09-29", Locale.JAPAN))
        assertEquals("오후 6시", ReminderPlanner.hourLabel(18, AppLanguage.KO, Locale.KOREA))
        assertEquals("6\u202FPM", ReminderPlanner.hourLabel(18, AppLanguage.EN, Locale.US))
        assertEquals("12\u202FPM", ReminderPlanner.hourLabel(12, AppLanguage.EN, Locale.US))
        assertEquals("9\u202FAM", ReminderPlanner.hourLabel(9, AppLanguage.EN, Locale("en", "KR")))
        assertEquals("18時", ReminderPlanner.hourLabel(18, AppLanguage.JA, Locale.JAPAN))
        assertEquals("12時", ReminderPlanner.hourLabel(12, AppLanguage.JA, Locale.JAPAN))
        // 24시간제 지역의 영어 — iOS 템플릿 "j" 처럼 그 지역 서식을 따른다
        assertEquals("18", ReminderPlanner.hourLabel(18, AppLanguage.EN, Locale.UK))
    }

    @Test fun pushDates() {
        val date = LocalDate.of(2026, 10, 22)
        assertEquals("2026년 10월 22일", PushCopy.longDate(date, AppLanguage.KO, Locale.KOREA))
        assertEquals("October 22, 2026", PushCopy.longDate(date, AppLanguage.EN, Locale.US))
        assertEquals("2026年10月22日", PushCopy.longDate(date, AppLanguage.JA, Locale.JAPAN))
        assertEquals("2026.10.22", PushCopy.shortDate(date, AppLanguage.KO, Locale.KOREA))
        assertEquals("Agreed on Oct 22, 2026", PushCopy.consentSubtitle(en, date, Locale.US))
        assertEquals("Gugu Adventure · October 22, 2026\nYour consent to event & offer notifications has been recorded.",
            PushCopy.grantedMessage(en, date, Locale.US))
        assertEquals("九九アドベンチャー · 2026年10月22日\nイベント・特典のお知らせの受信停止を受け付けました。",
            PushCopy.revokedMessage(ja, date, Locale.JAPAN))
    }

    /** 영어만 복수형이 갈린다 — 1개/여러 개 */
    @Test fun englishPluralForms() {
        val id = R.plurals.just_more_correct_answers_to_reach_today
        assertEquals("오늘 목표까지 정답 1개 남았어요.", ko.plural(id, 1, 1))
        assertEquals("Just 1 more correct answer to reach today's goal.", en.plural(id, 1, 1))
        assertEquals("Just 3 more correct answers to reach today's goal.", en.plural(id, 3, 3))
        assertEquals("きょうの もくひょうまで あと 3もん！", ja.plural(id, 3, 3))
    }

    /** 보호자 리포트 한마디 — 단 숫자가 번역문 안 자리에 맞게 들어간다(약한 단 둘이면 첫째가 권하는 단) */
    @Test fun guardianHeadlineSentencesPerLanguage() {
        val hi = TestStrings(AppLanguage.HI)
        val vi = TestStrings(AppLanguage.VI)
        val id = TestStrings(AppLanguage.ID)
        val weakTwo = ReportHeadline.Weak(first = 7, second = 8)
        assertEquals("7단·8단이 약해요. 오늘은 7단 「표 보고 외우기」부터 권해요.", weakTwo.text(ko))
        assertEquals("Tables 7 and 8 need work. Today, start table 7 with “Look & learn”.", weakTwo.text(en))
        assertEquals("7のだんと 8のだんが にがてです。きょうは 7のだん「ひょうを 見て おぼえる」から はじめましょう。", weakTwo.text(ja))
        assertEquals("7 और 8 के पहाड़े कमज़ोर हैं। आज 7 के पहाड़े से “पहाड़ा देखकर याद करें” शुरू करें।", weakTwo.text(hi))
        assertEquals("Bảng nhân 7 và 8 còn yếu. Hôm nay hãy bắt đầu bảng nhân 7 với “Xem bảng và học thuộc”.", weakTwo.text(vi))
        assertEquals("Perkalian 7 dan 8 masih lemah. Hari ini mulai perkalian 7 dengan “Lihat tabel & hafalkan”.", weakTwo.text(id))

        val keepGoing = ReportHeadline.KeepGoing(next = 5)
        assertEquals("약한 단은 없어요. 오늘은 5단을 연습해 보세요.", keepGoing.text(ko))
        assertEquals("No weak tables. Today, practice table 5.", keepGoing.text(en))
        assertEquals("にがてな だんは ありません。きょうは 5のだんを れんしゅうしましょう。", keepGoing.text(ja))
        assertEquals("कोई पहाड़ा कमज़ोर नहीं है। आज 5 का पहाड़ा अभ्यास करें।", keepGoing.text(hi))
        assertEquals("Không có bảng nhân nào còn yếu. Hôm nay hãy luyện bảng nhân 5.", keepGoing.text(vi))
        assertEquals("Tidak ada perkalian yang lemah. Hari ini latih perkalian 5.", keepGoing.text(id))

        // 나머지 3경우(NoRecord · Weak(1개) · AllStrong)도 ko·en·ja 문장 + 6개 언어 번역 누락·한글 누출 없음을 확인 (6-1 감사)
        assertEquals("최근 2주 동안 기록이 없어요. 아이와 함께 한 판 해 보세요.", ReportHeadline.NoRecord.text(ko))
        assertEquals("No records in the last 2 weeks. Try a round together with your child.", ReportHeadline.NoRecord.text(en))
        assertEquals("さいきん 2週間の きろくが ありません。お子さんと いっしょに 1かい やってみましょう。", ReportHeadline.NoRecord.text(ja))

        val weakOne = ReportHeadline.Weak(first = 7, second = null)
        assertEquals("7단이 약해요. 오늘은 7단 「표 보고 외우기」부터 권해요.", weakOne.text(ko))
        assertEquals("Table 7 needs work. Today, start table 7 with “Look & learn”.", weakOne.text(en))
        assertEquals("7のだんが にがてです。きょうは 7のだん「ひょうを 見て おぼえる」から はじめましょう。", weakOne.text(ja))

        assertEquals("모든 단을 잘해요! 섞어서 60초 챌린지에 도전해 보세요.", ReportHeadline.AllStrong.text(ko))
        assertEquals("Great at every table! Try the 60-Second Challenge with mixed tables.", ReportHeadline.AllStrong.text(en))
        assertEquals("どの だんも よく できています！ミックスで 60びょうチャレンジに ちょうせんしてみましょう。", ReportHeadline.AllStrong.text(ja))

        val allFive = listOf(ReportHeadline.NoRecord, weakOne, weakTwo, keepGoing, ReportHeadline.AllStrong)
        for (headline in allFive) {
            for ((lang, strings) in listOf(
                AppLanguage.EN to en, AppLanguage.JA to ja, AppLanguage.HI to hi, AppLanguage.VI to vi, AppLanguage.ID to id,
            )) {
                val text = headline.text(strings)
                assertTrue(text.isNotBlank(), "$lang $headline 비어 있음")
                assertFalse(hangul.containsMatchIn(text), "$lang $headline 한글 누출: $text")
            }
        }
    }

    /** 테마 이름 — 낮·밤·기기 따라 (저장값 light·dark·system 은 그대로) */
    @Test fun themeLabelsPerLanguage() {
        val hi = TestStrings(AppLanguage.HI)
        val vi = TestStrings(AppLanguage.VI)
        val id = TestStrings(AppLanguage.ID)
        val labels = { t: Theme -> listOf(ko, en, ja, hi, vi, id).map { it.get(ThemeStore.labelRes(t)) } }
        assertEquals(listOf("낮", "Day", "ひる", "दिन", "Ngày", "Siang"), labels(Theme.LIGHT))
        assertEquals(listOf("밤", "Night", "よる", "रात", "Đêm", "Malam"), labels(Theme.DARK))
        assertEquals(listOf("기기 따라", "Match device", "端末と おなじ", "डिवाइस के अनुसार", "Theo thiết bị", "Ikuti perangkat"), labels(Theme.SYSTEM))
    }

    @Test fun reminderMessagesPerLanguage() {
        val seoul = ZoneId.of("Asia/Seoul")
        val state = GameState(lastPlayedDate = "2026-09-21", streak = 4, dailyGoal = 20)
        val settings = ReminderSettings(enabled = true, hour = 18, askedPermission = true)
        val now = ZonedDateTime.of(2026, 9, 22, 10, 0, 0, 0, seoul)
        val first = { s: Strings -> ReminderPlanner.plan(s, state, settings, now).first() }
        assertEquals("연속 기록 이어가기", first(ko).title)
        assertEquals("4일 연속 중이에요! 오늘도 한 판 하면 5일째예요.", first(ko).body)
        assertEquals("You're on a 4-day streak! Play today to make it 5 days.", first(en).body)
        assertEquals("4日 れんぞく中！きょうも 1回 あそぶと 5日目だよ。", first(ja).body)
        // 같은 계획(시각·식별자)에 문구만 언어별
        assertEquals(ReminderPlanner.plan(ko, state, settings, now).map { it.id to it.fireAtEpochMs },
            ReminderPlanner.plan(en, state, settings, now).map { it.id to it.fireAtEpochMs })
    }

    // MARK: 푸시·결제·법무 (M6)

    /** 공지 토픽 — 한국어는 기존 이름 유지(구버전 기기와 같은 토픽), 다른 언어는 언어별 토픽 */
    @Test fun noticeTopicsPerLanguage() {
        assertEquals(setOf("notice", "notice-android"), PushTopics.noticeTopics("android", AppLanguage.KO))
        assertEquals(setOf("notice-en", "notice-en-android"), PushTopics.noticeTopics("android", AppLanguage.EN))
        assertEquals(setOf("notice-ja", "notice-ja-android"), PushTopics.noticeTopics("android", AppLanguage.JA))
        assertEquals(setOf("notice-en", "notice-en-ios"), PushTopics.noticeTopics("ios", AppLanguage.EN))
        val on = PushSettings(serviceOptIn = true, marketingOptIn = true)
        assertEquals(setOf("notice-ja", "notice-ja-android", "promo"), PushTopics.desired(on, language = AppLanguage.JA))
        // 언어를 바꾸면 기존 diff 가 이전 언어 토픽을 해제하고 새 언어 토픽을 구독한다
        val diff = PushTopics.diff(PushTopics.desired(on, language = AppLanguage.EN), PushTopics.desired(on, language = AppLanguage.KO))
        assertEquals(setOf("notice-en", "notice-en-android"), diff.subscribe)
        assertEquals(setOf("notice", "notice-android"), diff.unsubscribe)
    }

    @Test fun promoToggleShownOnlyInKoreanPlayCountry() {
        assertTrue(PromoVisibility.showsToggle("KR", marketingOn = false))
        assertFalse(PromoVisibility.showsToggle("US", marketingOn = false))
        assertFalse(PromoVisibility.showsToggle("JP", marketingOn = false))
        assertFalse(PromoVisibility.showsToggle(null, marketingOn = false))
        // 이미 켜 둔 사람에게는 끌 수 있도록 계속 보인다
        assertTrue(PromoVisibility.showsToggle("US", marketingOn = true))
        assertTrue(PromoVisibility.showsToggle(null, marketingOn = true))
    }

    /** 서버는 이 값으로 알림 언어를 고른다 — 기기 언어가 아니라 앱 언어 + 기기 지역 */
    @Test fun localeTagUsesAppLanguageAndDeviceRegion() {
        assertEquals("ko-KR", PushApi.localeTag(AppLanguage.KO, Locale.KOREA))
        assertEquals("en-FR", PushApi.localeTag(AppLanguage.EN, Locale.FRANCE))
        assertEquals("ja-JP", PushApi.localeTag(AppLanguage.JA, Locale.JAPAN))
        assertEquals("ja-KR", PushApi.localeTag(AppLanguage.JA, Locale.KOREA))
        assertEquals("en", PushApi.localeTag(AppLanguage.EN, Locale("en")))
        assertEquals("Asia/Seoul", PushApi.timeZoneId(ZoneId.of("Asia/Seoul")))
    }

    @Test fun legalUrlsPerLanguage() {
        assertEquals("https://gugu.aiagnt.kr/terms", PremiumConfig.Legal.url("terms", AppLanguage.KO))
        assertEquals("https://gugu.aiagnt.kr/en/privacy", PremiumConfig.Legal.url("privacy", AppLanguage.EN))
        assertEquals("https://gugu.aiagnt.kr/ja/delete-account", PremiumConfig.Legal.url("delete-account", AppLanguage.JA))
    }

    /** 화폐 문구(재디자인 U10) — 미션 "코인 N개 모으기"와 일시정지 창이 6개 언어의 코인 낱말로 나오고 다듬은 번역이 반영된다 */
    @Test fun coinMissionAndPauseTextPerLanguage() {
        val hi = TestStrings(AppLanguage.HI)
        val vi = TestStrings(AppLanguage.VI)
        val id = TestStrings(AppLanguage.ID)
        val mission = Mission(MissionKind.STARS_EARNED, 15)
        assertEquals("게임에서 코인 15개 모으기", MissionText.title(ko, mission))
        assertEquals("Collect 15 coins in games", MissionText.title(en, mission))
        assertEquals("ゲームで コインを 15こ あつめよう", MissionText.title(ja, mission))
        assertEquals("गेम में 15 सिक्के जमा करें", MissionText.title(hi, mission))
        assertEquals("Thu 15 xu trong trò chơi", MissionText.title(vi, mission))
        assertEquals("Kumpulkan 15 koin di permainan", MissionText.title(id, mission))

        assertEquals("지금 나가면 이번 판 코인 1개와\n기록이 사라져요", PauseLayout.message(ko, starsThisRound = 1))
        assertEquals("Leaving now loses 1 coin\nand this round's record", PauseLayout.message(en, starsThisRound = 1))
        assertEquals("いま やめると コイン 1こと\nきろくが きえるよ", PauseLayout.message(ja, starsThisRound = 1))
        assertEquals("अभी छोड़ा तो 1 सिक्का\nऔर रिकॉर्ड मिट जाएगा", PauseLayout.message(hi, starsThisRound = 1))
        assertEquals("Thoát bây giờ sẽ mất 1 xu\nvà kết quả ván này", PauseLayout.message(vi, starsThisRound = 1))
        assertEquals("Keluar sekarang, 1 koin\ndan catatan ronde ini hilang", PauseLayout.message(id, starsThisRound = 1))

        // U10 에서 다듬은 번역 확인 (en Look & learn / Clear the clouds / Here today!, ja, vi, hi)
        assertEquals("Look & learn", en.get(R.string.table_listen))
        assertEquals("Clear the clouds", en.get(R.string.chase_the_clouds))
        assertEquals("Here today!", en.get(R.string.today_here))
        assertEquals("きょうは ここ！", ja.get(R.string.today_here))
        assertEquals("Trộn bảng, ôn đều mọi bảng", vi.get(R.string.mixed_all_tables_evenly))
        assertEquals("अभिभावक को बुलाने के लिए दबाएँ", hi.get(R.string.tap_to_call_a_grown_up))
    }
}
