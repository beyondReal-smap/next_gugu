package site.smap.gugudan

import org.junit.Test
import site.smap.gugudan.core.AppLanguage
import site.smap.gugudan.core.DayLogEntry
import site.smap.gugudan.core.GameState
import site.smap.gugudan.core.Hints
import site.smap.gugudan.core.PremiumConfig
import site.smap.gugudan.core.TableMastery
import site.smap.gugudan.core.TableTally
import site.smap.gugudan.core.games.DailyMissionLog
import site.smap.gugudan.core.games.DailyMissionPlan
import site.smap.gugudan.core.games.MissionKind
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.PlayRewards
import site.smap.gugudan.designsystem.keepJapaneseChunks
import site.smap.gugudan.designsystem.splitWords
import site.smap.gugudan.features.home.HomeFill
import site.smap.gugudan.features.home.HomeYard
import site.smap.gugudan.features.home.splitBubbleWords
import site.smap.gugudan.store.AppTab
import site.smap.gugudan.store.DebugSeed
import site.smap.gugudan.store.IslandPick
import site.smap.gugudan.store.Minigame
import site.smap.gugudan.store.MinigameStart
import site.smap.gugudan.store.PlayRewardsDebug
import site.smap.gugudan.store.PlayRewardsStorage
import site.smap.gugudan.store.PlayRewardsStore
import site.smap.gugudan.store.Router
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 홈 「구구네 마당」 (계획서 redesign-v1 3-2, iOS HomeYardTests.swift 대응) —
 * 아이가 홈에서 보고 누르는 결과를 저장본에서 바로 검사한다.
 * 첫 실행 빈 상태, 말풍선이 여는 섬, 구슬이 시작하는 게임, 보물상자가 단추가 되는 때, 무료·이용권 게임 문 칩.
 */
class HomeYardTests {

    /** 2026-11-24(화): 미션 계단 10 · 몬스터 5 · 별 15 */
    private val tueStr = "2026-11-24"
    private val tue = LocalDate.of(2026, 11, 24)

    private fun yard(
        state: GameState = GameState(),
        rewards: PlayRewards = PlayRewards(),
        premium: Boolean = true,
    ): HomeYard = HomeYard.from(state = state, rewards = rewards, isPremium = premium, now = tue)

    /** 오늘 미션 진행도를 실제 판 기록 길(adding)로 채운 보상 저장본 */
    private fun rewards(
        stairs: Int = 0,
        monsters: Int = 0,
        stars: Int = 0,
        chestOpened: Boolean = false,
    ): PlayRewards {
        var log = DailyMissionLog(day = tueStr)
            .adding(PlayGame.STAIRS, score = stairs, stars = stars, bestStreak = 0)
            .adding(PlayGame.MONSTER, score = monsters, stars = 0, bestStreak = 0)
            .copy(chestOpened = chestOpened)
        return PlayRewards(
            missionLog = log,
            chestDays = if (chestOpened) listOf(tueStr) else emptyList(),
        )
    }

    /** 단별 최근 기록 — 그 단을 풀어 맞힌/틀린 날 하나 */
    private fun played(tables: Map<Int, Pair<Int, Int>>, on: String): DayLogEntry {
        val tallies = tables.mapValues { (_, counts) ->
            TableTally(correct = counts.first, wrong = counts.second, msSum = (counts.first + counts.second) * 3000)
        }
        return DayLogEntry(
            date = on,
            correct = tallies.values.sumOf { it.correct },
            wrong = tallies.values.sumOf { it.wrong },
            msSum = tallies.values.sumOf { it.msSum },
            misses = emptyMap(),
            tables = tallies,
        )
    }

    private class MemoryStorage : PlayRewardsStorage {
        private val data = mutableMapOf<String, String>()
        override fun read(key: String): String? = data[key]
        override fun write(key: String, value: String) { data[key] = value }
        override fun quarantine(key: String, raw: String, cause: Throwable) {}
    }

    // MARK: 빈 상태 (첫 실행)

