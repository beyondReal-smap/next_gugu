import XCTest
import UIKit
import CoreText
@testable import Gugu

/// 고정 크기 글자 재기(계획서 redesign-v1 3-0, spec-u13) — 줄이지도 감지도 않는 수·식이 칸에 드는지를
/// 화면과 같은 글꼴(UIFont.board = Font.board)로 6개 언어 모두 잰다. 크기를 설계 px 로 넘기면 폭도 설계 px 다
enum CanvasText {
    /// 글 한 줄의 폭(글꼴에 없는 글자는 시스템 대체 글꼴로 — SwiftUI Text 와 같다)
    static func width(_ text: String, size: CGFloat, language: AppLanguage, monospacedDigits: Bool = false) -> CGFloat {
        var font = UIFont.board(.extrabold, size, language: language)
        if monospacedDigits {
            let feature: [UIFontDescriptor.FeatureKey: Int] = [.type: kNumberSpacingType, .selector: kMonospacedNumbersSelector]
            font = UIFont(descriptor: font.fontDescriptor.addingAttributes([.featureSettings: [feature]]), size: size)
        }
        return ceil(NSAttributedString(string: text, attributes: [.font: font]).size().width)
    }

    /// texts 중 가장 넓은 글과 그 폭
    static func widest(_ texts: [String], size: CGFloat, language: AppLanguage, monospacedDigits: Bool = false) -> (text: String, width: CGFloat) {
        texts.map { ($0, width($0, size: size, language: language, monospacedDigits: monospacedDigits)) }.max { $0.1 < $1.1 }!
    }

    /// 그 언어로 컴파일된 문구(수 인자를 넣어)
    static func localized(_ key: String, _ language: AppLanguage, _ args: CVarArg...) throws -> String {
        let path = try XCTUnwrap(Bundle.main.path(forResource: language.rawValue, ofType: "lproj"), language.rawValue)
        let bundle = try XCTUnwrap(Bundle(path: path), language.rawValue)
        let format = bundle.localizedString(forKey: key, value: "<없음>", table: nil)
        XCTAssertNotEqual(format, "<없음>", "\(language) 표에 없음: \(key)")
        return String(format: format, locale: Locale(identifier: language.rawValue), arguments: args)
    }
}

/// 결과 창·옷장 카드·세션 식의 최악값이 칸에 드는지(spec-u13 ①). 번역 낱말(이름표·단추)은 감기고 상자가 커지므로 여기서 재지 않는다
final class CanvasTextFitTests: XCTestCase {
    /// 한 판 값의 현실 상한 — 계단 오른 칸·몬스터 처치·최고 연속·받은 코인(정답 1 + 5연속마다 2 + 보물 5)은 한 판에 세 자리를 넘기 어렵다
    /// (몬스터는 60초 판, 계단은 먹구름이 계속 올라 수백 칸 전에 잡힌다). 저장 상한은 없어 네 자리 이상이면 칸이 넘을 수 있다
    static let roundMax = 999
    /// 모은 코인의 현실 상한 — 저장 상한은 없고(Int), 캡처 시드 max(GUGU_PLAY_STARS=99999)와 같은 다섯 자리
    static let totalCoinsMax = 99_999

    /// 결과 창 수·식(spec-u13 ①): 주 점수 190·보조 점수 96 은 칸 폭 안, 받은 코인 그림 + "+999" 는 오른쪽 칸 안,
    /// 다시 볼 식은 계단 문제 판에 나올 수 있는 가장 긴 식("19 × 19 = 361")까지 가운데 줄 안
    func testResultPanelNumbersFitInEveryLanguage() {
        let round = "\(Self.roundMax)"
        let misses = StairsEngine.boardProblems.map(StairsEngine.revealText)
        for language in AppLanguage.allCases {
            XCTAssertLessThanOrEqual(CanvasText.width(round, size: 190, language: language), GameResultPanel.centerWidth, "\(language)")
            XCTAssertLessThanOrEqual(CanvasText.width(round, size: 96, language: language), GameResultPanel.columnWidth, "\(language)")
            let coins = GameResultPanel.coinIcon + GameResultPanel.coinGap
                + CanvasText.width("+\(round)", size: GameResultPanel.coinFontSize, language: language)
            XCTAssertLessThanOrEqual(coins, GameResultPanel.columnWidth, "\(language) 받은 코인 +\(round)")
            let miss = CanvasText.widest(misses, size: 92, language: language)
            XCTAssertLessThanOrEqual(miss.width, GameResultPanel.centerWidth, "\(language) \(miss.text)")
        }
    }

    /// 두 자리 받은 코인은 예전 자리(그림 가운데 135)에 그대로 든다 — 기본 모습이 바뀌지 않음
    func testTwoDigitEarnedCoinsKeepTheirPlace() {
        for language in AppLanguage.allCases {
            let width = GameResultPanel.coinLead + GameResultPanel.coinIcon + GameResultPanel.coinGap
                + CanvasText.width("+99", size: GameResultPanel.coinFontSize, language: language)
            XCTAssertLessThanOrEqual(width, GameResultPanel.columnWidth, "\(language)")
        }
    }

    /// 옷장 카드: "쓰는 중"·"가짐" 은 감지 않아도 카드 글 칸(280)에 한 줄로 든다(카드 그림은 자라지 않는다),
    /// 값은 가장 비싼 장신구 값이 값 칸(140)에 든다
    func testWardrobeCardTextsFitInEveryLanguage() throws {
        let size = WardrobeCard.fontSize
        let priciest = "\(Accessory.allCases.map(\.price).max()!)"
        XCTAssertEqual(priciest, "200")
        for language in AppLanguage.allCases {
            for key in ["쓰는 중", "가짐"] {
                let text = try CanvasText.localized(key, language)
                XCTAssertLessThanOrEqual(CanvasText.width(text, size: size, language: language), WardrobeCard.ownedTextWidth,
                                         "\(language) \(text)")
            }
            XCTAssertLessThanOrEqual(CanvasText.width(priciest, size: size, language: language), WardrobeCard.priceTextWidth,
                                     "\(language)")
        }
    }

    /// 세션 식(spec-u13 ①): 가장 긴 식은 "19 × 19 = 3자리". 가장 좁은 화면(iPhone SE 375pt, 좌우 여백 20)에서 한 줄에 안 들면
    /// "=" 뒤에서 두 줄로 감싸는데, 감싼 두 줄은 6개 언어 모두 그 폭에 든다
    func testSessionLongestEquationFitsSmallestPhone() {
        let longest = SessionEquation.longest
        XCTAssertEqual(longest.lhs, "19 × 19")
        XCTAssertEqual(longest.rhs, "888")
        let width: CGFloat = 375 - 2 * 20
        for language in AppLanguage.allCases {
            let first = CanvasText.width(longest.lhs + " =", size: SessionEquation.fontSize, language: language, monospacedDigits: true)
            let second = CanvasText.width(longest.rhs, size: SessionEquation.fontSize, language: language, monospacedDigits: true)
            XCTAssertLessThanOrEqual(first, width, "\(language)")
            XCTAssertLessThanOrEqual(second, width, "\(language)")
        }
    }
}
