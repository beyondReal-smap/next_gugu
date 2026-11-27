import XCTest
@testable import Gugu

/// 보물 탭(재디자인 V1 U5) — 옷장 칸 모습과 배지 판 메달 순서
final class TreasureTests: XCTestCase {

    /// 쓰는 중이 가장 먼저, 그다음 가짐 / 값이 잔고 이하면 살 수 있음 / 모자라면 못 삼(값과 잔고가 같으면 살 수 있음)
    func testWardrobeSlotLook() {
        let owned = Accessory.ribbon.bit | Accessory.partyHat.bit
        func look(_ item: Accessory, balance: Int = 80) -> WardrobeSlot {
            Wardrobe.slot(item, ownedMask: owned, equipped: .partyHat, balance: balance)
        }
        XCTAssertEqual(look(.partyHat), .wearing)
        XCTAssertEqual(look(.ribbon), .owned)
        XCTAssertEqual(look(.flowerCrown), .affordable)      // 30 ≤ 80
        XCTAssertEqual(look(.pirateHat), .affordable)        // 80 == 80
        XCTAssertEqual(look(.wizardHat), .tooPricey)        // 120 > 80
        XCTAssertEqual(look(.pirateHat, balance: 79), .tooPricey)
        XCTAssertEqual(Wardrobe.slot(.crown, ownedMask: 0, equipped: nil, balance: 0), .tooPricey)
    }

    /// 받은 배지가 먼저(정의 순서), 모자라면 못 받은 배지로 채운다(정의 순서). 배지가 없으면 앞 5개가 모두 못 받은 것
    func testBadgeShowcaseOrder() {
        let all = Achievements.all.map(\.id)
        let earned: Set<String> = [all[9], all[2]]
        XCTAssertEqual(Achievements.showcase(unlocked: earned, limit: 5).map(\.id),
                       [all[2], all[9], all[0], all[1], all[3]])

        XCTAssertEqual(Achievements.showcase(unlocked: [], limit: 5).map(\.id), Array(all.prefix(5)))
        let everything = Set(all)
        XCTAssertEqual(Achievements.showcase(unlocked: everything, limit: 5).map(\.id), Array(all.prefix(5)))
        XCTAssertEqual(Achievements.showcase(unlocked: earned, limit: 40).count, all.count)
    }
}
