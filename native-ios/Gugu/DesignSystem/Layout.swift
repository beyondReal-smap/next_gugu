import SwiftUI

// 레이아웃 보조 모디파이어 — 화면들이 같은 규칙으로 상태바·태블릿 폭·고정 위치 오버레이를 다룬다

extension View {
    /// 태블릿에서 한 줄이 지나치게 길어지지 않게 콘텐츠 폭을 제한하고 가운데 둔다
    func readableWidth(_ max: CGFloat = 640) -> some View {
        frame(maxWidth: max).frame(maxWidth: .infinity)
    }

    /// 레이아웃을 밀지 않고 이 뷰 바로 위에 붙는 오버레이 (정답/오답 표시용).
    /// 정렬 가이드는 조건부(if) 콘텐츠 바깥에 걸어야 overlay 배치에 반영된다.
    func pinnedAbove<Content: View>(
        spacing: CGFloat = 12,
        @ViewBuilder _ content: () -> Content
    ) -> some View {
        overlay(alignment: .top) {
            content()
                .fixedSize()
                .alignmentGuide(.top) { d in d[.bottom] + spacing }
        }
    }

    /// 레이아웃을 밀지 않고 이 뷰 바로 아래에 붙는 오버레이.
    /// 오답 설명·힌트가 나타나도 문제 식이 제자리에 있게 한다 (식 위치가 튀면 아이가 혼란스러워한다).
    func pinnedBelow<Content: View>(
        spacing: CGFloat = 12,
        width: CGFloat,
        @ViewBuilder _ content: () -> Content
    ) -> some View {
        overlay(alignment: .bottom) {
            content()
                .frame(width: width)
                .fixedSize(horizontal: false, vertical: true)
                .alignmentGuide(.bottom) { d in d[.top] - spacing }
        }
    }
}

// MARK: - 글 줄바꿈 규칙 (계획서 redesign-v1 3-0, spec-u11a 1·plus A1)

/// 줄을 바꿀 수 있는 자리 규칙 한 곳. 낱말(일본어는 띄어 쓴 덩어리) 안에서는 끊지 않는다.
/// 아이용 일본어 문구는 낱말 사이를 띄어 쓴다(わかち書き) — 그런데 시스템은 일본어를 글자 사이 어디서나 끊어
/// "子どもの 画面に も/どる" 처럼 덩어리 중간에서 줄이 바뀐다. 그래서 일본어는 공백에서만 줄을 바꾼다.
/// 한국어도 어절(띄어 쓴 덩어리) 안에서 끊지 않는다 — 시스템은 숫자와 한글 사이를 끊을 수 있는 자리로 봐서
/// "카드 2/장을" 처럼 어절 중간에서 줄이 바뀌었다(AX5). Android PhraseText(LineBreak.Phrase)는 어절 단위로 감긴다
enum LineBreakRule {
    /// 띄어 쓴 덩어리 안에서 줄을 바꾸지 않는 언어
    static func keepsSpacedChunks(_ language: AppLanguage) -> Bool { language == .ja || language == .ko }

    /// 덩어리 안을 잇는 글자 — 보이지 않고 화면 읽기도 읽지 않으며 그 앞뒤에서 줄을 바꾸지 않는다(UAX #14 WJ)
    static let joiner: Character = "\u{2060}"

    /// 줄을 바꿀 수 있는 자리로 나눈 조각 — 가장 긴 조각이 그 글을 감을 수 있는 가장 좁은 폭이다.
    /// 일본어·한국어는 띄어 쓴 덩어리 그대로. 다른 언어는 띄어쓰기로 나누고(쉼표·느낌표는 앞 낱말에 붙는다),
    /// 띄어쓰기 없이 여러 낱말이 이어진 조각은 낱말마다 나눈다
    static func chunks(_ text: String, language: AppLanguage = .current) -> [String] {
        let tokens = text.split(whereSeparator: \.isWhitespace)
        guard !keepsSpacedChunks(language) else { return tokens.map(String.init) }
        return tokens.flatMap { token -> [String] in
            var pieces: [String] = []
            token.enumerateSubstrings(in: token.startIndex..., options: .byWords) { w, _, _, _ in
                if let w { pieces.append(w) }
            }
            return pieces.count > 1 ? pieces : [String(token)]
        }
    }

