import SwiftUI

// 피드백 오버레이 — Confetti / LevelUpOverlay / AchievementToast (components/feedback 이식)

// MARK: - lucide 아이콘명 → SF Symbols 매핑 (업적 아이콘)

enum IconMap {
    static func sf(_ lucide: String) -> String {
        switch lucide {
        case "Check": return "checkmark"
        case "Target": return "target"
        case "Award": return "rosette"
        case "Zap": return "bolt.fill"
        case "Flame": return "flame.fill"
        case "CalendarCheck": return "calendar.badge.checkmark"
        case "CalendarHeart": return "calendar"
        case "Crown": return "crown.fill"
        case "Star": return "star.fill"
        case "GraduationCap": return "graduationcap.fill"
        case "Sparkles": return "sparkles"
        case "Trophy": return "trophy.fill"
        case "TrendingUp": return "chart.line.uptrend.xyaxis"
        case "Rocket": return "airplane"
        case "Timer": return "timer"
        case "HeartPulse": return "heart.fill"
        case "Compass": return "safari.fill"
        default: return "star.fill"
        }
    }
}

// MARK: - 배지 메달

/// 동그란 배지 메달(보물 탭·배지 목록·업적 상세·업적 알림이 같이 쓴다) — 받은 것은 sun 원 + 업적 기호, 못 받은 것은 점선 원 + 회색 기호. 기호는 그림이라 글꼴 크기를 따라 커지지 않는다
struct BadgeMedal: View {
    /// AchievementDef.icon (IconMap 이 SF 기호로 바꾼다)
    let icon: String
    let earned: Bool
    let diameter: CGFloat

    var body: some View {
        Image(systemName: IconMap.sf(icon))
            .font(.system(size: diameter * 0.4, weight: .bold))
            .foregroundStyle(earned ? Color.world.ink : Color.world.text3)
            .frame(width: diameter, height: diameter)
            .background {
                if earned {
                    ZStack {
                        Circle().fill(Color.world.line).offset(y: 4)
                        Circle().fill(Color.world.sun)
                        Circle().strokeBorder(Color.world.line, lineWidth: 3)
                    }
                } else {
                    ZStack {
                        Circle().fill(Color.world.paper2)
                        Circle().strokeBorder(Color.world.line.opacity(0.7), style: StrokeStyle(lineWidth: 2.5, dash: [5, 4]))
                    }
                }
            }
            .accessibilityHidden(true)
    }
}

// MARK: - Confetti

struct ConfettiView: View {
    var trigger: Int
    /// 월드 색(낮·밤 같은 값) + 월드에 없는 빨강·파랑은 GG 색(새 토큰을 만들지 않는다) — 밤 바탕에서도 보이는 밝은 조각만
    private let colors: [Color] = [.world.sun, .world.ok, .world.pink, .world.lav, .gg.danger, .gg.sky]

    struct Piece: Identifiable {
        let id = UUID()
        let x: CGFloat
        let color: Color
        let delay: Double
        let rotation: Double
        let size: CGFloat
    }
    @State private var pieces: [Piece] = []
    @State private var animate = false

    var body: some View {
        GeometryReader { geo in
            ZStack {
                ForEach(pieces) { p in
                    Rectangle()
                        .fill(p.color)
                        .frame(width: p.size, height: p.size * 1.6)
                        .rotationEffect(.degrees(animate ? p.rotation + 360 : p.rotation))
                        .position(x: p.x * geo.size.width,
                                  y: animate ? geo.size.height + 40 : -40)
                        .opacity(animate ? 0 : 1)
                        .animation(.easeIn(duration: 1.8).delay(p.delay), value: animate)
                }
            }
        }
        .allowsHitTesting(false)
        .onChange(of: trigger) { _, newValue in
            guard newValue > 0 else { return }
            spawn()
        }
    }

    private func spawn() {
        pieces = (0..<40).map { _ in
            Piece(x: CGFloat.random(in: 0...1), color: colors.randomElement()!,
                  delay: Double.random(in: 0...0.4), rotation: Double.random(in: 0...360),
                  size: CGFloat.random(in: 6...11))
        }
        animate = false
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.02) {
            animate = true
        }
    }
}

// MARK: - LevelUpOverlay

struct LevelUpOverlay: View {
    var show: Bool
    var level: Int
    var onClose: () -> Void

    var body: some View {
        if show {
            // 월드 창(잠김 카드·게임 시작 창)과 같은 남색 막 + paper 젤리 판 + 월드 글색.
            // 예전 흰 글은 밝은 테마의 흰 카드 위에서 보이지 않았다
            ZStack {
                Color(red: 27 / 255, green: 29 / 255, blue: 70 / 255).opacity(0.55).ignoresSafeArea().onTapGesture(perform: onClose)
                VStack(spacing: 12) {
                    Image(systemName: "sparkles").font(.system(size: 44)).foregroundStyle(Color.world.sun)
                        .accessibilityHidden(true)
                    WordWrappedText(String(localized: "레벨 업!"))
                        .font(.suite(.heavy, 28)).foregroundStyle(Color.world.text)
                    // 큰 숫자는 고정 설계 크기(게임 판 숫자와 같은 규칙) — "Lv.999" 도 휴대폰 폭에 든다
                    Text("Lv.\(level)").font(.board(.heavy, 48)).foregroundStyle(Color.world.text).monospacedDigit()
                        .fixedSize()
                    WordWrappedText(Level.title(level))
                        .font(.suite(.bold, 15)).foregroundStyle(Color.world.text2)
                }
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 32).padding(.vertical, 28)
                .worldCard(radius: 30)
                .padding(.horizontal, 24)
                .transition(.scale.combined(with: .opacity))
            }
            .onAppear { Haptics.success() }
        }
    }
}

// MARK: - AchievementToast

struct AchievementToast: View {
    var ids: [String]
    @State private var visible: [String] = []

    var body: some View {
        VStack(spacing: 8) {
            ForEach(visible, id: \.self) { id in
                // 정의된 업적(Achievements.all)만 — 2.9.0 에서 지운 어드벤처 업적 id 는 그리지 않는다
                if let a = Achievements.get(id) {
                    // 보물 탭과 같은 sun 메달 + paper 젤리 판(블러 그림자 없음)
                    HStack(spacing: 10) {
                        BadgeMedal(icon: a.icon, earned: true, diameter: 40)
                        VStack(alignment: .leading, spacing: 1) {
                            Text("배지를 받았어요").font(.suite(.bold, 11)).foregroundStyle(Color.world.text2)
                            Text(a.name).font(.suite(.extrabold, 15)).foregroundStyle(Color.world.text)
                        }
                        Spacer()
                    }
                    .padding(12)
                    .worldCard(radius: 18)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
        }
        .onChange(of: ids) { _, _ in showAll() }
        .onAppear { showAll() }
    }

    private func showAll() {
        guard !ids.isEmpty else { return }
        withAnimation(.spring(response: 0.4, dampingFraction: 0.7)) { visible = ids }
        Haptics.success()
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.8) {
            withAnimation { visible = [] }
        }
    }
}
