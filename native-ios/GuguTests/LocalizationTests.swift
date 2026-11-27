import XCTest
import UIKit
@testable import Gugu

/// 다국어 기반 — 앱 언어 결정과 언어별 폰트.
/// 스킴 기본 실행은 한국어(language: ko)이고, 다른 언어는 `xcodebuild test -testLanguage fr|en|ja` 로 돌려
/// 실제 번들 언어 선택(개발 지역 en 폴백 포함)을 확인한다.
final class LocalizationTests: XCTestCase {
    func testNewLanguagesHaveCompiledResources() throws {
        for code in ["hi", "vi", "id"] {
            XCTAssertEqual(AppLanguage.resolve([code + "-" + (code == "hi" ? "IN" : code.uppercased())]).rawValue, code)
            let path = try XCTUnwrap(Bundle.main.path(forResource: "Localizable", ofType: "strings", inDirectory: nil, forLocalization: code))
            let data = try Data(contentsOf: URL(fileURLWithPath: path))
            let strings = try XCTUnwrap(PropertyListSerialization.propertyList(from: data, format: nil) as? [String: String])
            XCTAssertNotNil(strings["지도"])
            XCTAssertNotEqual(strings["지도"], "지도")
        }
    }

    func testReadAloudIsLimitedToRecordedPackLanguages() {
        XCTAssertEqual(AppLanguage.allCases.filter(\.supportsReadAloud), [.ko, .en, .ja])
    }

    func testUnsupportedLanguageCannotStartSpeech() throws {
        guard !AppLanguage.current.supportsReadAloud else {
            throw XCTSkip("hi·vi·id 실행에서 낭독 차단을 확인합니다")
        }
        let speech = Speech.shared
        speech.speak(VoiceLines.chant(19, 19))
        XCTAssertFalse(speech.isSpeaking)
        XCTAssertNil(speech.speakingKey)
        XCTAssertNil(speech.errorMessage)
        speech.speak([VoiceLines.chant(2, 1), VoiceLines.chant(19, 19)])
        XCTAssertFalse(speech.isSpeaking)
        XCTAssertNil(speech.speakingKey)
    }

    func testResolvePicksFirstSupportedLanguage() {
        XCTAssertEqual(AppLanguage.resolve(["ko"]), .ko)
        XCTAssertEqual(AppLanguage.resolve(["ja-JP"]), .ja)
        XCTAssertEqual(AppLanguage.resolve(["en-GB"]), .en)
        XCTAssertEqual(AppLanguage.resolve(["fr", "ja"]), .ja)
    }

    func testResolveFallsBackToEnglish() {
        XCTAssertEqual(AppLanguage.resolve(["fr", "de"]), .en)
        XCTAssertEqual(AppLanguage.resolve([]), .en)
    }

    /// 실행 언어 목록의 첫 지원 언어(없으면 en)와 앱 언어가 같아야 한다 — fr 로 실행하면 en 이 나와야 한다
    func testCurrentFollowsLaunchLanguages() {
        let expected = Locale.preferredLanguages.lazy
            .compactMap { Locale(identifier: $0).language.languageCode?.identifier }
            .compactMap(AppLanguage.init(rawValue:))
            .first ?? .en
        print("[i18n] 실행 언어 \(Locale.preferredLanguages) → 번들 \(Bundle.main.preferredLocalizations) → 앱 언어 \(AppLanguage.current)")
        XCTAssertEqual(AppLanguage.current, expected, "실행 언어 \(Locale.preferredLanguages)")
    }

    func testBundleDeclaresAllLanguages() {
        XCTAssertEqual(Set(Bundle.main.localizations).intersection(["ko", "en", "ja", "hi", "vi", "id"]), ["ko", "en", "ja", "hi", "vi", "id"])
        XCTAssertEqual(Bundle.main.developmentLocalization, "en")
    }

