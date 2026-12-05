import SwiftUI

// 섬 시트 타일 (계획서 redesign-v1 3-4, V1 shots/03-island-sheet.png).
// MethodTile = ② 풀기 — 위 칸에 실제 문제 모양("5 × 3 = ?"), 아래 칸에 모드 이름. StudyTile = ① 배우기, GameTile = ③ 놀기.
// 넘침 규칙(3-0): 숫자 상자는 내용 폭(최소 정사각)이고 식은 한 줄로 둔다 — 안 들어가면 섬 시트의 TileGrid 가 1열로 바꾼다.
// 이름은 감겨서 두 줄이 될 수 있고, 같은 줄의 타일은 TileGrid 가 높이를 맞춘다(그래서 상자는 maxHeight .infinity 로 늘어난다).
// 타일 바탕은 낮·밤 모두 같은 파스텔이다 — 위에 남색(World.ink) 식을 그려 밤 테마에서도 대비가 유지된다.

struct MethodTile: View {
    let mode: GameMode
    let sample: Problem
    let recommended: Bool
    let locked: Bool
    /// 최고 기록(섞어서의 60초 챌린지·서바이벌) — 0 이면 없음
    let best: Int
    var action: () -> Void

    init(mode: GameMode, sample: Problem, recommended: Bool, locked: Bool, best: Int, action: @escaping () -> Void) {
        precondition(Modes.list.contains { $0.id == mode }, "섬 시트 풀기 타일이 없는 모드: \(mode)")
        self.mode = mode
        self.sample = sample
        self.recommended = recommended
        self.locked = locked
        self.best = best
        self.action = action
    }

    private var name: String { Modes.def(mode).name }

    var body: some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            VStack(spacing: 0) {
                VStack(spacing: 2) {
                    // 글 딱지(추천·최고 기록) 자리를 비워 둔다 — 딱지 글은 글꼴을 따라 커져서 겹쳐 두면 식을 덮는다(자물쇠는 그림이라 V1 처럼 겹친다)
                    if hasTextCorner { corner.hidden() }
                    TileFigure(mode: mode, sample: sample)
                        .opacity(locked ? 0.45 : 1)
                }
                .padding(.horizontal, 8).padding(.top, hasTextCorner ? 0 : 16).padding(.bottom, 14)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Self.tint(mode))
                Rectangle().fill(Color.world.line).frame(height: 2.5)
                Text(name)
                    .font(.suite(.heavy, 15))
                    .foregroundStyle(Color.world.text)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 8).padding(.vertical, 8)
                    .frame(maxWidth: .infinity, minHeight: 38)
                    .background(Color.world.paper)
            }
            .overlay(alignment: .topTrailing) { corner }
            .worldTile()
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(accessibilityName)
        .accessibilityHint(locked ? Text("눌러서 보호자 부르기") : Text("눌러서 바로 시작"))
    }

    private var hasTextCorner: Bool { !locked && (recommended || best > 0) }

    @ViewBuilder
    private var corner: some View {
        if locked {
            GameArt.image("icon_lock").resizable().scaledToFit()
                .frame(width: 28, height: 28)
                .padding(6)
        } else if recommended {
            RecommendRibbon()
        } else if best > 0 {
            Text("최고 \(best)")
                .font(.suite(.heavy, 11)).foregroundStyle(World.ink).monospacedDigit()
                .padding(.horizontal, 8).padding(.vertical, 3)
                .background(Capsule().fill(Color.white))
                .overlay(Capsule().strokeBorder(World.ink, lineWidth: 2))
                .padding(6)
        }
    }

    private var accessibilityName: String {
        if locked { return String(localized: "\(name), 잠김", comment: "섬 시트 잠긴 타일 낭독") }
        if recommended { return String(localized: "\(name), 추천", comment: "섬 시트 추천 타일 낭독") }
        return best > 0 ? String(localized: "\(name), 최고 \(best)점") : name
    }

    /// 모드별 위 칸 바탕(V1 시제품 색)
    static func tint(_ mode: GameMode) -> Color {
        switch mode {
        case .practice: return Color(hex: "#E9E8FF")
        case .timeAttack: return Color(hex: "#FFF0CC")
        case .missing: return Color(hex: "#F3E6FF")
        case .truefalse: return Color(hex: "#DFF7EA")
        case .challenge: return Color(hex: "#FFE6D5")
        case .survival: return Color(hex: "#FFE1E8")
        default: return Color(hex: "#EEF2FF")
        }
    }
}

