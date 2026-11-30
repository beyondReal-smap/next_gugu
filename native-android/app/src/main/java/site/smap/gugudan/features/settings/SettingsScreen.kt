package site.smap.gugudan.features.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import site.smap.gugudan.BuildConfig
import site.smap.gugudan.R
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.Theme
import site.smap.gugudan.core.guardian.GuardedAction
import site.smap.gugudan.designsystem.LocalGG
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldButtonPair
import site.smap.gugudan.designsystem.WorldChoiceChips
import site.smap.gugudan.designsystem.WorldPairAction
import site.smap.gugudan.designsystem.WorldRoundButton
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.designsystem.readableWidth
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.services.Haptics
import site.smap.gugudan.services.rememberStrings
import site.smap.gugudan.store.AuthStore
import site.smap.gugudan.store.LocalAuth
import site.smap.gugudan.store.LocalGame
import site.smap.gugudan.store.LocalPrefs
import site.smap.gugudan.store.LocalPremium
import site.smap.gugudan.store.LocalReminder
import site.smap.gugudan.store.LocalTheme
import site.smap.gugudan.store.ThemeStore

// 보호자 설정·계정 쪽 — 보호자 화면(GuardianScreen)의 [설정·계정] 쪽 내용
// (계획서 redesign-v1 3-8, V1 shots/07-guardian-settings.png, iOS SettingsView.swift 대응).
// 묶음: 학습 / 화면·소리·알림 / 계정·이용권 / 되돌릴 수 없는 일.
// 알림·이용권·기록 지키기는 안쪽 쪽(SettingsSubpage)으로 들어간다.
// 월드 스타일(U15): 묶음 = worldCard(paper) + line 15~20% 구분선, 고르는 칩 = lav/paper2, 토글 켜짐 = ok,
// 위험 동작은 글만 상태색 빨강(GG danger) + paper2 판(빨강 토큰을 새로 만들지 않음).

val DAILY_GOAL_OPTIONS = listOf(10, 20, 30, 50)

/** V1 순서 — 낮·밤·기기 따라 */
private val THEME_OPTIONS = listOf(Theme.LIGHT, Theme.DARK, Theme.SYSTEM)

/** 설정 안쪽 쪽 식별자 */
enum class SettingsRoute { NOTIFICATIONS, PREMIUM, ACCOUNT }

