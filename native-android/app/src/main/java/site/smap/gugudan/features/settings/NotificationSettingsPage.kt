package site.smap.gugudan.features.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import site.smap.gugudan.R
import site.smap.gugudan.core.PromoVisibility
import site.smap.gugudan.core.PushCopy
import site.smap.gugudan.core.ReminderPlanner
import site.smap.gugudan.designsystem.LocalGG
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.features.guardian.BirthYearGateDialog
import site.smap.gugudan.features.reminder.rememberEnableReminder
import site.smap.gugudan.features.reminder.rememberNotificationAccess
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalPush
import site.smap.gugudan.store.LocalReminder
import site.smap.gugudan.store.PushStore
import java.time.ZoneId

// 보호자 설정 › 알림 — 학습 알림·시각, 새 기능 안내 띠, 공지, 보호자 학습 소식, 광고(이벤트·혜택)
// (계획서 redesign-v1 3-8, iOS NotificationSettingsPage.swift 대응).
// 알림 이동 settings/notifications 는 이 쪽을 바로 연다.
// 월드 스타일(U15): 묶음·토글은 SettingsScreen 공용 줄, 새 기능 안내 띠는 cream 바탕 + 별 그림, 경고 글만 GG warning 그대로.

private enum class MarketingStep { NONE, GATE, CONSENT }

@Composable
fun NotificationSettingsPage() {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val game = LocalGame.current
    val reminder = LocalReminder.current
    val premium = LocalPremium.current
    val auth = LocalAuth.current
    val push = LocalPush.current
    val context = LocalContext.current
    val strings = rememberStrings()
    val scope = rememberCoroutineScope()

    val enableReminder = rememberEnableReminder { }
    val notificationAccess = rememberNotificationAccess()

    // 광고 동의 흐름: 보호자 출생연도 확인 → 동의 시트 → 서버 기록 → 처리 결과 알림창
    var marketingStep by remember { mutableStateOf(MarketingStep.NONE) }
    var marketingBusy by remember { mutableStateOf(false) }
    var marketingResult by remember { mutableStateOf<Pair<String?, String>?>(null) }
    val learningEligible = auth.isPermanent && premium.isPremium

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroup(stringResource(R.string.notifications)) {
            // 기존 사용자 1회 안내 — 공지 알림이 꺼져 있고 아직 닫지 않았을 때만
            if (push.settings.showsNoticeHint) {
                NoticeHintRow(onDismiss = { push.dismissNoticeHint() })
                SettingsDivider()
            }
            ToggleRow(
                icon = Icons.Filled.Notifications,
                title = stringResource(R.string.practice_reminder),
                subtitle = stringResource(R.string.once_a_day_we_ll_remind_you_about_today),
                checked = reminder.settings.enabled,
            ) { on -> if (on) enableReminder(reminder.settings.hour) else reminder.disable() }

            if (reminder.settings.enabled) {
                SettingsDivider()
                ReminderHourRow(
                    hour = reminder.settings.hour,
                    onChange = { nextHour -> reminder.setHour(nextHour, game.state) },
                )
            }
            SettingsDivider()
            ToggleRow(
                icon = Icons.Filled.Campaign,
                title = stringResource(R.string.announcements),
                subtitle = stringResource(R.string.important_news_such_as_updates_and),
                checked = push.settings.serviceOptIn,
            ) { on ->
                if (!on) push.setService(false)
                else notificationAccess { allowed ->
                    if (allowed) push.setService(true) else push.markDeniedBySystem()
                }
            }
            SettingsDivider()
            ToggleRow(
                icon = Icons.Filled.FamilyRestroom,
                title = stringResource(R.string.weekly_progress_for_parents),
                subtitle = if (learningEligible) stringResource(R.string.we_ll_let_you_know_when_the_weekly)
                else stringResource(R.string.available_after_you_link_an_email_and),
                checked = learningEligible && push.settings.learningOptIn,
                enabled = learningEligible,
            ) { on ->
                if (!on) push.setLearning(false)
                else notificationAccess { allowed ->
                    if (allowed) push.setLearning(true) else push.markDeniedBySystem()
                }
            }
            // 광고 토글은 한국 Play 결제 국가에만 보인다 — 이미 켜 둔 사람에게는 끌 수 있게 계속 보인다
            if (PromoVisibility.showsToggle(premium.billingCountry, push.settings.marketingOptIn)) {
                SettingsDivider()
                val consentDate = PushCopy.localDate(push.settings.marketingOptInAt, ZoneId.systemDefault())
                ToggleRow(
                    icon = Icons.Filled.CardGiftcard,
                    title = stringResource(R.string.events_offers_promotional),
                    subtitle = if (push.settings.marketingOptIn && consentDate != null) {
                        PushCopy.consentSubtitle(strings, consentDate)
                    } else {
                        PushCopy.marketingOffSubtitle(strings)
                    },
                    checked = push.settings.marketingOptIn,
                    enabled = !marketingBusy,
                ) { on ->
                    if (on) {
                        notificationAccess { allowed ->
                            if (allowed) marketingStep = MarketingStep.GATE else push.markDeniedBySystem()
                        }
                    } else {
                        // 끄기는 즉시 — 서버 기록이 실패해도 대기열에 두고 기기 날짜로 결과를 알린다
                        marketingBusy = true
                        scope.launch {
                            val done = push.revokeMarketing()
                            marketingBusy = false
                            marketingResult = PushCopy.revokedTitle(strings) to PushCopy.revokedMessage(strings, done.date)
                        }
                    }
                }
            }
        }

        // 앱에서는 켰지만 시스템 설정에서 꺼진 경우 — 앱이 대신 켤 수 없어 설정으로 안내한다
        if (reminder.deniedBySystem || push.deniedBySystem) {
            BoxRowFitOrStack(
                modifier = Modifier.fillMaxWidth(),
                leading = {
                    Text(
                        stringResource(R.string.gugu_adventure_notifications_are_turned),
                        style = suite(FontWeight.Medium, 12),
                        color = gg.warning,
                    )
                },
                trailing = {
                    Text(
                        stringResource(R.string.open_settings),
                        style = suite(FontWeight.ExtraBold, 12),
                        color = world.text,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .wrapContentHeight()
                            .clickable(role = Role.Button) {
                                Haptics.impactLight()
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                )
                            },
                    )
                },
            )
        }

        Text(
            stringResource(R.string.all_features_work_even_with),
            style = suite(FontWeight.Medium, 12),
            color = world.text2,
        )
    }

    when (marketingStep) {
        MarketingStep.NONE -> Unit
        MarketingStep.GATE -> BirthYearGateDialog(
            onCancel = { marketingStep = MarketingStep.NONE },
            onPassed = { marketingStep = MarketingStep.CONSENT },
        )
        MarketingStep.CONSENT -> MarketingConsentSheet(
            busy = marketingBusy,
            onCancel = { marketingStep = MarketingStep.NONE },
            onAgree = {
                marketingBusy = true
                scope.launch {
                    val result = push.grantMarketing()
                    marketingBusy = false
                    marketingStep = MarketingStep.NONE
                    marketingResult = when (result) {
                        is PushStore.MarketingResult.Recorded ->
                            PushCopy.grantedTitle(strings) to PushCopy.grantedMessage(strings, result.date)
                        PushStore.MarketingResult.Failed -> null to PushCopy.failedMessage(strings)
                    }
                }
            },
        )
    }

    marketingResult?.let { (title, message) ->
        PushResultDialog(title, message) { marketingResult = null }
    }
}

