import SwiftUI

// 홈 「구구네 마당」 (계획서 redesign-v1 3-2, V1 shots/01-home.png·01-home-night.png·01-home-vi.png).
// 블록: 머리 줄(연속 칩 · 코인 칩 · 보호자 열쇠) → 마당 장면(하늘·구름·새·무지개·집·언덕, 옷 입은 구구 + Lv 딱지 + 옷걸이, 오늘의 섬 말풍선)
// → 미션 판(구슬 3개 + 보물상자 + 이번 주 도장) → 게임 문 두 장 → (탭 바는 MainTabView).
// 누르는 곳: 말풍선 → 지도 탭 + 섬 시트, 구슬 → 그 게임, 보물상자(준비됐을 때만), 게임 문 → 게임, 옷걸이 → 옷장. 칩·Lv 딱지는 단추가 아니다.
// 390×844 기본 글꼴은 스크롤 없이 들어가고, SE·큰 글꼴은 세로 스크롤로 넘친다(장면을 줄여 맞추지 않는다).
// 더 긴 화면(Pro Max·iPad 세로)은 남는 높이를 문 그림 칸 → 블록 사이 간격 순으로 나눠 아래가 비지 않게 한다(HomeFill).
// 넘침 규칙(3-0): 같은 줄의 칩·구슬·문은 높이를 맞추고, 안 들어가면 줄을 바꾼다(글자를 줄이거나 자르지 않는다).

