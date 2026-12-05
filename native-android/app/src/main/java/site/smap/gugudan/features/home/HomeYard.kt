package site.smap.gugudan.features.home

import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.GameState
import site.smap.gugudan.core.Level
import site.smap.gugudan.core.TodayIsland
import site.smap.gugudan.core.games.DailyMissionLog
import site.smap.gugudan.core.games.DailyMissionPlan
import site.smap.gugudan.core.games.Mission
import site.smap.gugudan.core.games.MissionBoard
import site.smap.gugudan.core.games.MissionItem
import site.smap.gugudan.core.games.PlayGame
import site.smap.gugudan.core.games.PlayRewards
import site.smap.gugudan.core.games.WeekStamp
import site.smap.gugudan.core.guardian.TableSkills
import site.smap.gugudan.features.paywall.MinigameTrial
import site.smap.gugudan.store.IslandPick
import site.smap.gugudan.store.Minigame
import java.time.LocalDate

// 홈 「구구네 마당」이 그리는 값 한 벌 (계획서 redesign-v1 3-2, iOS HomeYard.swift 대응) —
// 저장본(GameState·PlayRewards)과 이용권 여부만으로 만든다.
// 화면은 이 값을 그리고, 누르는 곳은 여기 적힌 대상(말풍선 → 섬, 구슬 → 게임)으로만 간다. 문구는 화면이 만든다.

data class HomeYard(
    /** 끊긴 연속 기록은 0(불 꺼진 그림) */
    val streak: Int,
    /** 옷장 코인 잔고(PlayRewards.stars — 저장 이름은 그대로, 화면 이름은 코인) */
    val coins: Int,
    val level: Int,
    val today: TodayIsland,
    val orbs: List<Orb>,
    val chest: Chest,
    /** 이번 주 월~일 도장 */
    val week: List<WeekStamp>,
    /** 구구 계단 → 구구 몬스터 */
    val doors: List<Door>,
) {
    /** 미션 구슬 하나 — 누르면 game 을 시작한다(다 한 미션도 시작) */
    data class Orb(
        val mission: Mission,
        /** 목표에서 자른 진행도 — 고리·"3 / 5" */
        val progress: Int,
        val game: Minigame,
    ) {
        val done: Boolean get() = progress >= mission.target
    }

    /** 보물상자 — 단추가 되는 것은 READY 일 때뿐 */
    enum class Chest {
        /** 미션이 남음 */
        LOCKED,
        /** 미션 3개를 다 했고 아직 안 엶 */
        READY,
        /** 오늘 이미 엶 */
        OPENED,
    }

    /** 게임 문 왼쪽 위 칩 — 무료는 체험 문제 수, 이용권은 최고 기록(0 이면 칩 없음). 가격·권유 글은 없다 */
    sealed interface DoorChip {
        data class Trial(val questions: Int) : DoorChip
        data class Best(val count: Int) : DoorChip
    }

    data class Door(
        val game: Minigame,
        val chip: DoorChip?,
    )

    /** 말풍선을 누르면 열 섬 시트 — 오늘의 섬이 단이면 그 단, 섞어서면 섞어서 */
    val bubble: IslandPick get() = today.islandPick
    val doneCount: Int get() = orbs.count { it.done }

    companion object {
        fun from(
            state: GameState,
            rewards: PlayRewards,
            isPremium: Boolean,
            now: LocalDate = LocalDate.now(),
        ): HomeYard {
            val day = Commit.todayStr(now)
            val streak = Commit.activeStreak(state, now)
            val coins = rewards.stars
            val level = Level.info(state.totalXp).level
            val today = TodayIsland.pick(state.tableMastery, TableSkills.build(state.dayLog, today = day))
            val log = rewards.missionLog?.takeIf { it.day == day } ?: DailyMissionLog(day = day)
            val board = MissionBoard(
                items = DailyMissionPlan.missions(day).map { m ->
                    MissionItem(m, progress = minOf(log.progress(m.kind), m.target), done = log.reached(m))
                },
                chestOpened = log.chestOpened,
                week = DailyMissionPlan.week(now).map { date ->
                    val key = Commit.todayStr(date)
                    WeekStamp(date, stamped = key in rewards.chestDays, isToday = key == day)
                },
            )
            val orbs = board.items.map { item ->
                Orb(
                    mission = item.mission,
                    progress = item.progress,
                    game = board.game(item.mission).toMinigame(),
                )
            }
            val chest = when {
                board.chestReady -> Chest.READY
                board.chestOpened -> Chest.OPENED
                else -> Chest.LOCKED
            }
            val doors = Minigame.entries.map { game ->
                val best = rewards.best(game.toPlayGame())
                val chip = if (isPremium) {
                    if (best > 0) DoorChip.Best(best) else null
                } else {
                    DoorChip.Trial(MinigameTrial.questions)
                }
                Door(game = game, chip = chip)
            }
            return HomeYard(
                streak = streak,
                coins = coins,
                level = level,
                today = today,
                orbs = orbs,
                chest = chest,
                week = board.week,
                doors = doors,
            )
        }
    }
}

