package site.smap.gugudan.features.games.train

import site.smap.gugudan.core.games.TrainSession
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

// 구구 기차 선로 모양 (2.12.0, iOS TrainTrack.swift 와 1:1) — 화면과 무관한 순수 계산.
// 세계 좌표는 설계 px(오른쪽 +x, 위 +y). 선로는 길이 SEGMENT 인 구간을 이어 붙인 것이고, 구간 i 는 x ∈ [i·SEGMENT, (i+1)·SEGMENT).
// 구간마다 가운데 본선에서 세 갈래(0 위·1 가운데·2 아래)로 갈라져 역(표지판)을 지난 뒤 다시 가운데로 모인다.
//
//  local:  0 ── REST(기차가 서서 기다림) ── BRANCH_START ─(곡선)─ BRANCH_END ── STATION(표지판) ── MERGE_START ─(곡선)─ SEGMENT
//  y:      0                                0             → laneY             laneY                laneY       → 0
//
// 곡선은 smoothstep — 양 끝 기울기가 0 이라 본선·역 직선과 매끄럽게 이어진다.

object TrainTrack {
    /** 구간 하나의 길이(설계 px) */
    const val SEGMENT = 1100.0
    /** 기차 머리가 신호 앞에서 기다리는 곳(구간 시작에서) */
    const val REST = 60.0
    /** 신호등 자리 */
    const val SIGNAL = 74.0
    const val BRANCH_START = 80.0
    const val BRANCH_END = 380.0
    /** 역 표지판 가운데 */
    const val STATION = 520.0
    /** 엉뚱한 역에 들어갔다가 멈추는 곳(표지판 바로 앞) */
    const val DETOUR_STOP = 400.0
    const val MERGE_START = 700.0
    /** 선로 사이 높이 */
    const val LANE_GAP = 330.0
    /** 기차 그림이 기울어지는 최대 각(라디안) — 곡선이 가팔라도 뒤집혀 보이지 않게 */
    const val MAX_TILT = 0.5

    /** 선로 높이 — 0 위 +LANE_GAP, 1 가운데 0, 2 아래 −LANE_GAP */
    fun laneY(lane: Int): Double {
        require(lane in 0 until TrainSession.LANES) { "없는 선로: $lane" }
        return (1 - lane) * LANE_GAP
    }

    /** 구간 안 위치(local)에서 lane 갈래의 높이. lane 이 null 이면(아직 고르지 않은 구간) 본선 높이 0 */
    fun y(local: Double, lane: Int?): Double {
        if (lane == null) return 0.0
        val top = laneY(lane)
        if (local <= BRANCH_START) return 0.0
        if (local < BRANCH_END) return top * smooth((local - BRANCH_START) / (BRANCH_END - BRANCH_START))
        if (local <= MERGE_START) return top
        return top * (1 - smooth((local - MERGE_START) / (SEGMENT - MERGE_START)))
    }

    fun smooth(t: Double): Double {
        val c = t.coerceIn(0.0, 1.0)
        return c * c * (3 - 2 * c)
    }

    /** 구간 번호와 구간 안 위치 */
    fun split(x: Double): Pair<Int, Double> {
        val index = floor(x / SEGMENT).toInt()
        return index to (x - index * SEGMENT)
    }

    fun restX(junction: Int): Double = junction * SEGMENT + REST
    fun stationX(junction: Int): Double = junction * SEGMENT + STATION
}