struct HomeView: View {
    @Environment(GameStore.self) private var game
    @Environment(SessionStore.self) private var session
    @Environment(PlayRewardsStore.self) private var playRewards
    @Environment(PremiumStore.self) private var premium
    @Environment(Router.self) private var router
    /// 앱으로 돌아올 때마다 다시 그린다 — 그사이 날짜가 바뀌었으면 새 미션·연속 기록을 읽는다(HomeYard 는 그리는 순간의 오늘 기준)
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.dynamicTypeSize) private var typeSize

    /// 언덕 꼭대기 y(마당 좌표) — 장면 아래쪽에서 잰다. 장면이 커지면(큰 글꼴) 언덕도 따라 내려간다
    @State private var hillTop: CGFloat = 0

    /// 언덕 꼭대기가 장면 아래 끝보다 위로 올라오는 높이(V1: 장면 아래 312, 언덕 262)
    private static let hillRise: CGFloat = 52

    /// 스크롤 칸의 보이는 높이와 늘리기 전 내용 높이(잰 높이 − 지금 늘린 양). 재기 전에는 nil 이라 늘리지 않는다
    @State private var room: HomeFill.Room?
    /// 게임 문 줄 수 — 나란히 1, 낱말이 한 장 폭에 안 들어가 세로로 쌓이면 2(doors 가 잰 값)
    @State private var doorRows = 1

    var body: some View {
        let yard = HomeYard(state: game.state, rewards: playRewards.rewards, isPremium: premium.isPremium, now: Date())
        // 문이 세로 두 줄이면 그림 칸을 늘린 만큼 내용이 두 배로 길어진다
        let fill = HomeFill(room: room, doorRows: doorRows)
        ScrollView {
            VStack(spacing: HomeFill.blockSpacing + fill.gap) {
                header(yard)
                scene(yard)
                    .padding(.top, fill.scene)   // 간격 상한을 넘는 높이 — 장면 위 하늘이 늘고 구구·집·언덕은 아래에 붙어 있다
                    .onGeometryChange(for: CGFloat.self) { $0.frame(in: .named(Self.space)).maxY } action: {
                        hillTop = $0 - Self.hillRise
                    }
                DailyMissionsCard(yard: yard) { router.open($0) }
                doors(yard, artGrowth: fill.art)
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)   // 지도·보물 머리와 같은 위 여백 — 탭을 바꿔도 보호자 열쇠가 같은 자리에 있다
            .padding(.bottom, HomeFill.bottomPadding + fill.bottom)
            .readableWidth()
            // 하늘·언덕은 읽기 폭(640) 밖 화면 끝까지
            .background(alignment: .top) { YardBackdrop(hillTop: hillTop) }
            .coordinateSpace(.named(Self.space))
        }
        .scrollBounceBehavior(.basedOnSize)
        .scrollIndicators(.hidden)
        // 보이는 높이와 내용 높이를 한 번에 잰다. containerSize 는 이미 상태 표시줄·탭 바 안쪽 높이다(contentInsets 를 또 빼지 않는다).
        // 늘린 양을 빼서 자연 높이로 되돌려 두므로 늘린 뒤 다시 재도 같은 값이 나와 멈춘다(1pt 안쪽 반올림 차이는 무시)
        .onScrollGeometryChange(for: HomeFill.Room.self) { geo in
            HomeFill.Room(viewport: geo.containerSize.height,
                          natural: geo.contentSize.height - fill.total(doorRows: doorRows))
        } action: { _, measured in
            if let room, room.isClose(to: measured) { return }
            room = measured
        }
        // 내용 위·아래로 당겨도 하늘·풀밭이 이어지게
        .background {
            VStack(spacing: 0) {
                Color.world.sky1
                Color.world.grass2
            }
            .ignoresSafeArea()
        }
        // 스크롤한 내용이 상태 표시줄 글자 밑으로 비치지 않게 그 자리를 하늘 윗색으로 덮는다
        .safeAreaInset(edge: .top, spacing: 0) {
            Color.clear.frame(height: 0)
                .background(Color.world.sky1.ignoresSafeArea(edges: .top))
        }
    }

    private static let space = "yard"

    /// 게임·세션·옷장이 홈을 덮거나 다른 탭이 보이는 동안은 문 그림 숨쉬기를 쉰다
    private var covered: Bool {
        router.minigame != nil || router.wardrobeOpen || session.active != nil || router.tab != .home
    }

    // MARK: - 머리 줄

    /// 한 줄에 다 들어가면 [연속 코인 … 열쇠], 아니면 칩 줄 아래 열쇠, 그래도 넘치면 하나씩. 같은 줄이면 키를 맞춘다(3-0)
    private func header(_ yard: HomeYard) -> some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) {
                streakChip(yard.streak)
                coinChip(yard.coins)
                Spacer(minLength: 8)
                GuardianKeyButton()
            }
            .fixedSize(horizontal: false, vertical: true)
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    streakChip(yard.streak)
                    coinChip(yard.coins)
                }
                .fixedSize(horizontal: false, vertical: true)
                GuardianKeyButton()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            VStack(alignment: .leading, spacing: 10) {
                streakChip(yard.streak)
                coinChip(yard.coins)
                GuardianKeyButton()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    /// 끊긴 연속 기록은 0일째 + 불 꺼진 그림 — 오늘 다시 시작하게 한다
    private func streakChip(_ streak: Int) -> some View {
        WorldChip(text: String(localized: "\(streak)일째", comment: "홈 연속 칩 — 연속 학습 일수")) {
            GameArt.image("combo_flame").resizable().scaledToFit()
                .frame(width: 22, height: 22)
                .grayscale(streak > 0 ? 0 : 1)
                .opacity(streak > 0 ? 1 : 0.45)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(streak > 0 ? Text("\(streak)일 연속 학습 중") : Text("연속 학습 기록 없음, 오늘 시작해요"))
        .accessibilityIdentifier("home.streak")
    }

    private func coinChip(_ coins: Int) -> some View {
        WorldChip(text: coins.formatted()) {
            GameArt.image("icon_coin").resizable().scaledToFit().frame(width: 22, height: 22)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("코인 \(coins)개", comment: "홈 코인 칩 낭독 — 옷장 화폐 잔고"))
        .accessibilityIdentifier("home.coins")
    }

    // MARK: - 마당 장면

    /// 왼쪽 구구(+ Lv 딱지·옷걸이), 오른쪽 말풍선 + 집. 구구 옆 칸에 말풍선 글의 가장 긴 낱말이 안 들어가면
    /// 말풍선을 위 한 줄 전체로 올린다 — 좁은 칸에서는 낱말이 가운데서 잘려 감겼다(id "perkalia/n 7!" SE 기본 글꼴·xLarge).
    /// 접근성 큰 글꼴은 늘 위로 올린다(Lv 딱지·옷걸이가 구구 아래 줄로 내려가 구구 칸이 넓다)
    @ViewBuilder
    private func scene(_ yard: HomeYard) -> some View {
        let bubble = TodayBubble(today: yard.today) { router.openIsland(yard.bubble) }
        let stacked = VStack(alignment: .trailing, spacing: 4) {
            bubble
            HStack(alignment: .bottom, spacing: 0) {
                guguColumn(level: yard.level)
                Spacer(minLength: 0)
                house
            }
        }
        Group {
            if typeSize.isAccessibilitySize {
                stacked
            } else {
                ViewThatFits(in: .horizontal) {
                    HStack(alignment: .bottom, spacing: 0) {
                        guguColumn(level: yard.level)
                        VStack(alignment: .trailing, spacing: -24) {   // 집 지붕이 말풍선 밑으로 살짝 들어간다(말풍선이 위)
                            bubble.zIndex(1)
                            house
                        }
                        .frame(maxWidth: .infinity, alignment: .trailing)
                    }
                    stacked
                }
            }
        }
        .background(alignment: .topLeading) {
            // 하늘 장식 — 장면 왼쪽 위 기준(묶음 안에서도 왼쪽 위 기준이어야 새가 구름 가운데로 끌려가지 않는다)
            ZStack(alignment: .topLeading) {
                GameArt.image("sky_cloud_puff").resizable().scaledToFit()
                    .frame(width: 120).opacity(0.9)
                    .offset(x: -46, y: 4)
                GameArt.image("sky_bird").resizable().scaledToFit()
                    .frame(width: 34)
                    .offset(x: 102, y: 16)
            }
            .accessibilityHidden(true)
        }
        .background(alignment: .bottomLeading) {
            // 구구 발밑 꽃 덤불 — 언덕 위
            GameArt.image("grass_hill").resizable().scaledToFit()
                .frame(width: 120)
                .offset(x: -36, y: 34)
                .accessibilityHidden(true)
        }
    }

    /// 옷 입은 구구 + 발밑 Lv 딱지 + 옆 옷걸이 단추.
    /// 접근성 큰 글꼴에서는 Lv 딱지가 길어져 옷걸이에 가리므로(vi "Cấp 8" AX5) 둘을 구구 아래 한 줄로 내린다
    @ViewBuilder
    private func guguColumn(level: Int) -> some View {
        let gugu = DressedGugu(pose: .happy, wearing: playRewards.equipped, bodyItem: playRewards.equippedBody, size: 138)
            .padding(.top, 22)   // 모자가 머리 줄에 닿지 않게
            .accessibilityHidden(true)
        if typeSize.isAccessibilitySize {
            VStack(alignment: .leading, spacing: 6) {
                gugu
                HStack(spacing: 8) {
                    levelBadge(level)
                    hangerButton
                }
            }
        } else {
            gugu
                .overlay(alignment: .bottomLeading) {
                    levelBadge(level).offset(x: 6, y: 4)
                }
                .overlay(alignment: .bottomTrailing) {
                    hangerButton.offset(x: 26, y: -16)
                }
                .padding(.trailing, 4)
        }
    }

    private func levelBadge(_ level: Int) -> some View {
        Text("Lv.\(level)")
            .font(.suite(.heavy, 14))
            .foregroundStyle(World.ink)
            .monospacedDigit()
            .fixedSize()
            .padding(.horizontal, 10).padding(.vertical, 4)
            .background(Capsule().fill(Color.world.lav))
            .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2.5))
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text("레벨 \(level)", comment: "홈 구구 발밑 레벨 딱지 낭독"))
    }

    private var hangerButton: some View {
        Button {
            Haptics.impact(.light)
            router.openWardrobe()
        } label: {
            GameArt.image("icon_hanger").resizable().scaledToFit()
                .frame(width: 30, height: 30)
                .frame(width: 50, height: 50)
                .background {
                    Circle().fill(Color.world.line).offset(y: 4)
                    Circle().fill(Color.world.paper)
                    Circle().strokeBorder(Color.world.line, lineWidth: 3)
                }
                .contentShape(Circle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text("옷장 열기"))
        .accessibilityIdentifier("home.hanger")
    }

    /// 구구네 집 + 뒤 무지개
    private var house: some View {
        WorldArt.houseGugu.image
            .frame(width: 116)
            .background(alignment: .topTrailing) {
                GameArt.image("sky_rainbow").resizable().scaledToFit()
                    .frame(width: 150).opacity(0.75)
                    .offset(x: 38, y: -12)
                    .accessibilityHidden(true)
            }
            .offset(y: 8)
    }

    // MARK: - 게임 문

    /// 앞 두 장(구구 계단·구구 몬스터)은 나란히(안 들어가면 세로), 3번째 문(구구 빙고)은 아래 전체 폭으로 균형 배치.
    /// 낱말이 한 장 폭에 안 들어가 세로로 쌓이면 3줄, 나란히면 2줄(HomeFill 이 줄 수를 쓴다)
    private func doors(_ yard: HomeYard, artGrowth: CGFloat) -> some View {
        let pair = Array(yard.doors.prefix(2))
        let extra = Array(yard.doors.dropFirst(2))
        return VStack(spacing: 14) {
            TileGrid(maxColumns: 2, spacing: 14) {
                ForEach(pair, id: \.game) { door in
                    GameDoor(door: door, paused: covered, artGrowth: artGrowth) { router.open(door.game) }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .onGeometryChange(for: Bool.self) { $0.frame(in: .named(Self.doorsSpace)).minY > 1 } action: { below in
                            if door.game == pair.last?.game { doorRows = (below ? 2 : 1) + extra.count }
                        }
                }
            }
            .coordinateSpace(.named(Self.doorsSpace))
            ForEach(extra, id: \.game) { door in
                GameDoor(door: door, paused: covered, artGrowth: artGrowth) { router.open(door.game) }
                    .frame(maxWidth: .infinity)
            }
        }
    }

    private static let doorsSpace = "doors"
}

