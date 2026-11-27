import XCTest
@testable import Gugu

/// Core 문구가 앱 언어를 따르는지 — 실행 언어별로 기대값이 다르다.
/// 스킴 기본(ko) 실행 외에 `xcodebuild test-without-building -only-testing:GuguTests/CoreLocalizationTests
/// -testLanguage en -testRegion US` / `-testLanguage ja -testRegion JP` 로 돌린다.
final class CoreLocalizationTests: XCTestCase {
    /// 현재 앱 언어에 해당하는 기대값
    private func expected(ko: String, en: String, ja: String, hi: String, vi: String, id: String) -> String {
        switch AppLanguage.current {
        case .ko: return ko
        case .en: return en
        case .ja: return ja
        case .hi: return hi
        case .vi: return vi
        case .id: return id
        }
    }

    func testModeNames() {
        // 2.7.0 모드 이름 "학습" → "차근차근" (탭 이름과 겹침 해소, 내부 id practice 유지)
        XCTAssertEqual(Modes.def(.practice).name, expected(ko: "차근차근", en: "Step by step", ja: "じっくり", hi: "कदम दर कदम", vi: "Từng bước một", id: "Langkah demi langkah"))
        XCTAssertEqual(Modes.def(.truefalse).name, expected(ko: "OX 퀴즈", en: "True or False", ja: "○×クイズ", hi: "सही या गलत", vi: "Đúng hay sai", id: "Benar atau Salah"))
    }

    func testAchievementAndLevelText() {
        let first = Achievements.get("first_correct")
        XCTAssertEqual(first?.name, expected(ko: "첫 정답", en: "First Correct", ja: "はじめての 正かい", hi: "पहला सही जवाब", vi: "Câu đúng đầu tiên", id: "Jawaban Benar Pertama"))
        XCTAssertEqual(Level.title(1), expected(ko: "구구단 입문자", en: "Times Table Beginner", ja: "九九ビギナー", hi: "पहाड़ों के नए साथी", vi: "Người mới học bảng nhân", id: "Pemula Perkalian"))
    }

    /// 2.9.0 게임 이름 — 홈·단 시트 카드와 학습 기록 모드 이름이 같은 번역을 쓴다
    func testGameNames() {
        XCTAssertEqual(Minigame.stairs.title, expected(ko: "구구 계단", en: "Gugu Stairs", ja: "九九かいだん", hi: "गुगु सीढ़ियाँ", vi: "Gugu Cầu thang", id: "Tangga Gugu"))
        XCTAssertEqual(Minigame.monster.title, expected(ko: "구구 몬스터", en: "Gugu Monsters", ja: "九九モンスター", hi: "गुगु मॉन्स्टर", vi: "Gugu Quái vật", id: "Monster Gugu"))
        XCTAssertEqual(Modes.def(.stairs).name, Minigame.stairs.title)
        XCTAssertEqual(Modes.def(.monster).name, Minigame.monster.title)
    }

    /// 힌트 제목은 번역되고, 식 부분은 언어와 무관하게 같다
    func testHintTitleTranslatesButMathStays() {
        let hint = Hints.coach(a: 9, b: 7)
        XCTAssertEqual(hint.title, expected(ko: "10단에서 한 번 빼기", en: "Times 10, take one away", ja: "10のだんから 1回分 ひく", hi: "10 गुना में से एक बार घटाएँ", vi: "Nhân 10 rồi bớt đi một lần", id: "Kalikan 10, kurangi sekali"))
        XCTAssertEqual(hint.scaffold, "70 − 7 = ?")
        XCTAssertEqual(hint.full, "9 × 7 = 70 − 7 = 63")
        XCTAssertEqual(Hints.coach(a: 4, b: 3).title, expected(ko: "2단을 두 배로", en: "Double the 2s", ja: "2のだんを 2ばいに", hi: "2 के पहाड़े को दोगुना करें", vi: "Gấp đôi bảng nhân 2", id: "Gandakan perkalian 2"))
    }

    func testWeekdayAndHourLabels() {
        // 2026-09-29 는 화요일. 영어 시각은 숫자와 AM/PM 사이에 좁은 줄바꿈 없는 공백(U+202F)을 쓴다
        XCTAssertEqual(WeeklyReport.weekdayLabel("2026-09-29"), expected(ko: "화", en: "T", ja: "火", hi: "मं", vi: "T3", id: "S"))
        XCTAssertEqual(ReminderPlanner.hourLabel(18), expected(ko: "오후 6시", en: "6\u{202F}PM", ja: "18時", hi: "शाम 6", vi: "18 giờ", id: "18"))
        XCTAssertEqual(ReminderPlanner.hourLabel(12), expected(ko: "낮 12시", en: "12\u{202F}PM", ja: "12時", hi: "दोप॰ 12", vi: "12 giờ", id: "12"))
    }

