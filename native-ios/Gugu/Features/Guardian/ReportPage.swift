import SwiftUI

// 보호자 리포트 — 한마디 → 단별 실력(최근 2주) → 이번 주(월~일) → 최근 정확도 추이 (계획서 redesign-v1 3-7, V1 shots/06).
// 읽기 전용이다. 아이의 복습 입구는 지도 탭 "먹구름 쫓기" 한 곳이라 여기에는 시작 단추를 두지 않는다.
// 상태는 늘 기호(✔ ● ▲)와 글을 같이 보인다 — 색만으로 구별하지 않는다.
// 모양은 월드 스타일(spec-u15): 판은 paper 젤리 판, 안쪽 작은 상자는 paper2 + line 2, 막대는 lav(오늘 sun), 점선은 text3.
// 상태색(잘해요·연습 중·약해요)은 GG.success·warning·danger 그대로 — 월드에 상태색 토큰을 새로 만들지 않는다.

struct ReportPage: View {
    let report: GuardianReport
    let dailyGoal: Int
    let recentAccuracy: [Int]

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            headline
            SkillCard(report: report)
            WeekCard(week: report.week, dailyGoal: dailyGoal)
            if recentAccuracy.count >= 2 { AccuracyTrendCard(recentAccuracy: recentAccuracy) }
        }
    }

    /// 구구 옆 칸에 가장 긴 낱말(일본어는 덩어리)이 안 들어가면(ja AX5 "「ひょうを") 구구를 글 위로 올려 글이 한 줄 전체를 쓴다(3-0 ③)
    private var headline: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .center, spacing: 12) {
                headlineArt
                headlineText
            }
            VStack(alignment: .leading, spacing: 8) {
                headlineArt
                headlineText
            }
        }
        .padding(16)
        .worldCard(radius: 22)
        .accessibilityElement(children: .combine)
    }

    private var headlineArt: some View {
        GameArt.image("gugu_idle").resizable().scaledToFit().frame(width: 52, height: 52)
            .accessibilityHidden(true)
    }

    private var headlineText: some View {
        WordWrappedText(report.headline.text)
            .font(.suite(.bold, 16)).foregroundStyle(Color.world.text)
            .lineSpacing(3)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - 상태 표시

extension SkillStatus {
    var label: String {
        switch self {
        case .strong: return String(localized: "잘해요", comment: "보호자 리포트 단 상태 — 최근 2주 정확도 90% 이상")
        case .practicing: return String(localized: "연습 중", comment: "보호자 리포트 단 상태 — 문제가 적거나 정확도 70~89%")
        case .weak: return String(localized: "약해요", comment: "보호자 리포트 단 상태 — 최근 2주 정확도 70% 미만")
        case .noRecord: return String(localized: "기록 없음", comment: "보호자 리포트 단 상태 — 최근 2주 동안 이 단 문제를 안 풂")
        }
    }

    /// 색 없이도 읽히는 기호 — 기록 없음은 기호 없이 글만
    fileprivate var symbol: String? {
        switch self {
        // U+FE0E(글자 모양 선택) — 없으면 ✔ 가 그림 글자(회색 체크)로 그려져 상태색을 안 받고, 밤 남색 칩 위에서 안 보인다
        case .strong: return "✔\u{FE0E}"
        case .practicing: return "●"
        case .weak: return "▲"
        case .noRecord: return nil
        }
    }

    fileprivate var color: Color {
        switch self {
        case .strong: return .gg.success
        case .practicing: return .gg.warning
        case .weak: return .gg.danger
        case .noRecord: return .world.text3
        }
    }
}

private struct StatusChip: View {
    let status: SkillStatus
    var text: String? = nil

    var body: some View {
        HStack(spacing: 4) {
            if let symbol = status.symbol {
                Text(symbol).font(.system(size: 11, weight: .black)).foregroundStyle(status.color)
            }
            Text(text ?? status.label)
                .font(.suite(.extrabold, 14)).foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 10).padding(.vertical, 5)
        .background(status == .noRecord ? Color.world.paper2 : status.color.opacity(0.15),
                    in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

private func percent(_ accuracy: Double) -> Int { Int((accuracy * 100).rounded()) }

/// 카드 머리 — 제목 + 작은 보조 글(긴 언어에서는 보조 글이 아래 줄로)
private struct CardTitle: View {
    let title: String
    let detail: String
    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            // 낱말 단위로 감는다 — 옆 칸과 폭을 나눌 때 가장 긴 낱말 폭을 알려 줘 낱말 안에서 끊기지 않게 한다(3-0)
            WordWrappedText(title).font(.suite(.extrabold, 18)).foregroundStyle(Color.world.text)
                .accessibilityAddTraits(.isHeader)
            WordWrappedText(detail).font(.suite(.medium, 13)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

// MARK: - 단별 실력

private struct SkillCard: View {
    let report: GuardianReport

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            CardTitle(title: String(localized: "단별 실력", comment: "보호자 리포트 카드 제목"),
                      detail: String(localized: "최근 2주 · 정확도 · 한 문제 평균 시간", comment: "보호자 리포트 단별 실력 카드 설명 — 기간과 칸의 뜻"))
            FlowRow(spacing: 8) {
                if !report.weak.isEmpty {
                    WordWrappedText(String(localized: "약한 단", comment: "보호자 리포트 — 약한 단 딱지 줄 머리"))
                        .font(.suite(.bold, 14)).foregroundStyle(Color.world.text2)
                        .padding(.vertical, 5)
                    ForEach(report.weak, id: \.self) { table in
                        StatusChip(status: .weak, text: String(localized: "\(table)단"))
                    }
                }
                WordWrappedText(String(localized: "잘해요 기준 \(percent(TableSkills.strongAccuracy))%",
                                       comment: "보호자 리포트 — 잘해요 판정 정확도 기준(막대의 점선 자리)"))
                    .font(.suite(.medium, 13)).foregroundStyle(Color.world.text2)
                    .padding(.vertical, 5)
            }
            // 한 줄 표(단 | 막대 | % | 초 | 상태)가 안 들어가면(큰 글꼴·긴 언어) 행마다 두 줄로 바꾼다 — 글자는 줄이지 않는다
            // 화면 읽기는 보이는 행마다 한 문장 — 예전 accessibilityChildren 은 가짜 글 줄을 따로 쌓아 초점 자리가
            // 실제 행과 어긋났다(SE AX5 에서 9단 초점이 "자주 틀린 문제" 칩 위에 놓임)
            ViewThatFits(in: .horizontal) {
                oneLineTable
                twoLineTable
            }
            if !report.topMisses.isEmpty {
                FlowRow(spacing: 8) {
                    WordWrappedText(String(localized: "자주 틀린 문제"))
                        .font(.suite(.bold, 14)).foregroundStyle(Color.world.text2)
                        .padding(.vertical, 6)
                    ForEach(report.topMisses, id: \.key) { miss in
                        Text(miss.key.replacingOccurrences(of: "x", with: "×"))
                            .font(.suiteNum(.extrabold, 15)).foregroundStyle(Color.world.text).monospacedDigit()
                            .padding(.horizontal, 12).padding(.vertical, 6)
                            .background(Color.world.paper2, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2))
                            .accessibilityLabel(Problems.parseKey(miss.key).map { SpokenMath.factLabel($0.a, $0.b) } ?? miss.key)
                    }
                }
            }
        }
        .padding(20)
        .worldCard()
    }

    private var oneLineTable: some View {
        Grid(alignment: .leading, horizontalSpacing: 10, verticalSpacing: 12) {
            ForEach(report.rows, id: \.table) { skill in
                // 격자 행에는 수식어를 걸 수 없어(걸면 칸이 풀린다) 행 문장은 단 이름 칸이 들고 나머지 칸은 읽지 않는다
                GridRow {
                    tableName(skill)
                        .accessibilityLabel(rowLabel(skill))
                    Group {
                        AccuracyBar(skill: skill).frame(minWidth: 72, maxWidth: .infinity)
                        accuracyText(skill).gridColumnAlignment(.trailing)
                        secondsText(skill).gridColumnAlignment(.trailing)
                        StatusChip(status: skill.status).fixedSize()
                    }
                    .accessibilityHidden(true)
                }
            }
        }
    }

    private var twoLineTable: some View {
        VStack(alignment: .leading, spacing: 14) {
            ForEach(report.rows, id: \.table) { skill in
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 10) {
                        tableName(skill)
                        AccuracyBar(skill: skill).frame(maxWidth: .infinity)
                    }
                    FlowRow(spacing: 10) {
                        accuracyText(skill).padding(.vertical, 5)
                        secondsText(skill).padding(.vertical, 5)
                        StatusChip(status: skill.status)
                    }
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(rowLabel(skill))
            }
        }
    }

    private func tableName(_ skill: TableSkill) -> some View {
        Text("\(skill.table)단").font(.suite(.extrabold, 18)).foregroundStyle(Color.world.text).fixedSize()
    }

    private func accuracyText(_ skill: TableSkill) -> some View {
        Text(skill.accuracy.map { "\(percent($0))%" } ?? "—")
            .font(.suiteNum(.bold, 16)).foregroundStyle(Color.world.text).monospacedDigit().fixedSize()
    }

    private func secondsText(_ skill: TableSkill) -> some View {
        Text(skill.avgMs.map { Seconds.text(Double($0) / 1000) } ?? "—")
            .font(.suiteNum(.medium, 16)).foregroundStyle(Color.world.text2).monospacedDigit().fixedSize()
    }

    private func rowLabel(_ skill: TableSkill) -> String {
        guard let accuracy = skill.accuracy, let avgMs = skill.avgMs else {
            return String(localized: "\(skill.table)단, 최근 기록 없음", comment: "보호자 리포트 단 행 화면 읽기 — 최근 2주 기록 없음")
        }
        return String(localized: "\(skill.table)단, 정확도 \(percent(accuracy))%, 한 문제 평균 \(Seconds.text(Double(avgMs) / 1000)), \(skill.status.label)",
                      comment: "보호자 리포트 단 행 화면 읽기 — 단, 정확도(%), 평균 시간(1.5초), 상태(잘해요 등)")
    }
}

/// 정확도 막대 — 월드 게이지(track 바탕 + line 테두리) 안에 상태색 채움. 기록이 없으면 빈 바탕만.
/// 잘해요 기준(90%) 점선은 뺐다(대표님 11-27 "게이지 뒤 직선은 뭐냐") — 채움 위를 가로질러 그려져 흠집처럼 보였고, 기준은 카드 위 "잘해요 기준 90%" 글과 상태 딱지가 이미 알려 준다
private struct AccuracyBar: View {
    let skill: TableSkill

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.world.track)
                if let accuracy = skill.accuracy {
                    Capsule().fill(skill.status == .noRecord ? Color.world.text3 : skill.status.color)
                        .frame(width: max(geo.size.height, geo.size.width * accuracy))
                }
            }
            .clipShape(Capsule())
            .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2))
        }
        .frame(height: 22)
        .accessibilityHidden(true)
    }
}

