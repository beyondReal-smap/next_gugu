import Foundation
import Observation

// 탭·전체화면·보호자 흐름 — 화면이 바꾸는 이동 상태 한 곳 (계획서 redesign-v1 2-1)

/// 탭 — 재디자인 V1 의 최종 이름(홈·지도·보물). 화면은 단계마다 바뀌어도(지금 지도 = 학습 화면) 이름은 한 번만 바꾼다.
/// 선언 순서 = 탭 바 순서. 저장하지 않는 값이라 이관이 없다
enum AppTab: Hashable, CaseIterable {
    case home, map, treasure
}

/// 지도 탭에서 열 섬 시트 — 홈 말풍선·지도 섬·알림 이동이 Router 를 거쳐 연다(계획서 2-1). 단은 2~19단 모두 같은 섬 시트
enum IslandPick: Hashable {
    case table(Int)
    case mixed
}

/// 지도 탭에 뜨는 시트 — 섬 시트, 또는 섬 시트 ① 배우기에서 여는 표 보고 외우기 시트. 한 번에 하나만 뜬다(U16c)
enum MapSheet: Hashable {
    case island(IslandPick)
    case table(Int)
}

/// 게임(구구 계단·구구 몬스터·구구 빙고·구구 기차) — 홈·단 시트 어디서나 이 순서로 보여 준다
enum Minigame: String, CaseIterable, Identifiable {
    case stairs, monster, bingo, train
    var id: String { rawValue }

    /// 단 시트에서 고른 단으로 시작할 수 있는지 (nil = 섞어서는 모두 가능).
    /// 구구 계단·구구 빙고·구구 기차는 2~19단 어디서나 시작한다. 구구 몬스터는 카드가 1~9 라 2~9단만 만들 수 있다(대표님 결정)
    func supports(table: Int?) -> Bool {
        guard let table else { return true }
        switch self {
        case .stairs: return StairsSession.firstTables.contains(table)
        case .monster: return MonsterSession.tables.contains(table)
        case .bingo: return BingoSession.tables.contains(table)
        case .train: return TrainSession.tables.contains(table)
        }
    }
}

/// 미니게임을 열 때 처음 골라 둘 단.
/// 단을 정하지 않은 진입(홈)과 '섞어서'(nil)를 구분해야 해서 Int? 하나로 두지 않는다 — 엔진 기본값이 게임마다 다르다
enum MinigameStart: Equatable {
    /// 단을 정하지 않음 — 각 엔진의 기본값 (두 게임 모두 2~9단 섞어서)
    case standard
    /// 단 시트에서 고른 단 (nil = 섞어서)
    case table(Int?)

    /// 엔진에 넘길 시작 단 — 단을 정하지 않았으면 그 게임의 기본값
    func table(defaultTable: Int?) -> Int? {
        if case .table(let table) = self { return table }
        return defaultTable
    }
}

/// 전체화면으로 띄울 미니게임 한 판 — 같은 게임을 다시 열어도 새 화면이 되도록 id 를 따로 둔다
struct MinigameLaunch: Identifiable, Equatable {
    let game: Minigame
    let start: MinigameStart
    let id = UUID()
}

@Observable
final class Router {
    var tab: AppTab = .home
    /// 지도 탭 섬 시트 — 예전 학습 탭 지역 상태를 올렸다. 홈 말풍선이 다른 탭의 시트를 열고,
    /// 알림 이동이 떠 있는 시트를 닫아야 하기 때문이다(iOS 는 떠 있는 시트 위에 루트 겹침이 보이지 않는다)
    var islandSheet: IslandPick?
    /// 표 보고 외우기 시트(섬 시트 ① 배우기) — 섬 시트가 다 내려간 뒤 새 시트로 올라온다(U16c).
    /// 풀기가 섬 시트가 닫힌 뒤 세션을 띄우는 것과 같은 "닫힌 뒤 실행" — 시트 안에서 내용만 바꾸던 안쪽 단계는 없앴다
    var tableSheet: Int?
    /// 떠 있는 지도 시트가 다 내려간 뒤 올릴 다음 시트 — 지도 탭이 시트 onDismiss 에서 sheetDismissed() 로 꺼낸다
    private(set) var nextSheet: MapSheet?
    /// 게임(구구 계단·구구 몬스터) 전체화면 오버레이 — 홈·학습 탭 단 시트에서 진입
    var minigame: MinigameLaunch?
    /// 구구 꾸미기(옷장) 전체화면 — 홈 "게임" 묶음에서 진입
    var wardrobeOpen: Bool = false
    /// 탭 화면 위의 보호자 흐름(문 카드 → 보호자 화면·결제 화면) — 바꾸는 길은 send 하나(GuardianFlow.reduce)
    private(set) var guardian: GuardianStep = .idle
    /// 알림을 눌러 들어온 이동 — 온보딩·세션·게임·옷장이 끝난 뒤 RootView 가 적용하고 비운다
    var pendingRoute: PushRoute?