    func testPushDates() {
        let date = ISO8601DateFormatter().date(from: "2026-10-22T03:00:00Z")!
        let seoul = TimeZone(identifier: "Asia/Seoul")!
        XCTAssertEqual(PushDateText.long(date, timeZone: seoul),
                       expected(ko: "2026년 10월 22일", en: "October 22, 2026", ja: "2026年10月22日", hi: "22 अक्तूबर 2026", vi: "ngày 22 tháng 10, 2026", id: "22 Oktober 2026"))
    }

    /// 영어·힌디어의 단수/복수와 나머지 언어의 수량 문구를 확인한다
    func testEnglishPluralForms() {
        let one = String(localized: "오늘 목표까지 정답 \(1)개 남았어요.")
        let many = String(localized: "오늘 목표까지 정답 \(3)개 남았어요.")
        XCTAssertEqual(one, expected(ko: "오늘 목표까지 정답 1개 남았어요.",
                                     en: "Just 1 more correct answer to reach today's goal.",
                                     ja: "きょうの もくひょうまで あと 1もん！", hi: "आज के लक्ष्य के लिए 1 सही जवाब बाकी है।", vi: "Còn 1 câu đúng để đạt mục tiêu hôm nay.", id: "Tinggal 1 jawaban benar untuk target hari ini."))
        XCTAssertEqual(many, expected(ko: "오늘 목표까지 정답 3개 남았어요.",
                                      en: "Just 3 more correct answers to reach today's goal.",
                                      ja: "きょうの もくひょうまで あと 3もん！", hi: "आज के लक्ष्य के लिए 3 सही जवाब बाकी हैं।", vi: "Còn 3 câu đúng để đạt mục tiêu hôm nay.", id: "Tinggal 3 jawaban benar untuk target hari ini."))
    }

    func testReorderedArgumentsKeepMeaning() {
        let tip = String(localized: "\(7)씩 \(3)번 더해 봐요")
        XCTAssertEqual(tip, expected(ko: "7씩 3번 더해 봐요", en: "Try adding 7, 3 times", ja: "7を 3回 たしてみよう", hi: "7 को 3 बार जोड़कर देखें", vi: "Thử cộng 7, 3 lần nhé", id: "Coba tambahkan 7 sebanyak 3 kali"))
    }

    /// 보호자 리포트 한마디 — 단 숫자가 번역문 안 자리에 맞게 들어간다(약한 단 둘이면 첫째가 권하는 단)
    func testGuardianHeadlineSentences() {
        XCTAssertEqual(ReportHeadline.weak(first: 7, second: 8).text, expected(
            ko: "7단·8단이 약해요. 오늘은 7단 「표 보고 외우기」부터 권해요.",
            en: "Tables 7 and 8 need work. Today, start table 7 with “Look & learn”.",
            ja: "7のだんと 8のだんが にがてです。きょうは 7のだん「ひょうを 見て おぼえる」から はじめましょう。",
            hi: "7 और 8 के पहाड़े कमज़ोर हैं। आज 7 के पहाड़े से “पहाड़ा देखकर याद करें” शुरू करें।",
            vi: "Bảng nhân 7 và 8 còn yếu. Hôm nay hãy bắt đầu bảng nhân 7 với “Xem bảng và học thuộc”.",
            id: "Perkalian 7 dan 8 masih lemah. Hari ini mulai perkalian 7 dengan “Lihat tabel & hafalkan”."))
        XCTAssertEqual(ReportHeadline.keepGoing(next: 5).text, expected(
            ko: "약한 단은 없어요. 오늘은 5단을 연습해 보세요.",
            en: "No weak tables. Today, practice table 5.",
            ja: "にがてな だんは ありません。きょうは 5のだんを れんしゅうしましょう。",
            hi: "कोई पहाड़ा कमज़ोर नहीं है। आज 5 का पहाड़ा अभ्यास करें।",
            vi: "Không có bảng nhân nào còn yếu. Hôm nay hãy luyện bảng nhân 5.",
            id: "Tidak ada perkalian yang lemah. Hari ini latih perkalian 5."))
    }

