package site.smap.gugudan.store

import site.smap.gugudan.core.Achievements
import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.DayLogEntry
import site.smap.gugudan.core.GameMode
import site.smap.gugudan.core.GameState
import site.smap.gugudan.core.Level
import site.smap.gugudan.core.Modes
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.TableMastery
import site.smap.gugudan.core.TableTally
import site.smap.gugudan.core.WeeklyReport
import site.smap.gugudan.core.games.DailyMissionPlan

// 재디자인 캡처용 진행 상태 (계획서 redesign-v1 6-3 — iOS DebugSeed.swift 대응).
// DEBUG 빌드에서 debug.gugu.seed=v1|max|empty 이면 GameStore 가 저장본 대신 이 값으로 시작한다.
// 옷장 코인·도감·미션은 PlayRewardsStore 의 기존 훅(debug.gugu.play_*)으로 함께 넣는다 — tools/redesign/shoot.sh.
//   v1   : V1 시제품 숫자 — Lv.8 38/305, 연속 3일, 2단 별 3·3단 별 2·4단 별 1, 배지 7/17, 헷갈린 문제 11개(7·8단),
//          14일 단별 2단 98%·3단 92%·4단 85%·5단 88%·6단 71%·7단 58%·8단 62%·9단 없음, 이번 주 월 32·화 45
//   max  : 가장 긴 내용 — Lv.99, 연속 365일, 최고 기록 999, 10~19단 모두 기록, 헷갈린 문제에 19×19, 약한 단 18·19단, 배지 전부
//   empty: 첫 실행 빈 상태(온보딩만 마침) — debug.gugu.play_fresh=1 과 함께 써서 첫 실행 홈 마당을 재현

object DebugSeed {
    fun state(name: String, today: String): GameState = when (name) {
        "v1" -> v1(today)
        "max" -> longest(today)
        "empty" -> GameState(onboarded = true)
        else -> throw IllegalArgumentException("debug.gugu.seed 는 v1|max|empty 중 하나: $name")
    }

    /**
     * 단별 (정답, 오답) → 14일 기간 안의 날짜 기록. 이번 주 월요일·오늘 몫을 먼저 떼고 나머지는 지난주 수요일에 둔다.
     * 오답은 그 단의 곱하는 수 6·7·8·9·4·3 순으로 나눠 misses 에 넣는다(그날 오답 합 = misses 합)
     */
    private fun dayLog(
        totals: Map<Int, Pair<Int, Int>>,
        monday: Pair<Int, Int>,
        todayShare: Pair<Int, Int>,
        today: String,
    ): List<DayLogEntry> {
        val week = DailyMissionPlan.week(DailyMissionPlan.parseDay(today)).map { Commit.todayStr(it) }
        val rest = WeeklyReport.shift(week[0], -5)   // 지난주 수요일 — 14일 안
        val byDate = mutableMapOf<String, MutableMap<Int, TableTally>>()
        val left = totals.toMutableMap()

        for ((date, share) in listOf(week[0] to monday, today to todayShare)) {
            val (table, want) = share
            val total = left[table] ?: throw IllegalArgumentException("시드에 없는 단: $table")
            val take = minOf(want, total.first)
            val dateTables = byDate.getOrPut(date) { mutableMapOf() }
            val prev = dateTables[table] ?: TableTally()
            dateTables[table] = TableTally(
                correct = prev.correct + take,
                wrong = prev.wrong,
                msSum = prev.msSum + take * 2600,
            )
            left[table] = (total.first - take) to total.second
        }
        for ((table, total) in left) {
            val (correct, wrong) = total
            if (correct + wrong > 0) {
                val dateTables = byDate.getOrPut(rest) { mutableMapOf() }
                dateTables[table] = TableTally(
                    correct = correct,
                    wrong = wrong,
                    msSum = (correct + wrong) * (2400 + table * 120),
                )
            }
        }
        val bs = intArrayOf(6, 7, 8, 9, 4, 3)
        return byDate.keys.sorted().map { date ->
            val tables = byDate.getValue(date).toMap()
            val misses = mutableMapOf<String, Int>()
            for ((table, tally) in tables) {
                for (i in 0 until tally.wrong) {
                    val key = Problems.key(table, bs[i % bs.size])
                    misses[key] = (misses[key] ?: 0) + 1
                }
            }
            val correctSum = tables.values.sumOf { it.correct }
            val wrongSum = tables.values.sumOf { it.wrong }
            val msSum = tables.values.sumOf { it.msSum }
            DayLogEntry(
                date = date,
                correct = correctSum,
                wrong = wrongSum,
                msSum = msSum,
                misses = misses,
                tables = tables,
            )
        }
    }