    /** 연속 0일(불 꺼짐), 코인 0, Lv.1, 말풍선 "2단 가 볼까?", 미션 0 / 3, 상자 잠김, 도장 빈칸(오늘 = 화요일 칸), 이용권 게임 문 칩 없음 */
    @Test fun firstLaunchShowsEmptyYard() {
        val y = yard()
        assertEquals(0, y.streak)
        assertEquals(0, y.coins)
        assertEquals(1, y.level)
        assertEquals(IslandPick.Table(2), y.bubble)
        assertEquals(listOf(0, 0, 0), y.orbs.map { it.progress })
        assertEquals(0, y.doneCount)
        assertEquals(HomeYard.Chest.LOCKED, y.chest)
        assertEquals(7, y.week.size)
        assertFalse(y.week.any { it.stamped })
        assertEquals(1, y.week.indexOfFirst { it.isToday }, "월요일 다음 칸이 오늘(화)")
        assertEquals(listOf(Minigame.STAIRS, Minigame.MONSTER, Minigame.BINGO, Minigame.TRAIN), y.doors.map { it.game })
        assertEquals(listOf(null, null, null, null), y.doors.map { it.chip }, "기록 0 이면 최고 기록 칩을 숨긴다")
    }

    /** 연속 칩은 어제·오늘 이어진 기록만 — 하루를 건너뛰면 0(불 꺼진 그림) */
    @Test fun streakChipDropsToZeroAfterMissedDay() {
        val yesterday = GameState(streak = 3, lastPlayedDate = "2026-11-23")
        assertEquals(3, yard(yesterday).streak)
        val missed = GameState(streak = 3, lastPlayedDate = "2026-11-22")
        assertEquals(0, yard(missed).streak)
    }

    // MARK: 말풍선 → 섬 시트

    /**
     * 약한 단이 있으면 그 단, 없으면 로드맵의 다음 단(잘해요 단은 건너뜀), 남은 단이 모두 별 3개면 섞어서.
     * 누르면 지도 탭으로 가서 그 섬 시트가 열린다
     */
    @Test fun bubbleOpensTodaysIsland() {
        // 7단 58% (12문제) — 약해요
        val weak = GameState(dayLog = listOf(played(mapOf(7 to (7 to 5), 2 to (10 to 0)), on = "2026-11-20")))
        assertEquals(IslandPick.Table(7), yard(weak).bubble)

        // 약한 단 없음, 2단은 최근 잘해요 → 로드맵 다음 5단
        val strong2 = GameState(dayLog = listOf(played(mapOf(2 to (10 to 0)), on = "2026-11-20")))
        assertEquals(IslandPick.Table(5), yard(strong2).bubble)

        // 모든 단 별 3개 → 섞어서
        val mastered = GameState(
            tableMastery = Hints.ROADMAP_TABLES.associateWith {
                TableMastery(stars = 3, bestAccuracy = 1.0, bestAvgMs = 2000, plays = 3)
            },
        )
        assertEquals(IslandPick.Mixed, yard(mastered).bubble)

        val router = Router()
        router.openIsland(yard(weak).bubble)
        assertEquals(AppTab.MAP, router.tab)
        assertEquals(IslandPick.Table(7), router.islandSheet)

        router.tab = AppTab.HOME
        router.islandSheet = null
        router.openIsland(yard(mastered).bubble)
        assertEquals(AppTab.MAP, router.tab)
        assertEquals(IslandPick.Mixed, router.islandSheet)
    }

    // MARK: 구슬 → 게임

    /** 구슬 순서 = 미션 순서. 계단·몬스터 미션은 그 게임, 별 미션은 아직 못 끝낸 첫 게임. 누르면 그 게임이 기본 시작으로 뜬다 */
    @Test fun orbsStartTheirGame() {
        val fresh = yard()
        assertEquals(
            listOf(MissionKind.STAIRS_STEPS, MissionKind.MONSTERS_DEFEATED, MissionKind.STARS_EARNED),
            fresh.orbs.map { it.mission.kind },
        )
        assertEquals(listOf(Minigame.STAIRS, Minigame.MONSTER, Minigame.STAIRS), fresh.orbs.map { it.game })

        val stairsDone = yard(GameState(), rewards(stairs = 10, monsters = 3))
        assertEquals(listOf(10, 3, 0), stairsDone.orbs.map { it.progress })
        assertEquals(listOf(true, false, false), stairsDone.orbs.map { it.done })
        assertEquals(1, stairsDone.doneCount)
        assertEquals(listOf(Minigame.STAIRS, Minigame.MONSTER, Minigame.MONSTER), stairsDone.orbs.map { it.game }, "별 미션은 남은 몬스터로")

        val router = Router()
        router.openMinigame(stairsDone.orbs[0].game)
        assertEquals(Minigame.STAIRS, router.minigame?.game, "다 한 미션도 시작")
        assertEquals(MinigameStart.Default, router.minigame?.start)
        router.openMinigame(stairsDone.orbs[2].game)
        assertEquals(Minigame.MONSTER, router.minigame?.game)
    }

