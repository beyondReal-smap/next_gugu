import Foundation

// 구구 꾸미기(옷장): 모은 별로 사는 머리 장신구 (Unity 시험판 Core/Wardrobe.cs 이식 → 2.11.0 24종 확장)
// 옷장 화면에서 사고 하나를 골라 쓰면 게임·홈·보물 탭의 구구가 쓰고 나온다.
// 기존 0~5 비트 위치를 그대로 유지해 구버전 저장본과 100% 호환된다.
// 표시 이름은 UI 층에서 현지화한다(Core 에는 문자열을 두지 않음).

/// 옷장 분류 탭 — 전체 / 귀요미 / 모험 / 스페셜 / 가방 / 망토·날개
enum WardrobeCategory: Int, CaseIterable, Identifiable {
    case all, cute, adventure, special, bag, capeWing

    var id: Int { rawValue }

    /// 머리 장신구만 (기존 API 호환)
    var items: [Accessory] {
        let filtered: [Accessory] = switch self {
        case .all: Accessory.allCases
        case .cute, .adventure, .special: Accessory.allCases.filter { $0.category == self }
        case .bag, .capeWing: []
        }
        return filtered.sorted { lhs, rhs in
            lhs.price != rhs.price ? lhs.price < rhs.price : lhs.rawValue < rhs.rawValue
        }
    }

    /// 머리 + 가방·망토 통합 목록 (가격순)
    var allItems: [WardrobeItem] {
        let head: [WardrobeItem] = items.map { .head($0) }
        let body: [WardrobeItem] = switch self {
        case .all: BodyAccessory.allCases.map { .body($0) }
        case .bag: BodyAccessory.allCases.filter { $0.category == .bag }.map { .body($0) }
        case .capeWing: BodyAccessory.allCases.filter { $0.category == .capeWing }.map { .body($0) }
        case .cute, .adventure, .special: []
        }
        return (head + body).sorted { lhs, rhs in
            if lhs.price != rhs.price { return lhs.price < rhs.price }
            return lhs.sortOrder < rhs.sortOrder
        }
    }
}

/// 몸·등 장신구(가방·망토·날개) — 머리 장신구(Accessory)와 별도 슬롯으로 동시 착용 가능.
/// 순서는 저장 비트 위치라 바꾸지 말 것(0~9).
enum BodyAccessory: Int, CaseIterable {
    // 가방 6종 (0~5)
    case starBag         // 별 크로스백
    case strawberryBag   // 딸기 크로스백
    case bearBag         // 곰돌이 가방
    case cloudBag        // 구름 크로스백
    case schoolBag       // 학교 책가방
    case explorerPack    // 탐험가 배낭
    // 망토·날개 4종 (6~9)
    case starCape        // 별빛 망토
    case angelWings      // 천사 날개
    case butterflyWings  // 나비 날개
    case dragonWings     // 아기 용 날개

    enum Layer: Equatable {
        case behind  // 등 뒤(배낭·망토·날개)
        case front   // 몸 앞(크로스백)
    }

    var layer: Layer {
        switch self {
        case .starBag, .strawberryBag, .bearBag, .cloudBag:
            return .front
        case .schoolBag, .explorerPack, .starCape, .angelWings, .butterflyWings, .dragonWings:
            return .behind
        }
    }

    var price: Int {
        switch self {
        case .starBag: return 35
        case .strawberryBag: return 55
        case .bearBag: return 75
        case .cloudBag: return 95
        case .schoolBag: return 110
        case .explorerPack: return 140
        case .starCape: return 170
        case .angelWings: return 220
        case .butterflyWings: return 280
        case .dragonWings: return 360
        }
    }

    var category: WardrobeCategory {
        switch self {
        case .starBag, .strawberryBag, .bearBag, .cloudBag, .schoolBag, .explorerPack:
            return .bag
        case .starCape, .angelWings, .butterflyWings, .dragonWings:
            return .capeWing
        }
    }

    var bit: Int { 1 << rawValue }
}

/// 옷장 통합 아이템(머리 또는 가방·날개) — 두 슬롯을 한 그리드에서 고르고 동시 코디한다
enum WardrobeItem: Hashable, Identifiable {
    case head(Accessory)
    case body(BodyAccessory)

    var id: Int { sortOrder }

    var sortOrder: Int {
        switch self {
        case .head(let a): return a.rawValue
        case .body(let b): return 100 + b.rawValue
        }
    }