    private fun mastery(stars: Int) = TableMastery(
        stars = stars,
        bestAccuracy = if (stars == 3) 1.0 else 0.85,
        bestAvgMs = 2200,
        plays = stars + 1,
    )

    private fun v1(today: String): GameState {
        val totals = mapOf(
            2 to (98 to 2),
            3 to (92 to 8),
            4 to (85 to 15),
            5 to (88 to 12),
            6 to (71 to 29),
            7 to (58 to 42),
            8 to (62 to 38),
        )
        return GameState(
            totalXp = Level.xpToReach(8) + 38,
            streak = 3,
            lastPlayedDate = today,
            dailyDate = today,
            dailyCorrect = 45,
            onboarded = true,
            tableMastery = mapOf(2 to mastery(3), 3 to mastery(2), 4 to mastery(1)),
            unlockedAchievements = listOf(
                "first_correct", "correct_100", "correct_500", "combo_10", "streak_3", "first_master", "level_5",
            ),
            totalCorrect = 612,
            totalWrong = 160,
            maxCombo = 14,
            recentAccuracy = listOf(80, 86, 90, 84),
            recentAvgMs = listOf(2900, 2700, 2600, 2500),
            modesPlayed = listOf(GameMode.PRACTICE, GameMode.TIME_ATTACK, GameMode.STAIRS, GameMode.MONSTER),
            wrongPool = mapOf(
                "7x3" to 2, "7x4" to 2, "7x6" to 4, "7x7" to 2, "7x8" to 6, "7x9" to 4,
                "8x4" to 2, "8x6" to 4, "8x7" to 6, "8x8" to 2, "8x9" to 4,
            ),
            dayLog = dayLog(totals, monday = 2 to 32, todayShare = 3 to 45, today = today),
        )
    }

    private fun longest(today: String): GameState {
        val mastery = (Problems.MIN_TABLE..Problems.MAX_TABLE).associateWith { table ->
            mastery(if (table >= 18) 1 else 3)
        }
        val totals = (Problems.MIN_TABLE..Problems.MAX_TABLE).associateWith { 95 to 5 }.toMutableMap()
        totals[18] = 55 to 45
        totals[19] = 50 to 50
        return GameState(
            totalXp = Level.xpToReach(99) + 1234,
            streak = 365,
            lastPlayedDate = today,
            dailyDate = today,
            dailyGoal = 50,
            dailyCorrect = 999,
            onboarded = true,
            tableMastery = mastery,
            unlockedAchievements = Achievements.all.map { it.id },
            totalCorrect = 99_999,
            totalWrong = 9_999,
            maxCombo = 999,
            recentAccuracy = List(20) { 100 },
            recentAvgMs = List(20) { 1200 },
            bestScores = mapOf(GameMode.CHALLENGE to 999, GameMode.SURVIVAL to 999),
            modesPlayed = Modes.list.map { it.id },
            wrongPool = mapOf(
                "19x19" to 6, "18x19" to 6, "19x17" to 4, "18x17" to 4, "17x19" to 2, "12x13" to 2,
            ),
            dayLog = dayLog(totals, monday = 2 to 95, todayShare = 19 to 50, today = today),
        )
    }
}