/** 기차가 실제로 지나간(지나가는) 길 — 구간마다 고른 갈래 */
class TrainRoute(
    /** 구간 번호 → 그 구간에서 탄 갈래(없으면 본선) */
    private val laneOf: (Int) -> Int?,
) {
    fun y(x: Double): Double {
        val (index, local) = TrainTrack.split(x)
        return TrainTrack.y(local, laneOf(index))
    }

    /** x 에서의 기울기 각(라디안, 위로 오르면 +) — MAX_TILT 로 자른다 */
    fun tilt(x: Double): Double {
        val h = 4.0
        val slope = (y(x + h) - y(x - h)) / (2 * h)
        return atan(slope).coerceIn(-TrainTrack.MAX_TILT, TrainTrack.MAX_TILT)
    }

    /**
     * 머리(headX)에서 길을 따라 뒤로 distances(오름차순, 설계 px)만큼 간 자리들의 x.
     * 칸마다 같은 길이로 이어 보이게 x 가 아니라 실제 길이(곡선 포함)로 잰다
     */
    fun pointsBehind(headX: Double, distances: List<Double>): List<Double> {
        require(distances.zipWithNext().all { (a, b) -> a <= b }) { "거리는 오름차순이어야 함" }
        val result = ArrayList<Double>(distances.size)
        val step = 6.0
        var x = headX
        var prevY = y(x)
        var walked = 0.0
        for (d in distances) {
            while (walked < d) {
                val nx = x - step
                val ny = y(nx)
                val len = hypot(step, ny - prevY)
                if (walked + len >= d) {
                    // 마지막 한 걸음 안에서 비율로 맞춘다
                    val t = (d - walked) / len
                    x -= step * t
                    prevY = y(x)
                    walked = d
                    break
                }
                walked += len
                x = nx
                prevY = ny
            }
            result.add(x)
        }
        return result
    }
}

/** 설계 px 2차원 값(그림 속 자리·크기) */
data class TrainVec(val x: Double, val y: Double)

/**
 * 기차 그림 크기와 그림 속 자리(설계 px) — 그림(game_train_engine·game_train_car)을 바꾸면 함께 고친다.
 * 그림은 바퀴 밑(레일 닿는 곳)을 기준점으로 길 위에 세우고 기울기만큼 돌린다
 */
object TrainArtGeometry {
    const val ENGINE_WIDTH = 360.0
    const val ENGINE_HEIGHT = 360.0 * 440 / 640
    const val CAR_WIDTH = 210.0
    const val CAR_HEIGHT = 210.0 * 338 / 512
    /** 그림 높이 대비 바퀴 밑 위치(위에서) — 기준점 */
    const val ENGINE_RAIL = 0.89
    const val CAR_RAIL = 0.875
    /** 머리(기관차 앞 끝)에서 기관차 그림 가운데까지 */
    const val ENGINE_CENTER_BEHIND = ENGINE_WIDTH * 0.48
    /** 머리에서 첫 칸 가운데까지, 칸 사이 */
    const val FIRST_CAR_BEHIND = ENGINE_WIDTH * 0.86 + CAR_WIDTH * 0.45 - 6
    const val CAR_SPACING = CAR_WIDTH * 0.89 - 4
    /** 기준점에서 굴뚝 위까지(기울기 0 일 때, 위가 +) */
    val CHIMNEY_OFFSET = TrainVec(ENGINE_WIDTH * 0.28, ENGINE_HEIGHT * 0.84)
    /** 운전석 창(그림 속 투명 구멍, 640×440 중 x 167…281·y 129…207) 가운데와 크기 — 구구는 창으로만 보인다 */
    val WINDOW_OFFSET = TrainVec(-ENGINE_WIDTH * 0.15, ENGINE_HEIGHT * (ENGINE_RAIL - 0.381))
    val WINDOW_SIZE = TrainVec(ENGINE_WIDTH * 0.178, ENGINE_HEIGHT * 0.177)
    /** 객차 그림 위 테두리 높이(기준점에서) — 승객 몬스터를 이 높이에 앉힌다 */
    const val CAR_RIM_Y = CAR_HEIGHT * 0.68

    /** 기준점·기울기 tilt 에서 그림 속 offset 자리 */
    fun rotate(offset: TrainVec, tilt: Double): TrainVec =
        TrainVec(offset.x * cos(tilt) - offset.y * sin(tilt), offset.x * sin(tilt) + offset.y * cos(tilt))

    /** 굴뚝 위 세계 좌표 — 연기가 나오는 곳 */
    fun chimney(headX: Double, route: TrainRoute): TrainVec {
        val x = route.pointsBehind(headX, listOf(ENGINE_CENTER_BEHIND))[0]
        val o = rotate(CHIMNEY_OFFSET, route.tilt(x))
        return TrainVec(x + o.x, route.y(x) + o.y)
    }
}
