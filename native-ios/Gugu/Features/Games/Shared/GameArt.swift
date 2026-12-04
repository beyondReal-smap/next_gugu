import SwiftUI

// A·B 게임 그림과 색 (Unity 시험판 GameArt.cs·Palette.cs 이식)
// 그림은 Assets.xcassets/Games(이름공간 폴더, universal 1배)에 원본 PNG 그대로 들어 있다 — 이름은 "Games/<파일 이름>".
// 크기 계산에 쓰는 원본 px 크기도 여기 둔다(그림을 바꾸면 함께 고칠 것).

enum GameArt {
    /// 캐릭터 그림(512px 정사각형) 아래쪽 투명 여백 비율 — 발을 발판 위에 붙일 때 뺀다
    static let feetPad: CGFloat = 0.04

    /// 그림 이름 — Assets.xcassets/Games 의 이미지 세트
    static func name(_ file: String) -> String { "Games/\(file)" }

    static func image(_ file: String) -> Image { Image(name(file)) }

    // MARK: - 구구(주인공)

    enum GuguPose: Equatable {
        case idle, jump, happy, oops

        var file: String {
            switch self {
            case .idle: return "gugu_idle"
            case .jump: return "gugu_jump"
            case .happy: return "gugu_happy"
            case .oops: return "gugu_oops"
            }
        }

        /// 머리 윗면 가운데 — 그림 크기 대비, 그림 중심 기준(y 위가 +). 자세마다 실측(점프는 웅크려 낮음)
        var headTop: CGPoint {
            switch self {
            case .idle: return CGPoint(x: 0.001, y: 0.299)
            case .jump: return CGPoint(x: -0.007, y: 0.230)
            case .happy: return CGPoint(x: -0.02, y: 0.309)
            case .oops: return CGPoint(x: 0.006, y: 0.307)
            }
        }
    }

    // MARK: - 장신구

    static func file(_ item: Accessory) -> String {
        switch item {
        case .ribbon: return "acc_ribbon"
        case .flowerCrown: return "acc_flower_crown"
        case .partyHat: return "acc_party_hat"
        case .pirateHat: return "acc_pirate_hat"
        case .wizardHat: return "acc_wizard_hat"
        case .crown: return "acc_crown"
        case .sprout: return "acc_sprout"
        case .cap: return "acc_cap"
        case .beret: return "acc_beret"
        case .beanie: return "acc_beanie"
        case .bunnyEars: return "acc_bunny_ears"
        case .catEars: return "acc_cat_ears"
        case .chefHat: return "acc_chef_hat"
        case .explorerHat: return "acc_explorer_hat"
        case .sailorHat: return "acc_sailor_hat"
        case .graduationCap: return "acc_graduation_cap"
        case .knightHelmet: return "acc_knight_helmet"
        case .astronautHelmet: return "acc_astronaut_helmet"
        case .halo: return "acc_halo"
        case .witchHat: return "acc_witch_hat"
        case .dinoHood: return "acc_dino_hood"
        case .unicornHorn: return "acc_unicorn_horn"
        case .starTiara: return "acc_star_tiara"
        case .rainbowCrown: return "acc_rainbow_crown"
        }
    }