    /// 한국어 표가 번들에 있어야 한다 — 없으면 iOS 가 개발 지역(en) 표로 넘어가 한국어 기기에 영어가 보인다
    /// (카탈로그 원문 항목이 translated 가 아니면 생기는 문제, tools/i18n/catalog.py sync 가 채운다)
    func testEveryLanguageHasCompiledStringTable() {
        for language in AppLanguage.allCases {
            XCTAssertNotNil(Bundle.main.path(forResource: "Localizable", ofType: "strings", inDirectory: nil,
                                             forLocalization: language.rawValue), language.rawValue)
        }
    }

    /// 법적 문서는 언어별 주소 — 한국어는 기존 주소(심사·Android 와 같음)를 바꾸지 않는다
    func testLegalLinksPerLanguage() {
        XCTAssertEqual(PremiumConfig.Legal.url("privacy", language: .ko), "https://gugu.aiagnt.kr/privacy")
        XCTAssertEqual(PremiumConfig.Legal.url("privacy", language: .en), "https://gugu.aiagnt.kr/en/privacy")
        XCTAssertEqual(PremiumConfig.Legal.url("terms", language: .ja), "https://gugu.aiagnt.kr/ja/terms")
    }

    func testJapaneseFontsExistOnDevice() {
        for weight in [SUITE.light, .regular, .medium, .semibold, .bold, .extrabold, .heavy] {
            XCTAssertNotNil(UIFont(name: weight.japaneseFontName, size: 17), weight.japaneseFontName)
            XCTAssertNotNil(UIFont(name: weight.rawValue, size: 17), weight.rawValue)
        }
    }

    func testFontNameFollowsAppLanguage() {
        let expected = AppLanguage.current == .ja ? "RoundedMplus1c-Bold" : "SUITE-Bold"
        XCTAssertEqual(SUITE.bold.fontName, expected)
    }

    // MARK: - 용어 (재디자인 U10, 계획서 4-4) — 별은 단 실력 전용, 옷장 화폐는 코인, 아이 화면의 업적은 배지

    private static let missing = "<없음>"

    /// 그 언어로 컴파일된 표(.strings·복수형 .stringsdict)의 문구 — 수가 있으면 넣는다. 표에 없는 키는 "<없음>"
    private func compiled(_ key: String, _ language: String, count: Int? = nil) throws -> String {
        let path = try XCTUnwrap(Bundle.main.path(forResource: language, ofType: "lproj"), language)
        let bundle = try XCTUnwrap(Bundle(path: path), language)
        let format = bundle.localizedString(forKey: key, value: Self.missing, table: nil)
        guard let count else { return format }
        return String(format: format, locale: Locale(identifier: language), count)
    }

    /// 낱말이 들어 있는지 — 베트남어는 짧은 낱말(xu·sao)이 다른 낱말 안에 섞이지 않게 띄어쓰기 단위로 본다.
    /// 나머지는 글자 단위(.literal)로 찾는다 — 힌디어 겹자음(क्का)은 한 글자 묶음이라 String.contains 로는 "सिक्क" 가 안 잡힌다
    private func mentions(_ text: String, _ word: String, _ language: String) -> Bool {
        let lower = text.lowercased()
        guard language == "vi" else { return lower.range(of: word, options: .literal) != nil }
        return lower.components(separatedBy: CharacterSet.letters.inverted).contains(word)
    }

    private let languages = ["ko", "en", "ja", "hi", "vi", "id"]
    private let coinWord = ["ko": "코인", "en": "coin", "ja": "コイン", "hi": "सिक्क", "vi": "xu", "id": "koin"]
    private let starWord = ["ko": "별", "en": "star", "ja": "ほし", "hi": "तार", "vi": "sao", "id": "bintang"]

