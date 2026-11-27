import SwiftUI

// 게임(구구 계단·구구 몬스터) 무료 체험 — 시작 전 안내, 진행 표시, 체험 종료 패널.
// 체험 규칙(몇 문제, 언제 끝나는지)은 게임 엔진의 trialLeft 가 맡고, 여기서는 보여 주기만 한다.

enum MinigameTrial {
    static var questions: Int { PremiumConfig.minigameTrialQuestions }

    /// 새 판의 체험 문제 수 — 이용권이 있으면 제한 없음(nil)
    static func limit(isPremium: Bool) -> Int? { isPremium ? nil : questions }

    /// 홈·학습 탭 카드 배지 — 무료 사용자에게만
    static func badge(isPremium: Bool) -> String? { isPremium ? nil : String(localized: "\(questions)문제 체험") }
}

/// 시작 전 안내 — 체험이 몇 문제인지 먼저 알려 끝이 갑작스럽지 않게 한다
struct TrialNotice: View {
    /// 체험 범위 — 게임 둘 다 문제 수 단위
    private var title: String { String(localized: "무료 체험 · \(MinigameTrial.questions)문제") }

    var body: some View {
        // 월드 창(게임 시작 창) 안의 크림 쪽지 — cream 바탕 + line 테두리 2
        let shape = RoundedRectangle(cornerRadius: 16, style: .continuous)
        HStack(spacing: 10) {
            // 밤 cream 은 남색이라 고정 남색(World.ink) 대신 글색을 쓴다
            Image(systemName: "ticket.fill")
                .font(.system(size: 16, weight: .heavy))
                .foregroundStyle(Color.world.text)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.suite(.heavy, 14)).foregroundStyle(Color.world.text)
                // 아이 화면이라 이용권 권유 대신 어른과 함께 연다고만 알린다(계획서 redesign-v1 3-9)
                Text("체험이 끝나면 어른이랑 같이 열 수 있어요.")
                    .font(.suite(.bold, 13)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
        }
        .padding(12)
        .background {
            shape.fill(Color.world.cream)
            shape.strokeBorder(Color.world.line, lineWidth: 2)
        }
        .accessibilityElement(children: .combine)
    }
}

/// 진행 중 "체험 2/3" — 지금 문제가 체험의 몇 번째인지. 게임 그림 위에 뜨는 paper 젤리 알약(WorldChip 과 같은 모양을 작게)
struct TrialProgressPill: View {
    /// 남은 체험 문제 수(지금 문제 포함)
    let left: Int

    var body: some View {
        let total = MinigameTrial.questions
        let current = min(total, max(1, total - left + 1))
        HStack(spacing: 4) {
            Image(systemName: "ticket.fill").font(.system(size: 9, weight: .bold))
            Text("체험 \(current)/\(total)").font(.suite(.extrabold, 11))
        }
        .foregroundStyle(Color.world.text)
        .padding(.horizontal, 8)
        .padding(.vertical, 3)
        .background {
            Capsule().fill(Color.world.line).offset(y: 2)
            Capsule().fill(Color.world.paper)
            Capsule().strokeBorder(Color.world.line, lineWidth: 2)
        }
        .fixedSize()   // 좁은 줄에서도 줄거나 접히지 않는다
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("무료 체험 \(total)문제 중 \(current)번째")
    }
}

/// 체험 문제 수를 다 채워 판이 끝났을 때의 창 — [보호자 부르기]로 그 게임 화면의 보호자 흐름을 연다(callGuardian → 3초 문 → 결제 화면).
/// 아이 화면이라 가격·이용권 이름은 없고, 잠김 카드처럼 따로 설명하지 않는다 — 이 창이 이미 아이용 설명을 한다(계획서 redesign-v1 2-8, 3-9).
/// 모양은 잠김 카드와 같은 월드 창(KidWorldModal·WorldPrimaryButton·WorldSecondaryButton, 계획서 8절 U11).
/// "다시 하기"는 두지 않는다: 체험을 이어 붙여 계속 노는 흐름을 막기 위해서다(대표님 결정).
/// 체험 수 전에 잡히거나 시간이 다 된 판은 이 창이 아니라 일반 결과 창([다시 하기])을 쓴다(2026-11-24 대표님 결정).
struct TrialEndPanel: View {
    /// 이번 판에서 맞힌 문제 수
    let correct: Int
    /// 맞힌 수 앞 문장 — 구구 몬스터는 문제가 아니라 물리친 몬스터 수로 말한다. nil 이면 "N문제를 맞혔어요!"
    var lead: String? = nil
    /// 학습 기록으로 받은 XP(구구 계단·구구 몬스터) — nil 이면 줄을 그리지 않음
    var xpEarned: Int? = nil
    /// 오늘의 미션 줄(GameResultContent.missionNote) — nil 이면 그리지 않음
    var missionNote: String? = nil
    /// [보호자 부르기] — 게임 화면의 지역 흐름 값에 callGuardian 을 보낸다
    let onCallGuardian: () -> Void
    let onExit: () -> Void

    var body: some View {
        // 밖 누르기로 닫히지 않는다 — 나가는 길은 두 단추뿐(옛 게임 창과 같음)
        KidWorldModal(onDismiss: nil) {
            GameArt.image(GameArt.GuguPose.happy.file).resizable().scaledToFit()
                .frame(width: 100, height: 100)
                .accessibilityHidden(true)

            VStack(spacing: 6) {
                // 큰 글꼴(AX5)에서 한 줄로 두면 "무료 체험은…" 으로 잘린다 — 줄을 바꿔 다 보인다(넘침 규칙 3-0)
                WordWrappedText(String(localized: "무료 체험은 여기까지!"))
                    .font(.suite(.heavy, 22)).foregroundStyle(Color.world.text)
                    .accessibilityAddTraits(.isHeader)
                WordWrappedText(message)
                    .font(.suite(.bold, 15)).foregroundStyle(Color.world.text2)
            }
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityElement(children: .combine)

            if let missionNote {
                Label {
                    WordWrappedText(missionNote)
                } icon: {
                    Image(systemName: "checkmark.seal.fill")
                }
                .font(.suite(.extrabold, 14)).foregroundStyle(Color.world.ok)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            }

            if let xpEarned {
                // 칩은 줄 높이 맞춤용으로 세로로 늘어나는 상자라, 세로 묶음 안에서는 글 높이로 고정한다
                WorldChip(text: "+\(xpEarned) XP", fill: .world.lav, foreground: World.ink)
                    .monospacedDigit()
                    .fixedSize(horizontal: false, vertical: true)
            }

            WorldPrimaryButton(title: String(localized: "보호자 부르기"), action: onCallGuardian) {
                WorldArt.iconKey.image.frame(width: 28, height: 28)
            }
            .accessibilityIdentifier("trial.callGuardian")
            WorldSecondaryButton(title: String(localized: "나가기"), action: onExit)
        }
    }

    private var message: String {
        let lead = correct > 0 ? (self.lead ?? String(localized: "\(correct)문제를 맞혔어요! ")) : ""
        return lead + String(localized: "더 놀고 싶으면 어른이랑 같이 열어요.")
    }
}