    /// 화면에 그릴 글 — 일본어·한국어는 덩어리 안 글자 사이를 이어 공백에서만 줄이 바뀐다. 다른 언어는 그대로(시스템이 낱말 단위로 감는다).
    /// wide 는 상자 폭보다 넓은 덩어리 번호(chunks 순서) — 이을 수 없으니 다음 줄로 내리고 그 안은 시스템 줄바꿈(일본어 금칙)에 맡긴다.
    /// 모두 이어 두면 넘치는 덩어리는 아무 글자에서나 끊겨 "、" 가 줄 머리에 온다(띄어 쓰지 않은 보호자용 문장)
    static func display(_ text: String, language: AppLanguage = .current, wide: Set<Int> = []) -> String {
        guard keepsSpacedChunks(language) else { return text }
        var out = ""
        var previous: Character?
        var chunk = -1
        for c in text {
            if !c.isWhitespace, previous?.isWhitespace ?? true {
                chunk += 1
                // 넓은 덩어리는 새 줄에서 시작한다(앞 공백을 줄바꿈으로)
                if wide.contains(chunk), let last = out.last, last.isWhitespace,
                   !out.reversed().prefix(while: \.isWhitespace).contains(where: \.isNewline) {
                    out.removeLast()
                    out.append("\n")
                }
            } else if let previous, !previous.isWhitespace, !c.isWhitespace, !wide.contains(chunk) {
                out.append(joiner)
            }
            out.append(c)
            previous = c
        }
        return out
    }

    /// 공백 사이 덩어리 안에서는 줄을 바꾸지 못하게 잇는다(공백·줄바꿈은 그대로) — 일본어 글, 가격처럼 한 덩어리여야 하는 값
    static func unbreakableRuns(_ text: String) -> String {
        var out = ""
        var previous: Character?
        for c in text {
            if let previous, !previous.isWhitespace, !c.isWhitespace { out.append(joiner) }
            out.append(c)
            previous = c
        }
        return out
    }
}

/// 감기는 글 — 폭을 받으면 그 폭에서 감기고(위아래로 자란다), 폭 없이 묻거나(ViewThatFits 의 이상적 크기)
/// 가장 좁게 접은 폭을 물으면(폭 0, TileGrid·CircleFit) 가장 긴 낱말(일본어는 덩어리) 폭을 답한다.
/// 그냥 Text 는 한 줄 전체 폭을 답해서, 좁은 칸에서 낱말이 가운데서 잘려 감기는지(id "perkalia/n 7!" SE 기본 글꼴)
/// 부모가 알 수 없었다. 글꼴·색은 바깥 수정자(.font·.foregroundStyle)를 그대로 받는다
struct WordWrappedText: View {
    let text: String
    /// 자로 잰 덩어리 폭(chunks 순서)과 이 글이 받은 폭 — 상자보다 넓은 덩어리를 가려낸다(LineBreakRule.display 의 wide)
    @State private var chunkWidths: [Int: CGFloat] = [:]
    @State private var boxWidth: CGFloat?

    init(_ text: String) {
        self.text = text
    }

    /// 잰 값 반영은 애니메이션 없이 — 부모의 반복 애니메이션(말풍선 둥실 repeatForever) 거래에 섞이면 글 바뀜이 끝없이 교차 페이드된다
    private func measured(_ update: () -> Void) {
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction, update)
    }

    private var wide: Set<Int> {
        guard let boxWidth else { return [] }
        return Set(chunkWidths.filter { $0.value > boxWidth + 0.5 }.keys)
    }

    var body: some View {
        WordWrapLayout {
            Text(verbatim: LineBreakRule.display(text, wide: wide))
            // 가장 긴 낱말을 재는 보이지 않는 자 — 그려지지도 읽히지도 않는다
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(LineBreakRule.chunks(text).enumerated()), id: \.offset) { index, chunk in
                    Text(verbatim: LineBreakRule.display(chunk)).fixedSize()
                        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { w in measured { chunkWidths[index] = w } }
                }
            }
            .hidden()
            .accessibilityHidden(true)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { w in measured { boxWidth = w } }
    }
}