    /// 장신구 원본 px 크기 — 머리에 얹을 때 가로세로 비율
    static func pixelSize(_ item: Accessory) -> CGSize {
        switch item {
        case .ribbon: return CGSize(width: 243, height: 150)
        case .flowerCrown: return CGSize(width: 252, height: 138)
        case .partyHat: return CGSize(width: 199, height: 235)
        case .pirateHat: return CGSize(width: 253, height: 146)
        case .wizardHat: return CGSize(width: 248, height: 199)
        case .crown: return CGSize(width: 244, height: 170)
        case .sprout: return CGSize(width: 256, height: 177)
        case .cap: return CGSize(width: 256, height: 200)
        case .beret: return CGSize(width: 256, height: 189)
        case .beanie: return CGSize(width: 251, height: 256)
        case .bunnyEars: return CGSize(width: 256, height: 223)
        case .catEars: return CGSize(width: 256, height: 135)
        case .chefHat: return CGSize(width: 256, height: 219)
        case .explorerHat: return CGSize(width: 256, height: 179)
        case .sailorHat: return CGSize(width: 256, height: 161)
        case .graduationCap: return CGSize(width: 256, height: 180)
        case .knightHelmet: return CGSize(width: 223, height: 256)
        case .astronautHelmet: return CGSize(width: 256, height: 163)
        case .halo: return CGSize(width: 256, height: 163)
        case .witchHat: return CGSize(width: 256, height: 227)
        case .dinoHood: return CGSize(width: 256, height: 220)
        case .unicornHorn: return CGSize(width: 256, height: 193)
        case .starTiara: return CGSize(width: 256, height: 172)
        case .rainbowCrown: return CGSize(width: 256, height: 189)
        }
    }

    /// 머리 맞춤: width = 구구 그림 폭 대비 장신구 폭(머리 폭 ≈ 0.48), sink = 장신구 높이 중 머리 윗면 아래로 덮는 비율
    static func fit(_ item: Accessory) -> (width: CGFloat, sink: CGFloat) {
        switch item {
        case .ribbon: return (0.34, 0.30)
        case .flowerCrown: return (0.50, 0.45)
        case .partyHat: return (0.30, 0.12)
        case .pirateHat: return (0.56, 0.35)
        case .wizardHat: return (0.56, 0.22)
        case .crown: return (0.44, 0.25)
        case .sprout: return (0.32, 0.22)
        case .cap: return (0.54, 0.38)
        case .beret: return (0.52, 0.38)
        case .beanie: return (0.52, 0.30)
        case .bunnyEars: return (0.52, 0.26)
        case .catEars: return (0.54, 0.34)
        case .chefHat: return (0.52, 0.26)
        case .explorerHat: return (0.60, 0.36)
        case .sailorHat: return (0.50, 0.36)
        case .graduationCap: return (0.58, 0.34)
        case .knightHelmet: return (0.52, 0.30)
        case .astronautHelmet: return (0.54, 0.36)
        case .halo: return (0.48, 0.04)
        case .witchHat: return (0.58, 0.26)
        case .dinoHood: return (0.56, 0.41)
        case .unicornHorn: return (0.52, 0.36)
        case .starTiara: return (0.48, 0.32)
        case .rainbowCrown: return (0.48, 0.28)
        }
    }

    /// 장신구 자리 — 구구 그림 크기 대비, 그림 중심 기준(y 위가 +)의 중심과 크기.
    /// 게임 속 구구·고도계 아이콘·옷장 미리 보기가 모두 이 계산을 써서 같은 자리에 얹힌다
    static func accessoryPlacement(_ item: Accessory, pose: GuguPose) -> (center: CGPoint, size: CGSize) {
        let px = pixelSize(item)
        let f = fit(item)
        let height = f.width * px.height / px.width
        let top = pose.headTop
        return (CGPoint(x: top.x, y: top.y + height * (0.5 - f.sink)), CGSize(width: f.width, height: height))
    }

    // MARK: - 몸·등 장신구 (가방·망토·날개)

    static func file(_ item: BodyAccessory) -> String {
        switch item {
        case .starBag: return "body_star_bag"
        case .strawberryBag: return "body_strawberry_bag"
        case .bearBag: return "body_bear_bag"
        case .cloudBag: return "body_cloud_bag"
        case .schoolBag: return "body_school_bag"
        case .explorerPack: return "body_explorer_pack"
        case .starCape: return "body_star_cape"
        case .angelWings: return "body_angel_wings"
        case .butterflyWings: return "body_butterfly_wings"
        case .dragonWings: return "body_dragon_wings"
        }
    }