/** 홈 말풍선이 여는 섬 시트 */
val TodayIsland.islandPick: IslandPick
    get() = when (this) {
        is TodayIsland.Table -> IslandPick.Table(table)
        TodayIsland.Mixed -> IslandPick.Mixed
    }

/** 보상·미션 기록의 게임 → 화면의 게임 */
fun PlayGame.toMinigame(): Minigame = when (this) {
    PlayGame.STAIRS -> Minigame.STAIRS
    PlayGame.MONSTER -> Minigame.MONSTER
    PlayGame.BINGO -> Minigame.BINGO
    PlayGame.TRAIN -> Minigame.TRAIN
}

fun Minigame.toPlayGame(): PlayGame = when (this) {
    Minigame.STAIRS -> PlayGame.STAIRS
    Minigame.MONSTER -> PlayGame.MONSTER
    Minigame.BINGO -> PlayGame.BINGO
    Minigame.TRAIN -> PlayGame.TRAIN
}

/**
 * 키 큰 화면의 홈 여백 분배 계산 (대표님 결정 선택지 A + 간격 상한 48dp).
 * 내용이 보이는 높이보다 짧으면 남는 높이를 먼저 게임 문 그림 칸(138dp → 최대 164dp)에 주고,
 * 그래도 남으면 4개 간격(머리↔마당, 마당↔미션, 미션↔문, 문↔탭바)으로 고르게 나눈다.
 * 간격 하나의 실제 크기(기본 간격 + 늘어난 양)는 [maxGapPx]를 넘지 않으며(기본 간격이 이미 상한 이상이면 늘리지 않음),
 * 상한 때문에 남는 높이는 마당 장면 위 하늘 높이([sceneExtraPx])에 더한다.
 * 내용이 화면보다 길면(작은 화면·큰 글꼴) 늘림·줄임 없이 자연 크기를 그대로 돌려주어 세로 스크롤한다.
 */
internal data class HomeFill(
    val doorArtPx: Int,
    val headerToScenePx: Int,
    val sceneExtraPx: Int,
    val sceneToMissionsPx: Int,
    val missionsToDoorsPx: Int,
    val bottomPaddingPx: Int,
    val totalHeightPx: Int,
) {
    companion object {
        const val GAP_COUNT = 4

        fun compute(
            viewportHeightPx: Int,
            topPaddingPx: Int,
            headerHeightPx: Int,
            sceneHeightPx: Int,
            missionsHeightPx: Int,
            doorsBaseHeightPx: Int,
            baseArtPx: Int,
            maxArtPx: Int,
            doorRows: Int,
            baseGapPx: Int,
            baseBottomPaddingPx: Int,
            maxGapPx: Int,
        ): HomeFill {
            require(doorRows >= 1) { "doorRows 는 1 이상이어야 함: $doorRows" }
            val naturalHeight = topPaddingPx +
                headerHeightPx + baseGapPx +
                sceneHeightPx + baseGapPx +
                missionsHeightPx + baseGapPx +
                doorsBaseHeightPx + baseBottomPaddingPx

            val slack = (viewportHeightPx - naturalHeight).coerceAtLeast(0)
            val maxGrowPerDoor = (maxArtPx - baseArtPx).coerceAtLeast(0)
            val artGrowPerDoor = minOf(maxGrowPerDoor, slack / doorRows)
            val leftover = slack - artGrowPerDoor * doorRows

            val gapExtra = leftover / GAP_COUNT
            val rem = leftover % GAP_COUNT
            val maxGapExtra = (maxGapPx - baseGapPx).coerceAtLeast(0)
            val maxBottomExtra = (maxGapPx - baseBottomPaddingPx).coerceAtLeast(0)

            val g1Extra = minOf(gapExtra + if (rem > 0) 1 else 0, maxGapExtra)
            val g2Extra = minOf(gapExtra + if (rem > 1) 1 else 0, maxGapExtra)
            val g3Extra = minOf(gapExtra + if (rem > 2) 1 else 0, maxGapExtra)
            val bottomExtra = minOf(gapExtra, maxBottomExtra)
            val usedByGaps = g1Extra + g2Extra + g3Extra + bottomExtra
            val sceneExtra = leftover - usedByGaps

            return HomeFill(
                doorArtPx = baseArtPx + artGrowPerDoor,
                headerToScenePx = baseGapPx + g1Extra,
                sceneExtraPx = sceneExtra,
                sceneToMissionsPx = baseGapPx + g2Extra,
                missionsToDoorsPx = baseGapPx + g3Extra,
                bottomPaddingPx = baseBottomPaddingPx + bottomExtra,
                totalHeightPx = naturalHeight + artGrowPerDoor * doorRows + leftover,
            )
        }
    }
}