    /** 진행도는 목표에서 자른다 — "15 / 10" 이 되지 않는다 */
    @Test fun orbProgressCappedAtTarget() {
        val y = yard(GameState(), rewards(stairs = 25))
        assertEquals(10, y.orbs[0].progress)
        assertTrue(y.orbs[0].done)
    }

    // MARK: 보물상자

    /** 미션 3개를 다 하고 아직 안 열었을 때만 단추(READY). 하나라도 남으면 잠김, 연 뒤에는 OPENED + 오늘 도장 */
    @Test fun chestIsButtonOnlyWhenReady() {
        assertEquals(HomeYard.Chest.LOCKED, yard(GameState(), rewards(stairs = 10, monsters = 5, stars = 14)).chest)
        assertEquals(HomeYard.Chest.READY, yard(GameState(), rewards(stairs = 10, monsters = 5, stars = 15)).chest)

        // 실제 저장소로 열기 → 코인 +10, 상자 OPENED, 오늘 도장
        val store = PlayRewardsStore(MemoryStorage())
        store.recordRound(PlayGame.STAIRS, score = 10, stars = 15, bestStreak = 0, now = tue)
        store.recordRound(PlayGame.MONSTER, score = 5, stars = 0, bestStreak = 0, now = tue)
        val before = yard(GameState(), store.rewards)
        assertEquals(HomeYard.Chest.READY, before.chest)
        assertEquals(15, before.coins)

        assertEquals(DailyMissionPlan.CHEST_STARS, store.openChest(now = tue))
        val after = yard(GameState(), store.rewards)
        assertEquals(HomeYard.Chest.OPENED, after.chest)
        assertEquals(25, after.coins, "머리 줄 코인 칩이 +10")
        assertEquals(true, after.week.firstOrNull { it.isToday }?.stamped)
    }

    // MARK: 게임 문 칩 (무료 / 이용권)

    /** 무료는 기록과 상관없이 "10문제 체험", 이용권은 최고 기록(0 이면 칩 없음) */
    @Test fun doorChipsDifferOnlyByPass() {
        val withStairs = PlayRewards(stairsBest = 42)
        assertEquals(listOf(HomeYard.DoorChip.Best(42), null, null, null), yard(GameState(), withStairs, premium = true).doors.map { it.chip })
        val trial = HomeYard.DoorChip.Trial(PremiumConfig.MINIGAME_TRIAL_QUESTIONS)
        assertEquals(listOf(trial, trial, trial, trial), yard(GameState(), withStairs, premium = false).doors.map { it.chip })

        val withAll = PlayRewards(stairsBest = 42, monsterBest = 18, bingoBest = 3, trainBest = 23)
        assertEquals(
            listOf(HomeYard.DoorChip.Best(42), HomeYard.DoorChip.Best(18), HomeYard.DoorChip.Best(3), HomeYard.DoorChip.Best(23)),
            yard(GameState(), withAll, premium = true).doors.map { it.chip },
        )
    }

    // MARK: 말풍선 낱말 자르기 · 빈 상태 시드/훅

    /** 인도네시아어 "Ayo, perkalian 7!" 은 "perkalian" 을 통째로 두고, 일본어는 띄어쓰기 없이도 낱말로 나눈다 */
    @Test fun bubbleWordSplitPreservesLongestWord() {
        assertEquals(listOf("Ayo,", "perkalian", "7!"), splitBubbleWords("Ayo, perkalian 7!", Locale.forLanguageTag("id")))
        assertEquals(listOf("7단", "가", "볼까?"), splitBubbleWords("7단 가 볼까?", Locale.KOREAN))
        val jaWords = splitBubbleWords("7のだん、いってみる？", Locale.JAPANESE)
        assertTrue(jaWords.size > 1, "일본어는 문장 통째가 아니라 낱말 조각으로 나뉘어야 함: $jaWords")
    }