// MARK: - 키 큰 화면 채우기

/// 내용이 보이는 높이보다 짧을 때 남는 높이를 나눠 주는 양(대표님 지시 A, 2026-11-24).
/// 남는 높이는 먼저 게임 문 그림 칸에(138 → 시안 164, 두 문 같은 높이), 그래도 남으면 블록 사이 간격 넷
/// (머리 줄↔마당↔미션 판↔게임 문↔탭 바)에 고르게 준다. 간격 하나의 실제 크기는 48 을 넘지 않고(대표님 결정 2026-11-25,
/// iPad 에서 92pt 까지 벌어져 휑했다), 그 상한 때문에 남는 높이는 마당 장면 위 하늘에 더한다.
/// 내용이 더 길면(SE·큰 글꼴) 0 — 지금처럼 스크롤한다.
struct HomeFill: Equatable {
    /// 잰 값 — 보이는 높이와 늘리기 전 내용 높이
    struct Room: Equatable {
        var viewport: CGFloat
        var natural: CGFloat

        /// 1pt 안쪽 차이는 같은 값으로 본다 — 픽셀 반올림으로 늘림 ↔ 재기가 서로 흔들지 않게
        func isClose(to other: Room) -> Bool {
            abs(viewport - other.viewport) < 1 && abs(natural - other.natural) < 1
        }
    }

