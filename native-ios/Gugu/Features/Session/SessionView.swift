import SwiftUI

// 세션 화면 (SessionScreen.tsx 이식) — 6개 모드 공용.
// 모양은 홈·지도와 같은 월드 스타일(하늘 바탕, paper 젤리 키, sun [확인], 진행 막대 track + ok, spec-u14). 글꼴 상한·식 배치는 U13 그대로

struct SessionView: View {
    let mode: GameMode
    let table: Int?
    var review: Bool = false
    var onExit: () -> Void

    @Environment(GameStore.self) private var game
    @Environment(SyncStore.self) private var sync
    @Environment(AuthStore.self) private var auth
    @State private var engine: SessionEngine?

    var body: some View {
        Group {
            if let engine {
                if let done = engine.done {
                    ResultView(engine: engine, done: done, onClose: onExit)
                } else {
                    SessionPlayView(engine: engine, onExit: onExit)
                }
            } else {
                World.skyGradient.ignoresSafeArea()
            }
        }
        .background(World.skyGradient.ignoresSafeArea())
        .onAppear {
            if engine == nil {
                let e = SessionEngine(mode: mode, table: table, review: review, game: game) { result in
                    // 학습 원장에 적재하고 바로 올려 본다.
                    // 보호자 검증 전이면 flush 가 요청 없이 큐에 남긴다.
                    sync.record(result)
                    sync.flush(auth: auth)
                    // 완료·중도 이탈(partial) 모두 여기로 온다. 푼 문제 없이 나가면 오지 않는다
                    AppAnalytics.log(.learnEnd(
                        mode: result.mode, table: result.table,
                        correct: result.answers.filter(\.correct).count, total: result.answers.count,
                        durationMs: result.durationMs, partial: result.partial
                    ))
                }
                e.start()
                engine = e
            }
        }
        .onDisappear { Speech.shared.stop() }
        .safeAreaInset(edge: .bottom) {
            if let message = Speech.shared.errorMessage {
                Text(message).font(.footnote).foregroundStyle(Color.gg.danger).padding()
            }
        }
    }
}

// MARK: - 플레이 화면

private struct SessionPlayView: View {
    @Bindable var engine: SessionEngine
    var onExit: () -> Void

    @Environment(PrefsStore.self) private var prefs
    @Environment(\.dynamicTypeSize) private var systemTypeSize
    /// 이 화면 글의 크기 — 상한 모디파이어(body 안)보다 바깥에서 환경을 읽으므로 상한을 직접 맞춘다.
    /// hi/vi/id 글꼴도 상한을 지키게 suite(_:_:in:) 에 넘긴다
    private var typeSize: DynamicTypeSize { min(systemTypeSize, Self.largestTextSize) }
    /// 게임 화면은 키패드·식 배치가 고정이라 아주 큰 글자에서는 더 키우지 않는다
    private static let largestTextSize = DynamicTypeSize.xxxLarge
    @State private var confirmExit = false
    /// 마지막으로 소리 내어 읽은 문제 번호 — 확인 시트 동안 넘어간 문제를 재개할 때 읽기 위해서다
    @State private var readSerial = -1
    /// 식·오답 설명 높이(pt) — 아주 큰 글꼴에서 설명이 문제 영역 아래로 넘칠 때만 식을 그만큼 올린다
    @State private var equationHeight: CGFloat = 0
    @State private var explanationHeight: CGFloat = 0