/// 타일 위 칸의 문제 모양 — 한 줄(식을 쪼개지 않는다)
private struct TileFigure: View {
    let mode: GameMode
    let sample: Problem

    var body: some View {
        if mode == .truefalse {
            // 식 상자 + O·✕ 가 한 줄에 안 들어가면(SE AX5 hi 에서 6.5pt 넘침) O·✕ 를 식 아래로 내린다 — 식은 쪼개지 않는다
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 5) { oxEquation; oxMarks }.fixedSize()
                VStack(spacing: 6) { oxEquation; HStack(spacing: 5) { oxMarks } }.fixedSize()
            }
            .accessibilityHidden(true)
        } else {
            row
        }
    }

    private var oxEquation: some View {
        NumberBox("\(sample.a)×\(sample.b)=\(IslandPlan.oxShown(sample))", small: true)
    }

    @ViewBuilder private var oxMarks: some View {
        OxCircle(mark: "O", fill: Color(hex: "#22B573"))
        OxCircle(mark: "✕", fill: Color(hex: "#F0506E"))
    }

    private var row: some View {
        let a = sample.a, b = sample.b
        return HStack(spacing: 5) {
            switch mode {
            case .practice:
                NumberBox("\(a)"); Operator("×"); NumberBox("\(b)"); Operator("="); NumberBox("?", blank: true)
            case .timeAttack:
                GameArt.image("icon_hourglass").resizable().scaledToFit().frame(width: 30, height: 40)
                NumberBox("\(a)"); Operator("×"); NumberBox("\(b)")
            case .missing:
                NumberBox("\(a)"); Operator("×"); NumberBox("?", blank: true); Operator("="); NumberBox("\(a * b)")
            case .challenge:
                CircleFit(minDiameter: 36, padding: 3) {
                    Text(verbatim: "60").font(.suite(.heavy, 15)).foregroundStyle(World.ink).monospacedDigit().fixedSize()
                }
                .background {
                    Circle().fill(Color.white)
                    Circle().strokeBorder(World.ink, lineWidth: 2.5)
                }
                NumberBox("\(a)"); Operator("×"); NumberBox("\(b)")
            case .survival:
                HStack(spacing: 1) {
                    ForEach(0..<3, id: \.self) { _ in
                        Image(systemName: "heart.fill").font(.system(size: 15, weight: .bold)).foregroundStyle(Color(hex: "#F0506E"))
                    }
                }
                NumberBox("\(a)"); Operator("×"); NumberBox("\(b)")
            default:
                EmptyView()   // .truefalse 는 body 가 따로 그린다, 나머지는 MethodTile.init 이 막는다
            }
        }
        .fixedSize()
        .accessibilityHidden(true)
    }
}

/// 숫자 상자 — 내용 폭, 최소 정사각. 빈칸(?)은 점선 + 노란 바탕
private struct NumberBox: View {
    let text: String
    var blank = false
    var small = false

    init(_ text: String, blank: Bool = false, small: Bool = false) {
        self.text = text
        self.blank = blank
        self.small = small
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: small ? 8 : 10, style: .continuous)
        Text(verbatim: text)
            .font(.suite(.heavy, small ? 14 : 20))
            .foregroundStyle(World.ink)
            .monospacedDigit()
            .padding(.horizontal, small ? 6 : 5)
            .padding(.vertical, small ? 3 : 2)
            .frame(minWidth: small ? 0 : 32, minHeight: small ? 26 : 34)
            .background(shape.fill(blank ? Color(hex: "#FFF3C4") : Color.white))
            .overlay(shape.strokeBorder(World.ink, style: StrokeStyle(lineWidth: small ? 2 : 2.5, dash: blank ? [4, 3] : [])))
    }
}

