import SwiftUI

// 구구단 표 보기 — 연습 전에 한 단 전체를 눈과 귀로 익힌다.
// "소리로 외우기"는 전통 구구단 읽기("칠 팔은 오십육")로 한 줄씩 읽고, 읽는 줄을 강조한다.
// 섬 시트(IslandSheet) ① 배우기 "표 보고 외우기" — 섬 시트가 다 내려간 뒤 따로 올라오는 시트다(U16c, MapView).
// 닫기 대신 [뒤로]: 이 시트가 내려간 뒤 그 단 섬 시트가 다시 올라온다. 아래로 끌어 닫으면 그냥 닫힌다.
// 넘침 규칙(계획서 redesign-v1 3-0, 3-4): 곱하는 수 19·큰 글꼴·긴 언어에서도 식·읽기 줄과 단추 글을 줄이거나 자르지 않는다.
// 식과 읽기가 한 줄에 안 들어가면 읽기를 식 아래로 내리고, 단추 둘이 나란히 안 들어가면 위아래로 쌓는다.
// 모양은 섬 시트와 같은 월드 스타일(paper 바탕, 안쪽 상자 paper2 + line 2, 읽는 줄은 lav, [N단 연습]은 sun 주 단추, spec-u14).

struct TableSheet: View {
    let table: Int
    var onPractice: () -> Void
    /// 그 단 섬 시트로 돌아가기(이 시트가 다 내려간 뒤 섬 시트가 다시 올라온다)
    var onBack: () -> Void

    @Environment(GameStore.self) private var game

    private var speech: Speech { Speech.shared }
    private var tip: CoachHint { Hints.tableTip(table) }
    private var stars: Int { game.state.tableMastery[table]?.stars ?? 0 }

    private func rowKey(_ b: Int) -> String { VoiceLines.chant(table, b).key }
    private var isChanting: Bool { speech.isSpeaking && speech.speakingKey?.hasPrefix("c-\(table)x") == true }

    var body: some View {
        VStack(spacing: 0) {
            header
            ScrollView {
                VStack(spacing: 16) {
                    tipCard
                    rows
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 16)
            }
            .scrollIndicators(.hidden)
            actions
        }
        .readableWidth(560)
        .background(Color.world.paper.ignoresSafeArea())
        .onDisappear { speech.stop() }
        .safeAreaInset(edge: .bottom) {
            if let message = Speech.shared.errorMessage {
                Text(message).font(.footnote).foregroundStyle(Color.gg.danger).padding()
            }
        }
    }