    /// 게임 결과 창·옷장·일시정지 창·미션의 화폐 문구는 6개 언어 모두 코인이라 부르고 별이라 부르지 않는다(단수·복수 둘 다)
    func testCurrencyTextSaysCoinInEveryLanguage() throws {
        let counted = ["게임에서 코인 %lld개 모으기", "모은 코인 %lld", "모은 코인 %lld개",
                       "코인 %lld개 더 모아요", "코인 %lld개로 사기", "지금 나가면 이번 판 코인 %lld개와\n기록이 사라져요"]
        for language in languages {
            for key in counted {
                for count in [1, 3] {
                    let text = try compiled(key, language, count: count)
                    XCTAssertNotEqual(text, Self.missing, "\(language) 표에 없음: \(key)")
                    XCTAssertTrue(text.contains("\(count)"), "\(language) 수가 안 들어감: \(text)")
                    XCTAssertTrue(mentions(text, coinWord[language]!, language), "\(language) 코인이 아님: \(text)")
                    XCTAssertFalse(mentions(text, starWord[language]!, language), "\(language) 화폐를 별로 부름: \(text)")
                }
            }
            let earned = try compiled("받은 코인", language)
            XCTAssertTrue(mentions(earned, coinWord[language]!, language), "\(language) 받은 코인: \(earned)")
            XCTAssertFalse(mentions(earned, starWord[language]!, language), "\(language) 받은 코인: \(earned)")
        }
    }

    /// 화폐를 별이라 부르던 옛 문구는 어느 언어 표에도 없다 — 남아 있으면 어딘가에서 아직 그 문구를 쓴다는 뜻
    func testOldStarCurrencyTextIsGone() throws {
        let old = ["게임에서 별 %lld개 모으기", "모은 별 %lld", "모은 별 %lld개", "받은 별", "별 %lld개 더 모아요",
                   "별 %lld개로 사기", "지금 나가면 이번 판 별 %lld개와\n기록이 사라져요", "업적 달성", "2~9단 모두 마스터"]
        for language in languages {
            for key in old {
                XCTAssertEqual(try compiled(key, language), Self.missing, "\(language) 옛 문구가 남음: \(key)")
            }
        }
    }

    /// 배지 받음 알림 — 6개 언어 모두 배지라 부르고 업적이라 부르지 않는다
    func testBadgeToastSaysBadgeInEveryLanguage() throws {
        let badge = ["ko": "배지", "en": "badge", "ja": "バッジ", "hi": "बैज", "vi": "huy hiệu", "id": "lencana"]
        let achievement = ["ko": "업적", "en": "achievement", "ja": "じっせき", "hi": "उपलब्धि", "vi": "thành tích", "id": "pencapaian"]
        for language in languages {
            let text = try compiled("배지를 받았어요", language)
            XCTAssertTrue(text.lowercased().range(of: badge[language]!, options: .literal) != nil, "\(language) 배지가 아님: \(text)")
            XCTAssertNil(text.lowercased().range(of: achievement[language]!, options: .literal), "\(language) 업적이라 부름: \(text)")
        }
    }

    /// 「구구단 완전정복」 설명은 판정 범위(Problems.minTable~maxTable, 18단)를 6개 언어 모두 그대로 말한다
    func testMasterAllDescriptionNamesTheJudgedRange() throws {
        let def = try XCTUnwrap(Achievements.get("master_all"))
        XCTAssertEqual(def.target, Problems.maxTable - Problems.minTable + 1)
        XCTAssertEqual([Problems.minTable, Problems.maxTable], [2, 19])
        for language in languages {
            let text = try compiled("2~19단 모두 마스터", language)
            XCTAssertNotEqual(text, Self.missing, language)
            XCTAssertTrue(text.contains("\(Problems.minTable)") && text.contains("\(Problems.maxTable)"), "\(language): \(text)")
        }
        if AppLanguage.current == .ko {
            XCTAssertEqual(def.description, "2~19단 모두 마스터")
        }
    }
}

/// 글 줄바꿈 규칙(LineBreakRule, spec-u11a-plus A1) — 일본어는 띄어 쓴 덩어리 안에서 줄을 바꾸지 않는다.
/// 실제 글 배치 엔진(CoreText)으로 여러 폭에서 줄을 나눠 보고, 줄이 바뀐 자리가 모두 공백 뒤인지 본다
final class LineBreakRuleTests: XCTestCase {
    private let font = UIFont.systemFont(ofSize: 17, weight: .heavy)