private struct Operator: View {
    let symbol: String
    init(_ symbol: String) { self.symbol = symbol }

    var body: some View {
        Text(verbatim: symbol).font(.suite(.heavy, 18)).foregroundStyle(World.ink.opacity(0.75))
    }
}

private struct OxCircle: View {
    let mark: String
    let fill: Color

    var body: some View {
        CircleFit(minDiameter: 30, padding: 3) {
            Text(verbatim: mark).font(.suite(.heavy, 16)).foregroundStyle(.white).fixedSize()
        }
        .background {
            Circle().fill(fill)
            Circle().strokeBorder(World.ink, lineWidth: 2.5)
        }
    }
}

/// "추천" 딱지 — 타일 오른쪽 위 모서리에 걸친다(sun 은 시작하는 것에만: 추천 타일이 곧 시작 단추라 sun)
private struct RecommendRibbon: View {
    var body: some View {
        let shape = UnevenRoundedRectangle(cornerRadii: .init(topLeading: 0, bottomLeading: 14, bottomTrailing: 0, topTrailing: 18),
                                           style: .continuous)
        Text("추천")
            .font(.suite(.heavy, 12)).foregroundStyle(World.ink)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.leading, 10).padding(.trailing, 9).padding(.vertical, 3)
            .background(shape.fill(Color.world.sun))
            .overlay(shape.strokeBorder(Color.world.line, lineWidth: 2.5))
            .accessibilityHidden(true)
    }
}

// MARK: - ① 배우기

/// 한 줄 전체 폭 타일 — 책 그림 + 식 칩 1개("5 × 2 = 10") + "표 보고 외우기". 칩과 글은 내용 폭.
/// 한 줄에 안 들어가면 글이 칩 아래로 내려가고, 그래도 넘치면 책 그림·칩·글을 한 줄씩 쌓는다(V1 의 칩 2개 + "…" 는 넘침의 원인이라 쓰지 않는다)
struct StudyTile: View {
    let table: Int
    let recommended: Bool
    var action: () -> Void

    private static let tint = Color(hex: "#E3F3FF")
    private var name: String { String(localized: "표 보고 외우기", comment: "섬 시트 ① 배우기 타일") }

    var body: some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 0) {
                    HStack(spacing: 10) { book; chip }
                        .padding(.horizontal, 12).padding(.vertical, 10)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                        .background(Self.tint)
                    Rectangle().fill(Color.world.line).frame(width: 2.5)
                    VStack(spacing: 2) { ribbonRoom; label }
                        .padding(.horizontal, 14).padding(.top, recommended ? 0 : 10).padding(.bottom, 10)
                        .frame(maxHeight: .infinity)
                        .background(Color.world.paper)
                }
                .fixedSize(horizontal: false, vertical: true)
                VStack(spacing: 0) {
                    VStack(spacing: 2) { ribbonRoom; HStack(spacing: 10) { book; chip } }
                        .padding(.horizontal, 12).padding(.top, recommended ? 0 : 10).padding(.bottom, 10)
                        .frame(maxWidth: .infinity)
                        .background(Self.tint)
                    Rectangle().fill(Color.world.line).frame(height: 2.5)
                    label.padding(.horizontal, 12).padding(.vertical, 10)
                        .frame(maxWidth: .infinity)
                        .background(Color.world.paper)
                }
                VStack(spacing: 0) {
                    VStack(spacing: 2) { ribbonRoom; VStack(spacing: 8) { book; chip } }
                        .padding(.horizontal, 12).padding(.top, recommended ? 0 : 10).padding(.bottom, 10)
                        .frame(maxWidth: .infinity)
                        .background(Self.tint)
                    Rectangle().fill(Color.world.line).frame(height: 2.5)
                    label.padding(.horizontal, 12).padding(.vertical, 10)
                        .frame(maxWidth: .infinity)
                        .background(Color.world.paper)
                }
            }
            .overlay(alignment: .topTrailing) { if recommended { RecommendRibbon() } }
            .worldTile()
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(recommended ? String(localized: "\(name), 추천") : name)
        .accessibilityHint(Text("구구단 표를 보고 소리로 외워요"))
    }

    /// 추천 띠 자리 — 띠는 오른쪽 위에 겹쳐 그리고, 그 아래 내용은 띠 높이만큼 내려 둔다(hi 처럼 글이 칸을 꽉 채우면 띠가 글을 덮었다)
    @ViewBuilder
    private var ribbonRoom: some View {
        if recommended { RecommendRibbon().hidden() }
    }

    private var book: some View {
        WorldArt.iconBook.image.frame(width: 46, height: 42)
    }

    /// 식 칩 하나(IslandPlan.studyChip) — 한 줄로 둔다
    private var chip: some View {
        let p = IslandPlan.studyChip(table: table)
        return NumberBox("\(p.a) × \(p.b) = \(p.a * p.b)", small: true).fixedSize()
    }

    private var label: some View {
        Text(name)
            .font(.suite(.heavy, 16))
            .foregroundStyle(Color.world.text)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
    }
}