    var body: some View {
        ZStack {
            VStack(spacing: 0) {
                topBar
                scoreComboBar
                problemArea
                Spacer(minLength: 8)
                if engine.mode == .truefalse {
                    OxPad { engine.handleOX($0) }
                } else {
                    Keypad(
                        onInput: { engine.handleInput($0) },
                        onDelete: { engine.handleDelete() },
                        onSubmit: { engine.handleManualSubmit() },
                        canSubmit: !engine.input.isEmpty
                    )
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 16)
            .readableWidth(560)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(World.skyGradient.ignoresSafeArea())
            .dynamicTypeSize(...Self.largestTextSize)

            if confirmExit {
                exitConfirm
                    .transition(.opacity)
            }
        }
        .onAppear(perform: readQuestion)
        .onChange(of: engine.problemSerial) { _, _ in readQuestion() }
    }

    /// 그만하기 확인 — 게임 시작·잠김 카드와 같은 월드 창. 아이가 실수로 닫기를 눌러도 쉽게 되돌아가도록
    /// [계속하기]를 sun 주 단추로, [그만하기]를 보조 단추로 둔다. 창 밖 누르기·화면 읽기 닫기도 계속하기
    private var exitConfirm: some View {
        KidWorldModal(onDismiss: cancelExit) {
            GameArt.image(GameArt.GuguPose.idle.file).resizable().scaledToFit()
                .frame(width: 96, height: 96)
                .accessibilityHidden(true)
            VStack(spacing: 6) {
                WordWrappedText(String(localized: "그만할까요?"))
                    .font(.suite(.heavy, 22)).foregroundStyle(Color.world.text)
                    .accessibilityAddTraits(.isHeader)
                WordWrappedText(String(localized: "지금까지 푼 \(engine.answeredCount)문제는 기록돼요."))
                    .font(.suite(.bold, 15)).foregroundStyle(Color.world.text2)
            }
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            WorldPrimaryButton(title: String(localized: "계속하기"), action: cancelExit)
            WorldSecondaryButton(title: String(localized: "그만하기")) {
                engine.abandon()
                onExit()
            }
        }
        .onAppear { Haptics.warning() }
    }

    private func cancelExit() {
        withAnimation(.easeOut(duration: 0.2)) { confirmExit = false }
        engine.resume()
        // 확인하는 사이에 다음 문제로 넘어갔으면 그 문제를 이제 읽어 준다
        if readSerial != engine.problemSerial { readQuestion() }
    }

    /// 닫기 — 푼 문제가 있으면 시간을 멈추고 한 번 묻는다. 없으면 잃을 것이 없으니 바로 닫는다.
    private func requestExit() {
        guard engine.answeredCount > 0 else {
            engine.abandon()
            onExit()
            return
        }
        engine.pause()
        Speech.shared.stop()
        withAnimation(.easeOut(duration: 0.2)) { confirmExit = true }
    }

    private func readQuestion() {
        // 확인 시트가 떠 있는 동안 넘어온 문제는 시트 뒤에서 읽지 않는다 — 재개할 때 읽는다
        guard AppLanguage.current.supportsReadAloud, prefs.readAloud, engine.pausedAt == nil else { return }
        readSerial = engine.problemSerial
        Speech.shared.speak(VoiceLines.question(engine.problem, mode: engine.mode, statement: engine.statement))
    }

    // 상단 바 — 모드별 진행 위젯
    private var topBar: some View {
        HStack(spacing: 8) {
            Button(action: { Haptics.impact(.light); requestExit() }) {
                roundIcon("xmark", tint: Color.world.text, fill: Color.world.paper2)
            }
            .buttonStyle(PressScaleStyle())
            .accessibilityLabel("그만하기")
            switch engine.modeKind {
            case .fixed:
                ProgressBar(value: Double(engine.idx) / Double(max(1, engine.total)))
                if engine.mode == .timeAttack {
                    SpeedTimer(engine: engine)
                } else {
                    // 폭은 가장 넓은 값("10/10")이 정한다 — 숫자가 바뀌어도 진행 막대가 흔들리지 않고, 큰 글꼴에서 잘리지 않는다
                    ZStack(alignment: .trailing) {
                        Text(verbatim: "\(engine.total)/\(engine.total)").hidden()
                        Text("\(engine.idx + 1)/\(engine.total)")
                    }
                    .font(.suite(.bold, 14, in: typeSize)).foregroundStyle(Color.world.text).monospacedDigit()
                    .fixedSize()
                    .accessibilityLabel("\(engine.total)문제 중 \(engine.idx + 1)번째")
                }
            case .timed:
                if let limit = engine.timeLimitMs {
                    CountdownTimer(engine: engine, limitMs: limit)
                }
            case .lives:
                Spacer()
                HeartsView(lives: engine.lives, max: engine.maxLives)
            }
            if AppLanguage.current.supportsReadAloud {
                readAloudToggle
            }
        }
        .frame(height: 44)
        .padding(.bottom, 8)
    }

    /// 문제 읽어주기 — 켜면 지금 문제부터 바로 읽는다. 켜진 쪽은 lav(고른 칸과 같은 색) + 남색 기호
    private var readAloudToggle: some View {
        Button {
            Haptics.impact(.light)
            prefs.readAloud.toggle()
            readQuestion()
        } label: {
            roundIcon(prefs.readAloud ? "speaker.wave.2.fill" : "speaker.slash",
                      tint: prefs.readAloud ? World.ink : Color.world.text2,
                      fill: prefs.readAloud ? Color.world.lav : Color.world.paper2)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(prefs.readAloud ? "문제 읽어주기 끄기" : "문제 읽어주기 켜기")
    }

    /// 머리 둥근 단추 — 섬 시트 머리의 닫기·뒤로 단추와 같은 모양(지름 42 + line 테두리, 누르는 칸 44)
    private func roundIcon(_ symbol: String, tint: Color, fill: Color) -> some View {
        Image(systemName: symbol)
            .font(.system(size: 17, weight: .black))
            .foregroundStyle(tint)
            .frame(width: 42, height: 42)
            .background(Circle().fill(fill))
            .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2.5))
            .frame(width: 44, height: 44)
            .contentShape(Circle())
    }