// MARK: - 이번 주

private struct WeekCard: View {
    let week: WeeklyReport
    let dailyGoal: Int

    private static let chartHeight: CGFloat = 120
    private var scaleMax: Int { max(dailyGoal, week.days.map(\.correct).max() ?? 0, 1) }
    private var today: String { Commit.todayStr() }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            CardTitle(title: String(localized: "이번 주", comment: "보호자 리포트 카드 제목 — 월~일"),
                      detail: String(localized: "정답 수", comment: "보호자 리포트 이번 주 막대가 나타내는 값"))
            // 일곱 칸(요일 글·막대 위 숫자)이 한 줄에 안 들어가면(큰 글꼴) 요일마다 한 줄인 가로 막대 목록으로 바꾼다
            ViewThatFits(in: .horizontal) {
                chart
                chartList
            }
            HStack(spacing: 6) {
                Path { p in p.move(to: .init(x: 0, y: 1)); p.addLine(to: .init(x: 22, y: 1)) }
                    .stroke(Color.world.text3, style: StrokeStyle(lineWidth: 1.5, dash: [4, 3]))
                    .frame(width: 22, height: 2)
                    .accessibilityHidden(true)
                WordWrappedText(String(localized: "하루 목표 \(dailyGoal)", comment: "보호자 리포트 이번 주 막대의 점선 — 하루 목표 정답 수"))
                    .font(.suite(.bold, 13)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let delta = deltaLabel {
                WordWrappedText(delta.text).font(.suite(.bold, 14)).foregroundStyle(delta.color)
                    .fixedSize(horizontal: false, vertical: true)
            }
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 8) { stats }
                Grid(horizontalSpacing: 8, verticalSpacing: 8) {
                    GridRow { stat(0); stat(1) }
                    GridRow { stat(2); stat(3) }
                }
                VStack(spacing: 8) { stats }
            }
        }
        .padding(20)
        .worldCard()
    }

    private var chart: some View {
        VStack(spacing: 6) {
            HStack(alignment: .bottom, spacing: 8) {
                ForEach(week.days, id: \.date) { day in
                    let isToday = day.date == today
                    VStack(spacing: 4) {
                        if day.correct > 0 {
                            Text("\(day.correct)").font(.suiteNum(.extrabold, 13)).foregroundStyle(Color.world.text)
                                .monospacedDigit().fixedSize()
                        }
                        WeekBar(isToday: isToday, correct: day.correct, cornerRadius: 6)
                            .frame(height: Self.chartHeight * CGFloat(day.correct) / CGFloat(scaleMax))
                    }
                    .frame(maxWidth: .infinity)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(isToday
                                        ? "\(WeeklyReport.weekdayName(day.date)), 오늘: 정답 \(day.correct)개, 오답 \(day.wrong)개"
                                        : "\(WeeklyReport.weekdayName(day.date)): 정답 \(day.correct)개, 오답 \(day.wrong)개")
                }
            }
            // 높이는 최소값만 — 가장 긴 막대 위 숫자가 큰 글꼴(ja AX5 "95")에서 24pt 보다 커지면 칸이 같이 커진다.
            // 고정 높이였을 때는 숫자가 칸 위로 넘쳐 카드 설명("正かい数")에 겹쳤다
            .frame(minHeight: Self.chartHeight + 24, alignment: .bottom)
            .overlay(alignment: .bottom) {
                // 하루 목표 점선 — 막대와 같은 눈금
                Path { p in p.move(to: .zero); p.addLine(to: CGPoint(x: 4000, y: 0)) }
                    .stroke(Color.world.text3, style: StrokeStyle(lineWidth: 1.5, dash: [4, 3]))
                    .frame(height: 1)
                    .clipped()
                    .offset(y: -Self.chartHeight * CGFloat(dailyGoal) / CGFloat(scaleMax))
                    .accessibilityHidden(true)
            }
            Rectangle().fill(Color.world.line.opacity(0.2)).frame(height: 1.5)
            HStack(spacing: 8) {
                ForEach(week.days, id: \.date) { day in
                    let isToday = day.date == today
                    Text(WeeklyReport.weekdayLabel(day.date))
                        .font(.suite(isToday ? .extrabold : .bold, 13))
                        .foregroundStyle(isToday ? Color.world.text : Color.world.text2)
                        .fixedSize()
                        .frame(maxWidth: .infinity)
                }
            }
            .accessibilityHidden(true)
        }
    }

    /// 큰 글꼴용 — 요일 | 가로 막대(하루 목표 눈금 기준) | 정답 수. 낭독은 세로 막대와 같다
    private var chartList: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(week.days, id: \.date) { day in
                let isToday = day.date == today
                HStack(spacing: 10) {
                    Text(WeeklyReport.weekdayLabel(day.date))
                        .font(.suite(isToday ? .extrabold : .bold, 13))
                        .foregroundStyle(isToday ? Color.world.text : Color.world.text2)
                        .fixedSize()
                    GeometryReader { geo in
                        WeekBar(isToday: isToday, correct: day.correct, cornerRadius: 4)
                            .frame(width: geo.size.width * CGFloat(day.correct) / CGFloat(scaleMax))
                            .frame(maxHeight: .infinity, alignment: .center)
                    }
                    .frame(minWidth: 40, maxWidth: .infinity)
                    .frame(height: 12)
                    Text("\(day.correct)").font(.suiteNum(.extrabold, 13)).foregroundStyle(Color.world.text)
                        .monospacedDigit().fixedSize()
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(isToday
                                    ? "\(WeeklyReport.weekdayName(day.date)), 오늘: 정답 \(day.correct)개, 오답 \(day.wrong)개"
                                    : "\(WeeklyReport.weekdayName(day.date)): 정답 \(day.correct)개, 오답 \(day.wrong)개")
            }
        }
    }

    private var deltaLabel: (text: String, color: Color)? {
        guard week.correct > 0 || week.prevCorrect > 0 else { return nil }
        let d = week.correctDelta
        if d > 0 { return (String(localized: "지난주보다 정답 +\(d)"), .gg.success) }
        if d < 0 { return (String(localized: "지난주보다 정답 −\(-d)"), .world.text2) }
        return (String(localized: "지난주와 같아요"), .world.text2)
    }

    private var minutesLabel: String {
        let minutes = Int((Double(week.studyMs) / 60_000).rounded())
        if week.studyMs > 0 && minutes == 0 { return String(localized: "1분 미만") }
        return String(localized: "\(minutes)분")
    }

    private var statValues: [(value: String, label: String)] {
        [
            (String(localized: "\(week.activeDays)일"), String(localized: "학습한 날")),
            (String(localized: "\(week.correct)개"), String(localized: "정답")),
            (week.accuracy.map { "\($0)%" } ?? "—", String(localized: "정확도")),
            (minutesLabel, String(localized: "푼 시간")),
        ]
    }

    @ViewBuilder private var stats: some View {
        ForEach(0..<4, id: \.self) { stat($0) }
    }

    private func stat(_ index: Int) -> some View {
        let item = statValues[index]
        return VStack(spacing: 2) {
            Text(item.value).font(.suite(.extrabold, 20)).foregroundStyle(Color.world.text).monospacedDigit()
                .fixedSize()
            Text(item.label).font(.suite(.bold, 12)).foregroundStyle(Color.world.text2)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.vertical, 12).padding(.horizontal, 6)
        .frame(maxWidth: .infinity)
        .background(Color.world.paper2, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2))
        .accessibilityElement(children: .combine)
    }
}

