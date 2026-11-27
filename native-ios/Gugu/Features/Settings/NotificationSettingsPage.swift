import SwiftUI
import StoreKit

// 보호자 설정 › 알림 — 학습 알림·시각, 새 기능 안내 띠, 공지, 보호자 학습 소식, 광고(이벤트·혜택) (계획서 redesign-v1 3-8).
// 예전 설정 시트의 알림 섹션을 그대로 옮겼다. 알림 이동 settings/notifications 는 이 쪽을 바로 연다.
// 모양은 월드 스타일(spec-u15) — 설정 쪽과 같은 묶음·줄·스위치, 시각 ± 는 paper2 둥근 단추(꺼지면 흐린 기호).

struct NotificationSettingsPage: View {
    @Environment(GameStore.self) private var game
    @Environment(ReminderStore.self) private var reminder
    @Environment(PremiumStore.self) private var premium
    @Environment(AuthStore.self) private var auth
    @Environment(PushStore.self) private var push
    @Environment(\.openURL) private var openURL

    /// 광고 켜기 — 보호자 확인·동의 시트
    @State private var showMarketingConsent = false
    /// App Store 국가(ISO 3166-1 alpha-3, 예: "KOR") — 광고성 알림 토글 노출을 정한다 (PromoVisibility)
    @State private var storefrontCountry: String?
    /// 동의 시트가 닫힌 뒤 띄울 처리 결과 (시트가 떠 있는 동안 알림창을 겹치면 무시된다)
    @State private var pendingConsentAlert: ConsentAlert?
    @State private var consentAlert: ConsentAlert?
    /// 원격 알림 처리 실패 문구 (오프라인 등)
    @State private var pushNotice: String?

    /// 처리 결과 알림창 — 제목·본문은 명세 고정 문구
    struct ConsentAlert: Identifiable {
        let id = UUID()
        let title: String
        let message: String
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SettingsGroup(title: String(localized: "알림")) {
                // 기존 사용자 1회 안내 — 공지가 꺼져 있고 아직 닫지 않았을 때만 (공지를 켜거나 닫으면 사라진다)
                if push.isAvailable, push.settings.showsNoticeHint {
                    NoticeHintRow(onDismiss: { push.dismissNoticeHint() })
                    SettingsDivider()
                }
                ToggleRow(icon: "bell.fill", title: String(localized: "학습 알림"),
                          subtitle: String(localized: "하루 한 번, 오늘의 구구단을 알려 드려요. 밤에는 보내지 않아요."),
                          isOn: Binding(get: { reminder.settings.enabled }, set: setReminder))
                if reminder.settings.enabled {
                    SettingsDivider()
                    reminderHourRow
                }
                // 원격 알림 — Firebase 구성 파일이 없는 디버그 빌드에서는 숨긴다
                if push.isAvailable {
                    SettingsDivider()
                    ToggleRow(icon: "megaphone.fill", title: PushCopy.noticeTitle,
                              subtitle: PushCopy.noticeSubtitle,
                              isOn: Binding(get: { push.settings.notice }, set: setNotice))
                    SettingsDivider()
                    ToggleRow(icon: "chart.bar.doc.horizontal", title: PushCopy.guardianTitle,
                              subtitle: guardianEligible ? PushCopy.guardianSubtitle : PushCopy.guardianIneligible,
                              isOn: Binding(get: { push.settings.guardianReportActive(eligible: guardianEligible) },
                                            set: setGuardianReport))
                        .disabled(!guardianEligible)
                    if PromoVisibility.showsToggle(storefrontCountry: storefrontCountry, marketingOn: push.settings.marketing) {
                        SettingsDivider()
                        ToggleRow(icon: "gift.fill", title: PushCopy.marketingTitle,
                                  subtitle: marketingSubtitle,
                                  isOn: Binding(get: { push.settings.marketing }, set: setMarketing))
                    }
                }
            }
            // 앱에서는 켰지만 시스템 설정에서 꺼진 경우 — 앱이 대신 켤 수 없어 설정으로 안내한다 (원격 토글도 같다)
            if reminder.deniedBySystem || push.deniedBySystem {
                HStack(spacing: 8) {
                    Text("설정 앱에서 구구 어드벤처 알림이 꺼져 있어요.")
                        .font(.suite(.medium, 12)).foregroundStyle(Color.gg.warning)
                        .fixedSize(horizontal: false, vertical: true)
                    Spacer(minLength: 4)
                    Button("설정 열기") {
                        Haptics.impact(.light)
                        if let url = URL(string: UIApplication.openNotificationSettingsURLString) { openURL(url) }
                    }
                    .font(.suite(.extrabold, 12)).foregroundStyle(Color.world.text)
                    .frame(minHeight: 44)
                }
            }
            if let pushNotice {
                Text(pushNotice)
                    .font(.suite(.medium, 12)).foregroundStyle(Color.gg.warning)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Text(PushCopy.sectionFooter)
                .font(.suite(.medium, 12)).foregroundStyle(Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
        }
        .task {
            #if DEBUG
            // 시뮬레이터 확인용 — StoreKit 설정 파일의 국가는 Xcode 실행에만 붙는다(SIMCTL_CHILD_GUGU_STOREFRONT=KOR)
            if let debug = ProcessInfo.processInfo.environment["GUGU_STOREFRONT"] {
                storefrontCountry = debug
                return
            }
            #endif
            storefrontCountry = await Storefront.current?.countryCode
        }
        .sheet(isPresented: $showMarketingConsent, onDismiss: {
            consentAlert = pendingConsentAlert
            pendingConsentAlert = nil
        }) {
            PushConsentSheet(
                grant: { await push.grantMarketing(ctx: pushContext) },
                onFinish: finishMarketingConsent)
        }
        .alert(item: $consentAlert) { alert in
            Alert(title: Text(alert.title), message: Text(alert.message), dismissButton: .default(Text("확인")))
        }
    }