    // 점수(무제한) + 콤보
    private var scoreComboBar: some View {
        ZStack {
            if engine.modeKind != .fixed {
                HStack {
                    HStack(spacing: 4) {
                        Image(systemName: "checkmark").font(.system(size: 13, weight: .heavy)).foregroundStyle(Color.world.ok)
                        Text("\(engine.score)").font(.suite(.extrabold, 14, in: typeSize)).foregroundStyle(Color.world.text).monospacedDigit()
                    }
                    .padding(.horizontal, 10).padding(.vertical, 5)
                    .background { chipBackground }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("맞힌 문제 \(engine.score)개")
                    Spacer()
                }
            }
            if engine.combo >= 2 {
                // 홈 연속 칩과 같은 불꽃 그림 + 젤리 알약
                HStack(spacing: 6) {
                    GameArt.image("combo_flame").resizable().scaledToFit()
                        .frame(width: 16, height: 16)
                        .accessibilityHidden(true)
                    Text("\(engine.combo) 콤보")
                }
                .font(.suite(.extrabold, 12, in: typeSize))
                .foregroundStyle(Color.world.text)
                .padding(.horizontal, 12)
                .padding(.vertical, 4)
                .background { chipBackground }
                .id(engine.combo)
                .transition(.scale.combined(with: .opacity))
            }
        }
        .frame(height: 28)
        .padding(.bottom, 8)
        .animation(.spring(response: 0.3, dampingFraction: 0.6), value: engine.combo)
    }

    /// 점수·콤보 알약 바탕 — WorldChip 과 같은 젤리 알약(paper + line 테두리 + 아래 그림자, 그림자는 자리를 차지하지 않는다)
    private var chipBackground: some View {
        ZStack {
            Capsule().fill(Color.world.line).offset(y: 3)
            Capsule().fill(Color.world.paper)
            Capsule().strokeBorder(Color.world.line, lineWidth: 2)
        }
    }

