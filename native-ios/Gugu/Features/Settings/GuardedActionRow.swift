import SwiftUI

// 되돌릴 수 없는 일 — 보호자 구역 안에서도 실행 직전에 출생연도를 한 번 더 묻는다(계획서 redesign-v1 2-3).
// 출생연도는 "누가", 그 뒤의 확인 단계는 "무엇을"을 묻는다. 통과 값은 기억하지 않고 누를 때마다 묻는다.

/// 줄 하나 — 제목 + 오른쪽 "보호자 확인" 칩. 누르면 출생연도 → 통과하면 확인 단계(confirm)를 그 자리에 보인다
struct GuardedActionRow<Confirm: View>: View {
    let action: GuardedAction
    @Binding var confirming: Bool
    @ViewBuilder var confirm: () -> Confirm

    @State private var askBirthYear = false

    var body: some View {
        Group {
            if confirming {
                VStack(alignment: .leading, spacing: 8) { confirm() }
                    .padding(.vertical, 12)
            } else {
                Button {
                    Haptics.impact(.light)
                    askBirthYear = true
                } label: {
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 8) { titleText; Spacer(minLength: 4); GuardianCheckChip() }
                        VStack(alignment: .leading, spacing: 8) { titleText; GuardianCheckChip() }
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .padding(.vertical, 14)
                    .frame(minHeight: 44)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .birthYearGate(isPresented: $askBirthYear) { confirming = true }
    }

    private var titleText: some View {
        Text(action.title)
            .font(.suite(.extrabold, 16)).foregroundStyle(Color.gg.danger)
            .fixedSize(horizontal: false, vertical: true)
    }
}

extension GuardedAction {
    var title: String {
        switch self {
        case .purchase: return String(localized: "평생 이용권")
        case .resetProgress: return String(localized: "학습 기록 초기화")
        case .deleteAccount: return String(localized: "계정 삭제")
        }
    }
}

/// 자물쇠 + "보호자 확인" — 누르면 출생연도를 묻는다는 표시. paper2 알약 + line 2, 글은 위험 동작 빨강(GG.danger)
private struct GuardianCheckChip: View {
    var body: some View {
        HStack(spacing: 4) {
            GameArt.image("icon_lock").resizable().scaledToFit().frame(width: 18, height: 18)
                .accessibilityHidden(true)
            Text(PushCopy.gateTitle)
                .font(.suite(.bold, 13)).foregroundStyle(Color.gg.danger)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 10).padding(.vertical, 6)
        .background(Color.world.paper2, in: Capsule())
        .overlay(Capsule().strokeBorder(Color.world.line, lineWidth: 2))
    }
}

/// 계정 삭제 (App Store 5.1.1(v)) — 계정 생성을 지원하는 앱은 앱 안에서 삭제도 제공해야 한다.
/// 예전 AccountSettingsCard.deleteAccountSection 을 옮겼다. 출생연도 확인 → 기존 확인 단계 → 삭제.
/// 결과 문구(notice)는 부르는 쪽이 든다 — 삭제하면 이메일 계정이 아니게 되어 이 줄의 단추가 사라지기 때문
struct DeleteAccountRow: View {
    @Binding var notice: String?
    /// false 면 결과 문구만 보인다(삭제 뒤 익명 계정)
    var showsAction: Bool

    @Environment(AuthStore.self) private var auth
    @Environment(SyncStore.self) private var sync
    @Environment(PremiumStore.self) private var premium
    @Environment(PushStore.self) private var push

    @State private var confirming = false
    @State private var deleting = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let notice {
                Text(notice)
                    .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 12)
            }
            if !showsAction {
                Color.clear.frame(height: 12)
            } else if auth.needsReauth {
                // 삭제 요청엔 유효한 로그인이 필요하다
                Text("계정 삭제는 다시 로그인한 뒤에 할 수 있어요.")
                    .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.vertical, 14)
            } else {
                GuardedActionRow(action: .deleteAccount, confirming: $confirming) {
                    Text("계정과 서버에 보관된 학습 기록을 지웁니다. 되돌릴 수 없어요.")
                        .font(.suite(.bold, 13)).foregroundStyle(Color.world.text)
                        .fixedSize(horizontal: false, vertical: true)
                    Text("기기에 있는 기록과 이용권은 그대로예요. 이용권은 「구매 복원」으로 다시 쓸 수 있어요.")
                        .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                        .fixedSize(horizontal: false, vertical: true)
                    // 나란한 두 단추는 높이를 맞추고, 가장 긴 낱말이 반 폭에 안 들면 위아래로 쌓는다(3-0)
                    TileGrid(maxColumns: 2, spacing: 8) {
                        WorldSecondaryButton(title: String(localized: "취소"), fillsHeight: true) { confirming = false }
                        WorldSecondaryButton(title: deleting ? String(localized: "삭제 중…") : String(localized: "삭제 확인"),
                                             destructive: true, fillsHeight: true, action: deleteAccount)
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .onChange(of: confirming) { _, on in if on { notice = nil } }
    }

    private func deleteAccount() {
        guard !deleting else { return }
        deleting = true
        notice = nil
        Task {
            // 기기에 남은 신원·아웃박스·서버 부여 이용권은 서버 삭제 직후(익명 재로그인을 기다리기 전)에 정리한다
            let ok = await auth.deleteAccount(onLocalSessionCleared: {
                sync.resetForAccountChange()
                premium.clearServerGrant()
                // 서버 purge 가 기기 행·동의 이력을 지웠다 — 광고 동의 초기화, 공지 토글은 유지
                push.resetForAccountDeletion()
            })
            deleting = false
            confirming = false
            notice = ok
                ? String(localized: "계정과 서버에 보관된 학습 기록을 지웠어요.")
                : String(localized: "계정을 삭제하지 못했어요. 잠시 후 다시 시도해 주세요.")
        }
    }
}
