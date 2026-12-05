package site.smap.gugudan.services

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.serialization.ExperimentalSerializationApi
import site.smap.gugudan.BuildConfig
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.PurchaseResult

// 이용 통계(Firebase Analytics) — 이벤트 이름·파라미터를 이 파일 한곳에서 정한다.
// iOS Services/AppAnalytics.swift 와 이름·파라미터를 똑같이 맞춘다 (GA 속성 하나에 두 앱 스트림이 모인다).
// 아동 대상 앱: 사용자 ID·이메일·자유 입력 문자열은 보내지 않는다. 파라미터는 정해 둔 열거값과 숫자만 쓴다.
// 광고 ID·SSAID 수집과 광고 개인화 신호는 매니페스트에서 끈다(AD_ID 권한도 제거). 결제(in_app_purchase)는
// Firebase 가 Play 결제를 자동으로 잡는다 — Firebase 프로젝트에 Google Play 연결이 필요하다.

/** 화면 이름 — screen_view 의 screen_name (iOS AnalyticsScreen) */
enum class AnalyticsScreen(val value: String) {
    ONBOARDING("onboarding"), HOME("home"), MAP("map"), TREASURE("treasure"), ISLAND("island"),
    TABLE_STUDY("table_study"), SESSION("session"), WARDROBE("wardrobe"),
    GAME_STAIRS("game_stairs"), GAME_MONSTER("game_monster"), GAME_BINGO("game_bingo"), GAME_TRAIN("game_train"),
}

/** 페이월로 가는 요청이 어디서 나왔는지 — 보호자 확인 전 단계 (paywall_request) */
sealed interface PaywallSource {
    /** 잠긴 학습 모드 카드 */
    data class LockedMode(val mode: GameMode) : PaywallSource
    /** 게임 체험 판(10문제)이 끝난 뒤 */
    data class TrialEnd(val game: Minigame) : PaywallSource
    /** 알림을 눌러 들어옴 */
    data object Push : PaywallSource

    val value: String
        get() = when (this) {
            is LockedMode -> "locked_${mode.analyticsValue}"
            is TrialEnd -> "trial_${game.analyticsValue}"
            Push -> "push"
        }
}

/** iOS rawValue 와 같은 이름 — 저장값(SerialName)을 그대로 쓴다 (timeAttack 등) */
@OptIn(ExperimentalSerializationApi::class)
val GameMode.analyticsValue: String get() = GameMode.serializer().descriptor.getElementName(ordinal)
val Minigame.analyticsValue: String get() = name.lowercase()

sealed interface AnalyticsEvent {
    data class Screen(val screen: AnalyticsScreen) : AnalyticsEvent
    data class LearnStart(val mode: GameMode, val table: Int?, val review: Boolean) : AnalyticsEvent
    data class LearnEnd(
        val mode: GameMode, val table: Int?, val correct: Int, val total: Int, val durationMs: Int, val partial: Boolean,
    ) : AnalyticsEvent
    data class GameStart(val game: Minigame, val table: Int?, val trial: Boolean) : AnalyticsEvent
    data class GameEnd(
        val game: Minigame, val score: Int, val trial: Boolean, val trialDone: Boolean, val partial: Boolean,
    ) : AnalyticsEvent
    data class PaywallRequest(val source: PaywallSource) : AnalyticsEvent
    data object PaywallView : AnalyticsEvent
    data class Purchase(val result: PurchaseResult) : AnalyticsEvent
    data class Restore(val success: Boolean) : AnalyticsEvent
    data object OnboardingComplete : AnalyticsEvent

    /** GA 이벤트 이름 (40자 이하, 영문 소문자·밑줄) */
    val name: String
        get() = when (this) {
            is Screen -> FirebaseAnalytics.Event.SCREEN_VIEW
            is LearnStart -> "learn_start"
            is LearnEnd -> "learn_end"
            is GameStart -> "game_start"
            is GameEnd -> "game_end"
            is PaywallRequest -> "paywall_request"
            PaywallView -> "paywall_view"
            is Purchase -> "purchase_result"
            is Restore -> "restore_result"
            OnboardingComplete -> "onboarding_complete"
        }