    /// 단 시트가 막아야 하는 조합(구구 몬스터 10단 이상)이 들어오면 화면 쪽 버그 — 엔진 precondition 보다 먼저 알린다
    func open(_ game: Minigame, start: MinigameStart = .standard) {
        if case .table(let table) = start {
            precondition(game.supports(table: table), "\(game) 은 \(table.map(String.init) ?? "섞어서")단으로 시작할 수 없음")
        }
        minigame = MinigameLaunch(game: game, start: start)
    }

    func openWardrobe() { wardrobeOpen = true }

    /// 지도 탭으로 가서 섬 시트를 연다. 표 시트가 떠 있거나 시트를 바꾸는 중이면 그 시트가 다 내려간 뒤 연다(시트는 하나씩)
    func openIsland(_ pick: IslandPick) {
        if case .table(let table) = pick {
            precondition((Problems.minTable...Problems.maxTable).contains(table), "섬이 없는 단: \(table)")
        }
        tab = .map
        if tableSheet != nil || nextSheet != nil {
            tableSheet = nil
            nextSheet = .island(pick)
        } else {
            islandSheet = pick
        }
    }

    /// 지금 떠 있는(띄울) 지도 시트 — 섬 시트와 표 시트는 같이 뜨지 않는다
    var mapSheet: MapSheet? {
        tableSheet.map(MapSheet.table) ?? islandSheet.map(MapSheet.island)
    }

    /// 섬 시트 ① 배우기 — 섬 시트를 내리고, 다 내려간 뒤(sheetDismissed) 표 보고 외우기 시트를 올린다
    func openTableStudy(_ table: Int) {
        precondition(islandSheet == .table(table), "\(table)단 섬 시트가 떠 있지 않은데 배우기: \(String(describing: islandSheet))")
        nextSheet = .table(table)
        islandSheet = nil
    }

    /// 표 시트 [뒤로] — 표 시트를 내리고, 다 내려간 뒤 그 단 섬 시트를 다시 올린다.
    /// 아래로 끌어 닫기는 closeMapSheet(다음 시트 없음)라 섬 시트로 돌아가지 않는다
    func backToIsland() {
        guard let table = tableSheet else { preconditionFailure("표 시트가 떠 있지 않은데 뒤로") }
        nextSheet = .island(.table(table))
        tableSheet = nil
    }

    /// 떠 있는 지도 시트를 그냥 닫는다(닫기 단추·아래로 끌기·풀기 고른 뒤) — 다음 시트를 올리지 않는다
    func closeMapSheet() {
        islandSheet = nil
        tableSheet = nil
    }

    /// 지도 시트가 다 내려간 뒤(onDismiss) — 미뤄 둔 다음 시트를 올린다
    func sheetDismissed() {
        guard let next = nextSheet else { return }
        nextSheet = nil
        switch next {
        case .island(let pick): islandSheet = pick
        case .table(let table): tableSheet = table
        }
    }