    // 문제 — 식은 영역 한가운데 고정. 설명·힌트는 레이아웃을 밀지 않는 오버레이로 단다.
    // 다만 아주 큰 글꼴(키패드가 커져 영역이 낮아짐)에서 오답 설명이 영역 아래(키패드)로 넘치면 넘치는 만큼만 식을 올린다
    // — 위 ✓/✗ 표시 자리는 남긴다(계획서 3-0: 겹치지 않게). 기본 글꼴에서는 늘 0 이라 식이 움직이지 않는다
    private var problemArea: some View {
        GeometryReader { geo in
            let room = (geo.size.height - equationHeight) / 2
            let lift = engine.feedback == .wrong
                ? min(max(0, explanationHeight + Self.explanationGap - room), max(0, room - Self.markRoom)) : 0
            equation
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { equationHeight = $0 }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(SpokenMath.question(engine.problem, mode: engine.mode, statement: engine.statement))
                .accessibilityValue(accessibilityAnswerState)
                .pinnedAbove(spacing: 14) { feedbackMark }
                .pinnedBelow(spacing: Self.explanationGap, width: geo.size.width) {
                    if engine.feedback == .wrong {
                        Text(wrongExplanation)
                            .font(.suite(.bold, 15, in: typeSize)).foregroundStyle(Color.world.text2)
                            .multilineTextAlignment(.center)
                            // 식의 접근성 값("오답. …")에 이미 들어 있다 — 두 번 읽히지 않게 숨긴다
                            .accessibilityHidden(true)
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { explanationHeight = $0 }
                    }
                }
                .offset(y: -lift)
                .frame(width: geo.size.width, height: geo.size.height)
                .overlay(alignment: .bottom) { coachHintCard }
                .animation(.easeOut(duration: 0.15), value: engine.feedback)
        }
    }

    /// 식과 오답 설명 사이(pinnedBelow 기본값과 같음)·식 위 ✓/✗ 표시 자리(30pt 기호 + 14 간격)
    private static let explanationGap: CGFloat = 12
    private static let markRoom: CGFloat = 50

    /// 정답/오답 표시 — 식 위쪽에 겹쳐 띄워 식을 움직이지 않는다
    @ViewBuilder
    private var feedbackMark: some View {
        if let fb = engine.feedback {
            Image(systemName: fb == .correct ? "checkmark.circle.fill" : "xmark.circle.fill")
                .font(.system(size: 30, weight: .bold))
                .foregroundStyle(fb == .correct ? Color.world.ok : Color.gg.danger)
                .accessibilityHidden(true)
                .transition(.opacity)
        }
    }