    /** U11a 6개 언어의 보호자 문 "꾹 누르기"·홈 문 이름·무료 체험 칩 낱말이 중간에서 깨지지 않고 온전한 낱말 목록으로 나뉜다 */
    @Test fun splitWordsPreservesGateAndDoorWordsAcrossAllSixLanguages() {
        assertEquals(listOf("꾹", "누르기"), splitWords("꾹 누르기", Locale.KOREAN))
        assertEquals(listOf("꾹", "누르는", "중…"), splitWords("꾹 누르는 중…", Locale.KOREAN))
        assertEquals(listOf("10문제", "체험"), splitWords("10문제 체험", Locale.KOREAN))

        val locales = mapOf(
            AppLanguage.KO to Locale.KOREAN,
            AppLanguage.EN to Locale.ENGLISH,
            AppLanguage.JA to Locale.JAPANESE,
            AppLanguage.HI to Locale.forLanguageTag("hi"),
            AppLanguage.VI to Locale.forLanguageTag("vi"),
            AppLanguage.ID to Locale.forLanguageTag("id"),
        )
        for (lang in AppLanguage.entries) {
            val s = TestStrings(lang)
            val loc = locales.getValue(lang)
            val samples = listOf(
                s.get(R.string.press_hold),
                s.get(R.string.holding),
                s.plural(R.plurals.free_problems, PremiumConfig.MINIGAME_TRIAL_QUESTIONS, PremiumConfig.MINIGAME_TRIAL_QUESTIONS),
                s.get(R.string.stairs_title),
                s.get(R.string.monster_title),
            )
            for (text in samples) {
                val words = splitWords(text, loc)
                assertTrue(words.isNotEmpty(), "$lang '$text' 낱말이 비어 있으면 안 됨")
                assertTrue(words.all { it.isNotBlank() }, "$lang '$text' 빈 낱말 포함: $words")
            }
        }
    }

    /** U11a+ A1: 일본어 띄어쓴 덩어리(わかち書き)는 공백·구두점 경계에서만 줄이 바뀌고 덩어리 안에서 끊기지 않는다 */
    @Test fun japaneseChunksNeverBreakMidWordAndOtherLanguagesStayUntouched() {
        // UAX #14 LB11(× WJ / WJ ×): Word Joiner(U+2060)로 묶이지 않은 경계만 줄바꿈 가능 자리로 본다
        fun breakableSegments(text: String): List<String> {
            val segs = mutableListOf<String>()
            val cur = StringBuilder()
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val n = Character.charCount(cp)
                if (cp == 0x2060) {
                    i += n
                    continue
                }
                cur.appendCodePoint(cp)
                val nextIdx = i + n
                val joinedToNext = nextIdx < text.length && text[nextIdx] == '\u2060'
                if (!joinedToNext) {
                    segs.add(cur.toString())
                    cur.setLength(0)
                }
                i = nextIdx
            }
            if (cur.isNotEmpty()) segs.add(cur.toString())
            return segs
        }

        // 1. 보호자 문 카드 닫기 단추("子どもの 画面に もどる" → "も/どる" 금지) 및 잠김·체험 끝·홈 칩 문구
        assertEquals(
            listOf("子どもの", " ", "画面に", " ", "もどる"),
            breakableSegments(keepJapaneseChunks("子どもの 画面に もどる", AppLanguage.JA)),
        )
        assertEquals(
            listOf("おうちの人と", " ", "いっしょに", " ", "ひらこう"),
            breakableSegments(keepJapaneseChunks("おうちの人と いっしょに ひらこう", AppLanguage.JA)),
        )
        assertEquals(
            listOf("また", " ", "こんどに", " ", "する"),
            breakableSegments(keepJapaneseChunks("また こんどに する", AppLanguage.JA)),
        )
        assertEquals(
            listOf("おためしは", " ", "ここまで！"),
            breakableSegments(keepJapaneseChunks("おためしは ここまで！", AppLanguage.JA)),
        )
        assertEquals(
            listOf("10もん", " ", "おためし"),
            breakableSegments(keepJapaneseChunks("10もん おためし", AppLanguage.JA)),
        )
        assertEquals(
            listOf("おうちの人を", " ", "よぶ"),
            breakableSegments(keepJapaneseChunks("おうちの人を よぶ", AppLanguage.JA)),
        )

