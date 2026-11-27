package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.guardian.GuardianDestination
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.core.guardian.GuardianFlow
import site.smap.gugudan.core.guardian.GuardianStep
import site.smap.gugudan.features.paywall.formatPriceChunk
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.Router
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * U9 체험 끝·결제 경로 구조 테스트 (iOS PaywallPathTests 미러):
 * 1) 체험 끝 → [보호자 부르기] → 3초 문 → 결제 화면 → 닫기 시 게임(체험 끝 창)으로 돌아온다.
 * 2) 앱 어디에서도 보호자 문 없이 PaywallScreen 을 띄울 수 없고, 옛 paywallOpen/openPaywall/gate 경로는 남아 있지 않다.
 * 3) 결제 화면에서 premium.purchase 는 출생연도 확인(BirthYearGateDialog) 통과 뒤에만 불리고, 구매 복원은 묻지 않는다.
 * 4) 새 체험 문구 2개 + "보호자 부르기"가 6개 언어 모두 번역돼 있고, 걷어 낸 옛 문구 3개는 문자열 자원에 없다.
 */
class PaywallPathTests {

    /** 1) 체험 끝 → 보호자 부르기 → 3초 문 → 결제 화면 → 닫기 → 게임 유지 */
    @Test fun trialEndCallsGuardianThenPaywallThenBackToGame() {
        val r = Router()
        r.openMinigame(Minigame.STAIRS)
        val gameId = r.minigame?.id
        assertNotNull(gameId)
        assertEquals(GuardianStep.Idle, r.guardian)

        // 체험 끝 [보호자 부르기] → 3초 문
        r.send(GuardianEvent.CallGuardian)
        assertEquals(GuardianStep.Holding(GuardianDestination.Paywall), r.guardian)
        assertEquals(gameId, r.minigame?.id, "보호자 문이 떠도 뒤 게임 화면은 닫히지 않는다")

        // 문에서 닫으면 게임(체험 끝 창)으로 그대로 복귀
        r.send(GuardianEvent.Dismiss)
        assertEquals(GuardianStep.Idle, r.guardian)
        assertEquals(gameId, r.minigame?.id)

        // 다시 불러서 3초 통과 → 결제 화면
        r.send(GuardianEvent.CallGuardian)
        r.send(GuardianEvent.HoldCompleted)
        assertEquals(GuardianStep.Open(GuardianDestination.Paywall), r.guardian)

        // 열린 상태에서 중복 CallGuardian 은 상태 유지
        r.send(GuardianEvent.CallGuardian)
        assertEquals(GuardianStep.Open(GuardianDestination.Paywall), r.guardian)

        // 결제 화면 닫기 → 게임(체험 끝 창) 그대로
        r.send(GuardianEvent.Dismiss)
        assertEquals(GuardianStep.Idle, r.guardian)
        assertEquals(gameId, r.minigame?.id)
    }

    /** 2) 앱 전체에서 결제 화면을 여는 길은 보호자 흐름(MainActivity·IslandSheet·GuardianScreen)뿐이며 옛 직접 열기 API 는 0건 */
    @Test fun paywallOpensOnlyThroughGuardianFlow() {
        val srcRoot = appMainDir().resolve("java/site/smap/gugudan")
        assertTrue(srcRoot.isDirectory, "앱 소스 폴더 없음: ${srcRoot.absolutePath}")

        val allowedPaywallFiles = setOf(
            "PaywallScreen.kt",   // 정의
            "MainActivity.kt",    // 루트 GuardianStep.Open(GuardianDestination.Paywall)
            "IslandSheet.kt",     // 섬 시트 지역 GuardianStep.Open(GuardianDestination.Paywall)
            "GuardianScreen.kt",  // 보호자 설정 › 평생 이용권 안쪽
        )
        val forbiddenLegacy = Regex("""\b(paywallOpen|openPaywall|closePaywall)\b|fun\s+gate\s*\(|\bpremium\.gate\s*\(""")

        val paywallCallers = mutableListOf<String>()
        val legacyHits = mutableListOf<String>()

        srcRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val code = stripComments(file.readText())
            if (code.contains("PaywallScreen(")) {
                paywallCallers += file.name
                assertTrue(
                    file.name in allowedPaywallFiles,
                    "보호자 흐름 밖에서 PaywallScreen 을 직접 열면 안 됨: ${file.relativeTo(srcRoot)}",
                )
            }
            forbiddenLegacy.findAll(code).forEach { m ->
                legacyHits += "${file.relativeTo(srcRoot)}: ${m.value}"
            }
        }

