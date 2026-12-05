import Foundation

// 구구 기차 선로 모양 (2.12.0, Android TrainTrack.kt 와 1:1) — 화면과 무관한 순수 계산.
// 세계 좌표는 설계 px(오른쪽 +x, 위 +y). 선로는 길이 segment 인 구간을 이어 붙인 것이고, 구간 i 는 x ∈ [i·segment, (i+1)·segment).
// 구간마다 가운데 본선에서 세 갈래(0 위·1 가운데·2 아래)로 갈라져 역(표지판)을 지난 뒤 다시 가운데로 모인다.
//
//  local:  0 ── rest(기차가 서서 기다림) ── branchStart ─(곡선)─ branchEnd ── station(표지판) ── mergeStart ─(곡선)─ segment
//  y:      0                                0            → laneY            laneY                laneY      → 0
//
// 곡선은 smoothstep — 양 끝 기울기가 0 이라 본선·역 직선과 매끄럽게 이어진다.

enum TrainTrack {
    /// 구간 하나의 길이(설계 px)
    static let segment: Double = 1100
    /// 기차 머리가 신호 앞에서 기다리는 곳(구간 시작에서)
    static let rest: Double = 60
    /// 신호등 자리
    static let signal: Double = 74
    static let branchStart: Double = 80
    static let branchEnd: Double = 380
    /// 역 표지판 가운데
    static let station: Double = 520
    /// 엉뚱한 역에 들어갔다가 멈추는 곳(표지판 바로 앞)
    static let detourStop: Double = 400
    static let mergeStart: Double = 700
    /// 선로 사이 높이
    static let laneGap: Double = 330
    /// 기차 그림이 기울어지는 최대 각(라디안) — 곡선이 가팔라도 뒤집혀 보이지 않게
    static let maxTilt: Double = 0.5

    /// 선로 높이 — 0 위 +laneGap, 1 가운데 0, 2 아래 −laneGap
    static func laneY(_ lane: Int) -> Double {
        precondition((0..<TrainSession.lanes).contains(lane), "없는 선로: \(lane)")
        return Double(1 - lane) * laneGap
    }

    /// 구간 안 위치(local)에서 lane 갈래의 높이. lane 이 nil 이면(아직 고르지 않은 구간) 본선 높이 0
    static func y(local: Double, lane: Int?) -> Double {
        guard let lane else { return 0 }
        let top = laneY(lane)
        if local <= branchStart { return 0 }
        if local < branchEnd { return top * smooth((local - branchStart) / (branchEnd - branchStart)) }
        if local <= mergeStart { return top }
        return top * (1 - smooth((local - mergeStart) / (segment - mergeStart)))
    }

    static func smooth(_ t: Double) -> Double {
        let c = min(max(t, 0), 1)
        return c * c * (3 - 2 * c)
    }

    /// 구간 번호와 구간 안 위치
    static func split(_ x: Double) -> (index: Int, local: Double) {
        let index = Int((x / segment).rounded(.down))
        return (index, x - Double(index) * segment)
    }

    static func restX(_ junction: Int) -> Double { Double(junction) * segment + rest }
    static func stationX(_ junction: Int) -> Double { Double(junction) * segment + station }
}

/// 기차가 실제로 지나간(지나가는) 길 — 구간마다 고른 갈래
struct TrainRoute {
    /// 구간 번호 → 그 구간에서 탄 갈래(없으면 본선)
    let laneOf: (Int) -> Int?

    func y(_ x: Double) -> Double {
        let (index, local) = TrainTrack.split(x)
        return TrainTrack.y(local: local, lane: laneOf(index))
    }

    /// x 에서의 기울기 각(라디안, 위로 오르면 +) — maxTilt 로 자른다
    func tilt(_ x: Double) -> Double {
        let h = 4.0
        let slope = (y(x + h) - y(x - h)) / (2 * h)
        return min(max(atan(slope), -TrainTrack.maxTilt), TrainTrack.maxTilt)
    }

    /// 머리(headX)에서 길을 따라 뒤로 distances(오름차순, 설계 px)만큼 간 자리들의 x.
    /// 칸마다 같은 길이로 이어 보이게 x 가 아니라 실제 길이(곡선 포함)로 잰다
    func pointsBehind(headX: Double, distances: [Double]) -> [Double] {
        precondition(zip(distances, distances.dropFirst()).allSatisfy { $0 <= $1 }, "거리는 오름차순이어야 함")
        var result: [Double] = []
        result.reserveCapacity(distances.count)
        let step = 6.0
        var x = headX
        var prevY = y(x)
        var walked = 0.0
        for d in distances {
            while walked < d {
                let nx = x - step
                let ny = y(nx)
                let len = hypot(step, ny - prevY)
                if walked + len >= d {
                    // 마지막 한 걸음 안에서 비율로 맞춘다
                    let t = (d - walked) / len
                    x -= step * t
                    prevY = y(x)
                    walked = d
                    break
                }
                walked += len
                x = nx
                prevY = ny
            }
            result.append(x)
        }
        return result
    }
}

/// 기차 그림 크기와 그림 속 자리(설계 px) — 그림(train_engine·train_car)을 바꾸면 함께 고친다.
/// 그림은 바퀴 밑(레일 닿는 곳)을 기준점으로 길 위에 세우고 기울기만큼 돌린다
enum TrainArtGeometry {
    static let engineWidth: Double = 360
    static let engineHeight: Double = 360 * 440 / 640
    static let carWidth: Double = 210
    static let carHeight: Double = 210 * 338 / 512
    /// 그림 높이 대비 바퀴 밑 위치(위에서) — 기준점
    static let engineRail: Double = 0.89
    static let carRail: Double = 0.875
    /// 머리(기관차 앞 끝)에서 기관차 그림 가운데까지
    static let engineCenterBehind: Double = engineWidth * 0.48
    /// 머리에서 첫 칸 가운데까지, 칸 사이
    static let firstCarBehind: Double = engineWidth * 0.86 + carWidth * 0.45 - 6
    static let carSpacing: Double = carWidth * 0.89 - 4
    /// 기준점에서 굴뚝 위·운전석 창 가운데까지(기울기 0 일 때, 위가 +)
    static let chimneyOffset = (x: engineWidth * 0.28, y: engineHeight * 0.84)
    /// 운전석 창(그림 속 투명 구멍, 640×440 중 x 167…281·y 129…207) 가운데와 크기 — 구구는 창으로만 보인다
    static let windowOffset = (x: -engineWidth * 0.15, y: engineHeight * (engineRail - 0.381))
    static let windowSize = (width: engineWidth * 0.178, height: engineHeight * 0.177)
    /// 객차 그림 위 테두리 높이(기준점에서) — 승객 몬스터를 이 높이에 앉힌다
    static let carRimY: Double = carHeight * 0.68

    /// 기준점(x, y)·기울기 tilt 에서 그림 속 offset 자리
    static func rotate(_ offset: (x: Double, y: Double), tilt: Double) -> (x: Double, y: Double) {
        (offset.x * cos(tilt) - offset.y * sin(tilt), offset.x * sin(tilt) + offset.y * cos(tilt))
    }

    /// 굴뚝 위 세계 좌표 — 연기가 나오는 곳
    static func chimney(headX: Double, route: TrainRoute) -> (x: Double, y: Double) {
        let x = route.pointsBehind(headX: headX, distances: [engineCenterBehind])[0]
        let tilt = route.tilt(x)
        let o = rotate(chimneyOffset, tilt: tilt)
        return (x + o.x, route.y(x) + o.y)
    }
}