/// 이번 주 막대 하나 — lav(오늘은 sun) 채움 + line 테두리. 낮·밤 모두 paper 판과 구별되게 테두리를 둔다(lav·sun 은 흰 판과 대비가 낮다).
/// 정답 0 인 날은 그리지 않는다(빈칸)
private struct WeekBar: View {
    let isToday: Bool
    let correct: Int
    let cornerRadius: CGFloat

    var body: some View {
        if correct > 0 {
            let shape = RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
            shape.fill(isToday ? Color.world.sun : Color.world.lav)
                .overlay(shape.strokeBorder(Color.world.line, lineWidth: 1.5))
        }
    }
}

// MARK: - 최근 정확도 추이 (프로필 화면에서 옮겨 옴)

private struct AccuracyTrendCard: View {
    let recentAccuracy: [Int]
    /// 그래프 높이 — 눈금 글(100·50·0)이 큰 글꼴에서 겹치지 않게 글 크기를 따라 늘린다
    @ScaledMetric(relativeTo: .caption2) private var chartHeight: CGFloat = 64

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            // 제목의 가장 긴 낱말이 최신값 옆에 안 들어가면(vi AX5 "hướng") 최신값을 제목 아래 줄로 내린다 — 낱말 안에서 끊지 않는다(3-0)
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .top) {
                    title
                    Spacer(minLength: 8)
                    latest
                }
                VStack(alignment: .leading, spacing: 6) {
                    title
                    latest
                }
            }
            HStack(spacing: 10) {
                // y축이 0~100 고정임을 눈으로 확인할 수 있게 눈금을 적는다
                ZStack {
                    Text("100").frame(maxHeight: .infinity, alignment: .top)
                    Text("50")
                    Text("0").frame(maxHeight: .infinity, alignment: .bottom)
                }
                .font(.suiteNum(.bold, 9)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: true, vertical: false)
                .frame(minWidth: 24, maxHeight: chartHeight)

                Sparkline(data: recentAccuracy, color: .world.text, fill: Color.world.lav.opacity(0.45),
                          lowerBound: 0, upperBound: 100, baseline: 50, markLast: true)
                    .frame(height: chartHeight)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("최근 정확도 \(recentAccuracy.map { "\($0)%" }.joined(separator: ", "))")
        }
        .padding(20)
        .worldCard()
    }

    private var title: some View {
        CardTitle(title: String(localized: "최근 정확도 추이"),
                  detail: String(localized: "최근 \(recentAccuracy.count)판 · 점선은 50%"))
    }

    /// 그래프만으로는 현재 수준을 읽을 수 없어 최신값을 숫자로 집어 준다
    private var latest: some View {
        Text("\(recentAccuracy.last ?? 0)%")
            .font(.suiteNum(.extrabold, 24)).foregroundStyle(Color.world.text).fixedSize()
    }
}