    /** GA 파라미터 — 단(table)은 섞어서(null)를 0 으로 보낸다. 참·거짓은 0/1 (iOS 와 같은 값) */
    val params: Map<String, Any>
        get() = when (this) {
            is Screen -> mapOf(
                FirebaseAnalytics.Param.SCREEN_NAME to screen.value,
                FirebaseAnalytics.Param.SCREEN_CLASS to screen.value,
            )
            is LearnStart -> mapOf("mode" to mode.analyticsValue, "table" to (table ?: 0), "review" to review.bit)
            is LearnEnd -> mapOf(
                "mode" to mode.analyticsValue, "table" to (table ?: 0), "correct" to correct, "total" to total,
                "duration_sec" to durationMs / 1000, "partial" to partial.bit,
            )
            is GameStart -> mapOf("game" to game.analyticsValue, "table" to (table ?: 0), "trial" to trial.bit)
            is GameEnd -> mapOf(
                "game" to game.analyticsValue, "score" to score, "trial" to trial.bit,
                "trial_done" to trialDone.bit, "partial" to partial.bit,
            )
            is PaywallRequest -> mapOf("paywall_source" to source.value)
            PaywallView, OnboardingComplete -> emptyMap()
            is Purchase -> mapOf("result" to result.name.lowercase())
            is Restore -> mapOf("success" to success.bit)
        }
}

private val Boolean.bit: Int get() = if (this) 1 else 0

object AppAnalytics {
    private const val TAG = "Analytics"

    /** 이벤트를 받는 곳 — 테스트는 기록용 람다로 바꾼다. 기본은 Firebase (init 전에는 아무것도 하지 않음) */
    @Volatile var sink: (AnalyticsEvent) -> Unit = ::firebaseSink

    @Volatile private var firebase: FirebaseAnalytics? = null

    /** 보호자 설정 › 이용 통계 보내기 — 저장값이 없으면 켜짐. 아동 앱이라 보호자가 언제든 끌 수 있게 둔다(개인정보 방침 제6항) */
    const val ALLOWED_KEY = "gugu.analytics"

    @Volatile var allowed = true
        private set

    /** Debug 빌드는 DebugView 를 켰을 때만 — init 에서 정한다 */
    @Volatile private var buildAllows = false

    private var persistence: Persistence? = null

    fun log(event: AnalyticsEvent) = sink(event)

    /**
     * 앱 시작 때 한 번 (MainActivity). 매니페스트에서 수집을 꺼 두었으므로 여기서 켠다.
     * Debug 빌드는 에뮬레이터·화면 촬영 자동화 기록이 운영 통계에 섞이지 않게, DebugView 를 켰을 때만
     * (adb shell setprop debug.firebase.analytics.app site.smap.gugudan) 수집한다. 설정은 기기에 남으므로 매번 정한다
     */
    fun init(context: Context, persistence: Persistence) {
        this.persistence = persistence
        allowed = persistence.getString(ALLOWED_KEY) != "0"
        buildAllows = !BuildConfig.DEBUG || DevProps.get("debug.firebase.analytics.app") == context.packageName
        firebase = FirebaseAnalytics.getInstance(context)
        applyCollection()
    }

    /**
     * 보호자가 스위치를 바꿀 때 (PrefsStore). 끄면 수집을 멈추고 기기에 쌓인 통계와 앱 인스턴스 ID 를 지운다 —
     * 다시 켜면 새 ID 로 시작해 끄기 전 기록과 이어지지 않는다
     */
    fun setAllowed(on: Boolean) {
        allowed = on
        val store = checkNotNull(persistence) { "AppAnalytics.init 전에 setAllowed" }
        store.putString(ALLOWED_KEY, if (on) "1" else "0")
        applyCollection()
        if (!on) firebase?.resetAnalyticsData()
    }

    private fun applyCollection() {
        val instance = firebase ?: return
        val enabled = buildAllows && allowed
        instance.setAnalyticsCollectionEnabled(enabled)
        val reason = if (!allowed) "보호자 설정" else "Debug — debug.firebase.analytics.app 로 켬"
        Log.i(TAG, "수집 ${if (enabled) "켜짐" else "꺼짐 ($reason)"}")
    }

    private fun firebaseSink(event: AnalyticsEvent) {
        if (!allowed) return
        val instance = firebase ?: return
        instance.logEvent(event.name, event.params.toBundle())
    }

    private fun Map<String, Any>.toBundle(): Bundle = Bundle().also { bundle ->
        for ((key, value) in this) {
            when (value) {
                is Int -> bundle.putLong(key, value.toLong())
                is String -> bundle.putString(key, value)
                else -> error("분석 파라미터 형식 아님: $key=$value")
            }
        }
    }
}