    /// 코치 힌트 — 같은 단을 여러 번 틀렸을 때 답을 뺀 풀이를 보여 준다
    @ViewBuilder
    private var coachHintCard: some View {
        if let hint = engine.coachHint, engine.feedback == nil {
            HStack(spacing: 10) {
                Image(systemName: "lightbulb.fill")
                    .font(.system(size: 16, weight: .bold)).foregroundStyle(Color.world.text)
                VStack(alignment: .leading, spacing: 2) {
                    Text(hint.title).font(.suite(.extrabold, 13, in: typeSize)).foregroundStyle(Color.world.text)
                    Text(hint.scaffold).font(.suite(.bold, 15, in: typeSize)).foregroundStyle(Color.world.text2).monospacedDigit()
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .worldCard(Color.world.paper, radius: 16, border: 2.5, drop: 4)
            .padding(.bottom, 4)
            .transition(.opacity)
            .accessibilityElement(children: .combine)
            .accessibilityLabel("힌트, \(hint.title), \(hint.scaffold)")
        }
    }

    /// 식 — 게임 판처럼 글꼴 크기 설정을 따르지 않는 고정 크기(이미 56pt 로 큼, 화면 읽기는 그대로).
    /// 한 줄에 들면 한 줄, 좁은 화면에서 안 들면(19 × 19 = 361 등) "=" 뒤에서 두 줄로 감싼다 — 줄이지 않는다(계획서 3-0, spec-u13)
    private var equation: some View {
        let parts = equationParts
        return ViewThatFits(in: .horizontal) {
            parts.lhs + op(" = ") + parts.rhs
            VStack(spacing: 0) {
                parts.lhs + op(" =")
                parts.rhs
            }
        }
        .font(.board(.extrabold, SessionEquation.fontSize))
    }

    /// 식 두 조각 — "=" 앞(a × b)과 뒤(결과 칸). 색이 다른 조각을 Text 로 이어 붙인다
    private var equationParts: (lhs: Text, rhs: Text) {
        let p = engine.problem
        let answer = p.a * p.b
        let showAnswer = engine.feedback == .wrong
        // 정답이면 입력한 수를 초록으로 — 위치는 그대로 두고 색으로만 알린다. 빈 칸 "?" 는 흐린 글색, 입력 중인 수는 본문 글색
        let inputColor: Color = engine.feedback == .correct ? .world.ok : (engine.input.isEmpty ? .world.text3 : .world.text)
        let slot = engine.input.isEmpty ? "?" : engine.input
        if engine.mode == .truefalse, let st = engine.statement {
            let shownColor: Color = engine.feedback == .correct ? .world.ok : engine.feedback == .wrong ? .gg.danger : .world.text
            return (num("\(p.a)", .world.text) + op(" × ") + num("\(p.b)", .world.text), num("\(st.shown)", shownColor))
        } else if engine.mode == .missing {
            return (num("\(p.a)", .world.text) + op(" × ") + num(showAnswer ? "\(p.b)" : slot, showAnswer ? .world.ok : inputColor),
                    num("\(answer)", .world.text))
        }
        return (num("\(p.a)", .world.text) + op(" × ") + num("\(p.b)", .world.text),
                num(showAnswer ? "\(answer)" : slot, showAnswer ? .world.ok : inputColor))
    }

    private func num(_ s: String, _ c: Color) -> Text {
        Text(s).foregroundStyle(c).monospacedDigit()
    }
    private func op(_ s: String) -> Text {
        Text(s).foregroundStyle(Color.world.text2)
    }

    private var accessibilityAnswerState: String {
        switch engine.feedback {
        case .correct: return String(localized: "정답")
        case .wrong: return String(localized: "오답. \(wrongExplanation)")
        case nil: return engine.input.isEmpty ? "" : String(localized: "입력 \(engine.input)")
        }
    }

    private var wrongExplanation: String {
        let p = engine.problem
        let answer = p.a * p.b
        if engine.mode == .truefalse, let st = engine.statement {
            return st.isTrue ? String(localized: "맞는 식이었어요 — \(p.a) × \(p.b) = \(answer)")
                             : String(localized: "\(p.a) × \(p.b) = \(answer) — 틀린 식이에요")
        }
        let expected = engine.mode == .missing ? p.b : answer
        if let given = engine.lastGiven {
            return SpokenMath.notButIs(given: given, answer: expected)
        }
        return SpokenMath.answerIs(expected)
    }
}

// MARK: - 진행 위젯

private struct ProgressBar: View {
    var value: Double
    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.world.track)
                Capsule().fill(Color.world.ok)
                    .frame(width: geo.size.width * max(0, min(1, value)))
                    .animation(.spring(response: 0.4, dampingFraction: 0.8), value: value)
            }
        }
        .frame(height: 10)
        .accessibilityHidden(true)
    }
}

