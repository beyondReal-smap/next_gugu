import SwiftUI

// 오늘의 섬 말풍선 — 홈 마당 오른쪽 위(계획서 redesign-v1 3-2, V1 shots/01-home.png).
// 섬 그림 + 단 숫자 원, "오늘의 섬" + "5단 가 볼까?", sun ▶. 누르면 지도 탭 + 그 단 섬 시트(섞어서면 섞어서 시트).
// 글은 내용만큼 키가 커진다(vi 3줄). 꼬리는 왼쪽 아래 — 구구 쪽을 가리킨다. 동작 줄이기가 아니면 위아래 2pt 둥실.
// 이상적 폭은 낱말을 자르지 않고 감을 수 있는 가장 좁은 폭이다 — 홈 장면이 이 폭으로 구구 옆에 둘지 위로 올릴지 고른다.

struct TodayBubble: View {
    let today: TodayIsland
    let action: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var floating = false

    /// 꼬리 자리 — 말풍선 아래로 내미는 높이
    static let tailHeight: CGFloat = 14

    var body: some View {
        Button {
            Haptics.impact(.light)
            action()
        } label: {
            // 가장 긴 낱말이 섬 그림·▶ 사이 글 칸에 안 들어가면(id "perkalian" AX5) 그림·▶ 을 위 줄로 올려
            // 글이 말풍선 폭 전체를 쓴다 — 낱말 안에서 끊지 않는다(3-0 ③ 배치 바꾸기)
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 8) {
                    islandArt
                    words
                    GoCircle(size: 36)
                }
                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .center, spacing: 8) {
                        islandArt
                        Spacer(minLength: 0)
                        GoCircle(size: 36)
                    }
                    words
                }
            }
            .padding(.leading, 10).padding(.trailing, 12).padding(.vertical, 10)
            .worldCard(radius: 26)
            .overlay(alignment: .bottomLeading) {
                BubbleTail()
                    .frame(width: 24, height: Self.tailHeight + 3)
                    .offset(x: 24, y: Self.tailHeight)
                    .accessibilityHidden(true)
            }
            .padding(.bottom, Self.tailHeight)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressScaleStyle())
        .offset(y: floating ? -2 : 2)
        .animation(floating ? .easeInOut(duration: 1.2).repeatForever(autoreverses: true) : .default, value: floating)
        .onAppear { floating = !reduceMotion }
        .onChange(of: reduceMotion) { _, reduce in floating = !reduce }
        .accessibilityLabel(Text("오늘의 섬, \(islandName)", comment: "홈 말풍선 낭독 — %@ = 5단 또는 섞어서"))
        .accessibilityHint(Text("눌러서 연습 방법 고르기"))
        .accessibilityIdentifier("home.bubble")
    }

    private var words: some View {
        VStack(alignment: .leading, spacing: 2) {
            WordWrappedText(String(localized: "오늘의 섬"))
                .font(.suite(.extrabold, 12))
                .foregroundStyle(Color.world.text2)
            WordWrappedText(prompt)
                .font(.suite(.heavy, 17))
                .foregroundStyle(Color.world.text)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var prompt: String {
        switch today {
        case .table(let table, _): return String(localized: "\(table)단 가 볼까?", comment: "홈 말풍선 — 오늘의 섬 권유")
        case .mixed: return String(localized: "섞어서 가 볼까?", comment: "홈 말풍선 — 모든 단을 다 했을 때 섞어서 권유")
        }
    }

    private var islandName: String {
        switch today {
        case .table(let table, _): return String(localized: "\(table)단")
        case .mixed: return String(localized: "섞어서")
        }
    }

    /// 섬 그림(지도 칸과 같은 단 → 섬) + 위에 단 숫자 원. 섞어서는 무지개(지도 섞어서 칸과 같음)
    @ViewBuilder
    private var islandArt: some View {
        switch today {
        case .table(let table, _):
            ZStack(alignment: .top) {
                IslandCell.art(table).image
                    .frame(width: 54)
                    .padding(.top, 14)
                CircleFit(minDiameter: 30, padding: 3) {
                    Text(verbatim: "\(table)")
                        .font(.suite(.heavy, 18))
                        .foregroundStyle(World.ink)
                        .monospacedDigit()
                        .fixedSize()
                }
                .background {
                    Circle().fill(Color.white)
                    Circle().strokeBorder(Color.world.line, lineWidth: 2.5)
                }
            }
            .accessibilityHidden(true)
        case .mixed:
            GameArt.image("sky_rainbow").resizable().scaledToFit()
                .frame(width: 54)
                .accessibilityHidden(true)
        }
    }
}

/// sun 원 + 남색 ▶ — 누르면 시작하는 것에만 쓴다(말풍선, 구슬 딱지)
struct GoCircle: View {
    let size: CGFloat

    var body: some View {
        ZStack {
            Circle().fill(Color.world.line).offset(y: size / 12)
            Circle().fill(Color.world.sun)
            Circle().strokeBorder(Color.world.line, lineWidth: size > 30 ? 2.5 : 2)
            PlayTriangle()
                .fill(World.ink)
                .frame(width: size * 0.3, height: size * 0.36)
                .offset(x: size * 0.05)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// ▶ 모양
struct PlayTriangle: Shape {
    func path(in rect: CGRect) -> Path {
        Path { p in
            p.move(to: CGPoint(x: rect.minX, y: rect.minY))
            p.addLine(to: CGPoint(x: rect.maxX, y: rect.midY))
            p.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
            p.closeSubpath()
        }
    }
}

/// 말풍선 꼬리 — 위 3pt 는 말풍선 테두리를 덮어 이음매를 지운다. 테두리는 아래 두 변만
private struct BubbleTail: View {
    var body: some View {
        ZStack {
            Triangle().fill(Color.world.paper)
            Triangle(open: true).stroke(Color.world.line, style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
        }
    }

    private struct Triangle: Shape {
        var open = false
        func path(in rect: CGRect) -> Path {
            Path { p in
                p.move(to: CGPoint(x: rect.minX, y: rect.minY))
                p.addLine(to: CGPoint(x: rect.minX + rect.width * 0.4, y: rect.maxY))
                p.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
                if !open { p.closeSubpath() }
            }
        }
    }
}
