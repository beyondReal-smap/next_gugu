import SwiftUI

// 보물 탭 — 아이가 모은 것을 본다(계획서 redesign-v1 3-5, V1 shots/04-treasure.png). 바탕 cream, 세로 스크롤.
// 블록: 머리("보물" + 보호자 열쇠) → 나 판(옷 입은 구구·레벨·XP) → 옷장 판(판 전체가 옷장 단추) → 몬스터 도감 판
// → 배지 판(메달 → 업적 상세, 머리 줄 → 배지 목록) → 최고 기록 판.
// 넘침 규칙(3-0): 글이 든 상자는 내용대로 커지고, 한 줄에 안 들어가면 ViewThatFits 로 칸 수를 줄이거나 세로로 쌓는다.

struct TreasureView: View {
    @Environment(GameStore.self) private var game
    @Environment(PlayRewardsStore.self) private var rewards
    @Environment(Router.self) private var router
    @Environment(\.dynamicTypeSize) private var typeSize

    @State private var selectedAchievement: AchievementDef?
    @State private var badgeListOpen = false
    @State private var dexChapter: MonsterChapter = .forest

    /// 배지 판에 보이는 메달 수
    static let medalCount = 5

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                header
                meCard
                wardrobeCard
                dexCard
                badgeCard
                recordsCard
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 32)
            .readableWidth()
        }
        .scrollIndicators(.hidden)
        .background(Color.world.cream.ignoresSafeArea())
        // 스크롤한 내용이 상태 표시줄 글자 밑으로 비치지 않게 그 자리를 바탕색으로 덮는다
        .safeAreaInset(edge: .top, spacing: 0) {
            Color.clear.frame(height: 0)
                .background(Color.world.cream.ignoresSafeArea(edges: .top))
        }
        .sheet(item: $selectedAchievement) { AchievementDetailSheet(def: $0) }
        .sheet(isPresented: $badgeListOpen) { BadgeListSheet() }
    }

    // MARK: - 머리

    /// 한 줄에 다 들어가면 [보물 … 열쇠], 아니면(큰 글꼴·긴 언어) 열쇠를 제목 아래 줄로
    private var header: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .center, spacing: 8) {
                headerTitle
                Spacer(minLength: 8)
                GuardianKeyButton()
            }
            VStack(alignment: .leading, spacing: 10) {
                headerTitle
                GuardianKeyButton()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var headerTitle: some View {
        Text("보물")
            .font(.suite(.heavy, 30))
            .foregroundStyle(Color.world.text)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }

    // MARK: - 나 판

    private var meCard: some View {
        let info = game.levelInfo
        let toNext = info.xpForNextLevel - info.currentLevelXp
        // 칭호가 길면(영어·베트남어) 옆 칸 안에서 두 줄로 감긴다. 큰 글꼴(접근성 크기)에서만 구구 아래로 쌓는다 —
        // ViewThatFits 로 고르면 긴 칭호 한 줄 폭 때문에 기본 글꼴에서도 세로로 쌓여 구구 옆이 비었다
        return Group {
            if typeSize.isAccessibilitySize {
                VStack(alignment: .leading, spacing: 12) {
                    meGugu
                    meInfo(info)
                }
            } else {
                HStack(alignment: .center, spacing: 14) {
                    meGugu
                    meInfo(info)
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .worldCard()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("레벨 \(info.level), \(Level.title(info.level)), 다음 레벨까지 \(toNext) XP"))
    }

    private var meGugu: some View {
        DressedGugu(pose: .happy, wearing: rewards.equipped, bodyItem: rewards.equippedBody, size: 112)
            .padding(.top, 14)   // 모자가 판 테두리에 닿지 않게
            .accessibilityHidden(true)
    }

    private func meInfo(_ info: LevelInfo) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Lv.\(info.level)")
                .font(.suite(.heavy, 16))
                .foregroundStyle(Color.world.ink)
                .monospacedDigit()
                .padding(.horizontal, 12).padding(.vertical, 3)
                .background(Capsule().fill(Color.world.lav))
                .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2.5))
            Text(Level.title(info.level))
                .font(.suite(.heavy, 22))
                .foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
            xpBar(info.progress)
            Text("\(info.currentLevelXp)/\(info.xpForNextLevel) XP")
                .font(.suite(.bold, 14))
                .foregroundStyle(Color.world.text2)
                .monospacedDigit()
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func xpBar(_ progress: Double) -> some View {
        Capsule()
            .fill(Color.world.paper2)
            .overlay(alignment: .leading) {
                GeometryReader { geo in
                    Capsule().fill(Color.world.lav)
                        .frame(width: geo.size.width * min(max(progress, 0), 1))
                }
            }
            .clipShape(Capsule())
            .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2.5))
            .frame(minWidth: 120, maxWidth: .infinity)
            .frame(height: 16)
    }

    // MARK: - 옷장 판 (판 전체가 단추 하나 — 사기·쓰기는 옷장 화면에서만)

    private var wardrobeCard: some View {
        let owned = Accessory.allCases.filter { rewards.owns($0) }.count
            + BodyAccessory.allCases.filter { rewards.owns($0) }.count
        return Button {
            Haptics.impact(.light)
            router.openWardrobe()
        } label: {
            VStack(alignment: .leading, spacing: 12) {
                cardHeader("옷장") {
                    GameArt.image("icon_hanger").resizable().scaledToFit()
                } trailing: {
                    HStack(spacing: 10) {
                        countText(owned, Wardrobe.totalCount)
                        HStack(spacing: 5) {
                            GameArt.image("icon_coin").resizable().scaledToFit().frame(width: 26, height: 26)
                            Text(rewards.stars, format: .number)
                                .font(.suite(.heavy, 18))
                                .foregroundStyle(Color.world.text)
                                .monospacedDigit()
                        }
                    }
                }
                wardrobeSlots
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .worldCard()
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(Text("옷장, 장신구 \(Wardrobe.totalCount)개 중 \(owned)개 가짐"))
        .accessibilityHint(Text("눌러서 옷장 열기"))
        .accessibilityIdentifier("treasure.wardrobe")
    }

    /// 6칸 한 줄 → 안 들어가면 3칸 2줄 → 2칸 3줄
    private var wardrobeSlots: some View {
        ViewThatFits(in: .horizontal) {
            slotGrid(perRow: 6)
            slotGrid(perRow: 3)
            slotGrid(perRow: 2)
        }
    }

    private func slotGrid(perRow: Int) -> some View {
        let preview = Wardrobe.showcaseAll(
            ownedMask: rewards.rewards.ownedMask,
            equipped: rewards.equipped,
            ownedBodyMask: rewards.rewards.ownedBodyMask,
            equippedBody: rewards.equippedBody,
            balance: rewards.stars,
            limit: 6
        )
        let rows = Self.chunked(preview, perRow)
        return Grid(horizontalSpacing: 8, verticalSpacing: 8) {
            ForEach(rows.indices, id: \.self) { r in
                GridRow {
                    ForEach(rows[r], id: \.self) { item in wardrobeSlot(item) }
                }
            }
        }
    }

    private func wardrobeSlot(_ item: WardrobeItem) -> some View {
        let look: WardrobeSlot = switch item {
        case .head(let a):
            Wardrobe.slot(a, ownedMask: rewards.rewards.ownedMask, equipped: rewards.equipped, balance: rewards.stars)
        case .body(let b):
            Wardrobe.slot(b, ownedBodyMask: rewards.rewards.ownedBodyMask, equippedBody: rewards.equippedBody, balance: rewards.stars)
        }
        let fill: Color = switch look {
        case .wearing: Color.world.ok.opacity(0.55)
        case .owned: Color.world.paper2
        case .affordable: Color.world.sun.opacity(0.45)
        case .tooPricey: Color.world.paper2
        }
        return VStack(spacing: 3) {
            GameArt.image(GameArt.file(item))
                .resizable().scaledToFit()
                .frame(width: 36, height: 28)
                .opacity(look == .tooPricey ? 0.45 : 1)
                .grayscale(look == .tooPricey ? 0.6 : 0)
            if look == .affordable || look == .tooPricey {
                HStack(spacing: 2) {
                    GameArt.image("icon_coin").resizable().scaledToFit().frame(width: 13, height: 13)
                    Text(item.price, format: .number)
                        .font(.suite(.heavy, 13))
                        .foregroundStyle(look == .tooPricey ? Color.world.text2 : Color.world.text)
                        .monospacedDigit()
                        .fixedSize()
                }
            }
        }
        .padding(.horizontal, 4).padding(.vertical, 6)
        .frame(minWidth: 46, maxWidth: .infinity, minHeight: 58, maxHeight: .infinity)
        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(fill))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2.5))
        .overlay(alignment: .topTrailing) {
            if look == .wearing {
                Image(systemName: "checkmark")
                    .font(.system(size: 10, weight: .black))
                    .foregroundStyle(.white)
                    .frame(width: 20, height: 20)
                    .background(Circle().fill(Color.world.ok))
                    .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2))
                    .offset(x: 6, y: -6)
            }
        }
    }

    // MARK: - 몬스터 도감 판 (단추 아님)

    private var dexCard: some View {
        let seen = MonsterDex.seenCount(rewards.dexSeenMask)
        return VStack(alignment: .leading, spacing: 12) {
            cardHeader("몬스터 도감") {
                GameArt.image("monster_green").resizable().scaledToFit()
            } trailing: {
                countText(seen, MonsterDex.kinds)
            }
            dexChapterTabs
            ViewThatFits(in: .horizontal) {
                dexGrid(perRow: 4)
                dexGrid(perRow: 2)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .worldCard()
        .accessibilityElement(children: .contain)
        .accessibilityLabel(Text("몬스터 도감, \(MonsterDex.kinds)종 중 \(seen)종 만남"))
    }

    private var dexChapterTabs: some View {
        HStack(spacing: 6) {
            ForEach(MonsterChapter.allCases) { chapter in
                let selected = dexChapter == chapter
                let chapterSeen = chapter.kinds.filter { MonsterDex.isSeen($0, seenMask: rewards.dexSeenMask) }.count
                Button {
                    Haptics.selection()
                    dexChapter = chapter
                } label: {
                    HStack(spacing: 4) {
                        Text(Self.chapterTitle(chapter))
                            .font(.suite(.heavy, 13))
                            .fixedSize(horizontal: false, vertical: true)
                        Text(verbatim: "\(chapterSeen)/\(chapter.kinds.count)")
                            .font(.suite(.bold, 11))
                            .monospacedDigit()
                            .opacity(0.8)
                    }
                    .foregroundStyle(selected ? World.ink : Color.world.text2)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .frame(maxWidth: .infinity)
                    .background(Capsule().fill(selected ? Color.world.sun : Color.world.paper2))
                    .overlay(Capsule().strokeBorder(selected ? Color.world.line : Color.world.track, lineWidth: 2))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
    }

    private static func chapterTitle(_ chapter: MonsterChapter) -> String {
        switch chapter {
        case .forest: return String(localized: "숲속")
        case .oceanSky: return String(localized: "바다·하늘")
        case .legend: return String(localized: "전설")
        }
    }

    private func dexGrid(perRow: Int) -> some View {
        let rows = Self.chunked(dexChapter.kinds, perRow)
        return Grid(horizontalSpacing: 10, verticalSpacing: 10) {
            ForEach(rows.indices, id: \.self) { r in
                GridRow {
                    ForEach(rows[r], id: \.self) { kind in dexCell(kind) }
                }
            }
        }
    }

    private func dexCell(_ kind: MonsterKind) -> some View {
        let total = rewards.dexTotal
        let seen = MonsterDex.isSeen(kind, seenMask: rewards.dexSeenMask)
        let unlocked = MonsterDex.isUnlocked(kind, totalDefeated: total)
        let art = GameArt.image(GameArt.monsterFile(kind)).resizable()
        let shape = RoundedRectangle(cornerRadius: 16, style: .continuous)
        return ZStack {
            if seen {
                art.scaledToFit().frame(width: 58, height: 58)
            } else {
                art.renderingMode(.template).scaledToFit().frame(width: 58, height: 58)
                    .foregroundStyle(Color.world.text3.opacity(0.45))
                VStack(spacing: 0) {
                    Text(verbatim: "?")
                        .font(.suite(.heavy, 26))
                        .foregroundStyle(Color.world.text2)
                    if !unlocked {
                        // 해금까지: 누적 처치 / 해금 기준
                        Text(verbatim: "\(total)/\(MonsterDex.unlockAt(kind))")
                            .font(.suite(.heavy, 13))
                            .foregroundStyle(Color.world.text2)
                            .monospacedDigit()
                            .fixedSize()
                    }
                }
            }
        }
        .padding(6)
        .frame(minWidth: 64, maxWidth: .infinity, minHeight: 74, maxHeight: .infinity)
        .background(shape.fill(seen ? Color.world.ok.opacity(0.12) : Color.world.paper2))
        .overlay {
            if unlocked {
                shape.strokeBorder(Color.world.line, lineWidth: 2.5)
            } else {
                shape.strokeBorder(Color.world.line, style: StrokeStyle(lineWidth: 2.5, dash: [6, 5]))
            }
        }
    }

    // MARK: - 배지 판

    private var badgeCard: some View {
        let unlocked = Set(game.state.unlockedAchievements)
        let earned = Achievements.all.filter { unlocked.contains($0.id) }.count
        let total = Achievements.all.count
        return VStack(alignment: .leading, spacing: 14) {
            Button {
                Haptics.impact(.light)
                badgeListOpen = true
            } label: {
                cardHeader("배지") {
                    WorldArt.iconTrophy.image
                } trailing: {
                    HStack(spacing: 4) {
                        countText(earned, total)
                        Image(systemName: "chevron.right")
                            .font(.system(size: 13, weight: .heavy))
                            .foregroundStyle(Color.world.text2)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("배지, \(total)개 중 \(earned)개"))
            .accessibilityHint(Text("눌러서 모든 배지 보기"))
            .accessibilityIdentifier("treasure.badges")

            HStack(spacing: 0) {
                ForEach(Achievements.showcase(unlocked: unlocked, limit: Self.medalCount)) { a in
                    let on = unlocked.contains(a.id)
                    Button {
                        Haptics.impact(.light)
                        selectedAchievement = a
                    } label: {
                        BadgeMedal(icon: a.icon, earned: on, diameter: 54)
                            .frame(maxWidth: .infinity)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(PressScaleStyle())
                    .accessibilityLabel(on ? Text("\(a.name), 달성") : Text("\(a.name), 진행 중"))
                    .accessibilityIdentifier("treasure.medal.\(a.id)")
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .worldCard()
    }

    // MARK: - 최고 기록 판 (단추 아님)

    private struct Record: Identifiable {
        let id: String
        let name: String
        /// 기록 0 은 "—"
        let value: String
    }

    private var records: [Record] {
        func value(_ n: Int, _ text: (Int) -> String) -> String { n > 0 ? text(n) : "—" }
        let challenge = game.state.bestScores[.challenge] ?? 0
        let survival = game.state.bestScores[.survival] ?? 0
        return [
            Record(id: "stairs", name: Minigame.stairs.title,
                   value: value(rewards.best(.stairs)) { String(localized: "\($0)칸", comment: "보물 탭 최고 기록 — 구구 계단에서 오른 칸 수") }),
            Record(id: "monster", name: Minigame.monster.title,
                   value: value(rewards.best(.monster)) { String(localized: "\($0)마리", comment: "보물 탭 최고 기록 — 구구 몬스터에서 물리친 몬스터 수") }),
            Record(id: "bingo", name: Minigame.bingo.title,
                   value: value(rewards.best(.bingo)) { String(localized: "\($0)줄", comment: "보물 탭 최고 기록 — 구구 빙고에서 완성한 빙고 줄 수") }),
            Record(id: "train", name: Minigame.train.title,
                   value: value(rewards.best(.train)) { String(localized: "기차 \($0)칸", comment: "보물 탭 최고 기록 — 구구 기차에서 늘린 기차 칸 수. 계단의 \"%lld칸\"과 다른 원문") }),
            Record(id: "challenge", name: Modes.def(.challenge).name, value: value(challenge) { String(localized: "\($0)점") }),
            Record(id: "survival", name: Modes.def(.survival).name, value: value(survival) { String(localized: "\($0)점") }),
        ]
    }

    private var recordsCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("최고 기록")
                .font(.suite(.heavy, 20))
                .foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            ViewThatFits(in: .horizontal) {
                recordGrid(perRow: 2)
                recordGrid(perRow: 1)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .worldCard()
    }

    private func recordGrid(perRow: Int) -> some View {
        let rows = Self.chunked(records, perRow)
        return Grid(horizontalSpacing: 10, verticalSpacing: 10) {
            ForEach(rows.indices, id: \.self) { r in
                GridRow {
                    ForEach(rows[r]) { record in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(record.name)
                                .font(.suite(.bold, 13))
                                .foregroundStyle(Color.world.text2)
                                .fixedSize(horizontal: false, vertical: true)
                            Text(record.value)
                                .font(.suite(.heavy, 20))
                                .foregroundStyle(Color.world.text)
                                .monospacedDigit()
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .padding(.horizontal, 12).padding(.vertical, 10)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.world.paper2))
                        .accessibilityElement(children: .combine)
                    }
                }
            }
        }
    }

    // MARK: - 공통

    /// 판 머리 — [그림 제목 … 오른쪽 값], 한 줄에 안 들어가면 값을 제목 아래 줄로
    private func cardHeader<Icon: View, Trailing: View>(_ title: LocalizedStringKey,
                                                        @ViewBuilder icon: () -> Icon,
                                                        @ViewBuilder trailing: () -> Trailing) -> some View {
        let titleRow = HStack(spacing: 8) {
            icon().frame(width: 30, height: 30).accessibilityHidden(true)
            Text(title)
                .font(.suite(.heavy, 20))
                .foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
        }
        let value = trailing()
        return ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) {
                titleRow
                Spacer(minLength: 8)
                value
            }
            VStack(alignment: .leading, spacing: 6) {
                titleRow
                value
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func countText(_ count: Int, _ total: Int) -> some View {
        Text(verbatim: "\(count) / \(total)")
            .font(.suite(.heavy, 18))
            .foregroundStyle(Color.world.text2)
            .monospacedDigit()
    }

    static func chunked<T>(_ items: [T], _ size: Int) -> [[T]] {
        precondition(size > 0, "한 줄 칸 수는 1 이상: \(size)")
        return stride(from: 0, to: items.count, by: size).map { Array(items[$0..<min($0 + size, items.count)]) }
    }
}
