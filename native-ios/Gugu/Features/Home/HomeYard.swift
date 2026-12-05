import Foundation

// 홈 「구구네 마당」이 그리는 값 한 벌 (계획서 redesign-v1 3-2) — 저장본(GameState·PlayRewards)과 이용권 여부만으로 만든다.
// 화면은 이 값을 그리고, 누르는 곳은 여기 적힌 대상(말풍선 → 섬, 구슬 → 게임)으로만 간다. 문구는 화면이 만든다.

struct HomeYard: Equatable {
    /// 미션 구슬 하나 — 누르면 game 을 시작한다(다 한 미션도 시작)
    struct Orb: Equatable {
        let mission: Mission
        /// 목표에서 자른 진행도 — 고리·"3 / 5"
        let progress: Int
        let game: Minigame
        var done: Bool { progress >= mission.target }
    }

    /// 보물상자 — 단추가 되는 것은 ready 일 때뿐
    enum Chest: Equatable {
        /// 미션이 남음
        case locked
        /// 미션 3개를 다 했고 아직 안 엶
        case ready
        /// 오늘 이미 엶
        case opened
    }

    /// 게임 문 왼쪽 위 칩 — 무료는 체험 문제 수, 이용권은 최고 기록(0 이면 칩 없음). 가격·권유 글은 없다
    enum DoorChip: Equatable {
        case trial(questions: Int)
        case best(Int)
    }

    struct Door: Equatable {
        let game: Minigame
        let chip: DoorChip?
    }

    /// 끊긴 연속 기록은 0(불 꺼진 그림)
    let streak: Int
    /// 옷장 코인 잔고(PlayRewards.stars — 저장 이름은 그대로, 화면 이름은 코인)
    let coins: Int
    let level: Int
    let today: TodayIsland
    let orbs: [Orb]
    let chest: Chest
    /// 이번 주 월~일 도장
    let week: [WeekStamp]
    /// 구구 계단 → 구구 몬스터
    let doors: [Door]

    /// 말풍선을 누르면 열 섬 시트 — 오늘의 섬이 단이면 그 단, 섞어서면 섞어서
    var bubble: IslandPick { today.islandPick }
    var doneCount: Int { orbs.filter(\.done).count }

    init(state: GameState, rewards: PlayRewards, isPremium: Bool, now: Date) {
        let day = Commit.todayStr(now)
        streak = Commit.activeStreak(state, now: now)
        coins = rewards.stars
        level = Level.info(totalXp: state.totalXp).level
        today = TodayIsland.pick(mastery: state.tableMastery, skills: TableSkills.build(state.dayLog, today: day))
        let board = MissionBoard(log: DailyMissionLog.forDay(rewards.missionLog, day: day), chestDays: rewards.chestDays)
        orbs = board.items.map { Orb(mission: $0.mission, progress: $0.progress, game: Minigame(board.game(for: $0.mission))) }
        chest = board.chestReady ? .ready : board.chestOpened ? .opened : .locked
        week = board.week
        doors = Minigame.allCases.map { game in
            let best = rewards.best(game.playGame)
            let chip: DoorChip? = isPremium ? (best > 0 ? .best(best) : nil) : .trial(questions: MinigameTrial.questions)
            return Door(game: game, chip: chip)
        }
    }
}

extension TodayIsland {
    /// 홈 말풍선이 여는 섬 시트
    var islandPick: IslandPick {
        switch self {
        case .table(let table, _): return .table(table)
        case .mixed: return .mixed
        }
    }
}

extension Minigame {
    /// 보상·미션 기록의 게임 → 화면의 게임
    init(_ game: PlayGame) {
        switch game {
        case .stairs: self = .stairs
        case .monster: self = .monster
        case .bingo: self = .bingo
        case .train: self = .train
        }
    }

    var playGame: PlayGame {
        switch self {
        case .stairs: return .stairs
        case .monster: return .monster
        case .bingo: return .bingo
        case .train: return .train
        }
    }
}