    /// 문 그림 칸 하나에 더하는 높이
    private(set) var art: CGFloat = 0
    /// 블록 사이 간격 셋(머리↔마당↔미션 판↔문) 하나에 더하는 높이
    private(set) var gap: CGFloat = 0
    /// 문 ↔ 탭 바 아래 여백에 더하는 높이
    private(set) var bottom: CGFloat = 0
    /// 간격 상한 때문에 남아 마당 장면(위 하늘)에 더하는 높이
    private(set) var scene: CGFloat = 0

    static let gapCount: CGFloat = 4
    /// 블록 사이 기본 간격(VStack spacing)과 내용 아래 기본 안쪽 여백
    static let blockSpacing: CGFloat = 10
    static let bottomPadding: CGFloat = 16
    /// 간격 하나의 실제 크기 상한. 아래 여백은 안쪽 여백 + restingSlack(내용 아래 남겨 두는 빈칸)까지가 실제 간격이다
    static let maxGap: CGFloat = 48
    /// 기준 화면(390×844 기본 글꼴)에 이미 남는 아래 여백(ko 에서 잰 23⅓ 을 올림) — 이만큼은 채우지 않아
    /// 그 화면은 시안 비교 캡처(compare/ios/01-home.png)와 같다. 더 긴 화면에서도 이 여백은 아래에 그대로 남는다
    static let restingSlack: CGFloat = 24

    /// - doorRows: 문 줄 수(나란히 1, 낱말이 안 들어가 세로로 쌓이면 2) — 그림 칸이 늘면 내용이 줄 수만큼 길어진다
    init(room: Room?, doorRows: Int) {
        guard let room else { return }
        let spare = room.viewport - room.natural - Self.restingSlack
        guard spare > 0 else { return }
        let rows = CGFloat(doorRows)
        art = min(spare / rows, GameDoor.artMaxHeight - GameDoor.artHeight)
        let share = (spare - art * rows) / Self.gapCount
        gap = min(share, max(0, Self.maxGap - Self.blockSpacing))
        bottom = min(share, max(0, Self.maxGap - Self.bottomPadding - Self.restingSlack))
        scene = spare - art * rows - gap * (Self.gapCount - 1) - bottom
    }

    /// 늘린 양의 합 — 잰 내용 높이에서 빼면 자연 높이
    func total(doorRows: Int) -> CGFloat { art * CGFloat(doorRows) + gap * (Self.gapCount - 1) + bottom + scene }
}

// MARK: - 하늘·언덕 바탕

/// 마당 바탕 — 하늘 그라데이션 위에 hillTop 부터 둥근 언덕(grass → grass2, 위 테두리 line). 폭은 화면 끝까지
private struct YardBackdrop: View {
    let hillTop: CGFloat

    var body: some View {
        ZStack(alignment: .top) {
            World.skyGradient
            WorldHill()
                .fill(LinearGradient(colors: [Color.world.grass, Color.world.grass2],
                                     startPoint: .top, endPoint: UnitPoint(x: 0.5, y: 0.35)))
                .overlay(WorldHill(edgeOnly: true).stroke(Color.world.line, lineWidth: 3))
                .padding(.top, hillTop)
        }
        .accessibilityHidden(true)
    }
}