@Composable
fun SettingsPage(onNavigate: (SettingsRoute) -> Unit) {
    val gg = LocalGG.current
    val world = LocalWorld.current
    val game = LocalGame.current
    val theme = LocalTheme.current
    val prefs = LocalPrefs.current
    val reminder = LocalReminder.current
    val premium = LocalPremium.current
    val auth = LocalAuth.current
    val context = LocalContext.current
    val strings = rememberStrings()

    var confirmReset by remember { mutableStateOf(false) }
    // 계정 삭제 결과 — 삭제하면 이메일 계정이 아니게 되어 줄이 사라지므로 결과는 이 쪽이 든다
    var deleteNoticeRes by remember { mutableStateOf<Int?>(null) }

    val showsDeleteAccount = auth.state !is AuthStore.State.Disabled && (auth.isPermanent || auth.needsReauth)

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        // 1. 학습
        SettingsGroup(stringResource(R.string.settings_group_learning)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsLabel(
                    icon = Icons.Filled.TrackChanges,
                    title = stringResource(R.string.daily_goal),
                    subtitle = stringResource(R.string.correct_answers_to_aim_for_each_day),
                )
                WorldChoiceChips(
                    options = DAILY_GOAL_OPTIONS,
                    selected = game.state.dailyGoal,
                    label = { strings.plural(R.plurals.answers, it, it) },
                    modifier = Modifier.padding(start = 36.dp),
                ) { goal ->
                    game.setDailyGoal(goal)
                    reminder.reschedule(game.state)
                }
            }
            SettingsDivider()
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsLabel(
                    icon = Icons.Filled.Calculate,
                    title = stringResource(R.string.multiply_up_to),
                    subtitle = stringResource(R.string.choose_how_far_each_table_goes),
                )
                WorldChoiceChips(
                    options = Problems.MAX_B_OPTIONS,
                    selected = prefs.maxMultiplier,
                    label = { strings.get(R.string.up_to_number, it) },
                    modifier = Modifier.padding(start = 36.dp),
                ) { prefs.updateMaxMultiplier(it) }
            }
            if (AppLanguage.current.supportsReadAloud) {
                SettingsDivider()
                ToggleRow(
                    icon = Icons.Filled.RecordVoiceOver,
                    title = stringResource(R.string.read_problems_aloud),
                    subtitle = stringResource(R.string.reads_each_new_problem_aloud),
                    checked = prefs.readAloud,
                ) { prefs.updateReadAloud(it) }
            }
        }

        // 2. 화면·소리·알림
        SettingsGroup(stringResource(R.string.display_sound_notifications)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsLabel(Icons.Filled.Contrast, stringResource(R.string.theme), null)
                WorldChoiceChips(
                    options = THEME_OPTIONS,
                    selected = theme.theme,
                    label = { strings.get(ThemeStore.labelRes(it)) },
                    modifier = Modifier.padding(start = 36.dp),
                ) { theme.set(it) }
            }
            // 앱 언어는 시스템 설정 > 앱 > 구구 어드벤처 > 언어에서 바꾼다 (Android 13+ 앱별 언어)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                SettingsDivider()
                LinkRow(Icons.Filled.Language, stringResource(R.string.language), AppLanguage.current.nativeName) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}".toUri())
                    )
                }
            }
            SettingsDivider()
            ToggleRow(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                title = stringResource(R.string.sound_effects),
                subtitle = null,
                checked = prefs.soundOn,
            ) { prefs.updateSound(it) }
            SettingsDivider()
            ToggleRow(
                icon = Icons.Filled.Vibration,
                title = stringResource(R.string.vibration),
                subtitle = stringResource(R.string.a_light_buzz_when_you_tap_a_button_or),
                checked = prefs.hapticsOn,
            ) { prefs.updateHaptics(it) }
            SettingsDivider()
            NavRow(
                icon = Icons.Filled.Notifications,
                title = stringResource(R.string.notifications),
                value = null,
                onTap = { onNavigate(SettingsRoute.NOTIFICATIONS) },
            )
        }

        // 3. 계정·이용권
        SettingsGroup(stringResource(R.string.account_pass)) {
            NavRow(
                icon = Icons.Filled.AutoAwesome,
                title = when {
                    premium.isPremium -> stringResource(R.string.lifetime_pass)
                    premium.isOneCoinPrice -> stringResource(R.string.lifetime_pass_just_one_500_yen_coin)
                    else -> stringResource(R.string.lifetime_pass_the_price_of_a_coffee)
                },
                value = if (premium.isPremium) stringResource(R.string.active) else premium.price,
                onTap = { onNavigate(SettingsRoute.PREMIUM) },
            )
            if (auth.state !is AuthStore.State.Disabled) {
                SettingsDivider()
                NavRow(
                    icon = Icons.Filled.Shield,
                    title = stringResource(R.string.protect_your_records),
                    value = if (auth.isPermanent) auth.email else null,
                    onTap = { onNavigate(SettingsRoute.ACCOUNT) },
                )
            }
            SettingsDivider()
            ToggleRow(
                icon = Icons.Filled.BarChart,
                title = stringResource(R.string.share_usage_statistics),
                subtitle = stringResource(R.string.share_usage_statistics_detail),
                checked = prefs.analyticsOn,
            ) { prefs.updateAnalytics(it) }
            SettingsDivider()
            val versionDescription = stringResource(
                R.string.version_build_description,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            )
            BoxRowFitOrStack(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .clearAndSetSemantics { contentDescription = versionDescription },
                leading = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Info, null, tint = world.text2, modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.version), style = suite(FontWeight.Bold, 15), color = world.text)
                    }
                },
                trailing = {
                    Text(
                        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = suite(FontWeight.Bold, 14).copy(fontFeatureSettings = "tnum"),
                        color = world.text2,
                    )
                },
            )
        }

        // 4. 되돌릴 수 없는 일 — 출생연도(누가) → 확인 단계(무엇을) → 실행 (계획서 2-3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.can_t_be_undone),
                style = suite(FontWeight.Bold, 14),
                color = gg.danger,
                modifier = Modifier.semantics { heading() },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .worldCard()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                GuardedActionRow(
                    action = GuardedAction.RESET_PROGRESS,
                    confirming = confirmReset,
                    onConfirmingChange = { confirmReset = it },
                ) {
                    Text(
                        stringResource(R.string.levels_stars_achievements_and_records),
                        style = suite(FontWeight.Bold, 13),
                        color = world.text,
                    )
                    // [취소] [초기화 확인] — 둘 다 paper2 판, 실행 쪽만 글이 상태색 빨강. 쌓일 때는 [취소]가 위
                    WorldButtonPair(
                        leading = WorldPairAction(
                            label = stringResource(R.string.cancel),
                            onClick = { confirmReset = false },
                        ),
                        trailing = WorldPairAction(
                            label = stringResource(R.string.confirm_reset),
                            onClick = {
                                game.resetProgress()
                                confirmReset = false
                            },
                            labelColor = gg.danger,
                        ),
                        trailingFirst = false,
                    )
                }
                if (showsDeleteAccount || deleteNoticeRes != null) {
                    Box(Modifier.fillMaxWidth().height(1.5.dp).background(world.line.copy(alpha = 0.18f)))
                    DeleteAccountRow(
                        noticeRes = deleteNoticeRes,
                        onNoticeChange = { deleteNoticeRes = it },
                        showsAction = showsDeleteAccount,
                    )
                }
            }
        }
    }
}

