import SwiftUI

// 옷 입은 구구 — 구구 그림 위에 쓰고 있는 장신구를 얹는다. 옷장 미리 보기·보물 탭 나 판·홈 마당이 같이 쓴다(계획서 redesign-v1 5-1).
// 장신구 자리는 GameArt.accessoryPlacement(게임 속 구구·고도계와 같은 계산). 모자는 그림 위로 삐져나올 수 있어 잘라 내지 않는다.

struct DressedGugu: View {
    let pose: GameArt.GuguPose
    /// 쓰고 있는 머리 장신구(nil = 맨머리)
    let wearing: Accessory?
    /// 메고·걸치고 있는 몸·등 장신구(가방·망토·날개, nil = 없음)
    var bodyItem: BodyAccessory? = nil
    /// 구구 그림 한 변(pt)
    let size: CGFloat

    var body: some View {
        ZStack {
            if let bodyItem, bodyItem.layer == .behind {
                bodyView(bodyItem)
            }
            GameArt.image(pose.file)
                .resizable()
                .scaledToFit()
                .frame(width: size, height: size)
            if let bodyItem, bodyItem.layer == .front {
                bodyView(bodyItem)
            }
            if let item = wearing {
                let place = GameArt.accessoryPlacement(item, pose: pose)
                GameArt.image(GameArt.file(item))
                    .resizable()
                    .scaledToFit()
                    .frame(width: place.size.width * size, height: place.size.height * size)
                    .offset(x: place.center.x * size, y: -place.center.y * size)
            }
        }
        .frame(width: size, height: size)
    }

    private func bodyView(_ item: BodyAccessory) -> some View {
        let place = GameArt.bodyPlacement(item, pose: pose)
        return GameArt.image(GameArt.file(item))
            .resizable()
            .scaledToFit()
            .frame(width: place.size.width * size, height: place.size.height * size)
            .offset(x: place.center.x * size, y: -place.center.y * size)
    }
}