// MARK: - ③ 놀기

/// 게임 타일 — 그림 + 이름 + 아래 줄(무료 "10문제 체험", 이용권 "5단으로"·"섞어서"). 고른 단을 못 쓰는 게임(구구 몬스터 10단 이상)은 회색 + "9단까지"
struct GameTile: View {
    let game: Minigame
    let table: Int?
    let isPremium: Bool
    var action: () -> Void

    private var enabled: Bool { game.supports(table: table) }

    private var note: String {
        guard enabled else { return String(localized: "9단까지") }
        if let trial = MinigameTrial.badge(isPremium: isPremium) { return trial }
        return table.map { String(localized: "\($0)단으로", comment: "섬 시트 게임 타일 아래 줄 — 그 단으로 시작") } ?? String(localized: "섞어서")
    }

    private var tint: Color {
        guard enabled else { return Color(hex: "#E6E9F2") }
        switch game {
        case .stairs: return Color(hex: "#D6EEFF")
        case .monster: return Color(hex: "#D4F5E1")
        case .bingo: return Color(hex: "#FFE1F0")
        case .train: return Color(hex: "#DDF3FF")
        }
    }

    var body: some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            HStack(spacing: 8) {
                GameArt.image(game.thumbnail).resizable().scaledToFit()
                    .frame(width: 56, height: 56)
                    .saturation(enabled ? 1 : 0)
                    .opacity(enabled ? 1 : 0.5)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    // 낱말(일본어는 띄어 쓴 덩어리) 안에서 끊지 않는다 — 그냥 Text 는 "九九モンスタ/ー" 처럼 장음을 줄 머리로 보냈다.
                    // 가장 좁게 접은 폭이 이름 전체라 칸에 안 들어가면 TileGrid 가 1열로 바꾼다(Android 와 같은 모습)
                    WordWrappedText(game.title)
                        .font(.suite(.heavy, 16))
                        .foregroundStyle(World.ink.opacity(enabled ? 1 : 0.55))
                        .fixedSize(horizontal: false, vertical: true)
                    Text(note)
                        .font(.suite(.bold, 12))
                        .foregroundStyle(World.ink.opacity(enabled ? 0.75 : 0.55))
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 10).padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: 72, maxHeight: .infinity, alignment: .leading)
            .background(tint)
            .worldTile()
        }
        .buttonStyle(PressScaleStyle())
        .disabled(!enabled)
        .accessibilityLabel(enabled ? "\(game.title), \(note)" : String(localized: "\(game.title), 9단까지만 할 수 있어요"))
        .accessibilityHint(enabled ? (table.map { String(localized: "\($0)단으로 시작해요") } ?? String(localized: "섞어서 시작해요")) : "")
    }
}

extension View {
    /// 섬 시트 타일 테두리 — 안쪽 칸(바탕색)을 잘라 담고 line 2.5 테두리 + 아래 4 그림자(V1 .tile)
    func worldTile(radius: CGFloat = 20) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        return clipShape(shape)
            .overlay(shape.strokeBorder(Color.world.line, lineWidth: 2.5))
            .background(shape.fill(Color.world.line).offset(y: 4))
            .contentShape(shape)
    }
}