    /// 폭 width 에서 줄이 바뀌는 자리(그 줄 끝 바로 앞 글자)들 — UTF-16 위치
    private func breaks(_ text: String, width: CGFloat) -> [Int] {
        let attributed = NSAttributedString(string: text, attributes: [.font: font])
        let typesetter = CTTypesetterCreateWithAttributedString(attributed)
        var start = 0, result: [Int] = []
        while start < attributed.length {
            let count = CTTypesetterSuggestLineBreak(typesetter, start, Double(width))
            start += count
            if start < attributed.length { result.append(start - 1) }
        }
        return result
    }

    private func width(_ text: String) -> CGFloat {
        ceil(NSAttributedString(string: text, attributes: [.font: font]).size().width)
    }

    /// 보호자 문 닫기 단추(Android 에서 "子どもの 画面に も/どる" 로 끊긴 글)와 아이용 일본어 문구들
    func testJapaneseBreaksOnlyAtSpaces() {
        let samples = ["子どもの 画面に もどる", "おうちの人と いっしょに ひらこう", "下の ボタンを 3びょう ながおし してください。",
                       "おしています…"]
        for sample in samples {
            let shown = LineBreakRule.display(sample, language: .ja)
            let utf16 = Array(shown.utf16)
            let widest = LineBreakRule.chunks(sample, language: .ja).map { width(LineBreakRule.display($0, language: .ja)) }.max() ?? 0
            for w in stride(from: widest, through: width(shown), by: 4) {
                for at in breaks(shown, width: w) {
                    let c = Character(UnicodeScalar(utf16[at])!)
                    XCTAssertTrue(c.isWhitespace, "\(sample) 폭 \(w): 덩어리 안에서 끊김(\(at))")
                }
            }
            XCTAssertEqual(shown.replacingOccurrences(of: String(LineBreakRule.joiner), with: ""), sample, "보이는 글자는 그대로")
        }
        // 규칙 없이는 시스템이 덩어리 안에서 끊는다 — 이 시험이 실제로 무언가를 막는지 확인
        let raw = "子どもの 画面に もどる"
        let midChunk = stride(from: width("もどる"), through: width(raw), by: 4).contains { w in
            breaks(raw, width: w).contains { !Character(UnicodeScalar(Array(raw.utf16)[$0])!).isWhitespace }
        }
        XCTAssertTrue(midChunk)
    }

    /// 한국어는 어절 안에서 끊지 않는다 — 시스템은 숫자와 한글 사이에서 끊어 "카드 2/장을" 이 됐다(구구 몬스터 시작 창 AX5)
    func testKoreanBreaksOnlyAtSpaces() {
        let samples = ["곱해서 몬스터 숫자가 되는 카드 2장을 골라 몬스터를 물리쳐요!", "19단 · 3번째 계단", "무료 체험 · 10문제"]
        for sample in samples {
            let shown = LineBreakRule.display(sample, language: .ko)
            let utf16 = Array(shown.utf16)
            let widest = LineBreakRule.chunks(sample, language: .ko).map { width(LineBreakRule.display($0, language: .ko)) }.max() ?? 0
            for w in stride(from: widest, through: width(shown), by: 3) {
                for at in breaks(shown, width: w) {
                    XCTAssertTrue(Character(UnicodeScalar(utf16[at])!).isWhitespace, "\(sample) 폭 \(w): 어절 안에서 끊김(\(at))")
                }
            }
            XCTAssertEqual(shown.replacingOccurrences(of: String(LineBreakRule.joiner), with: ""), sample, "보이는 글자는 그대로")
        }
        // 규칙 없이는 시스템이 "2장을" 안에서 끊는다 — 이 시험이 실제로 무언가를 막는지 확인
        let raw = "카드 2장을"
        let midWord = stride(from: width("2장을"), through: width(raw), by: 2).contains { w in
            breaks(raw, width: w).contains { !Character(UnicodeScalar(Array(raw.utf16)[$0])!).isWhitespace }
        }
        XCTAssertTrue(midWord)
    }