        // 2. 구두점(・、)으로 이어진 아이 문구도 낱말 중간이 아니라 구두점 뒤에서만 줄바꿈 가능
        assertEquals(
            listOf("けっさい・", "リセット・", "アカウントさくじょは", " ", "中で", " ", "もう一ど", " ", "かくにんします。"),
            breakableSegments(
                keepJapaneseChunks("けっさい・リセット・アカウントさくじょは 中で もう一ど かくにんします。", AppLanguage.JA),
            ),
        )
        assertEquals(
            listOf("7のだん、", "いってみる？"),
            breakableSegments(keepJapaneseChunks("7のだん、いってみる？", AppLanguage.JA)),
        )
        assertEquals(
            listOf("おしています…"),
            breakableSegments(keepJapaneseChunks("おしています…", AppLanguage.JA)),
        )
        assertEquals(listOf("子どもの", "画面に", "もどる"), splitWords("子どもの 画面に もどる", Locale.JAPANESE))
        assertEquals(listOf("おしています…"), splitWords("おしています…", Locale.JAPANESE))

        // 3. 이모지 서로게이트 쌍이 깨지지 않는다
        val emojiLine = "🪙 ワンコイン"
        val protectedEmoji = keepJapaneseChunks(emojiLine, AppLanguage.JA)
        assertEquals(emojiLine, protectedEmoji.replace("\u2060", ""))
        assertEquals(listOf("🪙", " ", "ワンコイン"), breakableSegments(protectedEmoji))

        // 4. 띄어쓰기 없는 긴 어른용 문구(결제 화면)는 WordBreak.Phrase 문절 줄바꿈에 맡긴다
        val paywallHero = "ワンコインで、\nお子さまの九九の力を育てる"
        val protectedHero = keepJapaneseChunks(paywallHero, AppLanguage.JA)
        assertEquals(paywallHero, protectedHero.replace("\u2060", ""))
        assertFalse(protectedHero.substringAfter('\n').contains('\u2060'), "띄어쓰기 없는 긴 어른 절은 문절 줄바꿈 유지")

