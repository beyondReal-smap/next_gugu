import Foundation

// 업적 정의 및 판정 (achievements.ts 이식)
// 모든 업적은 "측정값이 목표치에 도달"하는 형태다. 판정(check)과 진행도(progress)가
// 같은 metric/target 을 쓰게 해 두 곳의 기준이 어긋나지 않게 한다.

struct AchievementDef: Identifiable {
    let id: String
    let name: String
    let description: String
    let icon: String   // SF Symbols/에셋 아이콘 이름 (P2에서 매핑)
    let target: Int
    let metric: (GameState) -> Int

    func check(_ s: GameState) -> Bool { metric(s) >= target }
}

/// 업적 진행도 — current 는 target 을 넘지 않게 자른다
struct AchievementProgress: Equatable {
    let current: Int
    let target: Int

    var fraction: Double { target > 0 ? Double(current) / Double(target) : 0 }
}

enum Achievements {
    static func totalStars(_ s: GameState) -> Int {
        s.tableMastery.values.reduce(0) { $0 + $1.stars }
    }
    static func masteredTables(_ s: GameState) -> Int {
        s.tableMastery.values.filter { $0.stars >= 1 }.count
    }
    /// 학습 탭 모드 중 한 번이라도 플레이한 모드 수
    static func modesExplored(_ s: GameState) -> Int {
        Modes.list.filter { s.modesPlayed.contains($0.id) }.count
    }

    /// 보물 탭 메달 줄 — 받은 것 먼저(정의 순서), 이어서 못 받은 것(정의 순서)에서 앞 limit 개
    static func showcase(unlocked: Set<String>, limit: Int) -> [AchievementDef] {
        precondition(limit >= 0, "메달 수는 0 이상이어야 함: \(limit)")
        let earned = all.filter { unlocked.contains($0.id) }
        let rest = all.filter { !unlocked.contains($0.id) }
        return Array((earned + rest).prefix(limit))
    }

    static let all: [AchievementDef] = [
        AchievementDef(id: "first_correct", name: String(localized: "첫 정답", comment: "업적 이름"), description: String(localized: "처음으로 정답을 맞혔어요", comment: "업적 설명"), icon: "Check", target: 1, metric: { $0.totalCorrect }),
        AchievementDef(id: "correct_100", name: String(localized: "백 문제 돌파", comment: "업적 이름"), description: String(localized: "누적 100문제 정답", comment: "업적 설명"), icon: "Target", target: 100, metric: { $0.totalCorrect }),
        AchievementDef(id: "correct_500", name: String(localized: "오백 문제 돌파", comment: "업적 이름"), description: String(localized: "누적 500문제 정답", comment: "업적 설명"), icon: "Award", target: 500, metric: { $0.totalCorrect }),
        AchievementDef(id: "combo_10", name: String(localized: "콤보 10", comment: "업적 이름"), description: String(localized: "한 세션에서 10연속 정답", comment: "업적 설명"), icon: "Zap", target: 10, metric: { $0.maxCombo }),
        AchievementDef(id: "combo_20", name: String(localized: "콤보 20", comment: "업적 이름"), description: String(localized: "20연속 정답 달성", comment: "업적 설명"), icon: "Flame", target: 20, metric: { $0.maxCombo }),
        AchievementDef(id: "streak_3", name: String(localized: "3일 연속", comment: "업적 이름"), description: String(localized: "3일 연속 학습", comment: "업적 설명"), icon: "CalendarCheck", target: 3, metric: { $0.streak }),
        AchievementDef(id: "streak_7", name: String(localized: "일주일 개근", comment: "업적 이름"), description: String(localized: "7일 연속 학습", comment: "업적 설명"), icon: "CalendarHeart", target: 7, metric: { $0.streak }),
        AchievementDef(id: "streak_30", name: String(localized: "한 달 개근", comment: "업적 이름"), description: String(localized: "30일 연속 학습", comment: "업적 설명"), icon: "Crown", target: 30, metric: { $0.streak }),
        AchievementDef(id: "first_master", name: String(localized: "첫 마스터", comment: "업적 이름"), description: String(localized: "한 단을 마스터(별 획득)", comment: "업적 설명"), icon: "Star", target: 1, metric: { masteredTables($0) }),
        AchievementDef(id: "master_all", name: String(localized: "구구단 완전정복", comment: "업적 이름"), description: String(localized: "2~19단 모두 마스터", comment: "업적 설명"), icon: "GraduationCap", target: Problems.maxTable - Problems.minTable + 1, metric: { masteredTables($0) }),
        AchievementDef(id: "stars_12", name: String(localized: "별 수집가", comment: "업적 이름"), description: String(localized: "별 12개 수집", comment: "업적 설명"), icon: "Sparkles", target: 12, metric: { totalStars($0) }),
        AchievementDef(id: "stars_24", name: String(localized: "올스타", comment: "업적 이름"), description: String(localized: "모든 단 별 3개", comment: "업적 설명"), icon: "Trophy", target: (Problems.maxTable - Problems.minTable + 1) * 3, metric: { totalStars($0) }),
        AchievementDef(id: "level_5", name: String(localized: "레벨 5", comment: "업적 이름"), description: String(localized: "레벨 5 도달", comment: "업적 설명"), icon: "TrendingUp", target: 5, metric: { Level.info(totalXp: $0.totalXp).level }),
        AchievementDef(id: "level_15", name: String(localized: "레벨 15", comment: "업적 이름"), description: String(localized: "레벨 15 도달", comment: "업적 설명"), icon: "Rocket", target: 15, metric: { Level.info(totalXp: $0.totalXp).level }),
        AchievementDef(id: "challenge_15", name: String(localized: "번개 계산", comment: "업적 이름"), description: String(localized: "60초 챌린지에서 15점 달성", comment: "업적 설명"), icon: "Timer", target: 15, metric: { $0.bestScores[.challenge] ?? 0 }),
        AchievementDef(id: "survival_20", name: String(localized: "생존왕", comment: "업적 이름"), description: String(localized: "서바이벌에서 20문제 생존", comment: "업적 설명"), icon: "HeartPulse", target: 20, metric: { $0.bestScores[.survival] ?? 0 }),
        AchievementDef(id: "mode_explorer", name: String(localized: "모드 탐험가", comment: "업적 이름"), description: String(localized: "모든 게임 모드를 플레이", comment: "업적 설명"), icon: "Compass", target: Modes.list.count, metric: { modesExplored($0) }),
    ]

    static func newlyUnlocked(_ state: GameState) -> [String] {
        let have = Set(state.unlockedAchievements)
        return all.filter { !have.contains($0.id) && $0.check(state) }.map { $0.id }
    }

    static func get(_ id: String) -> AchievementDef? {
        all.first { $0.id == id }
    }

    /// 업적 진행도의 단일 기준 — 화면(프로필 타일·상세 시트)도 이것만 쓴다
    static func progress(_ def: AchievementDef, _ s: GameState) -> AchievementProgress {
        AchievementProgress(current: min(def.metric(s), def.target), target: def.target)
    }

    /// 업적 진행도. 알 수 없는 id 면 nil
    static func progress(_ id: String, _ s: GameState) -> AchievementProgress? {
        get(id).map { progress($0, s) }
    }
}