/** 알림 시각 — 야간 발송을 막기 위해 8~20시 안에서만 고른다. 큰 글꼴에서는 조절부가 아래 줄로 내려간다 */
@Composable
private fun ReminderHourRow(hour: Int, onChange: (Int) -> Unit) {
    val world = LocalWorld.current
    BoxRowFitOrStack(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        leading = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Schedule, null, tint = world.text2, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.reminder_time), style = suite(FontWeight.Bold, 15), color = world.text)
            }
        },
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HourStepButton(
                    icon = Icons.Filled.Remove,
                    description = stringResource(R.string.s_1_hour_earlier),
                    enabled = hour > ReminderPlanner.ALLOWED_HOURS.first,
                ) { onChange(hour - 1) }
                Text(
                    ReminderPlanner.hourLabel(hour),
                    style = suite(FontWeight.ExtraBold, 14).copy(fontFeatureSettings = "tnum"),
                    color = world.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 64.dp),
                )
                HourStepButton(
                    icon = Icons.Filled.Add,
                    description = stringResource(R.string.s_1_hour_later),
                    enabled = hour < ReminderPlanner.ALLOWED_HOURS.last,
                ) { onChange(hour + 1) }
            }
        },
    )
}

/** 설정 알림 섹션 맨 위 1회 안내 — 새로 생긴 공지 알림을 알린다 */
@Composable
private fun NoticeHintRow(onDismiss: () -> Unit) {
    val world = LocalWorld.current
    val dismissLabel = stringResource(R.string.dismiss)
    Row(
        Modifier
            .fillMaxWidth()
            .background(world.cream)
            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.game_star),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(22.dp),
        )
        Text(
            stringResource(R.string.new_turn_on_announcements_to_hear_about),
            style = suite(FontWeight.Bold, 13),
            color = world.text,
            modifier = Modifier.weight(1f),
        )
        // 보이는 아이콘은 18dp, 누르는 영역은 48dp
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { Haptics.impactLight(); onDismiss() }
                .semantics { contentDescription = dismissLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, null, tint = world.text2, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun HourStepButton(icon: ImageVector, description: String, enabled: Boolean, onTap: () -> Unit) {
    val world = LocalWorld.current
    // 보이는 원은 36dp, 누르는 영역은 48dp
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button) { Haptics.impactLight(); onTap() },
        contentAlignment = Alignment.Center,
    ) {
        // 동그란 월드 단추 모양(paper2 + line 2). 끝 시각이라 못 누르면 흐리게 하지 않고 text3 로(U14 5절)
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(world.paper2).border(2.dp, world.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                description,
                tint = if (enabled) world.text else world.text3,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