    private var header: some View {
        HStack(alignment: .center, spacing: 8) {
            Button {
                Haptics.impact(.light)
                speech.stop()
                onBack()
            } label: {
                // 섬 시트 머리의 둥근 단추와 같은 모양
                Image(systemName: "chevron.left").font(.system(size: 17, weight: .black)).foregroundStyle(Color.world.text)
                    .frame(width: 42, height: 42)
                    .background(Circle().fill(Color.world.paper2))
                    .overlay(Circle().strokeBorder(Color.world.line, lineWidth: 2.5))
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
            }
            .buttonStyle(PressScaleStyle())
            .accessibilityLabel("뒤로")
            VStack(alignment: .leading, spacing: 4) {
                if [.hi, .vi, .id].contains(AppLanguage.current) {
                    Text("\(table)단").font(.suite(.extrabold, 28)).foregroundStyle(Color.world.text)
                } else {
                    HStack(alignment: .firstTextBaseline, spacing: 2) {
                        Text("\(table)").font(.suite(.extrabold, 34)).foregroundStyle(Color.world.text).monospacedDigit()
                        Text("단").font(.suite(.bold, 20)).foregroundStyle(Color.world.text2)
                    }
                }
                // 섬 시트 머리와 같은 별 그림(못 받은 별은 흐리게)
                HStack(spacing: 2) {
                    ForEach(0..<3, id: \.self) { i in
                        GameArt.image("star").resizable().scaledToFit()
                            .frame(width: 18, height: 18)
                            .opacity(i < stars ? 1 : 0.2)
                    }
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("\(table)단, 별 \(stars)개")
            Spacer()
        }
        .padding(.horizontal, 12)
        .padding(.top, 24)
        .padding(.bottom, 12)
    }

    private var tipCard: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "lightbulb.fill").font(.system(size: 16, weight: .bold)).foregroundStyle(Color.world.text)
            VStack(alignment: .leading, spacing: 4) {
                Text("\(table)단 비법 · \(tip.title)").font(.suite(.extrabold, 14)).foregroundStyle(Color.world.text)
                Text(tip.full).font(.suite(.bold, 14)).foregroundStyle(Color.world.text2).monospacedDigit()
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
        }
        .padding(14)
        .background(Color.world.paper2, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Color.world.line, lineWidth: 2))
        .accessibilityElement(children: .combine)
    }

    private var rows: some View {
        VStack(spacing: 6) {
            ForEach(Problems.minB...Problems.maxB, id: \.self) { b in
                let speaking = speech.speakingKey == rowKey(b)
                let row = ViewThatFits(in: .horizontal) {
                    HStack(alignment: .firstTextBaseline) {
                        equation(b, speaking: speaking)
                        Spacer(minLength: 8)
                        chant(b, speaking: speaking)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        equation(b, speaking: speaking)
                        chant(b, speaking: speaking)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.horizontal, 16).padding(.vertical, 10)
                // 읽는 줄은 lav(고른 칸과 같은 색) — lav 는 낮·밤 같은 밝은 색이라 그 위 글은 남색(World.ink)
                .background(speaking ? Color.world.lav : Color.world.paper2,
                            in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(Color.world.line, lineWidth: 2))
                .animation(.easeOut(duration: 0.2), value: speaking)
                if AppLanguage.current.supportsReadAloud {
                    Button {
                        Haptics.impact(.light)
                        speech.speak(VoiceLines.chant(table, b))
                    } label: {
                        row
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(SpokenMath.equationLabel(table, b))
                    .accessibilityHint("눌러서 소리로 듣기")
                } else {
                    row
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(SpokenMath.equationLabel(table, b))
                }
            }
        }
    }

    /// 식 — 아주 큰 글꼴에서 줄 폭보다 길면 "=" 뒤에서 감긴다(글자를 줄이지 않는다)
    private func equation(_ b: Int, speaking: Bool) -> some View {
        (Text("\(table) × \(b) = ")
            .font(.suite(.bold, 22)).foregroundStyle(speaking ? World.ink : Color.world.text2)
        + Text("\(table * b)")
            .font(.suite(.extrabold, 24)).foregroundStyle(speaking ? World.ink : Color.world.text))
        .monospacedDigit()
        .fixedSize(horizontal: false, vertical: true)
    }

    /// 읽기 열 — 영어는 식과 같은 내용이라 없다 (SpokenMath.chantText)
    @ViewBuilder
    private func chant(_ b: Int, speaking: Bool) -> some View {
        if let chant = SpokenMath.chantText(table, b) {
            Text(chant)
                .font(.suite(.bold, 13))
                .foregroundStyle(speaking ? World.ink : Color.world.text2)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    /// 단추 줄 — 나란히 들어가면 같은 높이로, 한 단추라도 가장 긴 낱말이 반 폭에 안 들면(큰 글꼴·긴 언어) 위아래로 쌓는다(TileGrid, 계획서 3-0).
    /// ViewThatFits + HStack 은 두 단추의 가장 좁은 폭 합만 보고 나란히 둔 뒤 폭을 반씩 나눠, AX5 에서 "소리로" 가 낱말 안에서 끊겼다
    private var actions: some View {
        TileGrid(maxColumns: 2, spacing: 10) { actionButtons }
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 12)
            .background(Color.world.paper)
    }

    /// 같은 줄 높이 맞춤(fillsHeight) — 줄 높이는 TileGrid 가 정한다(쌓이면 각자 제 높이)
    @ViewBuilder
    private var actionButtons: some View {
        if AppLanguage.current.supportsReadAloud {
            WorldSecondaryButton(title: isChanting ? String(localized: "멈추기") : String(localized: "소리로 외우기"),
                                 fillsHeight: true, action: toggleChant) {
                Image(systemName: isChanting ? "stop.fill" : "speaker.wave.2.fill")
                    .font(.system(size: 16, weight: .heavy))
                    .accessibilityHidden(true)
            }
        }
        WorldPrimaryButton(title: String(localized: "\(table)단 연습"), fillsHeight: true, action: {
            speech.stop()
            onPractice()
        }) {
            PlayTriangle()
                .fill(World.ink)
                .frame(width: 13, height: 17)
                .accessibilityHidden(true)
        }
    }

    private func toggleChant() {
        if isChanting {
            speech.stop()
        } else {
            speech.speak((Problems.minB...Problems.maxB).map { VoiceLines.chant(table, $0) })
        }
    }
}
