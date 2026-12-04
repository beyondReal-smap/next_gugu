import SwiftUI

// 구구 꾸미기(옷장) 화면 (Unity 시험판 WardrobeScreen.cs 이식 → 2.11.0 24종 분류 + 스크롤 그리드 확장)
// 위 [메뉴로]·모은 코인 배지, 제목, 둥근 받침 위 큰 구구(써 보기), 분류 탭(전체·귀요미·모험·스페셜),
// 3열 스크롤 장신구 젤리 카드, 아래 큰 젤리 버튼(사기 / 코인 N개 더 모아요 / 쓰기 / 벗기).
// 규칙·상태는 WardrobeModel, 여기서는 그리기와 누름 연결만.

struct WardrobeView: View {
    let onClose: () -> Void

    @State private var model: WardrobeModel?
    @Environment(PlayRewardsStore.self) private var rewards

    /// 하늘빛 바탕
    static let backdrop = Color(hex: "#CFE9FF")

    var body: some View {
        GeometryReader { geo in
            let insets = geo.safeAreaInsets
            let full = CGSize(width: geo.size.width + insets.leading + insets.trailing,
                              height: geo.size.height + insets.top + insets.bottom)
            let viewport = GameViewport(size: full, safeArea: insets).fittingReferenceHeight()
            ZStack {
                Self.backdrop
                if let model {
                    WardrobeContent(model: model, viewport: viewport, onClose: close)
                }
            }
            .frame(width: full.width, height: full.height)
            .ignoresSafeArea()
        }
        .background(Self.backdrop.ignoresSafeArea())
        .onAppear {
            if model == nil { model = WardrobeModel(rewards: rewards) }
        }
        .onDisappear { model?.teardown() }
    }

    private func close() {
        model?.teardown()
        onClose()
    }
}

private struct WardrobeContent: View {
    let model: WardrobeModel
    let viewport: GameViewport
    let onClose: () -> Void

    private static let cardSize = CGSize(width: 292, height: 242)
    private static let previewSize: CGFloat = 340
    private static let menuLeft: CGFloat = -500
    private static let coinRight: CGFloat = 510
    private static let actionBottom: CGFloat = 54
    private static let actionHeight: CGFloat = 152
    private static let titleHeight: CGFloat = 104
    private static let titleCenter: CGFloat = 192

    /// 카드 파스텔 색 순환(무채색 젤리에 곱함)
    private static let cardColors: [Color] = [
        "#FFC2CC", "#D9F5C5", "#CDEBFF", "#D6D3E6", "#E3D6FF", "#FFF0B3",
    ].map { Color(hex: $0) }

    @State private var category: WardrobeCategory = .all
    @State private var titleGrow: CGFloat = 0
    @State private var actionGrow: CGFloat = 0

    var body: some View {
        let u = viewport.unit
        let safe = viewport.safeRect
        let topLimit = safe.minY + 250 * u + titleGrow
        let bottomLimit = safe.maxY - (Self.actionBottom + Self.actionHeight + 26) * u - actionGrow
        let middleH = max(200, bottomLimit - topLimit)

        ZStack {
            topRow(u)

            VStack(spacing: 18 * u) {
                preview(u)
                    .padding(.top, 12 * u)
                categoryBar(u)
                ScrollView {
                    let columns = Array(repeating: GridItem(.fixed((Self.cardSize.width + 26) * u), spacing: 14 * u), count: 3)
                    LazyVGrid(columns: columns, spacing: 14 * u) {
                        ForEach(cardFaces) { face in
                            card(face, u)
                        }
                    }
                    .padding(.vertical, 12 * u)
                    .padding(.horizontal, 12 * u)
                }
                .scrollIndicators(.hidden)
                .frame(maxWidth: 1020 * u)
                .frame(maxHeight: .infinity)
            }
            .frame(width: 1040 * u, height: middleH)
            .position(x: safe.midX, y: topLimit + middleH / 2)
        }
        .frame(width: viewport.size.width, height: viewport.size.height)
        .overlay(alignment: .top) { title(u) }
        .overlay(alignment: .bottom) { actionButton(u) }
    }

    private func title(_ u: CGFloat) -> some View {
        WordWrappedText(String(localized: "구구 꾸미기"))
            .font(.board(.extrabold, 76 * u))
            .foregroundStyle(GamePalette.ink)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .frame(width: 1000 * u)
            .frame(minHeight: Self.titleHeight * u)
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { max(0, $0.size.height - Self.titleHeight * u) } action: { titleGrow = $0 }
            .padding(.top, viewport.safeArea.top + (Self.titleCenter - Self.titleHeight / 2) * u)
            .accessibilityAddTraits(.isHeader)
    }

    // MARK: - 위 줄: 돌아가기 · 모은 코인

