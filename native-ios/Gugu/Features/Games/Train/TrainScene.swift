import SwiftUI

// 구구 기차 장면 그리기 (2.12.0) — 하늘·언덕·땅, 세 갈래 선로(Path), 신호등, 역, 기차(기관차+승객 칸), 표지판, 연기.
// 위치는 모두 TrainEngine 상태에서 계산한다(상태를 바꾸지 않음). 세계 좌표(설계 px, 위 +y) → 화면 pt 는 TrainCamera.
// 겹침 순서: 바탕 Canvas(하늘~기차) → 운전석 구구(옷장 장신구를 입은 View) → 앞 Canvas(표지판·연기)

/// 세계 좌표 → 화면 좌표. 카메라 x 가 머리를 따라가고, 기다리는 머리는 화면 가운데에서 restScreenX 만큼 왼쪽에 선다
struct TrainCamera {
    /// 기다리는 머리의 화면 x(설계 px, 가운데 기준)
    static let restScreenX: Double = -80
    /// 장면이 들어갈 칸 — 위는 문제 판 아래 글줄 밑(안전 영역 위에서), 아래는 체험 알약 위(안전 영역 아래에서)
    static let roomTop: CGFloat = 560
    static let roomBottom: CGFloat = 170
    /// 장면 내용의 위·아래 끝(원점 기준 설계 px) — 위 선로 표지판 별 꼭대기, 아래 선로 표지판 받침
    static var contentTop: CGFloat {
        CGFloat(TrainTrack.laneGap + (TrainSceneView.signBase - 0.02) * TrainSceneView.signHeight - TrainSceneView.signDrop)
    }
    static var contentBottom: CGFloat { CGFloat(TrainTrack.laneGap + TrainSceneView.signDrop) }

    let viewport: GameViewport
    let cameraX: Double

    /// 장면 원점(가운데 선로 높이) — 내용 전체가 칸 가운데에 오게 놓는다(화면 비율이 달라도 겹치지 않게)
    var origin: CGPoint {
        let top = viewport.safeTop(x: 0, y: -Self.roomTop).y
        let bottom = viewport.safeBottom(x: 0, y: Self.roomBottom).y
        let mid = (top + bottom) / 2
        return CGPoint(x: viewport.safeRect.midX, y: mid + (Self.contentTop - Self.contentBottom) / 2 * viewport.unit)
    }
    var unit: CGFloat { viewport.unit }

    func point(_ x: Double, _ y: Double) -> CGPoint {
        CGPoint(x: origin.x + CGFloat(x - cameraX + Self.restScreenX) * unit, y: origin.y - CGFloat(y) * unit)
    }

    /// 화면 왼쪽·오른쪽 끝의 세계 x (여유 margin 포함)
    func visibleX(margin: Double) -> ClosedRange<Double> {
        let half = Double(viewport.size.width / unit) / 2
        let left = cameraX - Self.restScreenX - half - margin
        return left...(left + 2 * half + 2 * margin)
    }
}

struct TrainSceneView: View {
    let engine: TrainEngine
    let viewport: GameViewport
    let wearing: Accessory?
    let bodyItem: BodyAccessory?

    static let signWidth: Double = 230
    static let signHeight: Double = 230 * 512 / 345
    /// 표지판 그림 밑(구름 받침) 위치(위에서 비율)와 판 가운데
    static let signBase: Double = 0.92
    static let signBoard: Double = 0.43
    /// 표지판 밑을 레일보다 이만큼 아래(앞쪽)에 세운다
    static let signDrop: Double = 30
    static let stationWidth: Double = 210
    static let stationAhead: Double = 230
    /// 운전석 구구 크기 — 얼굴(그림 위에서 0.42)이 창 가운데에 오게 놓고 창 모양으로 자른다
    static let guguSize: CGFloat = 96
    static let guguFace: CGFloat = 0.33