// MARK: 안쪽 쪽

@Composable
fun SettingsSubpage(
    route: SettingsRoute,
    onBack: () -> Unit,
    onOpenPaywall: () -> Unit,
) {
    val world = LocalWorld.current
    val title = when (route) {
        SettingsRoute.NOTIFICATIONS -> stringResource(R.string.notifications)
        SettingsRoute.PREMIUM -> stringResource(R.string.lifetime_pass)
        SettingsRoute.ACCOUNT -> stringResource(R.string.protect_your_records)
    }

    Column(Modifier.fillMaxSize().background(world.paper2).statusBarsPadding()) {
        Row(
            Modifier
                .readableWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 섬 시트·표 시트의 뒤로와 같은 동그란 월드 단추
            WorldRoundButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                title,
                style = suite(FontWeight.ExtraBold, 18),
                color = world.text,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .readableWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 32.dp),
        ) {
            when (route) {
                SettingsRoute.NOTIFICATIONS -> NotificationSettingsPage()
                SettingsRoute.PREMIUM -> PremiumSettingsPage(onOpenPaywall = onOpenPaywall)
                SettingsRoute.ACCOUNT -> AccountSettingsCard()
            }
        }
    }
}

// MARK: 설정 행 구성 요소 (NotificationSettingsPage·PremiumSettingsPage 에서 함께 사용)

@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val world = LocalWorld.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            style = suite(FontWeight.Bold, 14),
            color = world.text2,
            modifier = Modifier.semantics { heading() },
        )
        Column(Modifier.fillMaxWidth().worldCard(24.dp), content = content)
    }
}

/** 묶음 안 줄 구분선 — line 18% (U15 2절) */
@Composable
fun SettingsDivider() {
    val world = LocalWorld.current
    Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.5.dp).background(world.line.copy(alpha = 0.18f)))
}

@Composable
fun SettingsLabel(icon: ImageVector, title: String, subtitle: String?, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = world.text2, modifier = Modifier.size(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = suite(FontWeight.Bold, 15), color = world.text)
            if (subtitle != null) Text(subtitle, style = suite(FontWeight.Medium, 12), color = world.text2)
        }
    }
}

@Composable
fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val world = LocalWorld.current
    Row(
        Modifier
            .fillMaxWidth()
            // 행 전체가 하나의 스위치 — TalkBack 이 행과 스위치에서 두 번 멈추지 않고, 어디를 눌러도 켜고 끈다
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) { Haptics.selection(); onChange(it) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsLabel(icon, title, subtitle, Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,   // 표시만 — 입력은 행의 toggleable 이 받는다
            enabled = enabled,
            // 켜짐 = ok 바탕 + 흰 손잡이, 꺼짐 = paper2 바탕 + line 테두리. 꺼진(누를 수 없는) 토글은 흐리게 하지 않고 text3 로(U14 5절)
            colors = SwitchDefaults.colors(
                checkedTrackColor = world.ok,
                checkedThumbColor = Color.White,
                checkedBorderColor = world.line,
                uncheckedTrackColor = world.paper2,
                uncheckedThumbColor = world.text2,
                uncheckedBorderColor = world.line,
                disabledCheckedTrackColor = world.text3,
                disabledCheckedThumbColor = world.paper2,
                disabledCheckedBorderColor = world.text3,
                disabledUncheckedTrackColor = world.paper2,
                disabledUncheckedThumbColor = world.text3,
                disabledUncheckedBorderColor = world.text3,
            ),
        )
    }
}

/** 제목 + 오른쪽 값 + › — 값이 길면 제목 아래 줄로 내려간다(자르지 않는다) */
@Composable
private fun RowLabel(icon: ImageVector, title: String, value: String?) {
    val world = LocalWorld.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = world.text2, modifier = Modifier.size(20.dp))
        if (value == null) {
            Text(title, style = suite(FontWeight.Bold, 15), color = world.text, modifier = Modifier.weight(1f))
        } else {
            BoxRowFitOrStack(
                modifier = Modifier.weight(1f),
                leading = { Text(title, style = suite(FontWeight.Bold, 15), color = world.text) },
                trailing = { Text(value, style = suite(FontWeight.Bold, 14), color = world.text2) },
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            null,
            tint = world.text2,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
fun LinkRow(icon: ImageVector, title: String, value: String?, onTap: () -> Unit) {
    PressableCard(onClick = onTap) { RowLabel(icon, title, value) }
}

/** 안쪽 쪽으로 들어가는 줄 */
@Composable
private fun NavRow(icon: ImageVector, title: String, value: String?, onTap: () -> Unit) {
    PressableCard(onClick = onTap) { RowLabel(icon, title, value) }
}