    var price: Int {
        switch self {
        case .head(let a): return a.price
        case .body(let b): return b.price
        }
    }

    var colorIndex: Int {
        switch self {
        case .head(let a): return a.rawValue
        case .body(let b): return b.rawValue + 3
        }
    }
}

/// 장신구 — 기존 0~5 순서는 저장 비트 위치라 바꾸지 말 것. 신규 장신구는 6~23 으로 이어 붙인다
enum Accessory: Int, CaseIterable {
    // 기존 6종 (0~5)
    case ribbon           // 빨간 리본
    case flowerCrown      // 꽃 화관
    case partyHat         // 파티 모자
    case pirateHat        // 해적 모자
    case wizardHat        // 마법사 모자
    case crown            // 황금 왕관
    // 귀요미 6종 (6~11)
    case sprout           // 새싹 잎사귀
    case cap              // 야구 모자
    case beret            // 화가 베레모
    case beanie           // 방울 비니
    case bunnyEars        // 토끼 귀 머리띠
    case catEars          // 고양이 귀 머리띠
    // 모험 6종 (12~17)
    case chefHat          // 요리사 모자
    case explorerHat      // 탐험가 모자
    case sailorHat        // 선원 모자
    case graduationCap    // 학사모
    case knightHelmet     // 기사 투구
    case astronautHelmet  // 우주 헬멧
    // 스페셜 6종 (18~23)
    case halo             // 천사 링
    case witchHat         // 호박 마녀 모자
    case dinoHood         // 공룡 모자
    case unicornHorn      // 유니콘 화관
    case starTiara        // 별빛 티아라
    case rainbowCrown     // 무지개 왕관

    /// 값(별 코인)
    var price: Int {
        switch self {
        case .ribbon: return 15
        case .sprout: return 20
        case .cap: return 25
        case .flowerCrown: return 30
        case .beret: return 40
        case .beanie: return 45
        case .partyHat: return 50
        case .bunnyEars: return 60
        case .catEars: return 65
        case .pirateHat: return 80
        case .chefHat: return 90
        case .explorerHat: return 100
        case .sailorHat: return 110
        case .wizardHat: return 120
        case .graduationCap: return 140
        case .halo: return 150
        case .knightHelmet: return 160
        case .witchHat: return 170
        case .astronautHelmet: return 180
        case .crown: return 200
        case .dinoHood: return 220
        case .unicornHorn: return 250
        case .starTiara: return 300
        case .rainbowCrown: return 400
        }
    }

    /// 옷장 분류
    var category: WardrobeCategory {
        switch self {
        case .ribbon, .sprout, .cap, .flowerCrown, .beret, .beanie, .partyHat, .bunnyEars, .catEars:
            return .cute
        case .pirateHat, .chefHat, .explorerHat, .sailorHat, .graduationCap, .knightHelmet, .astronautHelmet:
            return .adventure
        case .wizardHat, .halo, .witchHat, .crown, .dinoHood, .unicornHorn, .starTiara, .rainbowCrown:
            return .special
        }
    }

    /// 가진 목록 비트
    var bit: Int { 1 << rawValue }
}

/// 사기가 막힌 이유 — 화면이 먼저 막아야 하는 상황(연타 등)이라 조용히 넘기지 않고 던진다
enum WardrobeError: Error, Equatable {
    case alreadyOwned(Accessory)
    case notEnoughStars(Accessory, lack: Int)
    case bodyAlreadyOwned(BodyAccessory)
    case bodyNotEnoughStars(BodyAccessory, lack: Int)
}

/// 보물 탭 옷장 칸 — 쓰는 중(ok 바탕 ✓) / 가짐(흰 칸) / 살 수 있음(sun 바탕 + 값) / 못 삼(회색 + 값)
enum WardrobeSlot: Equatable {
    case wearing, owned, affordable, tooPricey
}

enum Wardrobe {
    static let count = Accessory.allCases.count
    static let bodyCount = BodyAccessory.allCases.count
    static let totalCount = count + bodyCount

    static func owns(_ item: Accessory, ownedMask: Int) -> Bool {
        ownedMask & item.bit != 0
    }

    static func owns(_ item: BodyAccessory, ownedBodyMask: Int) -> Bool {
        ownedBodyMask & item.bit != 0
    }

    /// 사려면 별이 몇 개 더 필요한지(0 = 살 수 있음)
    static func shortfall(_ item: Accessory, balance: Int) -> Int {
        precondition(balance >= 0, "잔고는 0 이상이어야 함: \(balance)")
        return max(0, item.price - balance)
    }