    var body: some View {
        let camera = TrainCamera(viewport: viewport, cameraX: engine.cameraX)
        let route = engine.route
        let train = TrainPose(engine: engine, route: route)
        ZStack {
            Canvas { ctx, size in
                drawBackdrop(&ctx, size: size, camera: camera)
                drawTracks(&ctx, camera: camera)
                drawStations(&ctx, camera: camera)
                drawSignal(&ctx, camera: camera)
                drawCars(&ctx, camera: camera, train: train)
            }
            driver(train: train, camera: camera)
            Canvas { ctx, _ in
                drawEngine(&ctx, camera: camera, train: train)
                drawSigns(&ctx, camera: camera)
                drawPuffs(&ctx, camera: camera)
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    // MARK: - 바탕

    private func drawBackdrop(_ ctx: inout GraphicsContext, size: CGSize, camera: TrainCamera) {
        let u = camera.unit
        let full = CGRect(origin: .zero, size: size)
        ctx.fill(Path(full), with: .linearGradient(Gradient(colors: [Color(hex: "#9ED8FF"), Color(hex: "#E4F5FF")]),
                                                   startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height * 0.5)))

        // 구름 — 아주 느리게 흐른다(카메라의 0.1배)
        let cloud = ctx.resolve(GameArt.image("sky_cloud_puff"))
        for i in 0..<5 {
            let span = Double(size.width / u) + 400
            let raw = Double(i) * 310 - camera.cameraX * 0.1 + engine.time * 8
            let x = raw.truncatingRemainder(dividingBy: span) + (raw < 0 ? span : 0) - 200
            let y = TrainTrack.laneGap + 420 + Double((i * 137) % 260)
            let w = 200.0 + Double((i * 53) % 90)
            let p = CGPoint(x: CGFloat(x) * u, y: camera.origin.y - CGFloat(y) * u)
            ctx.opacity = 0.9
            ctx.draw(cloud, in: CGRect(x: p.x, y: p.y, width: CGFloat(w) * u, height: CGFloat(w * 162 / 292) * u))
        }
        ctx.opacity = 1

        // 먼 언덕 — 카메라의 0.3배로 흘러 깊이가 보인다
        let horizon = camera.origin.y - CGFloat(TrainTrack.laneGap + 150) * u
        let hill = ctx.resolve(GameArt.image("grass_hill"))
        let hillW = 290.0 * 1.6, hillH = 71.0 * 1.6
        let shift = (camera.cameraX * 0.3).truncatingRemainder(dividingBy: hillW)
        var hx = -shift - hillW
        while CGFloat(hx) * u < size.width {
            ctx.draw(hill, in: CGRect(x: CGFloat(hx) * u, y: horizon - CGFloat(hillH) * u * 0.8,
                                      width: CGFloat(hillW) * u + 1, height: CGFloat(hillH) * u))
            hx += hillW
        }

        // 땅
        let ground = CGRect(x: 0, y: horizon, width: size.width, height: size.height - horizon)
        ctx.fill(Path(ground), with: .linearGradient(Gradient(colors: [Color(hex: "#B5E68A"), Color(hex: "#86CC63")]),
                                                     startPoint: CGPoint(x: 0, y: horizon), endPoint: CGPoint(x: 0, y: size.height)))
    }

    // MARK: - 선로

    private func drawTracks(_ ctx: inout GraphicsContext, camera: TrainCamera) {
        let u = camera.unit
        let visible = camera.visibleX(margin: 200)
        let first = TrainTrack.split(visible.lowerBound).index
        let last = TrainTrack.split(visible.upperBound).index
        for j in first...last {
            for lane in 0..<TrainSession.lanes {
                var path = Path()
                var local = 0.0
                while local <= TrainTrack.segment {
                    let x = Double(j) * TrainTrack.segment + local
                    let p = camera.point(x, TrainTrack.y(local: local, lane: lane))
                    if local == 0 { path.move(to: p) } else { path.addLine(to: p) }
                    local += 20
                }
                // 침목(옆에서 본 나무 토막) → 레일 → 윤기
                ctx.stroke(path.offsetBy(dx: 0, dy: 9 * u), with: .color(Color(hex: "#8A5A3B")),
                           style: StrokeStyle(lineWidth: 22 * u, lineCap: .butt, dash: [16 * u, 20 * u]))
                ctx.stroke(path, with: .color(Color(hex: "#5D6B80")), style: StrokeStyle(lineWidth: 11 * u, lineCap: .round))
                ctx.stroke(path.offsetBy(dx: 0, dy: -2 * u), with: .color(Color.white.opacity(0.55)),
                           style: StrokeStyle(lineWidth: 3 * u, lineCap: .round))
            }
        }
    }

    private func drawStations(_ ctx: inout GraphicsContext, camera: TrainCamera) {
        let u = camera.unit
        let station = ctx.resolve(GameArt.image("train_station"))
        let w = Self.stationWidth, h = w * 510 / 768
        let visible = camera.visibleX(margin: w)
        for j in engine.junctions.keys.sorted() {
            let x = TrainTrack.stationX(j) + Self.stationAhead
            guard visible.contains(x) else { continue }
            for lane in 0..<TrainSession.lanes {
                let p = camera.point(x, TrainTrack.laneY(lane))
                ctx.draw(station, in: CGRect(x: p.x - CGFloat(w / 2) * u, y: p.y - CGFloat(h * 0.8) * u,
                                             width: CGFloat(w) * u, height: CGFloat(h) * u))
            }
        }
    }

    private func drawSignal(_ ctx: inout GraphicsContext, camera: TrainCamera) {
        let u = camera.unit
        let base = camera.point(Double(engine.junction) * TrainTrack.segment + TrainTrack.branchStart + 30, 40)
        let top = CGPoint(x: base.x, y: base.y - 150 * u)
        var post = Path()
        post.move(to: base)
        post.addLine(to: top)
        ctx.stroke(post, with: .color(Color(hex: "#2A2350")), style: StrokeStyle(lineWidth: 16 * u, lineCap: .round))
        ctx.stroke(post, with: .color(Color(hex: "#B7C3D6")), style: StrokeStyle(lineWidth: 9 * u, lineCap: .round))
        let r = 30 * u
        let lamp = CGRect(x: top.x - r, y: top.y - r, width: 2 * r, height: 2 * r)
        let color = engine.signalGreen ? Color(hex: "#3BD16F") : Color(hex: "#FF5A5A")
        ctx.fill(Path(ellipseIn: lamp.insetBy(dx: -8 * u, dy: -8 * u)), with: .color(Color(hex: "#2A2350")))
        if engine.signalGreen {
            // 고를 수 있을 때 숨 쉬듯 빛난다
            let glow = 0.35 + 0.25 * sin(engine.time * 6)
            ctx.fill(Path(ellipseIn: lamp.insetBy(dx: -22 * u, dy: -22 * u)), with: .color(color.opacity(glow)))
        }
        ctx.fill(Path(ellipseIn: lamp), with: .color(color))
        ctx.fill(Path(ellipseIn: CGRect(x: lamp.minX + r * 0.45, y: lamp.minY + r * 0.35, width: r * 0.6, height: r * 0.45)),
                 with: .color(.white.opacity(0.7)))
    }

    // MARK: - 기차

    /// 운전석 — 기관차 그림 뒤에 두고 창 크기로 잘라, 구구가 창 안에서만 보인다(옷장 장신구를 입은 모습)
    private func driver(train: TrainPose, camera: TrainCamera) -> some View {
        let u = camera.unit
        let size = Self.guguSize * u
        let window = CGSize(width: CGFloat(TrainArtGeometry.windowSize.width + 8) * u,
                            height: CGFloat(TrainArtGeometry.windowSize.height + 8) * u)
        return ZStack {
            LinearGradient(colors: [Color(hex: "#FFF6DD"), Color(hex: "#F3D9A6")], startPoint: .top, endPoint: .bottom)
            DressedGugu(pose: engine.guguPose, wearing: wearing, bodyItem: bodyItem, size: size)
                .offset(y: (0.5 - Self.guguFace) * size)
        }
        .frame(width: window.width, height: window.height)
        .clipShape(RoundedRectangle(cornerRadius: 10 * u, style: .continuous))
        .rotationEffect(.radians(-train.engine.tilt))
        .position(train.driverPoint(camera))
        .accessibilityHidden(true)
    }

    private func drawEngine(_ ctx: inout GraphicsContext, camera: TrainCamera, train: TrainPose) {
        draw(&ctx, ctx.resolve(GameArt.image("train_engine")), camera: camera, at: (train.engine.x, train.engine.y),
             width: TrainArtGeometry.engineWidth, height: TrainArtGeometry.engineHeight,
             anchorY: TrainArtGeometry.engineRail, tilt: train.engine.tilt)
    }

    private func drawCars(_ ctx: inout GraphicsContext, camera: TrainCamera, train: TrainPose) {
        let car = ctx.resolve(GameArt.image("train_car"))
        // 뒤 칸부터 그려 앞 칸이 위에 온다
        for (position, pose) in train.cars.enumerated().reversed() {
            let kind = engine.passenger(position: position)
            let pop = position == 0 ? 1 + 0.35 * sin(engine.boardPop * .pi) : 1
            let monsterW = 118.0 * pop
            let px = GameArt.monsterPixels(kind)
            let seat = TrainArtGeometry.rotate((0, TrainArtGeometry.carRimY + monsterW * 0.18), tilt: pose.tilt)
            draw(&ctx, ctx.resolve(GameArt.image(GameArt.monsterFile(kind))), camera: camera,
                 at: (pose.x + seat.x, pose.y + seat.y), width: monsterW * px.width / px.height, height: monsterW,
                 anchorY: 0.5, tilt: pose.tilt)
            draw(&ctx, car, camera: camera, at: (pose.x, pose.y), width: TrainArtGeometry.carWidth,
                 height: TrainArtGeometry.carHeight, anchorY: TrainArtGeometry.carRail, tilt: pose.tilt)
        }
    }

    /// 그림을 기준점(at, 세계 좌표)에 anchorY(위에서 비율) 높이를 맞춰 세우고 기울기만큼 돌린다
    private func draw(_ ctx: inout GraphicsContext, _ image: GraphicsContext.ResolvedImage, camera: TrainCamera,
                      at: (x: Double, y: Double), width: Double, height: Double, anchorY: Double, tilt: Double) {
        let u = camera.unit
        let p = camera.point(at.x, at.y)
        ctx.drawLayer { layer in
            layer.translateBy(x: p.x, y: p.y)
            layer.rotate(by: .radians(-tilt))
            layer.draw(image, in: CGRect(x: -CGFloat(width / 2) * u, y: -CGFloat(height * anchorY) * u,
                                         width: CGFloat(width) * u, height: CGFloat(height) * u))
        }
    }

    // MARK: - 표지판·연기

    private func drawSigns(_ ctx: inout GraphicsContext, camera: TrainCamera) {
        let u = camera.unit
        let sign = ctx.resolve(GameArt.image("train_sign"))
        let w = Self.signWidth, h = Self.signHeight
        let visible = camera.visibleX(margin: w)
        let reveal = engine.revealLanes
        for (j, junction) in engine.junctions.sorted(by: { $0.key < $1.key }) {
            let x = TrainTrack.stationX(j)
            guard visible.contains(x) else { continue }
            let past = j < engine.junction
            for lane in 0..<TrainSession.lanes {
                let base = camera.point(x, TrainTrack.laneY(lane) - Self.signDrop)
                let board = CGPoint(x: base.x, y: base.y - CGFloat((Self.signBase - Self.signBoard) * h) * u)
                var tint: Color?
                if j == engine.junction, let reveal {
                    if lane == reveal.correct { tint = GamePalette.correct }
                    if lane == reveal.wrong { tint = GamePalette.wrong }
                }
                ctx.opacity = past ? 0.6 : 1
                if let tint {
                    let glow = CGRect(x: board.x - 132 * u, y: board.y - 112 * u, width: 264 * u, height: 224 * u)
                    ctx.fill(Path(roundedRect: glow, cornerRadius: 50 * u), with: .color(tint.opacity(0.85)))
                }
                ctx.draw(sign, in: CGRect(x: base.x - CGFloat(w / 2) * u, y: base.y - CGFloat(h * Self.signBase) * u,
                                          width: CGFloat(w) * u, height: CGFloat(h) * u))
                let value = junction.choices[lane]
                let flip = j == engine.junction ? 1 - 0.6 * sin(engine.signFlip * .pi) : 1
                let text = Text(verbatim: "\(value)")
                    .font(.board(.extrabold, (value >= 100 ? 78 : 96) * u))
                    .foregroundStyle(tint ?? GamePalette.ink)
                ctx.drawLayer { layer in
                    layer.translateBy(x: board.x, y: board.y)
                    layer.scaleBy(x: 1, y: flip)
                    layer.draw(text, at: .zero)
                }
            }
        }
        ctx.opacity = 1
    }

    private func drawPuffs(_ ctx: inout GraphicsContext, camera: TrainCamera) {
        let u = camera.unit
        let puff = ctx.resolve(GameArt.image("sky_cloud_puff"))
        for p in engine.puffs {
            let life = p.age / TrainEngine.puffLifeSec
            let w = (70 + 90 * life) * p.size
            let c = camera.point(p.x, p.y)
            ctx.opacity = 0.85 * (1 - life)
            ctx.draw(puff, in: CGRect(x: c.x - CGFloat(w / 2) * u, y: c.y - CGFloat(w * 0.28) * u,
                                      width: CGFloat(w) * u, height: CGFloat(w * 0.55) * u))
        }
        ctx.opacity = 1
    }
}

/// 이번 프레임 기차 그림 자리 — 기관차와 칸들의 기준점(세계 좌표)과 기울기
struct TrainPose {
    struct Part {
        let x: Double
        let y: Double
        let tilt: Double
    }

    let engine: Part
    let cars: [Part]

    init(engine trainEngine: TrainEngine, route: TrainRoute) {
        let count = min(trainEngine.shownCars, TrainEngine.maxDrawnCars)
        let distances = [TrainArtGeometry.engineCenterBehind]
            + (0..<count).map { TrainArtGeometry.firstCarBehind + Double($0) * TrainArtGeometry.carSpacing }
        let xs = route.pointsBehind(headX: trainEngine.headX, distances: distances)
        let parts = xs.map { Part(x: $0, y: route.y($0), tilt: route.tilt($0)) }
        engine = parts[0]
        cars = Array(parts.dropFirst())
    }

    /// 운전석 창 가운데(화면 pt)
    func driverPoint(_ camera: TrainCamera) -> CGPoint {
        let o = TrainArtGeometry.rotate(TrainArtGeometry.windowOffset, tilt: engine.tilt)
        return camera.point(engine.x + o.x, engine.y + o.y)
    }
}
