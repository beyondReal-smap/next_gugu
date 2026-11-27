import SwiftUI
import UIKit
import UIKit

// 디자인 토큰 — globals.css의 라이트/다크 팔레트를 동적 컬러로 이식.
// UIColor dynamic provider로 콜러스킴에 따라 자동 전환(preferredColorScheme가 구동).

private func dyn(light: (Int, Int, Int), dark: (Int, Int, Int)) -> Color {
    Color(uiColor: UIColor { trait in
        let c = trait.userInterfaceStyle == .dark ? dark : light
        return UIColor(red: CGFloat(c.0) / 255, green: CGFloat(c.1) / 255, blue: CGFloat(c.2) / 255, alpha: 1)
    })
}

private func solid(_ r: Int, _ g: Int, _ b: Int) -> Color {
    Color(red: Double(r) / 255, green: Double(g) / 255, blue: Double(b) / 255)
}

/// 상태색 — 뷰에서 `Color.gg.danger` 형태로 사용. 화면 색·모양은 월드 토큰(WorldTheme.swift, `Color.world.*`)이고,
/// 여기에는 월드에 없는 상태색(잘해요·연습 중·약해요, 오답·오류·위험 동작 글)만 남았다(spec-u15 3절).
/// 새 토큰은 만들지 않는다 — 월드에 빨강·초록·노랑 상태 토큰이 없어 기존 값을 그대로 쓴다
enum GG {
    static let success     = dyn(light: (16, 185, 129),  dark: (52, 211, 153))
    static let warning     = dyn(light: (245, 158, 11),  dark: (251, 191, 36))
    static let danger      = dyn(light: (244, 63, 94),   dark: (251, 113, 133))

    /// 축하 색종이의 파랑(Feedback.swift) — 월드에 파랑 토큰이 없어 남김(spec-u14)
    static let sky     = solid(14, 165, 233)
}

extension Color {
    static let gg = GG.self
}

// MARK: - 폰트 (SUITE)

enum SUITE: String {
    case light = "SUITE-Light"
    case regular = "SUITE-Regular"
    case medium = "SUITE-Medium"
    case semibold = "SUITE-SemiBold"
    case bold = "SUITE-Bold"
    case extrabold = "SUITE-ExtraBold"
    case heavy = "SUITE-Heavy"

    /// 일본어 폰트(M PLUS Rounded 1c, OFL 서브셋) — SUITE 에는 가나·한자 글리프가 없다.
    /// 시스템 Hiragino 는 SwiftUI 글자 상자가 글자 크기와 거의 같아(행간이 빠진다) 쌓인 글이 붙어 보였다.
    /// M+ Rounded 는 줄 높이가 SUITE 와 비슷하고 둥근 글꼴이라 브랜드 톤에도 맞는다.
    /// 이름은 파일명(MPLUSRounded1c-*.ttf)이 아니라 폰트 안의 PostScript 이름이다
    var japaneseFontName: String {
        switch self {
        case .light: return "RoundedMplus1c-Light"
        case .regular: return "RoundedMplus1c-Regular"
        case .medium: return "RoundedMplus1c-Medium"
        case .semibold, .bold: return "RoundedMplus1c-Bold"
        case .extrabold: return "RoundedMplus1c-ExtraBold"
        case .heavy: return "RoundedMplus1c-Black"
        }
    }

    var systemWeight: UIFont.Weight {
        switch self {
        case .light: return .light
        case .regular: return .regular
        case .medium: return .medium
        case .semibold: return .semibold
        case .bold: return .bold
        case .extrabold: return .heavy
        case .heavy: return .black
        }
    }

    /// 앱 언어에 맞는 폰트 이름 — .custom 이름으로 지정해야 SUITE 와 똑같이 Dynamic Type 크기 조절을 받는다
    var fontName: String {
        AppLanguage.current == .ja ? japaneseFontName : rawValue
    }
}

