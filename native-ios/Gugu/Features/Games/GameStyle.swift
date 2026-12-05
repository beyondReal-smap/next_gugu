import SwiftUI

// 게임(구구 계단·구구 몬스터)의 이름·소개·썸네일 — 홈 게임 문과 섬 시트 놀기 타일이 같은 정의를 쓴다.
// (예전에는 홈과 학습 탭의 순서·문구가 달랐다)

extension Minigame {
    var title: String {
        switch self {
        case .stairs: return String(localized: "구구 계단")
        case .monster: return String(localized: "구구 몬스터")
        case .bingo: return String(localized: "구구 빙고")
        case .train: return String(localized: "구구 기차")
        }
    }

    var desc: String {
        switch self {
        case .stairs: return String(localized: "정답 발판으로 점프! 먹구름보다 높이 올라가요.")
        case .monster: return String(localized: "곱해서 몬스터 숫자가 되는 카드 2장을 골라요!")
        case .bingo: return String(localized: "정답 칸에 도장을 쾅! 가로·세로·대각선 빙고를 완성해요.")
        case .train: return String(localized: "정답 숫자 역으로 기차를 보내 몬스터 승객을 태워요. 칸이 늘수록 기차가 빨라져요!")
        }
    }

    /// 카드 썸네일 — 게임 그림(Assets.xcassets/Games). 계단은 점프하는 구구, 몬스터는 초록 몬스터, 빙고는 빙고 아이콘
    var thumbnail: String {
        switch self {
        case .stairs: return GameArt.GuguPose.jump.file
        case .monster: return GameArt.monsterFile(.green)
        case .bingo: return "icon_bingo"
        case .train: return "icon_train"
        }
    }
}
