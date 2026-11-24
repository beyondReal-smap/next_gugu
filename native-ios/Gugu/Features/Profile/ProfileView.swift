import SwiftUI

// 프로필 탭 (Profile.tsx 이식) — 레벨/주간 리포트/통계/업적.
// 설정·계정·이용권은 톱니바퀴 → SettingsView 시트로 옮겼다 (한 화면에 기능이 너무 많이 섞여 있었다).

struct ProfileView: View {
    @Environment(GameStore.self) private var game
    @Environment(PremiumStore.self) private var premium
    @Environment(AuthStore.self) private var auth
    @Environment(SessionStore.self) private var session
    /// 설정 시트 표시 — 알림 딥링크(settings/notifications)도 이 값을 연다
    @Environment(Router.self) private var router
    /// 창 전체의 테마 — 앱 테마가 '기기 설정'이면 곧 기기 테마다 (설정 시트에 넘긴다)
    @Environment(\.colorScheme) private var colorScheme

    @State private var selectedAchievement: AchievementDef?

    private let scoredModes: [GameMode] = [.challenge, .survival]

    private var accuracyTotal: Int { game.state.totalCorrect + game.state.totalWrong }
    private var accuracy: Int { accuracyTotal > 0 ? Int((Double(game.state.totalCorrect) / Double(accuracyTotal) * 100).rounded()) : 0 }
    private var unlocked: Set<String> { Set(game.state.unlockedAchievements) }
    private var weakProblems: [String] {
        game.state.wrongPool.sorted { $0.value != $1.value ? $0.value > $1.value : $0.key < $1.key }
            .prefix(6).map { $0.key }
    }
    private var report: WeeklyReport {
        WeeklyReport.build(game.state.dayLog, today: Commit.todayStr())
    }
    /// 이메일 로그인이 안 된 계정 — 익명이면 기기를 잃을 때 기록도 잃고, 재로그인 대기면 기록이 올라가지 않는다
    private var needsAccountLink: Bool {
        auth.state != .disabled && !auth.isPermanent
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                header
                levelHeader
                statsRow
                WeeklyReportCard(
                    report: report,
                    onReview: game.state.wrongPool.isEmpty ? nil : { session.startReview() }
                )
                bestRecords
                if game.state.recentAccuracy.count >= 2 { accuracyTrend }
                if !weakProblems.isEmpty { weakSection }
                achievements
                if needsAccountLink { accountNudge }
                if !premium.isPremium { premiumNudge }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 32)
            .readableWidth()
        }
        .background(Color.gg.bg.ignoresSafeArea())
        .scrollIndicators(.hidden)
        .statusBarBackdrop()
        .sheet(isPresented: Binding(
            get: { router.settingsOpen },
            set: { router.settingsOpen = $0 }
        )) { SettingsView(deviceScheme: colorScheme) }
        .sheet(item: $selectedAchievement) { AchievementDetailSheet(def: $0) }
    }

    private var header: some View {
        HStack {
            Text("프로필").font(.suite(.extrabold, 24)).foregroundStyle(Color.gg.text)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            Button {
                Haptics.impact(.light)
                router.settingsOpen = true
            } label: {
                Image(systemName: "gearshape.fill")
                    .font(.system(size: 20, weight: .semibold)).foregroundStyle(Color.gg.textMuted)
                    .frame(width: 44, height: 44)
                    .background(Color.gg.surface2, in: Circle())
            }
            .accessibilityLabel("설정")
        }
    }

    private var levelHeader: some View {
        HStack(spacing: 16) {
            Text("\(game.levelInfo.level)")
                .font(.suite(.extrabold, 24)).foregroundStyle(Color.gg.accentFg)
                .frame(width: 64, height: 64)
                .background(Color.gg.accent, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .monospacedDigit()
            VStack(alignment: .leading, spacing: 6) {
                Text("Lv.\(game.levelInfo.level) · \(Level.title(game.levelInfo.level))")
                    .font(.suite(.extrabold, 17)).foregroundStyle(Color.gg.text)
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(Color.gg.surface2)
                        Capsule().fill(Color.gg.accent).frame(width: geo.size.width * game.levelInfo.progress)
                    }
                }
                .frame(height: 8)
                Text("\(game.levelInfo.totalXp) XP · 다음 레벨까지 \(game.levelInfo.xpForNextLevel - game.levelInfo.currentLevelXp) XP")
                    .font(.suite(.bold, 12)).foregroundStyle(Color.gg.textMuted).monospacedDigit()
            }
        }
        .padding(20)
        .ggCard(padding: 0)
        .accessibilityElement(children: .combine)
    }

    private var statsRow: some View {
        let stats = [(label: String(localized: "정답"), value: "\(game.state.totalCorrect)"),
                     (label: String(localized: "정확도"), value: "\(accuracy)%"),
                     (label: String(localized: "최고 콤보"), value: "\(game.state.maxCombo)")]
        // 가장 긴 낱말이 칸에 안 들어가면(가장 큰 글꼴 영어 "Accuracy") 3열 → 1열 — 낱말 중간에서 끊기지 않게
        return ViewThatFits(in: .horizontal) {
            statRows(stats, columns: 3)
            statRows(stats, columns: 1)
        }
    }

    private func statRows(_ stats: [(label: String, value: String)], columns: Int) -> some View {
        VStack(spacing: 0) {
            wordProbe(columns: columns, spacing: 12, inset: 0, words: stats.flatMap { stat in
                [(stat.value, Font.suite(.extrabold, 20))] + stat.label.split(separator: " ").map { (String($0), Font.suite(.bold, 12)) }
            })
            VStack(spacing: 12) {
                ForEach(Array(stride(from: 0, to: stats.count, by: columns)), id: \.self) { start in
                    HStack(spacing: 12) {
                        ForEach(start..<min(start + columns, stats.count), id: \.self) { i in
                            miniStat(stats[i].label, stats[i].value)
                        }
                    }
                    // 한 칸만 이름이 두 줄이 돼도 같은 줄 칸 높이를 같이 쓴다
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    /// ViewThatFits 가 열 수를 고르는 기준 — 칸마다 가장 긴 낱말 폭(보이지 않음). inset 은 칸 안의 고정 폭(여백·아이콘)
    private func wordProbe(columns: Int, spacing: CGFloat, inset: CGFloat, words: [(String, Font)]) -> some View {
        HStack(spacing: spacing) {
            ForEach(0..<columns, id: \.self) { _ in
                ZStack {
                    ForEach(words.indices, id: \.self) { i in
                        Text(words[i].0).font(words[i].1).fixedSize()
                    }
                }
                .padding(.leading, inset)
            }
        }
        .frame(height: 0)
        .hidden()
    }

    private func miniStat(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(.suite(.extrabold, 20)).foregroundStyle(Color.gg.text).monospacedDigit()
            Text(label).font(.suite(.bold, 12)).foregroundStyle(Color.gg.textMuted)
        }
        .frame(idealWidth: 0, maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .padding(.vertical, 12)
        .ggCard(padding: 0)
        .accessibilityElement(children: .combine)
    }

    private var bestRecords: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("최고 기록").font(.suite(.bold, 14)).foregroundStyle(Color.gg.textMuted)
            // 가장 긴 낱말이 카드에 안 들어가면(가장 큰 글꼴 영어 "Challenge") 2열 → 1열 — 낱말 중간에서 끊기지 않게
            ViewThatFits(in: .horizontal) {
                bestRecordRows(columns: 2)
                bestRecordRows(columns: 1)
            }
        }
    }

    private func bestRecordRows(columns: Int) -> some View {
        VStack(spacing: 0) {
            // 카드 안 고정 폭: 좌우 여백 16+16, 아이콘 40, 간격 12
            wordProbe(columns: columns, spacing: 12, inset: 84, words: scoredModes.flatMap { id in
                (Modes.def(id).name.split(separator: " ").map { (String($0), Font.suite(.bold, 12)) })
                    + bestLabel(id).split(separator: " ").map { (String($0), Font.suite(.extrabold, 17)) }
            })
            VStack(spacing: 12) {
                ForEach(Array(stride(from: 0, to: scoredModes.count, by: columns)), id: \.self) { start in
                    HStack(spacing: 12) {
                        ForEach(scoredModes[start..<min(start + columns, scoredModes.count)], id: \.self) { bestRecordCard($0) }
                    }
                    // 영어 "60-Second Challenge" 처럼 한 카드만 이름이 줄바꿈돼도 두 카드 높이를 같이 쓴다
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    private func bestLabel(_ id: GameMode) -> String {
        let best = game.state.bestScores[id] ?? 0
        return best > 0 ? String(localized: "\(best)점") : "—"
    }

    private func bestRecordCard(_ id: GameMode) -> some View {
        HStack(spacing: 12) {
            Image(systemName: ModeStyle.icon(id)).font(.system(size: 18, weight: .bold)).foregroundStyle(ModeStyle.tint(id))
                .frame(width: 40, height: 40)
                .background(ModeStyle.tint(id).opacity(0.15), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            VStack(alignment: .leading, spacing: 1) {
                Text(Modes.def(id).name).font(.suite(.bold, 12)).foregroundStyle(Color.gg.textMuted)
                Text(bestLabel(id)).font(.suite(.extrabold, 17)).foregroundStyle(Color.gg.text).monospacedDigit()
            }
            Spacer()
        }
        .padding(.horizontal, 16).padding(.vertical, 12)
        .frame(idealWidth: 0, maxWidth: .infinity, maxHeight: .infinity)
        .ggCard(padding: 0)
        .accessibilityElement(children: .combine)
    }

    private var accuracyTrend: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("최근 정확도 추이").font(.suite(.bold, 14)).foregroundStyle(Color.gg.text)
                    Text(String(localized: "최근 \(game.state.recentAccuracy.count)판 · 점선은 50%"))
                        .font(.suite(.medium, 12)).foregroundStyle(Color.gg.textMuted)
                }
                Spacer(minLength: 8)
                // 그래프만으로는 현재 수준을 읽을 수 없어 최신값을 숫자로 집어 준다
                Text("\(game.state.recentAccuracy.last ?? 0)%")
                    .font(.suiteNum(.extrabold, 24)).foregroundStyle(Color.gg.accent)
            }
            HStack(spacing: 10) {
                // y축이 0~100 고정임을 눈으로 확인할 수 있게 눈금을 적는다
                // 큰 글꼴에서 "100" 이 "10/0" 으로 끊기거나 눈금끼리 겹치지 않게 눈금 칸은 글만큼 넓어지고 높아진다(최소 24×64)
                VStack(spacing: 0) {
                    Text("100")
                    Spacer(minLength: 0)
                    Text("50")
                    Spacer(minLength: 0)
                    Text("0")
                }
                .font(.suiteNum(.bold, 9)).foregroundStyle(Color.gg.textMuted)
                .fixedSize(horizontal: true, vertical: false)
                .frame(minWidth: 24, minHeight: 64)

                Sparkline(data: game.state.recentAccuracy, color: .gg.accent,
                          lowerBound: 0, upperBound: 100, baseline: 50, markLast: true)
                    .frame(minHeight: 64)
            }
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("최근 정확도 \(game.state.recentAccuracy.map { "\($0)%" }.joined(separator: ", "))")
        }
        .padding(20)
        .ggCard(padding: 0)
    }

    private var weakSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("집중 공략 문제").font(.suite(.bold, 14)).foregroundStyle(Color.gg.textMuted)
                Spacer()
                Button {
                    Haptics.impact(.light)
                    session.startReview()
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "play.fill").font(.system(size: 10, weight: .bold))
                        Text("복습 시작").font(.suite(.extrabold, 13))
                    }
                    .foregroundStyle(Color.gg.accentFg)
                    .padding(.horizontal, 12).frame(height: 32)
                    .background(Color.gg.accent, in: Capsule())
                }
                .buttonStyle(PressScaleStyle())
            }
            FlowRow(spacing: 8) {
                ForEach(weakProblems, id: \.self) { key in
                    Text(key.replacingOccurrences(of: "x", with: " × "))
                        .font(.suite(.extrabold, 14)).foregroundStyle(Color.gg.danger).monospacedDigit()
                        .padding(.horizontal, 12).padding(.vertical, 6)
                        .background(Color.gg.danger.opacity(0.1), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Color.gg.danger.opacity(0.2), lineWidth: 1))
                        .accessibilityLabel(Problems.parseKey(key).map { SpokenMath.factLabel($0.a, $0.b) } ?? key)
                }
            }
        }
    }

    private var achievements: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                Text("업적 (\(unlocked.count)/\(Achievements.all.count))").font(.suite(.bold, 14)).foregroundStyle(Color.gg.textMuted)
                Spacer()
                Text("눌러서 목표 보기").font(.suite(.medium, 11)).foregroundStyle(Color.gg.textMuted.opacity(0.8))
            }
            // 3열 — 4열에서는 "오백 문제 돌파" 같은 이름이 한 줄로 잘렸다.
            // 이름은 줄 수 제한 없이 감싸고, 같은 줄 타일은 가장 큰 타일 높이를 같이 쓴다.
            // 가장 긴 낱말이 칸에 안 들어가면(큰 글꼴 영어 "Champion") 3열 → 2열 → 1열 — 낱말 중간에서 끊기지 않게
            ViewThatFits(in: .horizontal) {
                achievementRows(columns: 3)
                achievementRows(columns: 2)
                achievementRows(columns: 1)
            }
        }
    }

    private func achievementRows(columns: Int) -> some View {
        let all = Achievements.all
        return VStack(spacing: 0) {
            wordProbe(columns: columns, spacing: 10, inset: 16, words: all.flatMap { a in
                a.name.split(separator: " ").map { (String($0), Font.suite(.bold, 11)) }
            })
            VStack(spacing: 10) {
                ForEach(Array(stride(from: 0, to: all.count, by: columns)), id: \.self) { start in
                    HStack(spacing: 10) {
                        ForEach(start..<start + columns, id: \.self) { i in
                            if i < all.count {
                                achievementTile(all[i])
                            } else {
                                // 마지막 줄 빈칸은 열 폭만 지킨다
                                Color.clear.frame(idealWidth: 0, maxWidth: .infinity)
                            }
                        }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    private func achievementTile(_ a: AchievementDef) -> some View {
        let on = unlocked.contains(a.id)
        let fraction = Achievements.progress(a, game.state).fraction
        return Button {
            Haptics.impact(.light)
            selectedAchievement = a
        } label: {
            VStack(spacing: 8) {
                Image(systemName: IconMap.sf(a.icon)).font(.system(size: 22, weight: .semibold))
                Text(a.name)
                    .font(.suite(.bold, 11))
                    .multilineTextAlignment(.center)
                // 잠긴 업적은 얼마나 왔는지 가는 막대로 보여 준다
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.gg.surface2)
                    Capsule().fill(Color.gg.accent.opacity(0.7))
                        .frame(width: 44 * fraction)
                }
                .frame(width: 44, height: 3)
                .opacity(on ? 0 : 1)
            }
            .foregroundStyle(on ? Color.gg.accent : Color.gg.textMuted)
            .frame(idealWidth: 0, maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .padding(.vertical, 12)
            .padding(.horizontal, 8)
            .background(on ? Color.gg.accent.opacity(0.1) : Color.gg.surface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(on ? Color.gg.accent.opacity(0.3) : Color.gg.border, lineWidth: 1))
            .opacity(on ? 1 : 0.7)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(on ? "\(a.name), 달성" : "\(a.name), 진행 중")
    }

    /// 계정 연결 권유 — 전체 흐름은 설정에 있고, 여기서는 존재를 알린다
    private var accountNudge: some View {
        Button {
            Haptics.impact(.light)
            router.settingsOpen = true
        } label: {
            HStack(spacing: 12) {
                Image(systemName: "person.badge.shield.checkmark")
                    .font(.system(size: 18, weight: .bold)).foregroundStyle(Color.gg.accent)
                    .frame(width: 40, height: 40)
                    .background(Color.gg.accent.opacity(0.15), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(auth.needsReauth ? "다시 로그인이 필요해요" : "기록 지키기")
                        .font(.suite(.extrabold, 15)).foregroundStyle(Color.gg.text)
                    Text(auth.needsReauth
                         ? "보호자 이메일로 확인해 주세요"
                         : "이메일로 로그인하면 새 기기에서도 이어서 쓸 수 있어요")
                        .font(.suite(.medium, 12)).foregroundStyle(Color.gg.textMuted)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 4)
                Image(systemName: "chevron.right").font(.system(size: 12, weight: .bold)).foregroundStyle(Color.gg.textMuted)
            }
            .padding(16)
            .ggCard(padding: 0)
        }
        .buttonStyle(PressScaleStyle())
    }

    private var premiumNudge: some View {
        Button {
            Haptics.impact(.light)
            premium.openPaywall()
        } label: {
            HStack(spacing: 12) {
                Image(systemName: "sparkles")
                    .font(.system(size: 18, weight: .bold)).foregroundStyle(.white)
                    .frame(width: 40, height: 40)
                    .background(Color.white.opacity(0.2), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text("평생 이용권").font(.suite(.extrabold, 15)).foregroundStyle(.white)
                    Text("모든 모드와 구구 계단·구구 몬스터 · 한 번 구매로 계속")
                        .font(.suite(.medium, 12)).foregroundStyle(.white.opacity(0.85))
                }
                Spacer(minLength: 4)
                if let price = premium.price {
                    Text(price).font(.suite(.extrabold, 14)).foregroundStyle(.white)
                }
            }
            .padding(16)
            .background(
                LinearGradient(colors: [Color.gg.indigo, Color.gg.violet], startPoint: .topLeading, endPoint: .bottomTrailing),
                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
            )
        }
        .buttonStyle(PressScaleStyle())
    }
}