extension Font {
    /// SUITE 커스텀 폰트 — 크기 지정
    static func suite(_ weight: SUITE, _ size: CGFloat) -> Font {
        if [.hi, .vi, .id].contains(AppLanguage.current) {
            return Font(UIFontMetrics.default.scaledFont(for: UIFont.systemFont(ofSize: size, weight: weight.systemWeight)))
        }
        return .custom(weight.fontName, size: size)
    }
    /// suite 와 같되 화면이 건 글꼴 크기 상한(`.dynamicTypeSize(...)`)을 지킨다 — 상한을 건 화면은 환경의 dynamicTypeSize 를 넘긴다.
    /// hi/vi/id 시스템 글꼴은 UIFontMetrics.default 가 기기 설정만 봐서 상한을 넘어 커졌다(세션 AX5 vi: 키가 81pt 로 자라
    /// 오답 설명이 키패드 밑에 가려짐). ko·en·ja 의 .custom 은 원래 환경을 따르므로 suite 그대로다
    static func suite(_ weight: SUITE, _ size: CGFloat, in typeSize: DynamicTypeSize) -> Font {
        if [.hi, .vi, .id].contains(AppLanguage.current) {
            let traits = UITraitCollection(preferredContentSizeCategory: UIContentSizeCategory(typeSize))
            return Font(UIFontMetrics.default.scaledFont(for: UIFont.systemFont(ofSize: size, weight: weight.systemWeight), compatibleWith: traits))
        }
        return suite(weight, size)
    }
    /// 숫자 강조(고정폭) — SUITE + tabular-nums 느낌은 .monospacedDigit 모디파이어로 보강
    static func suiteNum(_ weight: SUITE, _ size: CGFloat) -> Font {
        if [.hi, .vi, .id].contains(AppLanguage.current) {
            return Font(UIFontMetrics.default.scaledFont(for: UIFont.systemFont(ofSize: size, weight: weight.systemWeight)))
        }
        return .custom(weight.fontName, size: size)
    }
    /// 게임 판 글꼴(계단 발판 숫자·문제 판·몬스터 카드·몬스터 위 숫자·판 위 알림 글자) — 판 그림의 일부라
    /// 글꼴 크기 설정과 무관하게 설계 크기로 그린다(Android OutlinedText 의 fixedDensity 와 같음).
    /// 기본 글꼴 크기에서는 suite 와 같은 크기이고, 큰 글꼴에서 커지지 않을 뿐 줄이지 않는다. 판 밖 읽는 글은 suite 를 쓴다
    static func board(_ weight: SUITE, _ size: CGFloat) -> Font {
        if [.hi, .vi, .id].contains(AppLanguage.current) {
            return Font(UIFont.board(weight, size, language: .current))   // UIFontMetrics 를 거치지 않아 커지지 않음
        }
        return .custom(weight.fontName, fixedSize: size)
    }
}

extension UIFont {
    /// Font.board 와 같은 글꼴 — 언어를 골라 잴 수 있게(최악값 글자가 칸에 드는지 재는 테스트, 계획서 3-0·spec-u13)
    static func board(_ weight: SUITE, _ size: CGFloat, language: AppLanguage) -> UIFont {
        switch language {
        case .hi, .vi, .id: return .systemFont(ofSize: size, weight: weight.systemWeight)
        case .ja: return UIFont(name: weight.japaneseFontName, size: size)!
        case .ko, .en: return UIFont(name: weight.rawValue, size: size)!
        }
    }
}

/// hex 문자열(#rrggbb) → Color (게임 배경·옷장 색용)
extension Color {
    init(hex: String) {
        var s = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.hasPrefix("#") { s.removeFirst() }
        var v: UInt64 = 0
        Scanner(string: s).scanHexInt64(&v)
        let r, g, b: Double
        if s.count == 6 {
            r = Double((v >> 16) & 0xff) / 255
            g = Double((v >> 8) & 0xff) / 255
            b = Double(v & 0xff) / 255
        } else {
            r = 0; g = 0; b = 0
        }
        self.init(red: r, green: g, blue: b)
    }
}