    static func shortfall(_ item: BodyAccessory, balance: Int) -> Int {
        precondition(balance >= 0, "잔고는 0 이상이어야 함: \(balance)")
        return max(0, item.price - balance)
    }

    /// 보물 탭 옷장 칸 한 개의 모습(계획서 redesign-v1 3-5) — 사기·쓰기는 옷장 화면에서만 하고 여기서는 보여 주기만 한다
    static func slot(_ item: Accessory, ownedMask: Int, equipped: Accessory?, balance: Int) -> WardrobeSlot {
        if equipped == item { return .wearing }
        if owns(item, ownedMask: ownedMask) { return .owned }
        return shortfall(item, balance: balance) == 0 ? .affordable : .tooPricey
    }

    static func slot(_ item: BodyAccessory, ownedBodyMask: Int, equippedBody: BodyAccessory?, balance: Int) -> WardrobeSlot {
        if equippedBody == item { return .wearing }
        if owns(item, ownedBodyMask: ownedBodyMask) { return .owned }
        return shortfall(item, balance: balance) == 0 ? .affordable : .tooPricey
    }

    /// 보물 탭 옷장 카드 미리보기 6칸 — 쓰는 중 우선 → 살 수 있는 것 → 가진 것 → 다음 목표(값 순)
    static func showcase(ownedMask: Int, equipped: Accessory?, balance: Int, limit: Int = 6) -> [Accessory] {
        let sorted = WardrobeCategory.all.items
        var picked: [Accessory] = []
        func add(_ item: Accessory) {
            if picked.count < limit && !picked.contains(item) { picked.append(item) }
        }
        if let equipped { add(equipped) }
        for item in sorted where !owns(item, ownedMask: ownedMask) && shortfall(item, balance: balance) == 0 { add(item) }
        for item in sorted where owns(item, ownedMask: ownedMask) { add(item) }
        for item in sorted { add(item) }
        return picked
    }

    /// 보물 탭 통합 미리보기 6칸(머리 + 가방·날개) — 쓰는 중 2슬롯 우선 → 살 수 있는 것 → 가진 것 → 다음 목표
    static func showcaseAll(
        ownedMask: Int,
        equipped: Accessory?,
        ownedBodyMask: Int,
        equippedBody: BodyAccessory?,
        balance: Int,
        limit: Int = 6
    ) -> [WardrobeItem] {
        let sorted = WardrobeCategory.all.allItems
        var picked: [WardrobeItem] = []
        func add(_ item: WardrobeItem) {
            if picked.count < limit && !picked.contains(item) { picked.append(item) }
        }
        func isOwned(_ item: WardrobeItem) -> Bool {
            switch item {
            case .head(let a): return owns(a, ownedMask: ownedMask)
            case .body(let b): return owns(b, ownedBodyMask: ownedBodyMask)
            }
        }
        func canAfford(_ item: WardrobeItem) -> Bool {
            switch item {
            case .head(let a): return shortfall(a, balance: balance) == 0
            case .body(let b): return shortfall(b, balance: balance) == 0
            }
        }
        if let equipped { add(.head(equipped)) }
        if let equippedBody { add(.body(equippedBody)) }
        for item in sorted where !isOwned(item) && canAfford(item) { add(item) }
        for item in sorted where isOwned(item) { add(item) }
        for item in sorted { add(item) }
        return picked
    }

    /// 사기: 새 잔고와 가진 목록. 이미 가졌거나 별이 모자라면 WardrobeError
    static func buy(_ item: Accessory, balance: Int, ownedMask: Int) throws -> (balance: Int, ownedMask: Int) {
        if owns(item, ownedMask: ownedMask) { throw WardrobeError.alreadyOwned(item) }
        let lack = shortfall(item, balance: balance)
        if lack > 0 { throw WardrobeError.notEnoughStars(item, lack: lack) }
        return (balance - item.price, ownedMask | item.bit)
    }

    static func buy(_ item: BodyAccessory, balance: Int, ownedBodyMask: Int) throws -> (balance: Int, ownedBodyMask: Int) {
        if owns(item, ownedBodyMask: ownedBodyMask) { throw WardrobeError.bodyAlreadyOwned(item) }
        let lack = shortfall(item, balance: balance)
        if lack > 0 { throw WardrobeError.bodyNotEnoughStars(item, lack: lack) }
        return (balance - item.price, ownedBodyMask | item.bit)
    }
}