/// [글, 낱말 자] — 폭이 주어지면 글을 그 폭으로, 폭이 없거나 0 이면 자의 폭(가장 긴 낱말)으로 잰다
private struct WordWrapLayout: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let longest = subviews[1].sizeThatFits(.unspecified).width
        let width = proposal.width.map { $0 > 0 ? $0 : longest } ?? longest
        return subviews[0].sizeThatFits(ProposedViewSize(width: width, height: nil))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(width: bounds.width, height: nil))
        subviews[1].place(at: bounds.origin, proposal: .zero)
    }

    /// 세로 기준선은 글(subviews[0])의 것만 — 기본 구현은 보이지 않는 자(낱말마다 한 줄)의 기준선까지 섞어
    /// 부모의 .lastTextBaseline 정렬이 어긋났다(결제 화면 가격 옆 "· 딱 한 번"이 가격 위로 떠 있었다).
    /// 위·가운데·아래는 명시하지 않는다(nil) — 명시하면 바깥 padding·frame 을 뚫고 올라가 부모가 글 자체를 맞춰,
    /// 덧그림(.overlay(alignment: .top))이 padding 을 무시하고 ZStack 이 화면보다 커지는 일이 있었다(옷장 제목·버튼, U13)
    func explicitAlignment(of guide: VerticalAlignment, in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGFloat? {
        guard guide == .firstTextBaseline || guide == .lastTextBaseline else { return nil }
        return bounds.minY + subviews[0].dimensions(in: ProposedViewSize(width: bounds.width, height: nil))[guide]
    }
}

