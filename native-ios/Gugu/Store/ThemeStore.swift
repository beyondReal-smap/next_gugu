import SwiftUI
import Observation

// 테마 (ThemeProvider.tsx 이식) — 낮·밤·기기 따라 중 선택, UserDefaults 저장.
// 저장값이 없는 첫 실행은 낮으로 시작한다(Theme.initial).

@Observable
final class ThemeStore {
    var theme: Theme {
        didSet { Persistence.setString(theme.rawValue, key: Persistence.themeKey) }
    }

    init() {
        theme = Theme.initial(saved: Persistence.string(Persistence.themeKey))   // 2.10.0: 첫값 낮(redesign-v1 2-10). 2.9.0 커밋에서는 이 줄을 빼고 원래 다크 첫값 블록으로
    }

    /// nil 이면 기기 설정을 따른다
    var colorScheme: ColorScheme? {
        switch theme {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    static func label(_ theme: Theme) -> String {
        switch theme {
        // 낮·밤·기기 따라 (계획서 redesign-v1 2-10) — 저장값 light·dark·system 은 그대로
        case .system: return String(localized: "기기 따라", comment: "테마 선택지 — 기기의 밝은·어두운 모드를 따름")
        case .light: return String(localized: "낮", comment: "테마 선택지 — 밝은 화면(낮 하늘)")
        case .dark: return String(localized: "밤", comment: "테마 선택지 — 어두운 화면(밤하늘)")
        }
    }
}
