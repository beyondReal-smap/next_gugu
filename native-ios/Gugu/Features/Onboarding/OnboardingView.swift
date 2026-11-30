import SwiftUI

// 온보딩 (Onboarding.tsx 이식) — 홈·지도와 같은 월드 스타일(하늘 바탕, 젤리 판, sun [▶ 시작하기], spec-u14)

struct OnboardingView: View {
    @Environment(GameStore.self) private var game

    /// 그림 — 게임 그림(GameArt)이 있으면 그것(연속 = 불꽃, 마스터리 = 별), 없으면 SF 기호(레벨업 — lav 상자, 레벨 색)
    private enum PointIcon {
        case art(String)
        case symbol(String)
    }
    private struct Point: Identifiable {
        let id = UUID()
        let icon: PointIcon
        let title: String
        let desc: String
    }
    private let points: [Point] = [
        Point(icon: .symbol("chart.line.uptrend.xyaxis"), title: String(localized: "레벨업"), desc: String(localized: "정답마다 XP를 모아 레벨을 올려요")),
        Point(icon: .art("combo_flame"), title: String(localized: "스트릭"), desc: String(localized: "매일 학습하면 연속 기록이 쌓여요")),
        Point(icon: .art("star"), title: String(localized: "마스터리"), desc: String(localized: "단별로 별을 모아 완전 정복해요")),
    ]

    @State private var appear = false

    /// 제목 한 문장 — 언어마다 어순이 달라 조각으로 붙이지 않고, ** 로 감싼 부분만 강조한다.
    /// 하늘 바탕(낮 하늘색·밤 남색) 위에서 읽히는 강조 글색이 월드 토큰에 없어, lav 형광펜 + 남색 글로 칠한다(lav 는 낮·밤 같은 밝은 색)
    private var headline: AttributedString {
        var text = AttributedString(localized: "구구단,\n게임처럼\n**재미있게** 배워요",
                                    comment: "온보딩 제목 — ** 사이는 강조색, 줄바꿈 위치도 언어에 맞게")
        for run in text.runs where run.inlinePresentationIntent?.contains(.stronglyEmphasized) == true {
            text[run.range].foregroundColor = World.ink
            text[run.range].backgroundColor = Color.world.lav
        }
        return text
    }

    var body: some View {
        // 큰 글꼴·긴 언어에서 화면보다 길면 스크롤한다 — 고정 화면이라 글이 말줄임(…)으로 잘렸다(글자를 줄이거나 자르지 않는다, 계획서 3-0).
        // 들어가면 지금처럼 Spacer 가 남는 높이를 나눠 갖는다(월드 창 KidWorldModal 과 같은 방법)
        ViewThatFits(in: .vertical) {
            content
            ScrollView { content }.scrollIndicators(.hidden)
        }
        // 태블릿에서 카드·버튼이 화면 끝까지 늘어나지 않게
        .readableWidth(560)
        .background(World.skyGradient.ignoresSafeArea())
        .onAppear {
            withAnimation(.easeOut(duration: 0.5)) { appear = true }
        }
    }

    private var content: some View {
        VStack(alignment: .leading, spacing: 0) {
            Spacer(minLength: 24)

            VStack(alignment: .leading, spacing: 12) {
                WorldChip(text: String(localized: "매일 1분 구구단")) {
                    Image(systemName: "sparkles")
                        .font(.system(size: 15, weight: .heavy))
                        .foregroundStyle(Color.world.text)
                        .accessibilityHidden(true)
                }
                .fixedSize(horizontal: false, vertical: true)
                Text(headline)
                    .font(.suite(.extrabold, 38))
                    .foregroundStyle(Color.world.text)

                Text("레벨 · 스트릭 · 마스터리를 모으며 자연스럽게 구구단을 익혀요.")
                    .font(.suite(.medium, 15))
                    .foregroundStyle(Color.world.text2)
                    .padding(.top, 4)
            }
            .opacity(appear ? 1 : 0)
            .offset(y: appear ? 0 : 16)

            Spacer(minLength: 32)

            VStack(spacing: 12) {
                ForEach(Array(points.enumerated()), id: \.element.id) { i, p in
                    HStack(spacing: 16) {
                        pointIcon(p.icon)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(p.title).font(.suite(.bold, 16)).foregroundStyle(Color.world.text)
                            Text(p.desc).font(.suite(.regular, 14)).foregroundStyle(Color.world.text2)
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 14)
                    .worldCard(radius: 20)
                    .opacity(appear ? 1 : 0)
                    .offset(x: appear ? 0 : -12)
                    .animation(.easeOut(duration: 0.4).delay(0.1 + Double(i) * 0.08), value: appear)
                }
            }

            Spacer(minLength: 32)

            WorldPrimaryButton(title: String(localized: "시작하기"), large: true, action: begin) {
                PlayTriangle()
                    .fill(World.ink)
                    .frame(width: 15, height: 20)
                    .accessibilityHidden(true)
            }
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }

    /// 안쪽 작은 상자(44) — 레벨업은 lav(레벨 색) 바탕 + 남색 기호, 나머지는 paper2 바탕 + 게임 그림
    private func pointIcon(_ icon: PointIcon) -> some View {
        let shape = RoundedRectangle(cornerRadius: 12, style: .continuous)
        return Group {
            switch icon {
            case .art(let file):
                GameArt.image(file).resizable().scaledToFit()
                    .frame(width: 28, height: 28)
                    .frame(width: 44, height: 44)
                    .background(shape.fill(Color.world.paper2))
            case .symbol(let name):
                Image(systemName: name)
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(World.ink)
                    .frame(width: 44, height: 44)
                    .background(shape.fill(Color.world.lav))
            }
        }
        .overlay(shape.strokeBorder(Color.world.line, lineWidth: 2))
        .accessibilityHidden(true)
    }

    private func begin() {
        Haptics.impact(.medium)
        AppAnalytics.log(.onboardingComplete)
        withAnimation { game.setOnboarded(true) }
    }
}