        // 5. 일본어 외 언어는 원문 그대로
        for (lang in AppLanguage.entries.filter { it != AppLanguage.JA }) {
            val sample = "아이 화면으로 돌아가기"
            assertEquals(sample, keepJapaneseChunks(sample, lang), "$lang 원문 유지")
        }
    }

    /** DebugSeed "empty" 와 PlayRewardsDebug fresh=1 — 첫 실행 빈 마당을 만들고 이어지는 훅은 그 위에 덮어쓴다 */
    @Test fun emptySeedAndFreshPlayHookResetSavedState() {
        val empty = DebugSeed.state("empty", tueStr)
        assertTrue(empty.onboarded)
        assertEquals(0, empty.totalXp)
        assertEquals(0, empty.streak)
        assertTrue(empty.tableMastery.isEmpty())

        val storage = MemoryStorage()
        val seeded = PlayRewardsStore(storage)
        seeded.recordRound(PlayGame.STAIRS, score = 42, stars = 99, bestStreak = 12, now = tue)
        assertEquals(99, seeded.stars)
        assertEquals(42, seeded.best(PlayGame.STAIRS))

        val fresh = PlayRewardsStore(
            storage,
            debug = PlayRewardsDebug.from { if (it == "debug.gugu.play_fresh") "1" else null },
        )
        assertEquals(0, fresh.stars)
        assertEquals(0, fresh.best(PlayGame.STAIRS))
        assertEquals(0, fresh.best(PlayGame.MONSTER))
        assertTrue(fresh.rewards.adventureMigrated)

        val freshWithStars = PlayRewardsStore(
            storage,
            debug = PlayRewardsDebug.from {
                when (it) {
                    "debug.gugu.play_fresh" -> "1"
                    "debug.gugu.play_stars" -> "77"
                    else -> null
                }
            },
        )
        assertEquals(77, freshWithStars.stars)
        assertEquals(0, freshWithStars.best(PlayGame.STAIRS))
    }

    // MARK: 키 큰 화면 여백 분배 (HomeFill, 선택지 A + 간격 상한 48dp)

    private fun computeHomeFill(
        viewport: Int,
        doorRows: Int = 1,
        baseGapPx: Int = 10,
        baseBottomPaddingPx: Int = 16,
        maxGapPx: Int = 48,
    ): HomeFill = HomeFill.compute(
        viewportHeightPx = viewport,
        topPaddingPx = 4,
        headerHeightPx = 44,
        sceneHeightPx = 168,
        missionsHeightPx = 196,
        doorsBaseHeightPx = 188,
        baseArtPx = 138,
        maxArtPx = 164,
        doorRows = doorRows,
        baseGapPx = baseGapPx,
        baseBottomPaddingPx = baseBottomPaddingPx,
        maxGapPx = maxGapPx,
    )

    /** 남는 높이는 먼저 게임 문 그림(138→164)에 주고, 남은 여백은 4개 간격으로 고르게 나누며, 넘치면 줄이지 않는다 */
    @Test fun homeFillGrowsDoorArtFirstThenSpreadsFourGaps() {
        // 자연 높이 = 4 + 44 + 10 + 168 + 10 + 196 + 10 + 188 + 16 = 646

        // 1. 내용이 화면보다 길면(작은 화면·큰 글꼴) 줄이지 않고 자연 크기 유지
        val compact = computeHomeFill(viewport = 510)
        assertEquals(138, compact.doorArtPx)
        assertEquals(10, compact.headerToScenePx)
        assertEquals(0, compact.sceneExtraPx)
        assertEquals(10, compact.sceneToMissionsPx)
        assertEquals(10, compact.missionsToDoorsPx)
        assertEquals(16, compact.bottomPaddingPx)
        assertEquals(646, compact.totalHeightPx)

        // 2. 남는 높이가 26 이하이면 게임 문 그림만 키우고 간격·장면은 그대로
        val smallSlack = computeHomeFill(viewport = 660)
        assertEquals(152, smallSlack.doorArtPx)
        assertEquals(10, smallSlack.headerToScenePx)
        assertEquals(0, smallSlack.sceneExtraPx)
        assertEquals(10, smallSlack.sceneToMissionsPx)
        assertEquals(10, smallSlack.missionsToDoorsPx)
        assertEquals(16, smallSlack.bottomPaddingPx)
        assertEquals(660, smallSlack.totalHeightPx)

        // 3. 기준 휴대폰(예: Pixel 9 Pro viewport 796 — 모든 간격이 48 아래): 기존 기대값 그대로, 장면 추가 0
        val phone = computeHomeFill(viewport = 796)
        assertEquals(164, phone.doorArtPx)
        assertEquals(41, phone.headerToScenePx)
        assertEquals(0, phone.sceneExtraPx)
        assertEquals(41, phone.sceneToMissionsPx)
        assertEquals(41, phone.missionsToDoorsPx)
        assertEquals(47, phone.bottomPaddingPx)
        assertEquals(796, phone.totalHeightPx)

        // 4. 나머지가 4로 안 나누어 떨어져도 총 높이가 정확히 viewport 에 맞는다(장면 추가 0)
        val uneven = computeHomeFill(viewport = 799)
        assertEquals(164, uneven.doorArtPx)
        assertEquals(42, uneven.headerToScenePx)
        assertEquals(0, uneven.sceneExtraPx)
        assertEquals(42, uneven.sceneToMissionsPx)
        assertEquals(42, uneven.missionsToDoorsPx)
        assertEquals(47, uneven.bottomPaddingPx)
        assertEquals(799, uneven.totalHeightPx)
    }

    /** 세로 태블릿 높이에서는 간격 4곳이 모두 48 상한에서 멈추고 문 그림은 164, 남은 높이는 마당 장면 높이에 더한다 */
    @Test fun homeFillCapsEveryGapAt48AndAddsRemainderToSceneOnPortraitTablet() {
        // 800×1280dp 세로 태블릿 실측 viewport ≈ 1100dp (자연 높이 646, 문 그림 +26 → 간격 몫 428)
        val tablet = computeHomeFill(viewport = 1100)
        assertEquals(164, tablet.doorArtPx)
        assertEquals(48, tablet.headerToScenePx)
        assertEquals(48, tablet.sceneToMissionsPx)
        assertEquals(48, tablet.missionsToDoorsPx)
        assertEquals(48, tablet.bottomPaddingPx)
        // 간격 증가 상한 합 = (48 - 10) * 3 + (48 - 16) = 146 → 마당 장면 추가 = 428 - 146 = 282
        assertEquals(282, tablet.sceneExtraPx)
        assertEquals(1100, tablet.totalHeightPx)
        // 모든 블록·간격·장면 추가 합계 = 보이는 높이
        val summed = 4 + 44 + tablet.headerToScenePx + (168 + tablet.sceneExtraPx) +
            tablet.sceneToMissionsPx + 196 + tablet.missionsToDoorsPx +
            (188 + (tablet.doorArtPx - 138)) + tablet.bottomPaddingPx
        assertEquals(1100, summed)

        // 아래 여백(기본 16)만 먼저 48 상한에 걸리는 구간(viewport = 808 → 몫 34: 위 3간격은 44, 아래는 48에서 멈추고 남은 2가 장면으로)
        val partialCap = computeHomeFill(viewport = 808)
        assertEquals(164, partialCap.doorArtPx)
        assertEquals(44, partialCap.headerToScenePx)
        assertEquals(44, partialCap.sceneToMissionsPx)
        assertEquals(44, partialCap.missionsToDoorsPx)
        assertEquals(48, partialCap.bottomPaddingPx)
        assertEquals(2, partialCap.sceneExtraPx)
        assertEquals(808, partialCap.totalHeightPx)
    }

    /** 기본 간격이 이미 48 이상이면 그 간격은 늘리지 않고(줄이지도 않고) 남는 높이를 장면으로 보낸다 */
    @Test fun homeFillPreservesBaseGapWhenAlreadyAtOrAboveCap() {
        // baseGap = 52 (>= 48), baseBottom = 56 (>= 48)
        // 자연 높이 = 4 + 44 + 52 + 168 + 52 + 196 + 52 + 188 + 56 = 812
        val bigBase = computeHomeFill(
            viewport = 1000,
            baseGapPx = 52,
            baseBottomPaddingPx = 56,
            maxGapPx = 48,
        )
        assertEquals(164, bigBase.doorArtPx)
        assertEquals(52, bigBase.headerToScenePx)
        assertEquals(52, bigBase.sceneToMissionsPx)
        assertEquals(52, bigBase.missionsToDoorsPx)
        assertEquals(56, bigBase.bottomPaddingPx)
        // slack = 188, 문 그림 +26 → 남은 162 전부 장면으로
        assertEquals(162, bigBase.sceneExtraPx)
        assertEquals(1000, bigBase.totalHeightPx)

        // 한쪽(baseBottom = 50 >= 48)만 상한 이상이고 기본 간격(10)은 48 아래인 경우
        // 자연 높이 = 4 + 44 + 10 + 168 + 10 + 196 + 10 + 188 + 50 = 680
        val mixedBase = computeHomeFill(
            viewport = 900,
            baseGapPx = 10,
            baseBottomPaddingPx = 50,
            maxGapPx = 48,
        )
        assertEquals(164, mixedBase.doorArtPx)
        assertEquals(48, mixedBase.headerToScenePx)
        assertEquals(48, mixedBase.sceneToMissionsPx)
        assertEquals(48, mixedBase.missionsToDoorsPx)
        assertEquals(50, mixedBase.bottomPaddingPx)
        // slack = 220, 문 그림 +26 → 남은 194 중 위 3간격 38*3=114 사용, 아래 0, 장면 80
        assertEquals(80, mixedBase.sceneExtraPx)
        assertEquals(900, mixedBase.totalHeightPx)
    }
}