/// 칩 줄바꿈 레이아웃 — 한 줄에 안 들어가면 다음 줄로 넘긴다(계획서 redesign-v1 3-0: 글자를 줄이거나 자르지 않고 감싼다).
/// 칩 하나가 줄 폭보다 넓으면 줄 폭까지만 제안해 칩 안에서 글이 두 줄로 감기게 한다(넘쳐 나가지 않는다)
struct FlowRow: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0, widest: CGFloat = 0
        for sub in subviews {
            let size = sub.sizeThatFits(ProposedViewSize(width: maxWidth, height: nil))
            if x > 0, x + size.width > maxWidth {
                x = 0; y += rowHeight + spacing; rowHeight = 0
            }
            x += size.width + spacing
            widest = max(widest, x - spacing)
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: proposal.width ?? widest, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for sub in subviews {
            let size = sub.sizeThatFits(ProposedViewSize(width: bounds.width, height: nil))
            if x > bounds.minX, x + size.width > bounds.maxX {
                x = bounds.minX; y += rowHeight + spacing; rowHeight = 0
            }
            sub.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}

/// 타일 격자 — 열 수는 내용이 정하고, 한 줄의 타일은 그 줄에서 가장 큰 타일의 높이를 같이 쓴다(계획서 redesign-v1 3-0).
/// 열 폭이 minColumnWidth 와 "가장 좁게 접은 타일 폭"(그림·식처럼 줄일 수 없는 내용 — 글은 감긴다) 중 큰 값보다 좁아지면 열을 하나씩 줄인다.
/// 그래서 큰 글꼴·긴 언어에서는 2열 → 1열로 바뀌고 글자를 줄이거나 자르지 않는다.
/// 타일은 배경 앞에 `.frame(maxWidth: .infinity, maxHeight: .infinity)` 를 둬야 줄 높이만큼 늘어난다
struct TileGrid: Layout {
    var minColumnWidth: CGFloat = 0
    var maxColumns: Int = 2
    var spacing: CGFloat = 10
    /// 줄마다 같은 수만 — 열을 줄일 때 마지막 줄이 덜 차는 열 수(4개를 3열 → 3 + 1)는 건너뛴다(값 고르기 칩)
    var evenRows: Bool = false

    private struct Plan {
        let columns: Int
        let columnWidth: CGFloat
        let rowHeights: [CGFloat]
    }

    private func plan(width proposed: CGFloat?, subviews: Subviews) -> Plan {
        guard !subviews.isEmpty else { return Plan(columns: 1, columnWidth: 0, rowHeights: []) }
        // 폭 0 을 제안하면 타일은 줄일 수 없는 폭(고정 크기 내용)만 남기고 글을 감는다
        let floor = subviews.map { $0.sizeThatFits(ProposedViewSize(width: 0, height: nil)).width }.max() ?? 0
        let need = max(minColumnWidth, floor)
        var columns = max(1, min(maxColumns, subviews.count))
        let width: CGFloat
        if let proposed {
            width = proposed
            while columns > 1, (width - CGFloat(columns - 1) * spacing) / CGFloat(columns) < need { columns -= 1 }
            while evenRows, columns > 1, subviews.count % columns != 0 { columns -= 1 }
        } else {
            // 폭 제안이 없으면(이상 크기) 타일 이상 폭으로 maxColumns 열
            let ideal = subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
            width = CGFloat(columns) * max(need, ideal) + CGFloat(columns - 1) * spacing
        }
        let columnWidth = max(0, (width - CGFloat(columns - 1) * spacing) / CGFloat(columns))
        var rowHeights: [CGFloat] = []
        for start in stride(from: 0, to: subviews.count, by: columns) {
            let row = subviews[start..<min(start + columns, subviews.count)]
            rowHeights.append(row.map { $0.sizeThatFits(ProposedViewSize(width: columnWidth, height: nil)).height }.max() ?? 0)
        }
        return Plan(columns: columns, columnWidth: columnWidth, rowHeights: rowHeights)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let p = plan(width: proposal.width, subviews: subviews)
        let height = p.rowHeights.reduce(0, +) + CGFloat(max(0, p.rowHeights.count - 1)) * spacing
        let width = proposal.width ?? (CGFloat(p.columns) * p.columnWidth + CGFloat(p.columns - 1) * spacing)
        return CGSize(width: width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let p = plan(width: bounds.width, subviews: subviews)
        var y = bounds.minY
        for (r, height) in p.rowHeights.enumerated() {
            for c in 0..<p.columns {
                let i = r * p.columns + c
                guard i < subviews.count else { break }
                let x = bounds.minX + CGFloat(c) * (p.columnWidth + spacing)
                subviews[i].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(width: p.columnWidth, height: height))
            }
            y += height + spacing
        }
    }
}

/// 내용을 감싸는 원 — 지름은 최소값에서 시작해 내용(글이 길거나 글꼴이 크면)만큼 커진다(계획서 3-0: 원형 딱지는 최소 지름만 고정).
/// 보호자 문 누르기 원, 지도·섬 시트의 단 숫자 원이 같이 쓴다
struct CircleFit: Layout {
    var minDiameter: CGFloat
    var padding: CGFloat

    private func diameter(_ subviews: Subviews) -> (CGFloat, CGSize) {
        guard let child = subviews.first else { return (minDiameter, .zero) }
        // 내용 폭은 최소 원 안쪽 정사각형까지만 제안해 글이 감기게 한다 — 다만 가장 좁게 접은 폭(가장 긴 낱말,
        // WordWrappedText)보다 좁게는 제안하지 않는다. 그러면 큰 글꼴에서 "꾹/누르/기" 대신 원이 커진다
        let folded = child.sizeThatFits(ProposedViewSize(width: 0, height: nil)).width
        let inner = max((minDiameter - padding * 2) / 2.squareRoot() * 1.25, folded)
        let size = child.sizeThatFits(ProposedViewSize(width: inner, height: nil))
        // 내용 사각형의 네 귀퉁이가 원 안에 들어가고, 위·아래·옆에는 여백이 남게
        let diagonal = (size.width * size.width + size.height * size.height).squareRoot()
        return (max(minDiameter, max(size.width, size.height) + padding * 2, diagonal + 4), size)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let d = diameter(subviews).0
        return CGSize(width: d, height: d)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let (_, size) = diameter(subviews)
        subviews.first?.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: ProposedViewSize(size))
    }
}