    /// 상자보다 넓은 덩어리(띄어 쓰지 않은 보호자용 문장) — 다음 줄에서 시작하고 그 안은 시스템 금칙대로 끊긴다.
    /// 모두 이어 두면 아무 글자에서나 끊겨 "、" 가 줄 머리에 왔다(결제 화면 ja AX5 "一度の購入で / 、ずっと使え / る")
    func testWideJapaneseChunkStartsNewLineAndKeepsKinsoku() {
        let sample = "中で 一度の購入で、ずっと使える もう一ど"
        let shown = LineBreakRule.display(sample, language: .ja, wide: [1])
        let lines = shown.components(separatedBy: "\n")
        XCTAssertEqual(lines.count, 2, "넓은 덩어리 앞 공백이 줄바꿈이 된다")
        XCTAssertEqual(lines[0], LineBreakRule.display("中で", language: .ja))
        XCTAssertFalse(lines[1].hasPrefix(" "))
        XCTAssertEqual(shown.replacingOccurrences(of: String(LineBreakRule.joiner), with: "").replacingOccurrences(of: "\n", with: " "),
                       sample, "보이는 글자는 그대로")
        // 넓은 덩어리 안 — 어느 폭에서도 줄 머리에 "、" 가 오지 않는다. 뒤 덩어리("もう一ど")는 여전히 이어져 있다
        let utf16 = Array(lines[1].utf16)
        let space = utf16.firstIndex(of: 0x20)!
        for w in stride(from: width("一度の購"), through: width(lines[1]), by: 3) {
            for at in breaks(lines[1], width: w) {
                XCTAssertNotEqual(Character(UnicodeScalar(utf16[at + 1])!), "、", "폭 \(w): 줄 머리 금칙")
                if at >= space {
                    XCTAssertTrue(Character(UnicodeScalar(utf16[at])!).isWhitespace, "폭 \(w): 뒤 덩어리 안에서 끊김")
                }
            }
        }
        // 이미 줄바꿈으로 나뉜 앞에서는 줄을 더 넣지 않는다
        XCTAssertEqual(LineBreakRule.display("あ\nいう", language: .ja, wide: [1]), "あ\nいう")
        XCTAssertEqual(LineBreakRule.display("あい", language: .ja, wide: [0]), "あい", "맨 앞 덩어리는 그대로")
    }

    /// 감을 수 있는 가장 좁은 폭의 단위 — 일본어·한국어는 띄어 쓴 덩어리, 다른 언어는 낱말(띄어쓰기 없이 이어진 조각은 낱말마다)
    func testChunks() {
        XCTAssertEqual(LineBreakRule.chunks("子どもの 画面に もどる", language: .ja), ["子どもの", "画面に", "もどる"])
        XCTAssertEqual(LineBreakRule.chunks("7のだん、いってみる？", language: .ja), ["7のだん、いってみる？"])
        XCTAssertEqual(LineBreakRule.chunks("꾹 누르기", language: .ko), ["꾹", "누르기"])
        XCTAssertEqual(LineBreakRule.chunks("카드 2장을", language: .ko), ["카드", "2장을"], "한국어는 어절 그대로")
        XCTAssertEqual(LineBreakRule.chunks("Mua Vé trọn đời", language: .vi), ["Mua", "Vé", "trọn", "đời"])
        XCTAssertEqual(LineBreakRule.display("Mua Vé", language: .vi), "Mua Vé", "일본어·한국어가 아니면 글을 바꾸지 않는다")
    }

    /// 가격처럼 한 덩어리여야 하는 값 — 어느 폭에서도 가운데서 끊기지 않는다("$2./99" 막기)
    func testUnbreakableRunsKeepPriceTogether() {
        for price in ["$2.99", "79.000\u{00A0}₫", "¥500"] {
            let shown = LineBreakRule.unbreakableRuns(price)
            XCTAssertEqual(breaks(shown, width: width(shown) + 1), [])
            XCTAssertEqual(breaks("· " + shown, width: width("· " + shown) - 2).count, 1, "앞 공백에서만 줄이 바뀐다")
        }
    }
}