        assertTrue(paywallCallers.containsAll(allowedPaywallFiles), "예상 보호자 경로 누락: $paywallCallers")
        assertEquals(emptyList(), legacyHits, "옛 페이월 우회 API 가 남아 있음")
    }

    /** 3) 구매는 출생연도 확인 통과 뒤 startPurchase() 한 곳에서만 호출, 복원은 출생연도를 묻지 않음 */
    @Test fun purchaseRunsOnlyAfterBirthYear() {
        val paywallFile = appMainDir().resolve("java/site/smap/gugudan/features/paywall/PaywallScreen.kt")
        val code = stripComments(paywallFile.readText())

        // premium.purchase( 호출은 startPurchase() 본문 단 1곳뿐
        val purchaseMatches = Regex("""premium\.purchase\s*\(""").findAll(code).toList()
        assertEquals(1, purchaseMatches.size, "premium.purchase() 는 startPurchase() 한 곳에서만 불러야 함")

        val startPurchaseDecl = code.indexOf("fun startPurchase()")
        assertTrue(startPurchaseDecl >= 0, "startPurchase() 함수가 있어야 함")
        val purchaseIdx = purchaseMatches.single().range.first
        assertTrue(purchaseIdx > startPurchaseDecl, "premium.purchase() 는 startPurchase() 안에 있어야 함")

        // startPurchase() 호출처는 BirthYearGateDialog 의 onPassed 블록 단 1곳뿐
        val startCalls = Regex("""(?<!fun\s)startPurchase\s*\(\s*\)""").findAll(code).toList()
        assertEquals(1, startCalls.size, "startPurchase() 는 출생연도 확인 통과 경로에서만 불러야 함")
        val dialogIdx = code.indexOf("BirthYearGateDialog(")
        assertTrue(dialogIdx >= 0, "PaywallScreen 에 BirthYearGateDialog 가 있어야 함")
        assertTrue(startCalls.single().range.first > dialogIdx, "startPurchase() 는 BirthYearGateDialog.onPassed 안에서만 불러야 함")

        // 구매 복원은 출생연도를 묻지 않고 바로 premium.restore 를 부른다
        val restoreIdx = code.indexOf("premium.restore")
        assertTrue(restoreIdx >= 0, "구매 복원 경로가 유지돼야 함")
        val restoreWindow = code.substring(maxOf(0, restoreIdx - 120), minOf(code.length, restoreIdx + 120))
        assertFalse(restoreWindow.contains("askBirthYear"), "구매 복원은 출생연도를 묻지 않아야 함")

        // BirthYearGate 는 통과 값을 저장하지 않고 입력란을 비운다
        val gateCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/features/guardian/BirthYearGate.kt").readText())
        assertTrue(gateCode.contains("GuardianGate.isValidBirthYear("))
        assertTrue(gateCode.contains("input = \"\""))
    }

    /** 4) 새 체험 문구 2개 + "보호자 부르기"가 6개 언어 모두 번역돼 있고, 걷어 낸 옛 문구 3개는 없다 */
    @Test fun trialCopyIsTranslatedInEveryLanguage() {
        val ko = TestStrings(AppLanguage.KO)
        val koEnd = ko.get(R.string.want_to_play_more_let_s_open_it_with_a)
        val koNotice = ko.get(R.string.when_the_trial_ends_you_can_open_it_with)
        val koCall = ko.get(R.string.call_a_grown_up)
        assertEquals("더 놀고 싶으면 어른이랑 같이 열어요.", koEnd)
        assertEquals("체험이 끝나면 어른이랑 같이 열 수 있어요.", koNotice)
        assertEquals("보호자 부르기", koCall)

        for (lang in AppLanguage.entries) {
            val s = TestStrings(lang)
            val end = s.get(R.string.want_to_play_more_let_s_open_it_with_a)
            val notice = s.get(R.string.when_the_trial_ends_you_can_open_it_with)
            val call = s.get(R.string.call_a_grown_up)
            assertTrue(end.isNotBlank(), "$lang 체험 끝 설명이 비어 있음")
            assertTrue(notice.isNotBlank(), "$lang 시작 안내 설명이 비어 있음")
            assertTrue(call.isNotBlank(), "$lang 보호자 부르기 라벨이 비어 있음")
            if (lang != AppLanguage.KO) {
                assertNotEquals(koEnd, end, "$lang 체험 끝 설명 미번역")
                assertNotEquals(koNotice, notice, "$lang 시작 안내 설명 미번역")
                assertNotEquals(koCall, call, "$lang 보호자 부르기 미번역")
            }
        }

        // 걷어 낸 옛 U9 문구 3개는 모든 values*/strings.xml 에서 사라져야 한다
        val retired = listOf(
            "name=\"see_lifetime_pass\"",
            "name=\"with_the_lifetime_pass_you_can_keep\"",
            "name=\"with_the_lifetime_pass_you_can_play_with\"",
        )
        val resDir = appMainDir().resolve("res")
        val xmlFiles = resDir.walkTopDown().filter { it.isFile && it.name == "strings.xml" }.toList()
        assertTrue(xmlFiles.size >= 6, "strings.xml 6개 이상 필요: ${xmlFiles.size}")
        for (xml in xmlFiles) {
            val text = xml.readText()
            for (oldKey in retired) {
                assertFalse(text.contains(oldKey), "걷어 낸 옛 키 $oldKey 가 ${xml.relativeTo(resDir)} 에 남아 있음")
            }
        }
    }

    /** 5) U11a 게임 화면(구구 계단·구구 몬스터) 위 보호자 흐름 + 섬 시트 복귀 신호가 299초 유지 · 300초 재잠금한다 */
    @Test fun minigameGuardianFlowRelocksAt300SecondsAndStaysAt299() {
        for (game in listOf(Minigame.STAIRS, Minigame.MONSTER)) {
            val r = Router()
            r.openMinigame(game)
            val gameId = r.minigame?.id
            assertNotNull(gameId)

            // 문(Holding) 상태: 299초 유지, 300초 재잠금 — 뒤 게임은 그대로 유지
            r.send(GuardianEvent.CallGuardian)
            assertEquals(GuardianStep.Holding(GuardianDestination.Paywall), r.guardian, "$game")
            r.onAppResumed(GuardianFlow.RELOCK_AFTER_AWAY_SECONDS - 1)
            assertEquals(GuardianStep.Holding(GuardianDestination.Paywall), r.guardian, "$game Holding 299s")
            assertEquals(gameId, r.minigame?.id)
            val seq1 = r.lastAppResume?.seq
            assertEquals(1L, seq1)

            r.onAppResumed(GuardianFlow.RELOCK_AFTER_AWAY_SECONDS)
            assertEquals(GuardianStep.Idle, r.guardian, "$game Holding 300s")
            assertEquals(gameId, r.minigame?.id, "재잠금 뒤에도 뒤 게임(체험 끝 창)은 닫히지 않는다")
            assertEquals(2L, r.lastAppResume?.seq)

            // 열린 결제 화면(Open) 상태: 299초 유지, 300초 재잠금 — 뒤 게임은 그대로 유지
            r.send(GuardianEvent.CallGuardian)
            r.send(GuardianEvent.HoldCompleted)
            assertEquals(GuardianStep.Open(GuardianDestination.Paywall), r.guardian, "$game")
            r.onAppResumed(299)
            assertEquals(GuardianStep.Open(GuardianDestination.Paywall), r.guardian, "$game Open 299s")
            r.onAppResumed(300)
            assertEquals(GuardianStep.Idle, r.guardian, "$game Open 300s")
            assertEquals(gameId, r.minigame?.id)
        }

        // MainActivity.onStart → router.onAppResumed, IslandSheet → router.lastAppResume → GuardianEvent.Resumed 배선 확인
        val mainCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/MainActivity.kt").readText())
        assertTrue(mainCode.contains("router.onAppResumed(awaySeconds)"), "MainActivity 가 onAppResumed 로 복귀 신호를 보내야 함")
        val sheetCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/features/map/IslandSheet.kt").readText())
        assertTrue(sheetCode.contains("router.lastAppResume"), "IslandSheet 도 복귀 신호를 받아야 함")
        assertTrue(sheetCode.contains("GuardianEvent.Resumed(signal.awaySeconds)"), "IslandSheet 가 GuardianFlow.reduce(Resumed) 경로를 써야 함")
    }

    /** 6) U11a 체험 끝 창이 잠김 카드 월드 컴포넌트를 재사용하고, 체험 칩의 한 줄 강제·미사용 PremiumStore.isPremiumMode 가 없다 */
    @Test fun trialEndReusesWorldModalAndRemovesUnusedPremiumStoreWrapper() {
        val trialCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/features/paywall/MinigameTrial.kt").readText())
        assertTrue(trialCode.contains("KidWorldModalCard("), "TrialEndPanel 은 KidWorldModalCard 를 재사용해야 함")
        assertTrue(trialCode.contains("WorldPrimaryButton("), "TrialEndPanel 주 단추는 디자인 시스템 WorldPrimaryButton 재사용")
        assertTrue(trialCode.contains("GuardianKeyArt()"), "TrialEndPanel [보호자 부르기]는 잠김 카드와 같은 열쇠 그림")
        assertTrue(trialCode.contains("WorldSecondaryButton("), "TrialEndPanel 보조 단추는 디자인 시스템 WorldSecondaryButton 재사용")
        assertFalse(trialCode.contains("GGButton("), "TrialEndPanel 에 옛 보라 GGButton 이 남아 있으면 안 됨")
        assertFalse(trialCode.contains("maxLines = 1"), "TrialProgressPill·XP 칩에 한 줄 강제가 남아 있으면 안 됨")
        assertFalse(trialCode.contains("softWrap = false"), "TrialProgressPill 에 softWrap = false 가 남아 있으면 안 됨")

        val premiumStoreCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/store/PremiumStore.kt").readText())
        assertFalse(premiumStoreCode.contains("fun isPremiumMode("), "미사용 PremiumStore.isPremiumMode 래퍼는 삭제돼야 함")
    }

    /** 7) U11a 결제 가격 문자열이 공백으로 쪼개지지 않고 한 덩어리(NBSP)로 유지된다 */
    @Test fun paywallPriceFormatsAsNonBreakingChunk() {
        assertEquals("79.000\u00A0₫", formatPriceChunk("79.000 ₫"))
        assertEquals("$2.99", formatPriceChunk("$2.99"))
        assertEquals("₩4,400", formatPriceChunk(" ₩4,400 "))
        assertEquals("₹\u00A0299", formatPriceChunk("₹  299"))
    }

    /** 8) U11b 6-1 감사: 위험 동작(기록 초기화·계정 삭제)은 GuardedActionRow 의 출생연도 확인 통과 뒤에만 확인·실행 단계가 열린다 */
    @Test fun resetAndDeleteAccountRequireBirthYearGate() {
        val guardedCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/features/settings/GuardedActionRow.kt").readText())
        val settingsCode = stripComments(appMainDir().resolve("java/site/smap/gugudan/features/settings/SettingsScreen.kt").readText())

        // GuardedActionRow 에서 onConfirmingChange(true) 는 BirthYearGateDialog.onPassed 안에서만 호출
        val dialogIdx = guardedCode.indexOf("BirthYearGateDialog(")
        assertTrue(dialogIdx >= 0, "GuardedActionRow 는 BirthYearGateDialog 를 띄워야 함")
        val confirmTrueCalls = Regex("""onConfirmingChange\s*\(\s*true\s*\)""").findAll(guardedCode).toList()
        assertEquals(1, confirmTrueCalls.size, "확인 단계 진입은 BirthYearGateDialog 통과 단 1곳뿐이어야 함")
        assertTrue(confirmTrueCalls.single().range.first > dialogIdx)

        // resetProgress() 는 SettingsScreen 의 GuardedAction.RESET_PROGRESS 블록 안 단 1곳에서만 호출
        val resetCalls = Regex("""game\.resetProgress\s*\(""").findAll(settingsCode).toList()
        assertEquals(1, resetCalls.size)
        val resetActionIdx = settingsCode.indexOf("GuardedAction.RESET_PROGRESS")
        assertTrue(resetActionIdx >= 0 && resetCalls.single().range.first > resetActionIdx)

        // auth.deleteAccount( 는 GuardedActionRow.kt 의 GuardedAction.DELETE_ACCOUNT 블록 안 단 1곳에서만 호출
        val deleteCalls = Regex("""auth\.deleteAccount\s*\(""").findAll(guardedCode).toList()
        assertEquals(1, deleteCalls.size)
        val deleteActionIdx = guardedCode.indexOf("GuardedAction.DELETE_ACCOUNT")
        assertTrue(deleteActionIdx >= 0 && deleteCalls.single().range.first > deleteActionIdx)
    }

    private fun appMainDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return listOf(cwd.resolve("src/main"), cwd.resolve("app/src/main"))
            .firstOrNull { it.isDirectory }
            ?: error("app/src/main 폴더를 찾을 수 없음 (cwd=${cwd.absolutePath})")
    }

    /** // 줄 주석과 /* */ 블록 주석을 뺀 코드 본문만 남긴다(문자열 리터럴은 유지) */
    private fun stripComments(src: String): String =
        src.replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .replace(Regex("""(?m)//.*$"""), "")
}
