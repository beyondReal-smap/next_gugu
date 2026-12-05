import SwiftUI

// 게임 문 — 홈 아래 두 장(구구 계단·구구 몬스터, 계획서 redesign-v1 3-2, V1 shots/01-home.png).
// 위는 게임 그림(문 그림 + 주인공, 고정 크기 그림 칸), 아래는 sun 이름판 "▶ 구구 계단"(낱말 단위로 감김).
// 왼쪽 위 칩: 무료 "10문제 체험", 이용권 🏆 최고 기록(0 이면 없음). 두 장은 같은 줄이라 이름판이 늘어나 키를 맞춘다(3-0).
// 주인공 그림은 천천히 숨쉰다(cardBreathing — 동작 줄이기면 멈춤, 덮여 있으면 쉼).

struct GameDoor: View {
    let door: HomeYard.Door
    /// 다른 화면이 홈을 덮고 있음 — 숨쉬기를 쉰다
    let paused: Bool
    /// 키 큰 화면에서 남는 높이로 그림 칸을 늘리는 양(HomeFill) — 두 문에 같은 값을 줘 높이를 맞춘다
    var artGrowth: CGFloat = 0
    let action: () -> Void

    /// 그림 칸 기본 높이 — 그림이라 글꼴로는 바꾸지 않는다(글은 이름판이 받는다)
    static let artHeight: CGFloat = 138
    /// 키 큰 화면에서 그림 칸이 늘 수 있는 끝(V1 시안 높이)
    static let artMaxHeight: CGFloat = 164

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 28, style: .continuous)
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            VStack(spacing: 0) {
                // 칩은 그림 칸 위에 얹되 겹침(overlay)이 아니라 같은 ZStack 에 둔다 — 문 폭을 정할 때 칩의 가장 긴 낱말 폭도 세어
                // 문 두 장이 나란히 들어가는지 고른다(HomeView doors, 3-0)
                ZStack(alignment: .topLeading) {
                    art
                        .frame(maxWidth: .infinity)
                        .frame(height: Self.artHeight + artGrowth)
                        .clipped()
                    if let chip = door.chip { chipView(chip).padding(10) }
                }
                namePlate
            }
            .frame(maxHeight: .infinity)
            .background(doorBackground)
            .clipShape(shape)
            .overlay(shape.strokeBorder(Color.world.line, lineWidth: 3))
            .background(shape.fill(Color.world.line).offset(y: 6))
            .contentShape(shape)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text(label))
        .accessibilityHint(Text(door.game.desc))
        .accessibilityIdentifier("home.door.\(door.game.rawValue)")
    }

    private var label: String {
        guard let chip = door.chip else { return door.game.title }
        return "\(door.game.title), \(chipSpoken(chip))"
    }

    private var doorBackground: LinearGradient {
        switch door.game {
        case .stairs: return World.stairsDoor
        case .monster: return World.monsterDoor
        case .bingo: return World.bingoDoor
        case .train: return World.trainDoor
        }
    }

    /// 칩 낭독 — 최고 기록은 단위까지 말한다(구구 계단 칸, 구구 몬스터 마리, 구구 빙고 줄, 구구 기차 기차 칸)
    private func chipSpoken(_ chip: HomeYard.DoorChip) -> String {
        switch chip {
        case .trial(let questions): return String(localized: "\(questions)문제 체험")
        case .best(let n):
            switch door.game {
            case .stairs: return String(localized: "최고 \(n)칸", comment: "홈 게임 문 낭독 — 구구 계단 최고 기록")
            case .monster: return String(localized: "최고 \(n)마리", comment: "홈 게임 문 낭독 — 구구 몬스터 최고 기록")
            case .bingo: return String(localized: "최고 \(n)줄", comment: "홈 게임 문 낭독 — 구구 빙고 최고 기록")
            case .train: return String(localized: "최고 기차 \(n)칸", comment: "홈 게임 문 낭독 — 구구 기차 최고 기록(기차 칸 수). 계단의 \"최고 %lld칸\"과 다른 원문")
            }
        }
    }

    // MARK: - 그림 칸 (V1 배치: 계단 = 문 왼쪽 + 점프하는 구구 오른쪽, 몬스터 = 숲 문 + 초록·분홍 몬스터)

    @ViewBuilder
    private var art: some View {
        switch door.game {
        case .stairs:
            ZStack(alignment: .topLeading) {
                WorldArt.portalStairs.image
                    .frame(width: 148)
                    .offset(x: -12, y: 14)
                Color.clear
            }
            .overlay(alignment: .topTrailing) {
                GameArt.image(GameArt.GuguPose.jump.file).resizable().scaledToFit()
                    .frame(width: 100)
                    .cardBreathing(phase: 0, paused: paused)
                    .offset(x: 4, y: 20)
                    .accessibilityHidden(true)
            }
        case .monster:
            ZStack(alignment: .top) {
                WorldArt.portalForest.image
                    .frame(width: 156)
                    .offset(y: 6)
                Color.clear
            }
            .overlay(alignment: .top) {
                GameArt.image(GameArt.monsterFile(.green)).resizable().scaledToFit()
                    .frame(width: 96)
                    .cardBreathing(phase: Motion.cardBreathPhaseStep, paused: paused)
                    .offset(x: -14, y: 40)
                    .accessibilityHidden(true)
            }
            .overlay(alignment: .topTrailing) {
                GameArt.image(GameArt.monsterFile(.pink)).resizable().scaledToFit()
                    .frame(width: 62)
                    .offset(x: 12, y: 74)
                    .accessibilityHidden(true)
            }
        case .bingo:
            ZStack(alignment: .center) {
                WorldArt.portalBingo.image
                    .frame(width: 146)
                    .offset(x: -10, y: 8)
                Color.clear
            }
            .overlay(alignment: .topTrailing) {
                GameArt.image("bingo_stamp").resizable().scaledToFit()
                    .frame(width: 66)
                    .cardBreathing(phase: Motion.cardBreathPhaseStep * 2, paused: paused)
                    .offset(x: -16, y: 26)
                    .accessibilityHidden(true)
            }
        case .train:
            ZStack(alignment: .center) {
                WorldArt.portalTrain.image
                    .frame(width: 150)
                    .offset(x: -6, y: 8)
                Color.clear
            }
            .overlay(alignment: .topTrailing) {
                GameArt.image(GameArt.monsterFile(.purple)).resizable().scaledToFit()
                    .frame(width: 58)
                    .cardBreathing(phase: Motion.cardBreathPhaseStep * 3, paused: paused)
                    .offset(x: -8, y: 18)
                    .accessibilityHidden(true)
            }
        }
    }

    private func chipView(_ chip: HomeYard.DoorChip) -> some View {
        HStack(spacing: 3) {
            if case .best = chip {
                WorldArt.iconTrophy.image.frame(width: 18, height: 18)
            }
            WordWrappedText(chipText(chip))
                .font(.suite(.heavy, 13))
                .foregroundStyle(World.ink)
                .monospacedDigit()
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.leading, 6).padding(.trailing, 9).padding(.vertical, 3)
        .frame(minHeight: 28)
        // 모서리 14 고정 — 기본 크기(높이 28)에서는 알약 그대로, 큰 글꼴에서 두 줄로 감기면 알약 모서리가 글 귀퉁이를 덮지 않게
        .background(RoundedRectangle(cornerRadius: 14).fill(Color.white.opacity(0.92)))
        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(Color.world.line, lineWidth: 2))
        .accessibilityHidden(true)
    }

    private func chipText(_ chip: HomeYard.DoorChip) -> String {
        switch chip {
        case .trial(let questions): return String(localized: "\(questions)문제 체험")
        case .best(let n): return "\(n)"
        }
    }

    // MARK: - 이름판

    private var namePlate: some View {
        HStack(spacing: 8) {
            PlayTriangle()
                .fill(World.ink)
                .frame(width: 13, height: 18)
                .accessibilityHidden(true)
            WordWrappedText(door.game.title)
                .font(.suite(.heavy, 18))
                .foregroundStyle(World.ink)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 8).padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 50, maxHeight: .infinity)
        .background(Color.world.sun)
        .overlay(alignment: .top) { Rectangle().fill(Color.world.line).frame(height: 3) }
    }
}