    private func topRow(_ u: CGFloat) -> some View {
        ZStack {
            Button {
                Haptics.impact(.light)
                onClose()
            } label: {
                Text("메뉴로")
                    .font(.board(.extrabold, 50 * u))
                    .foregroundStyle(GamePalette.ink)
                    .fixedSize()
                    .padding(.horizontal, 30 * u)
                    .frame(minWidth: 260 * u, minHeight: HudBadgeState.height * u)
                    .background { PillBackground() }
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .frame(width: 520 * u, alignment: .leading)
            .position(viewport.safeTop(x: Self.menuLeft + 260, y: PauseLayout.hudRowY))

            HudBadgeView(state: model.starsBadge, icon: "icon_coin", width: 280, unit: u)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Text("모은 코인 \(model.stars)개"))
                .frame(width: 520 * u, alignment: .trailing)
                .position(viewport.safeTop(x: Self.coinRight - 260, y: PauseLayout.hudRowY))
        }
    }

    // MARK: - 큰 구구(써 보기)

    private func preview(_ u: CGFloat) -> some View {
        let size = Self.previewSize * u
        return ZStack {
            Circle()
                .fill(Color.white.opacity(0.6))
                .frame(width: size + 52 * u, height: size + 52 * u)
                .offset(y: -8 * u)
            DressedGugu(pose: .happy, wearing: model.previewWearing, bodyItem: model.previewBody, size: size)
                .cardBreathing(phase: 0)
                .scaleEffect(model.previewScale)
        }
        .frame(height: size + 64 * u)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(previewLabel))
        .accessibilityIdentifier("wardrobe.preview")
    }

    private var previewLabel: String {
        let parts: [String] = [
            model.previewWearing.map { WardrobeContent.name($0) },
            model.previewBody.map { WardrobeContent.name($0) },
        ].compactMap { $0 }
        guard !parts.isEmpty else { return String(localized: "구구 — 맨머리") }
        return String(localized: "구구 — \(parts.joined(separator: ", "))")
    }

    // MARK: - 분류 탭

    private func categoryBar(_ u: CGFloat) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 12 * u) {
                ForEach(WardrobeCategory.allCases) { cat in
                    let selected = category == cat
                    Button {
                        Haptics.selection()
                        category = cat
                    } label: {
                        Text(Self.categoryTitle(cat))
                            .font(.board(.extrabold, 40 * u))
                            .foregroundStyle(GamePalette.ink)
                            .fixedSize()
                            .padding(.horizontal, 24 * u)
                            .padding(.vertical, 14 * u)
                            .background(Capsule().fill(selected ? GamePalette.gold : Color.white.opacity(0.75)))
                            .overlay(Capsule().strokeBorder(GamePalette.ink, lineWidth: (selected ? 6 : 3.5) * u))
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
            .padding(.horizontal, 20 * u)
        }
        .frame(maxWidth: 1040 * u)
    }

    private static func categoryTitle(_ cat: WardrobeCategory) -> String {
        switch cat {
        case .all: return String(localized: "전체")
        case .cute: return String(localized: "귀요미")
        case .adventure: return String(localized: "모험")
        case .special: return String(localized: "스페셜")
        case .bag: return String(localized: "가방")
        case .capeWing: return String(localized: "망토·날개")
        }
    }

    // MARK: - 장신구 카드

    private struct CardFace: Identifiable, Equatable {
        let id: WardrobeItem
        let owned: Bool
        let selected: Bool
        let cannotAfford: Bool
        let priceText: String
    }

    private var cardFaces: [CardFace] {
        category.allItems.map { item in
            CardFace(id: item, owned: model.owns(item), selected: model.selectedItem == item,
                     cannotAfford: model.cannotAfford(item), priceText: priceText(item))
        }
    }

    private func card(_ face: CardFace, _ u: CGFloat) -> some View {
        let item = face.id
        let w = Self.cardSize.width * u
        let h = Self.cardSize.height * u
        let owned = face.owned
        let selected = face.selected
        return Button {
            model.select(item)
        } label: {
            ZStack {
                if selected {
                    GameArt.image("card_jelly")
                        .resizable()
                        .frame(width: w + 26 * u, height: h + 26 * u)
                }
                GameArt.image("card_jelly")
                    .resizable()
                    .colorMultiply(Self.cardColors[item.colorIndex % Self.cardColors.count])
                    .frame(width: w, height: h)
                GameArt.image(GameArt.file(item))
                    .resizable()
                    .scaledToFit()
                    .frame(width: 176 * u, height: 112 * u)
                    .offset(y: -34 * u)
                if owned {
                    WordWrappedText(face.priceText)
                        .font(.board(.extrabold, WardrobeCard.fontSize * u))
                        .foregroundStyle(GamePalette.ink)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(width: WardrobeCard.ownedTextWidth * u)
                        .offset(y: 62 * u)
                } else {
                    GameArt.image("icon_coin")
                        .resizable()
                        .scaledToFit()
                        .frame(width: 50 * u, height: 50 * u)
                        .offset(x: -50 * u, y: 64 * u)
                    Text(face.priceText)
                        .font(.board(.extrabold, WardrobeCard.fontSize * u))
                        .foregroundStyle(face.cannotAfford ? GamePalette.wrong : GamePalette.ink)
                        .fixedSize()
                        .frame(width: WardrobeCard.priceTextWidth * u, height: 70 * u, alignment: .leading)
                        .offset(x: 50 * u, y: 62 * u)
                }
            }
            .frame(width: w + 26 * u, height: h + 26 * u)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("\(WardrobeContent.name(item)), \(face.priceText)"))
        .accessibilityAddTraits(selected ? .isSelected : [])
        .accessibilityIdentifier("wardrobe.card.\(Self.cardId(item))")
    }

    private static func cardId(_ item: WardrobeItem) -> String {
        switch item {
        case .head(let a): return String(describing: a)
        case .body(let b): return String(describing: b)
        }
    }

    private func priceText(_ item: WardrobeItem) -> String {
        if model.isEquipped(item) { return String(localized: "쓰는 중") }
        if model.owns(item) { return String(localized: "가짐") }
        return "\(item.price)"
    }

    // MARK: - 아래 큰 버튼

    private func actionButton(_ u: CGFloat) -> some View {
        JellyButton(title: model.actionTitle, color: actionColor, textColor: GamePalette.ink,
                    fontSize: 60, jellyScale: 0.75, minHeight: Self.actionHeight, unit: u, action: model.pressAction)
            .frame(width: 860 * u)
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { max(0, $0.size.height - Self.actionHeight * u) } action: { actionGrow = $0 }
            .offset(x: CGFloat(model.actionShakeX) * u)
            .padding(.bottom, viewport.safeArea.bottom + Self.actionBottom * u)
            .accessibilityIdentifier("wardrobe.action")
    }

    private var actionColor: Color {
        switch model.action {
        case .buy, .wear: return GamePalette.correct
        case .takeOff: return GamePalette.gold
        case .none, .needMore: return GamePalette.quit
        }
    }

    /// 장신구 표시 이름(읽어 주기용)
    static func name(_ item: Accessory) -> String {
        switch item {
        case .ribbon: return String(localized: "빨간 리본")
        case .flowerCrown: return String(localized: "꽃 화관")
        case .partyHat: return String(localized: "파티 모자")
        case .pirateHat: return String(localized: "해적 모자")
        case .wizardHat: return String(localized: "마법사 모자")
        case .crown: return String(localized: "황금 왕관")
        case .sprout: return String(localized: "새싹 잎사귀")
        case .cap: return String(localized: "야구 모자")
        case .beret: return String(localized: "화가 베레모")
        case .beanie: return String(localized: "방울 비니")
        case .bunnyEars: return String(localized: "토끼 귀 머리띠")
        case .catEars: return String(localized: "고양이 귀 머리띠")
        case .chefHat: return String(localized: "요리사 모자")
        case .explorerHat: return String(localized: "탐험가 모자")
        case .sailorHat: return String(localized: "선원 모자")
        case .graduationCap: return String(localized: "학사모")
        case .knightHelmet: return String(localized: "기사 투구")
        case .astronautHelmet: return String(localized: "우주 헬멧")
        case .halo: return String(localized: "천사 링")
        case .witchHat: return String(localized: "호박 마녀 모자")
        case .dinoHood: return String(localized: "공룡 모자")
        case .unicornHorn: return String(localized: "유니콘 화관")
        case .starTiara: return String(localized: "별빛 티아라")
        case .rainbowCrown: return String(localized: "무지개 왕관")
        }
    }

    static func name(_ item: BodyAccessory) -> String {
        switch item {
        case .starBag: return String(localized: "별 크로스백")
        case .strawberryBag: return String(localized: "딸기 크로스백")
        case .bearBag: return String(localized: "곰돌이 가방")
        case .cloudBag: return String(localized: "구름 크로스백")
        case .schoolBag: return String(localized: "학교 책가방")
        case .explorerPack: return String(localized: "탐험가 배낭")
        case .starCape: return String(localized: "별빛 망토")
        case .angelWings: return String(localized: "천사 날개")
        case .butterflyWings: return String(localized: "나비 날개")
        case .dragonWings: return String(localized: "아기 용 날개")
        }
    }

    static func name(_ item: WardrobeItem) -> String {
        switch item {
        case .head(let a): return name(a)
        case .body(let b): return name(b)
        }
    }
}

/// 장신구 카드 글(설계 px) — 가장 긴 "쓰는 중·가짐"·값이 칸에 한 줄로 드는지는 CanvasTextFitTests 가 잰다
enum WardrobeCard {
    static let fontSize: CGFloat = 50
    static let ownedTextWidth: CGFloat = 280
    static let priceTextWidth: CGFloat = 140
}