    /// 알림 이동을 화면 이동으로 바꾼다(NavTarget, 계획서 2-9). 탭 대상은 떠 있는 보호자 문·화면을 닫고 그 탭으로,
    /// 보호자 대상(리포트·설정 알림·결제)은 3초 문부터 시작한다 — 알림은 아이가 누를 수도 있다.
    /// 탭을 코드로 바꾸는 길은 이것과 탭 바 누르기 둘뿐이다
    /// 떠 있는 섬 시트·표 시트는 먼저 닫는다(미뤄 둔 다음 시트도 버린다) — 시트가 내려가는 동안 루트의 문 카드가 그 자리에 뜬다
    func follow(_ route: PushRoute, isPremium: Bool) {
        islandSheet = nil
        tableSheet = nil
        nextSheet = nil
        switch NavTarget.from(route, isPremium: isPremium) {
        case .tab(let target):
            send(.dismiss)
            tab = target
        case .guardian(let destination):
            // 보호자 흐름이 이미 떠 있으면 흐름이 무시하거나 목적지만 바꾸므로 새 요청으로 세지 않는다
            if destination == .paywall, guardian == .idle { AppAnalytics.log(.paywallRequest(.push)) }
            send(.route(destination))
        }
    }

    func send(_ event: GuardianEvent) {
        guardian = GuardianFlow.reduce(guardian, event)
        #if DEBUG
        debugGateProgress = nil   // 캡처용 멈춘 고리는 처음 한 번만
        #endif
    }

    #if DEBUG
    /// 캡처용 문 카드 고리 진행률(0~1) — GUGU_SCREEN=gate:62 처럼 숫자를 붙이면 누르는 중인 모습으로 멈춰 둔다
    @ObservationIgnored private(set) var debugGateProgress: Double?
    /// 캡처용 섬 시트 안 보호자 흐름 — GUGU_SCREEN=locked:<모드> 면 5단 섬 시트가 잠김 카드를 띄운 채 열린다. 시트가 처음 한 번 가져간다
    @ObservationIgnored var debugIslandGuardian: GuardianStep?

    /// 캡처용 시작 화면 — SIMCTL_CHILD_GUGU_SCREEN=home|map|treasure|gate|gate:<0~100>|report|settings
    /// |island:<2~19>|island:mixed|locked:<잠긴 모드> (계획서 redesign-v1 6-3).
    /// 체험 끝 창은 따로 값을 두지 않고 GUGU_GAME=stairs|monster + GUGU_STAIRS_AUTOPLAY·GUGU_MONSTER_AUTOPLAY=10 + GUGU_PREMIUM=0 으로 띄운다
    /// (엔진이 실제 탭 경로로 10문제를 풀어 끝낸다 — 엔진 상태를 꾸며 넣지 않는다). 모르는 값은 멈춘다
    init(environment env: [String: String] = ProcessInfo.processInfo.environment) {
        guard let screen = env["GUGU_SCREEN"] else { return }
        let supported = "home|map|treasure|gate|gate:<0~100>|report|settings|island:<2~19>|island:mixed|locked:<모드>"  // i18n:skip 개발용 멈춤 메시지
        let parts = screen.split(separator: ":", maxSplits: 1).map(String.init)
        switch (parts.first ?? "", parts.count == 2 ? parts[1] : nil) {
        case ("home", nil): tab = .home
        case ("map", nil): tab = .map
        case ("treasure", nil): tab = .treasure
        case ("gate", nil): guardian = .holding(.report)
        case ("report", nil): guardian = .open(.report)
        case ("settings", nil): guardian = .open(.settings(focus: nil))
        case ("island", "mixed"): openIsland(.mixed)
        case ("island", let value?):
            guard let table = Int(value), (Problems.minTable...Problems.maxTable).contains(table) else {
                preconditionFailure("GUGU_SCREEN island 은 2~19 또는 mixed: \(screen)")
            }
            openIsland(.table(table))
        case ("locked", let value?):
            guard let mode = GameMode(rawValue: value), PremiumConfig.isPremiumMode(mode) else {
                preconditionFailure("GUGU_SCREEN locked 은 잠긴 모드(\(PremiumConfig.premiumModes.map(\.rawValue).sorted())): \(screen)")
            }
            openIsland(.table(5))
            debugIslandGuardian = .kidLocked(mode)
        case ("gate", let value?):
            guard let percent = Int(value), (0...100).contains(percent) else {
                preconditionFailure("GUGU_SCREEN 은 \(supported) 만 지원: \(screen)")
            }
            guardian = .holding(.report)
            debugGateProgress = Double(percent) / 100
        default:
            preconditionFailure("GUGU_SCREEN 은 \(supported) 만 지원: \(screen)")
        }
    }
    #endif
}