private struct SpeedTimer: View {
    let engine: SessionEngine
    /// 화면이 건 글꼴 크기 상한까지 반영된 크기 — hi/vi/id 글꼴도 상한을 지키게 suite(_:_:in:) 에 넘긴다
    @Environment(\.dynamicTypeSize) private var typeSize
    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.1)) { _ in
            let elapsed = engine.elapsedMs(at: CACurrentMediaTime() * 1000)
            // 폭은 두 자리 초("00.0s")가 정한다 — 그보다 길어지면 글을 자르지 않고 칸이 늘어난다
            ZStack(alignment: .trailing) {
                Text(verbatim: "00.0s").hidden()
                Text(String(format: "%.1fs", elapsed / 1000))
            }
            .font(.suite(.bold, 14, in: typeSize)).foregroundStyle(Color.world.text).monospacedDigit()
            .fixedSize()
        }
    }
}

private struct CountdownTimer: View {
    let engine: SessionEngine
    var limitMs: Int
    /// 화면이 건 글꼴 크기 상한까지 반영된 크기 — hi/vi/id 글꼴도 상한을 지키게 suite(_:_:in:) 에 넘긴다
    @Environment(\.dynamicTypeSize) private var typeSize
    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.1)) { _ in
            let left = max(0, Double(limitMs) - engine.elapsedMs(at: CACurrentMediaTime() * 1000))
            let sec = Int(ceil(left / 1000))
            let urgent = sec <= 10
            HStack(spacing: 8) {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(Color.world.track)
                        Capsule().fill(urgent ? Color.gg.danger : Color.world.ok)
                            .frame(width: geo.size.width * (left / Double(limitMs)))
                    }
                }
                .frame(height: 10)
                // 폭은 처음 값(제한 시간)이 정한다 — 줄어드는 숫자에 막대가 흔들리지 않고, 큰 글꼴에서 잘리지 않는다
                ZStack(alignment: .trailing) {
                    Text("\(Int(ceil(Double(limitMs) / 1000)))s").hidden()
                    Text("\(sec)s")
                }
                .font(.suite(.bold, 14, in: typeSize)).foregroundStyle(urgent ? Color.gg.danger : Color.world.text)
                .monospacedDigit()
                .fixedSize()
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("남은 시간 \(sec)초")
        }
    }
}

private struct HeartsView: View {
    var lives: Int
    var max: Int
    var body: some View {
        HStack(spacing: 4) {
            ForEach(0..<max, id: \.self) { i in
                // 섬 시트 서바이벌 칸의 하트와 같은 빨강(#F0506E), 잃은 하트는 흐린 글색
                Image(systemName: i < lives ? "heart.fill" : "heart")
                    .font(.system(size: 20))
                    .foregroundStyle(i < lives ? Color(hex: "#F0506E") : Color.world.text3)
                    .opacity(i < lives ? 1 : 0.3)
                    .scaleEffect(i < lives ? 1 : 0.8)
                    .animation(.spring(response: 0.3, dampingFraction: 0.6), value: lives)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("남은 하트 \(lives)개")
    }
}

/// 세션 식 설계 값 — 고정 56pt. 가장 긴 식이 한 줄에 드는지·두 줄로 감싼 각 줄이 드는지는 CanvasTextFitTests.testSessionLongestEquationFitsSmallestPhone 이 잰다
enum SessionEquation {
    static let fontSize: CGFloat = 56

    /// 나올 수 있는 가장 긴 식의 "=" 앞·뒤 — 2~19단 × 1~19(빈칸·OX 포함). 결과 칸은 정답·OX 로 보여 주는 수·입력(3자리까지) 중 가장 긴 것
    static var longest: (lhs: String, rhs: String) {
        var lhs = "", rhs = ""
        for a in Problems.minTable...Problems.maxTable {
            for b in Problems.minB...Problems.supportedMaxB {
                let p = Problem(a: a, b: b)
                let left = "\(a) × \(b)"
                let right = ([p.a * p.b] + Problems.statementCandidates(p)).map(String.init).max { $0.count < $1.count }!
                if left.count >= lhs.count { lhs = left }
                if right.count >= rhs.count { rhs = right }
            }
        }
        return (lhs, String(repeating: "8", count: max(rhs.count, SessionEngine.maxInputDigits)))
    }
}