    // MARK: - 원격 알림

    private var guardianEligible: Bool { PushStore.guardianEligible(auth: auth, premium: premium) }

    /// 켜짐이면 서버가 기록한 동의 날짜 "{yyyy.MM.dd} 수신 동의"
    private var marketingSubtitle: String {
        if push.settings.marketing, let at = push.settings.marketingAt { return PushCopy.marketingSubtitleOn(at) }
        return PushCopy.marketingSubtitleOff
    }

    private var pushContext: PushStore.Context {
        .current(auth: auth, premium: premium, reminder: reminder)
    }

    private func setNotice(_ on: Bool) {
        pushNotice = nil
        Task { _ = await push.setNotice(on, ctx: pushContext) }
    }

    private func setGuardianReport(_ on: Bool) {
        pushNotice = nil
        Task { _ = await push.setGuardianReport(on, ctx: pushContext) }
    }

    /// 켜기는 보호자 확인 → 동의 → 서버 기록을 거치고, 끄기는 즉시 (결과 알림창)
    private func setMarketing(_ on: Bool) {
        pushNotice = nil
        if on {
            showMarketingConsent = true
            return
        }
        Task {
            let date = await push.revokeMarketing(ctx: pushContext)
            consentAlert = ConsentAlert(title: PushCopy.revokedTitle, message: PushCopy.revokedBody(date))
        }
    }

    private func finishMarketingConsent(_ outcome: PushStore.ConsentOutcome?) {
        switch outcome {
        case let .granted(date):
            pendingConsentAlert = ConsentAlert(title: PushCopy.grantedTitle, message: PushCopy.grantedBody(date))
        case .failed:
            pushNotice = PushCopy.consentFailed
        case .permissionDenied, nil:
            // 권한 거부는 위의 시스템 설정 안내가 맡는다
            break
        }
        showMarketingConsent = false
    }

    // MARK: - 학습 알림

    /// 알림 시각 — 야간 발송을 막기 위해 8~20시 안에서만 고른다
    private var reminderHourRow: some View {
        let hour = reminder.settings.hour
        let canEarlier = hour > ReminderPlanner.allowedHours.lowerBound
        let canLater = hour < ReminderPlanner.allowedHours.upperBound
        return HStack(spacing: 12) {
            SettingsIcon("clock")
            Text("알림 시각").font(.suite(.bold, 15)).foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
            Spacer()
            Button { changeReminderHour(by: -1) } label: { stepCircle("minus", enabled: canEarlier) }
                .buttonStyle(.plain)
                .disabled(!canEarlier)
                .accessibilityLabel("한 시간 앞당기기")
            Text(ReminderPlanner.hourLabel(hour))
                .font(.suite(.extrabold, 14)).foregroundStyle(Color.world.text).monospacedDigit()
                .frame(minWidth: 64)
            Button { changeReminderHour(by: 1) } label: { stepCircle("plus", enabled: canLater) }
                .buttonStyle(.plain)
                .disabled(!canLater)
                .accessibilityLabel("한 시간 늦추기")
        }
        .foregroundStyle(Color.world.text)
        .padding(.horizontal, 20).padding(.vertical, 10)
    }

    /// 시각 ± 둥근 단추 — paper2 원 + line 2(섬 시트 머리 둥근 단추와 같은 모양). 꺼지면 기호만 흐리게(opacity 대신 text3)
    private func stepCircle(_ symbol: String, enabled: Bool) -> some View {
        Image(systemName: symbol).font(.system(size: 13, weight: .black))
            .foregroundStyle(enabled ? Color.world.text : Color.world.text3)
            .frame(width: 36, height: 36)
            .background(Circle().fill(Color.world.paper2))
            .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2))
            .frame(width: 44, height: 44)   // 누르는 영역은 44pt (보이는 원은 36pt 그대로)
            .contentShape(Rectangle())
    }

    private func setReminder(_ on: Bool) {
        Task {
            if on {
                await reminder.enable(hour: reminder.settings.hour, state: game.state)
            } else {
                await reminder.disable()
            }
        }
    }

    private func changeReminderHour(by delta: Int) {
        Haptics.impact(.light)
        Task { await reminder.setHour(reminder.settings.hour + delta, state: game.state) }
    }
}

/// 알림 묶음 맨 위 한 줄 안내 + 닫기
private struct NoticeHintRow: View {
    var onDismiss: () -> Void
    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            SettingsIcon("sparkles", color: Color.world.text)
            Text(PushCopy.noticeHint)
                .font(.suite(.semibold, 13)).foregroundStyle(Color.world.text)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            Button {
                Haptics.impact(.light)
                withAnimation { onDismiss() }
            } label: {
                Image(systemName: "xmark").font(.system(size: 12, weight: .bold)).foregroundStyle(Color.world.text2)
                    .frame(width: 28, height: 28)
                    .background(Circle().fill(Color.world.paper2))
                    .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2))
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(PushCopy.noticeHintDismiss)
        }
        .padding(.leading, 20).padding(.trailing, 8).padding(.vertical, 6)
    }
}