    static func pixelSize(_ item: BodyAccessory) -> CGSize {
        switch item {
        case .starBag: return CGSize(width: 268, height: 258)
        case .strawberryBag: return CGSize(width: 251, height: 268)
        case .bearBag: return CGSize(width: 251, height: 268)
        case .cloudBag: return CGSize(width: 253, height: 268)
        case .schoolBag: return CGSize(width: 268, height: 239)
        case .explorerPack: return CGSize(width: 326, height: 348)
        case .starCape: return CGSize(width: 348, height: 235)
        case .angelWings: return CGSize(width: 348, height: 173)
        case .butterflyWings: return CGSize(width: 348, height: 259)
        case .dragonWings: return CGSize(width: 348, height: 140)
        }
    }

    /// 몸·등 장신구 맞춤: width = 구구 그림 폭 대비 폭, center = 그림 중심 기준(y 위가 +)
    static func bodyPlacement(_ item: BodyAccessory, pose: GuguPose) -> (center: CGPoint, size: CGSize) {
        let px = pixelSize(item)
        let (width, offsetX, offsetY): (CGFloat, CGFloat, CGFloat) = switch item {
        case .starBag:        (0.46, -0.02, -0.20)
        case .strawberryBag:  (0.44, -0.03, -0.20)
        case .bearBag:        (0.44, -0.03, -0.20)
        case .cloudBag:       (0.44, -0.03, -0.20)
        case .schoolBag:      (0.88,  0.00, -0.03)
        case .explorerPack:   (0.88,  0.00, -0.04)
        case .starCape:       (1.02,  0.00, -0.08)
        case .angelWings:     (1.14,  0.00, -0.03)
        case .butterflyWings: (1.12,  0.00, -0.04)
        case .dragonWings:    (1.18,  0.00, -0.02)
        }
        let poseNudgeY: CGFloat = (pose == .jump && item.layer == .front) ? 0.03 : (pose == .jump && item == .starCape ? -0.04 : 0)
        let height = width * px.height / px.width
        return (CGPoint(x: offsetX, y: offsetY + poseNudgeY), CGSize(width: width, height: height))
    }

    static func file(_ item: WardrobeItem) -> String {
        switch item {
        case .head(let a): return file(a)
        case .body(let b): return file(b)
        }
    }

    // MARK: - 원본 px 크기 (크기·비율 계산용)

    static let platformPixels = CGSize(width: 512, height: 200)
    static let stormCloudPixels = CGSize(width: 1200, height: 398)
    static let grassHillPixels = CGSize(width: 290, height: 71)
    static let flagPixels = CGSize(width: 212, height: 283)
    static let boardPixels = CGSize(width: 800, height: 240)
    static let comboFlamePixels = CGSize(width: 230, height: 266)
    static let sparklePixels = CGSize(width: 161, height: 171)
    static let starPixels = CGSize(width: 176, height: 168)
}

/// 게임 화면 색 (Unity Palette)
enum GamePalette {
    /// 결과·쉬는 창 버튼 글자 등 가장 어두운 남색
    static let background = Color(hex: "#141A33")
    static let wall = Color(hex: "#47538A")
    static let correct = Color(hex: "#3DDC84")
    static let wrong = Color(hex: "#FF5A5F")
    static let text = Color(hex: "#F4F6FF")
    static let textDim = Color(hex: "#9AA3C7")
    /// 젤리 창(쉬는 창·결과 창) 몸 색
    static let card = Color(hex: "#232C57")
    static let gold = Color(hex: "#FFD45C")
    /// 그림 외곽선 색 — 밝은 배지·카드 위 글자, 글자 테두리
    static let ink = Color(hex: "#2B2350")
    /// 쉬는 창 [메뉴로 나가기] 회색 젤리
    static let quit = Color(red: 0.72, green: 0.74, blue: 0.80)
}