    /// 한마디 나머지 3경우(기록 없음·약한 단 하나·모두 잘함) — 위와 합쳐 5경우 모두 언어마다 확인한다(계획서 6-1)
    func testGuardianHeadlineRemainingCases() {
        XCTAssertEqual(ReportHeadline.noRecord.text, expected(
            ko: "최근 2주 동안 기록이 없어요. 아이와 함께 한 판 해 보세요.",
            en: "No records in the last 2 weeks. Try a round together with your child.",
            ja: "さいきん 2週間の きろくが ありません。お子さんと いっしょに 1かい やってみましょう。",
            hi: "पिछले 2 हफ़्तों में कोई रिकॉर्ड नहीं है। बच्चे के साथ एक राउंड खेलकर देखें।",
            vi: "Chưa có kết quả trong 2 tuần gần đây. Hãy cùng bé chơi một lượt nhé.",
            id: "Belum ada catatan dalam 2 minggu terakhir. Coba main satu ronde bersama anak."))
        XCTAssertEqual(ReportHeadline.weak(first: 6, second: nil).text, expected(
            ko: "6단이 약해요. 오늘은 6단 「표 보고 외우기」부터 권해요.",
            en: "Table 6 needs work. Today, start table 6 with “Look & learn”.",
            ja: "6のだんが にがてです。きょうは 6のだん「ひょうを 見て おぼえる」から はじめましょう。",
            hi: "6 का पहाड़ा कमज़ोर है। आज 6 के पहाड़े से “पहाड़ा देखकर याद करें” शुरू करें।",
            vi: "Bảng nhân 6 còn yếu. Hôm nay hãy bắt đầu bảng nhân 6 với “Xem bảng và học thuộc”.",
            id: "Perkalian 6 masih lemah. Hari ini mulai perkalian 6 dengan “Lihat tabel & hafalkan”."))
        XCTAssertEqual(ReportHeadline.allStrong.text, expected(
            ko: "모든 단을 잘해요! 섞어서 60초 챌린지에 도전해 보세요.",
            en: "Great at every table! Try the 60-Second Challenge with mixed tables.",
            ja: "どの だんも よく できています！ミックスで 60びょうチャレンジに ちょうせんしてみましょう。",
            hi: "सभी पहाड़े बढ़िया! मिलाकर 60 सेकंड की चुनौती आज़माएँ।",
            vi: "Giỏi tất cả các bảng nhân! Hãy thử Thử thách 60 giây với bảng trộn.",
            id: "Semua perkalian sudah bagus! Coba Tantangan 60 Detik dengan campuran."))
    }

    /// 화폐 문구(재디자인 U10) — 미션 "코인 N개 모으기"와 일시정지 창이 앱 언어의 코인 낱말로 나온다
    func testCoinMissionAndPauseText() {
        XCTAssertEqual(Mission(kind: .starsEarned, target: 15).title, expected(
            ko: "게임에서 코인 15개 모으기", en: "Collect 15 coins in games", ja: "ゲームで コインを 15こ あつめよう",
            hi: "गेम में 15 सिक्के जमा करें", vi: "Thu 15 xu trong trò chơi", id: "Kumpulkan 15 koin di permainan"))
        XCTAssertEqual(PauseLayout.message(starsThisRound: 1), expected(
            ko: "지금 나가면 이번 판 코인 1개와\n기록이 사라져요", en: "Leaving now loses 1 coin\nand this round's record",
            ja: "いま やめると コイン 1こと\nきろくが きえるよ", hi: "अभी छोड़ा तो 1 सिक्का\nऔर रिकॉर्ड मिट जाएगा",
            vi: "Thoát bây giờ sẽ mất 1 xu\nvà kết quả ván này", id: "Keluar sekarang, 1 koin\ndan catatan ronde ini hilang"))
    }

    /// 테마 이름 — 낮·밤·기기 따라 (저장값 light·dark·system 은 그대로)
    func testThemeLabels() {
        XCTAssertEqual(ThemeStore.label(.light), expected(ko: "낮", en: "Day", ja: "ひる", hi: "दिन", vi: "Ngày", id: "Siang"))
        XCTAssertEqual(ThemeStore.label(.dark), expected(ko: "밤", en: "Night", ja: "よる", hi: "रात", vi: "Đêm", id: "Malam"))
        XCTAssertEqual(ThemeStore.label(.system), expected(ko: "기기 따라", en: "Match device", ja: "端末と おなじ", hi: "डिवाइस के अनुसार", vi: "Theo thiết bị", id: "Ikuti perangkat"))
    }

    /// 잠김 카드 둘째 줄 — 한국어는 모드 이름에 은/는을 붙이고(계획서 6-1), 다른 언어는 이름을 그대로 넣는다
    func testKidLockedLine() {
        XCTAssertEqual(KidLockedCard.lockedLine(.missing), expected(ko: "빈칸 추리는 잠겨 있어요.", en: "Missing Number is locked.",
                                                                    ja: "\(Modes.def(.missing).name)は ロックされて いるよ。",
                                                                    hi: "\(Modes.def(.missing).name) बंद है।",
                                                                    vi: "\(Modes.def(.missing).name) đang bị khóa.",
                                                                    id: "\(Modes.def(.missing).name) sedang terkunci."))
        if AppLanguage.current == .ko {
            XCTAssertEqual(KidLockedCard.lockedLine(.truefalse), "OX 퀴즈는 잠겨 있어요.")
            XCTAssertEqual(KidLockedCard.lockedLine(.challenge), "60초 챌린지는 잠겨 있어요.")
            XCTAssertEqual(KidLockedCard.lockedLine(.survival), "서바이벌은 잠겨 있어요.")
        }
    }
}
