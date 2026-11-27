package site.smap.gugudan.features.guardian

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.smap.gugudan.R
import site.smap.gugudan.core.Commit
import site.smap.gugudan.core.Problems
import site.smap.gugudan.core.Seconds
import site.smap.gugudan.core.SpokenMath
import site.smap.gugudan.core.WeeklyReport
import site.smap.gugudan.core.guardian.GuardianReport
import site.smap.gugudan.core.guardian.SkillStatus
import site.smap.gugudan.core.guardian.TableSkill
import site.smap.gugudan.core.guardian.TableSkills
import site.smap.gugudan.designsystem.LocalGG
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.Sparkline
import site.smap.gugudan.designsystem.WorldFlowRow
import site.smap.gugudan.designsystem.worldCard
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.services.rememberStrings
import kotlin.math.roundToInt

// 보호자 리포트 — 한마디 → 단별 실력(최근 2주) → 이번 주(월~일) → 최근 정확도 추이
// (계획서 redesign-v1 3-7, V1 shots/06-guardian-report.png, iOS ReportPage.swift 대응).
// 읽기 전용이다. 아이의 복습 입구는 지도 탭 "먹구름 쫓기" 한 곳이라 여기에는 시작 단추를 두지 않는다.
// 상태는 늘 기호(✔ ● ▲)와 글을 같이 보인다 — 색만으로 구별하지 않는다.
// 월드 스타일(U15): 카드 = worldCard(paper), 안쪽 작은 상자 = paper2 + line 2, 그래프 막대 = lav(오늘 = sun) + line 테두리,
// 목표선·기준선 = text3 점선, 축 글 = text2. 상태색만 GG(success·warning·danger) 그대로다(월드에 상태 토큰을 새로 만들지 않음).

@Composable
fun ReportPage(
    report: GuardianReport,
    dailyGoal: Int,
    recentAccuracy: List<Int>,
) {
    val world = LocalWorld.current
    val strings = rememberStrings()
    val headlineText = report.headline.text(strings)

    // 카드 사이 간격은 젤리 판 아래 그림자(5dp)를 빼고도 넉넉하게
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // 한마디 카드
        Row(
            Modifier
                .fillMaxWidth()
                .worldCard(radius = 20.dp)
                .padding(16.dp)
                .clearAndSetSemantics { contentDescription = headlineText },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.game_gugu_idle),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(52.dp),
            )
            PhraseText(
                headlineText,
                style = suite(FontWeight.Bold, 16).copy(lineHeight = 22.sp),
                color = world.text,
                modifier = Modifier.weight(1f),
            )
        }

        SkillCard(report = report)
        WeekCard(week = report.week, dailyGoal = dailyGoal)
        if (recentAccuracy.size >= 2) {
            AccuracyTrendCard(recentAccuracy = recentAccuracy)
        }
    }
}

// MARK: 상태 표시

@StringRes
private fun SkillStatus.labelRes(): Int = when (this) {
    SkillStatus.STRONG -> R.string.strong
    SkillStatus.PRACTICING -> R.string.practicing
    SkillStatus.WEAK -> R.string.weak
    SkillStatus.NO_RECORD -> R.string.no_record
}

/** 색 없이도 읽히는 기호 — 기록 없음은 기호 없이 글만 */
private fun SkillStatus.symbol(): String? = when (this) {
    SkillStatus.STRONG -> "✔"
    SkillStatus.PRACTICING -> "●"
    SkillStatus.WEAK -> "▲"
    SkillStatus.NO_RECORD -> null
}

@Composable
private fun SkillStatus.color(): Color {
    val gg = LocalGG.current
    return when (this) {
        SkillStatus.STRONG -> gg.success
        SkillStatus.PRACTICING -> gg.warning
        SkillStatus.WEAK -> gg.danger
        SkillStatus.NO_RECORD -> LocalWorld.current.text2
    }
}

private fun percent(accuracy: Double): Int = (accuracy * 100.0).roundToInt()

@Composable
private fun StatusChip(status: SkillStatus, text: String? = null, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val statusColor = status.color()
    val bg = if (status == SkillStatus.NO_RECORD) world.paper2 else statusColor.copy(alpha = 0.15f)
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        status.symbol()?.let { sym ->
            Text(sym, style = suite(FontWeight.Black, 11), color = statusColor)
        }
        Text(
            text ?: stringResource(status.labelRes()),
            style = suite(FontWeight.ExtraBold, 14),
            color = world.text,
        )
    }
}

/** 카드 머리 — 제목 + 작은 보조 글(긴 언어에서는 보조 글이 아래 줄로) */
@Composable
private fun CardTitle(title: String, detail: String, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            style = suite(FontWeight.ExtraBold, 18),
            color = world.text,
            modifier = Modifier.semantics { heading() },
        )
        PhraseText(detail, style = suite(FontWeight.Medium, 13), color = world.text2)
    }
}

// MARK: 단별 실력

@Composable
private fun SkillCard(report: GuardianReport) {
    val world = LocalWorld.current
    val strongThreshold = percent(TableSkills.STRONG_ACCURACY)
    val chipShape = RoundedCornerShape(10.dp)

    Column(
        Modifier.fillMaxWidth().worldCard().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CardTitle(
            title = stringResource(R.string.skill_by_table),
            detail = stringResource(R.string.last_2_weeks_accuracy_average_time_per),
        )

        WorldFlowRow(horizontalSpacing = 8.dp, verticalSpacing = 8.dp) {
            if (report.weak.isNotEmpty()) {
                Text(
                    stringResource(R.string.needs_work),
                    style = suite(FontWeight.Bold, 14),
                    color = world.text2,
                    modifier = Modifier.padding(vertical = 5.dp),
                )
                report.weak.forEach { table ->
                    StatusChip(status = SkillStatus.WEAK, text = stringResource(R.string.table, table))
                }
            }
            Text(
                stringResource(R.string.strong_at, strongThreshold),
                style = suite(FontWeight.Medium, 13),
                color = world.text2,
                modifier = Modifier.padding(vertical = 5.dp),
            )
        }

        // 한 줄 표(단 | 막대 | % | 초 | 상태)가 안 들어가면(큰 글꼴·긴 언어) 행마다 두 줄로 바꾼다 — 글자는 줄이지 않는다
        ResponsiveSkillTable(rows = report.rows)

        if (report.topMisses.isNotEmpty()) {
            WorldFlowRow(horizontalSpacing = 8.dp, verticalSpacing = 8.dp) {
                Text(
                    stringResource(R.string.often_missed),
                    style = suite(FontWeight.Bold, 14),
                    color = world.text2,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                report.topMisses.forEach { miss ->
                    val factLabel = Problems.parseKey(miss.key)?.let { SpokenMath.factLabel(it.a, it.b) } ?: miss.key
                    Box(
                        Modifier
                            .clip(chipShape)
                            .background(world.paper2)
                            .border(2.dp, world.line, chipShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clearAndSetSemantics { contentDescription = factLabel },
                    ) {
                        Text(
                            miss.key.replace("x", "×"),
                            style = suite(FontWeight.ExtraBold, 15).copy(fontFeatureSettings = "tnum"),
                            color = world.text,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 한 줄 정렬 표(단 | 정확도 막대(최소 72dp) | % | 초 | 상태 칩)와 두 줄 행 사이를
 * 실제 글자 폭을 재어 고른다 (SwiftUI ViewThatFits + Grid 대응).
 */
@Composable
private fun ResponsiveSkillTable(rows: List<TableSkill>) {
    val world = LocalWorld.current
    val strings = rememberStrings()

    @Composable
    fun rowLabel(skill: TableSkill): String {
        val acc = skill.accuracy
        val avgMs = skill.avgMs
        if (acc == null || avgMs == null) {
            return stringResource(R.string.table_no_recent_records, skill.table)
        }
        return stringResource(
            R.string.table_accuracy_per_problem,
            skill.table,
            percent(acc),
            Seconds.text(strings, avgMs / 1000.0),
            stringResource(skill.status.labelRes()),
        )
    }

    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val colGap = 10.dp.roundToPx()
        val minBarW = 72.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val namePlaceables = subcompose("names") {
            rows.forEach { skill ->
                Text(stringResource(R.string.table, skill.table), style = suite(FontWeight.ExtraBold, 18), color = world.text)
            }
        }.map { it.measure(loose) }

        val accPlaceables = subcompose("accs") {
            rows.forEach { skill ->
                Text(
                    skill.accuracy?.let { "${percent(it)}%" } ?: "—",
                    style = suite(FontWeight.Bold, 16).copy(fontFeatureSettings = "tnum"),
                    color = world.text,
                )
            }
        }.map { it.measure(loose) }

        val secPlaceables = subcompose("secs") {
            rows.forEach { skill ->
                Text(
                    skill.avgMs?.let { Seconds.text(strings, it / 1000.0) } ?: "—",
                    style = suite(FontWeight.Medium, 16).copy(fontFeatureSettings = "tnum"),
                    color = world.text2,
                )
            }
        }.map { it.measure(loose) }

        val chipPlaceables = subcompose("chips") {
            rows.forEach { skill -> StatusChip(status = skill.status) }
        }.map { it.measure(loose) }

        val nameColW = namePlaceables.maxOfOrNull { it.width } ?: 0
        val accColW = accPlaceables.maxOfOrNull { it.width } ?: 0
        val secColW = secPlaceables.maxOfOrNull { it.width } ?: 0
        val chipColW = chipPlaceables.maxOfOrNull { it.width } ?: 0
        val chipColH = chipPlaceables.maxOfOrNull { it.height } ?: 0

        val neededW = nameColW + minBarW + accColW + secColW + chipColW + colGap * 4
        if (neededW <= maxW) {
            val barW = maxW - nameColW - accColW - secColW - chipColW - colGap * 4
            val rowPlaceables = subcompose("oneLine") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { skill ->
                        val label = rowLabel(skill)
                        Row(
                            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(nameColW.toDp()), contentAlignment = Alignment.CenterStart) {
                                Text(
                                    stringResource(R.string.table, skill.table),
                                    style = suite(FontWeight.ExtraBold, 18),
                                    color = world.text,
                                )
                            }
                            AccuracyBar(skill = skill, modifier = Modifier.width(barW.toDp()))
                            Box(Modifier.width(accColW.toDp()), contentAlignment = Alignment.CenterEnd) {
                                Text(
                                    skill.accuracy?.let { "${percent(it)}%" } ?: "—",
                                    style = suite(FontWeight.Bold, 16).copy(fontFeatureSettings = "tnum"),
                                    color = world.text,
                                )
                            }
                            Box(Modifier.width(secColW.toDp()), contentAlignment = Alignment.CenterEnd) {
                                Text(
                                    skill.avgMs?.let { Seconds.text(strings, it / 1000.0) } ?: "—",
                                    style = suite(FontWeight.Medium, 16).copy(fontFeatureSettings = "tnum"),
                                    color = world.text2,
                                )
                            }
                            Box(Modifier.width(chipColW.toDp()), contentAlignment = Alignment.Center) {
                                StatusChip(
                                    status = skill.status,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = chipColH.toDp()),
                                )
                            }
                        }
                    }
                }
            }.map { it.measure(Constraints.fixedWidth(maxW)) }
            val totalH = rowPlaceables.sumOf { it.height }
            layout(maxW, totalH) {
                var y = 0
                rowPlaceables.forEach { it.place(0, y); y += it.height }
            }
        } else {
            // 한 줄에 안 들어가면 행마다 [단 + 막대] / [% · 초 · 상태 칩] 두 줄로 감싼다
            val twoLinePlaceables = subcompose("twoLine") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    rows.forEach { skill ->
                        val label = rowLabel(skill)
                        Column(
                            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.table, skill.table),
                                    style = suite(FontWeight.ExtraBold, 18),
                                    color = world.text,
                                )
                                AccuracyBar(skill = skill, modifier = Modifier.weight(1f))
                            }
                            WorldFlowRow(horizontalSpacing = 10.dp, verticalSpacing = 6.dp) {
                                Text(
                                    skill.accuracy?.let { "${percent(it)}%" } ?: "—",
                                    style = suite(FontWeight.Bold, 16).copy(fontFeatureSettings = "tnum"),
                                    color = world.text,
                                    modifier = Modifier.padding(vertical = 5.dp),
                                )
                                Text(
                                    skill.avgMs?.let { Seconds.text(strings, it / 1000.0) } ?: "—",
                                    style = suite(FontWeight.Medium, 16).copy(fontFeatureSettings = "tnum"),
                                    color = world.text2,
                                    modifier = Modifier.padding(vertical = 5.dp),
                                )
                                StatusChip(status = skill.status)
                            }
                        }
                    }
                }
            }.map { it.measure(Constraints.fixedWidth(maxW)) }
            val totalH = twoLinePlaceables.sumOf { it.height }
            layout(maxW, totalH) {
                var y = 0
                twoLinePlaceables.forEach { it.place(0, y); y += it.height }
            }
        }
    }
}

/**
 * 정확도 막대 — 월드 게이지(track 바탕 + line 테두리, GaugeBar 와 같은 모양) 안에 상태색 채움. 기록이 없으면 빈 바탕만.
 * 왼쪽 기준선·잘해요 기준(90%) 점선은 뺐다(대표님 11-27 "게이지 뒤 직선은 뭐냐") — 바탕 없이 선만 떠 있어 무엇인지 읽히지 않았고,
 * 기준은 카드 위 "잘해요 기준 90%" 글과 상태 딱지가 이미 알려 준다. iOS AccuracyBar 와 같은 모양
 */
@Composable
private fun AccuracyBar(skill: TableSkill, modifier: Modifier = Modifier) {
    val world = LocalWorld.current
    val barColor = skill.status.color()
    Box(
        modifier.height(22.dp).clip(CircleShape).background(world.track)
            .border(2.dp, world.line, CircleShape),
    ) {
        skill.accuracy?.let { acc ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val barW = maxOf(maxHeight, maxWidth * acc.toFloat().coerceIn(0f, 1f))
                Box(Modifier.fillMaxHeight().width(barW).clip(CircleShape).background(barColor))
            }
        }
    }
}

// MARK: 이번 주

private val WEEK_CHART_HEIGHT = 120.dp

@Composable
private fun WeekCard(week: WeeklyReport, dailyGoal: Int) {
    val world = LocalWorld.current
    val gg = LocalGG.current
    val today = Commit.todayStr()
    val scaleMax = maxOf(dailyGoal, week.days.maxOfOrNull { it.correct } ?: 0, 1)

    Column(
        Modifier.fillMaxWidth().worldCard().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CardTitle(
            title = stringResource(R.string.this_week_2),
            detail = stringResource(R.string.correct_answers_2),
        )

        // 일곱 칸(요일 글·막대 위 숫자)이 한 줄에 안 들어가면(큰 글꼴) 요일마다 한 줄인 가로 막대 목록으로 바꾼다
        ResponsiveWeekChart(week = week, dailyGoal = dailyGoal, today = today, scaleMax = scaleMax)

        // 하루 목표 점선 범례
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dashColor = world.text3
            Canvas(Modifier.width(22.dp).height(2.dp)) {
                drawLine(
                    color = dashColor,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
            }
            Text(
                stringResource(R.string.daily_goal_2, dailyGoal),
                style = suite(FontWeight.Bold, 13),
                color = world.text2,
            )
        }

        // 지난주 대비 변화
        if (week.correct > 0 || week.prevCorrect > 0) {
            val d = week.correctDelta
            val (deltaText, deltaColor) = when {
                // 늘어난 주만 상태색 초록(GG success), 줄거나 같으면 보조 글색
                d > 0 -> pluralStringResource(R.plurals.correct_answers_vs_last_week, d, d) to gg.success
                d < 0 -> pluralStringResource(R.plurals.correct_answers_vs_last_week_2, -d, -d) to world.text2
                else -> stringResource(R.string.same_as_last_week) to world.text2
            }
            Text(deltaText, style = suite(FontWeight.Bold, 14), color = deltaColor)
        }

        // 요약 타일 4개 (4열 → 2×2 → 1열)
        val minutes = (week.studyMs / 60_000.0).roundToInt()
        val minutesLabel = if (week.studyMs > 0 && minutes == 0) {
            stringResource(R.string.under_1_min)
        } else {
            pluralStringResource(R.plurals.min, minutes, minutes)
        }
        val items = listOf(
            pluralStringResource(R.plurals.days, week.activeDays, week.activeDays) to stringResource(R.string.days_practiced),
            pluralStringResource(R.plurals.answers, week.correct, week.correct) to stringResource(R.string.correct),
            (week.accuracy?.let { "$it%" } ?: "—") to stringResource(R.string.accuracy),
            minutesLabel to stringResource(R.string.time_spent),
        )
        ResponsiveStatTiles(items = items)
    }
}

@Composable
private fun ResponsiveWeekChart(
    week: WeeklyReport,
    dailyGoal: Int,
    today: String,
    scaleMax: Int,
) {
    val world = LocalWorld.current
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val numWidths = subcompose("weekNums") {
            week.days.forEach { day ->
                if (day.correct > 0) {
                    Text(
                        "${day.correct}",
                        style = suite(FontWeight.ExtraBold, 13).copy(fontFeatureSettings = "tnum"),
                        color = world.text,
                    )
                }
            }
        }.map { it.measure(loose).width }

        val labelWidths = subcompose("weekLabels") {
            week.days.forEach { day ->
                val isToday = day.date == today
                Text(
                    WeeklyReport.weekdayLabel(day.date),
                    style = suite(if (isToday) FontWeight.ExtraBold else FontWeight.Bold, 13),
                    color = if (isToday) world.text else world.text2,
                )
            }
        }.map { it.measure(loose).width }

        val maxCellW = maxOf(numWidths.maxOrNull() ?: 0, labelWidths.maxOrNull() ?: 0)
        val fitsVertical = maxCellW * 7 + gap * 6 <= maxW

        val content = subcompose("weekBody") {
            if (fitsVertical) {
                VerticalWeekChart(week = week, dailyGoal = dailyGoal, today = today, scaleMax = scaleMax)
            } else {
                HorizontalWeekChartList(week = week, today = today, scaleMax = scaleMax)
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val h = content.sumOf { it.height }
        layout(maxW, h) {
            var y = 0
            content.forEach { it.place(0, y); y += it.height }
        }
    }
}

@Composable
private fun VerticalWeekChart(
    week: WeeklyReport,
    dailyGoal: Int,
    today: String,
    scaleMax: Int,
) {
    val world = LocalWorld.current
    val dashColor = world.text3
    val chartHeightDp = WEEK_CHART_HEIGHT

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 막대 위 숫자 높이가 큰 글꼴에서 늘어나도 잘리지 않게 최소 높이만 두고 실제 내용 높이를 따른다
        Box(
            Modifier.fillMaxWidth().heightIn(min = chartHeightDp + 24.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            // 하루 목표 점선 — 막대와 같은 눈금(바닥에서 chartHeightDp * dailyGoal / scaleMax 위)
            Canvas(Modifier.matchParentSize()) {
                val chartPx = chartHeightDp.toPx()
                val goalY = size.height - chartPx * dailyGoal.toFloat() / scaleMax.toFloat()
                drawLine(
                    color = dashColor,
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                week.days.forEach { day ->
                    val isToday = day.date == today
                    val a11yLabel = stringResource(
                        if (isToday) R.string.today_correct_wrong else R.string.correct_wrong,
                        WeeklyReport.weekdayName(day.date),
                        day.correct,
                        day.wrong,
                    )
                    Column(
                        Modifier.weight(1f).clearAndSetSemantics { contentDescription = a11yLabel },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (day.correct > 0) {
                            Text(
                                "${day.correct}",
                                style = suite(FontWeight.ExtraBold, 13).copy(fontFeatureSettings = "tnum"),
                                color = world.text,
                            )
                        }
                        WeekBar(
                            isToday = isToday,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(chartHeightDp * (day.correct.toFloat() / scaleMax.toFloat())),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(world.text3))
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            week.days.forEach { day ->
                val isToday = day.date == today
                Text(
                    WeeklyReport.weekdayLabel(day.date),
                    style = suite(if (isToday) FontWeight.ExtraBold else FontWeight.Bold, 13),
                    color = if (isToday) world.text else world.text2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 이번 주 막대 한 칸 — lav(오늘은 sun) + line 테두리. sun·lav 는 낮·밤 같은 밝은 색이라 밤 남색 판 위에서도 또렷하다 */
@Composable
private fun WeekBar(isToday: Boolean, modifier: Modifier, radius: androidx.compose.ui.unit.Dp = 6.dp) {
    val world = LocalWorld.current
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .clip(shape)
            .background(if (isToday) world.sun else world.lav)
            .border(1.5.dp, world.line, shape),
    )
}

/** 큰 글꼴용 — 요일 | 가로 막대 | 정답 수. 낭독은 세로 막대와 같다 */
@Composable
private fun HorizontalWeekChartList(
    week: WeeklyReport,
    today: String,
    scaleMax: Int,
) {
    val world = LocalWorld.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        week.days.forEach { day ->
            val isToday = day.date == today
            val a11yLabel = stringResource(
                if (isToday) R.string.today_correct_wrong else R.string.correct_wrong,
                WeeklyReport.weekdayName(day.date),
                day.correct,
                day.wrong,
            )
            val fraction = (day.correct.toFloat() / scaleMax.toFloat()).coerceIn(0f, 1f)
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = a11yLabel },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    WeeklyReport.weekdayLabel(day.date),
                    style = suite(if (isToday) FontWeight.ExtraBold else FontWeight.Bold, 13),
                    color = if (isToday) world.text else world.text2,
                )
                BoxWithConstraints(
                    Modifier.weight(1f).widthIn(min = 40.dp).height(12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (fraction > 0f) {
                        WeekBar(
                            isToday = isToday,
                            modifier = Modifier.fillMaxHeight().fillMaxWidth(fraction),
                            radius = 4.dp,
                        )
                    }
                }
                Text(
                    "${day.correct}",
                    style = suite(FontWeight.ExtraBold, 13).copy(fontFeatureSettings = "tnum"),
                    color = world.text,
                )
            }
        }
    }
}

/** 4개 요약 타일 — 한 줄(4열) → 2×2 격자 → 1열 세로 스택 중 글자가 잘리지 않는 첫 배치를 고른다 */
@Composable
private fun ResponsiveStatTiles(items: List<Pair<String, String>>) {
    val world = LocalWorld.current
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val maxW = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val padH = 12.dp.roundToPx()
        val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = Constraints.Infinity)

        val valueWidths = subcompose("statVals") {
            items.forEach { (v, _) ->
                Text(v, style = suite(FontWeight.ExtraBold, 20).copy(fontFeatureSettings = "tnum"), color = world.text)
            }
        }.map { it.measure(loose).width }

        val labelWidths = subcompose("statLabels") {
            items.forEach { (_, l) ->
                Text(l, style = suite(FontWeight.Bold, 12), color = world.text2)
            }
        }.map { it.measure(loose).width }

        val maxValueNeed = (valueWidths.maxOrNull() ?: 0) + padH
        val maxLabelNeed = (labelWidths.maxOrNull() ?: 0) + padH
        val fourColWidth = (maxW - gap * 3) / 4
        val twoColWidth = (maxW - gap) / 2

        val cols = when {
            maxValueNeed <= fourColWidth && maxLabelNeed <= fourColWidth * 2 -> 4
            maxValueNeed <= twoColWidth -> 2
            else -> 1
        }

        val content = subcompose("statGrid") {
            when (cols) {
                4 -> Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items.forEach { (v, l) -> StatTile(v, l, Modifier.weight(1f).fillMaxHeight()) }
                }
                2 -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatTile(items[0].first, items[0].second, Modifier.weight(1f).fillMaxHeight())
                        StatTile(items[1].first, items[1].second, Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatTile(items[2].first, items[2].second, Modifier.weight(1f).fillMaxHeight())
                        StatTile(items[3].first, items[3].second, Modifier.weight(1f).fillMaxHeight())
                    }
                }
                else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { (v, l) -> StatTile(v, l, Modifier.fillMaxWidth()) }
                }
            }
        }.map { it.measure(Constraints.fixedWidth(maxW)) }

        val h = content.sumOf { it.height }
        layout(maxW, h) {
            var y = 0
            content.forEach { it.place(0, y); y += it.height }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    val world = LocalWorld.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(world.paper2)
            .border(2.dp, world.line, shape)
            .padding(vertical = 12.dp, horizontal = 6.dp)
            .clearAndSetSemantics { contentDescription = "$label $value" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            value,
            style = suite(FontWeight.ExtraBold, 20).copy(fontFeatureSettings = "tnum"),
            color = world.text,
            textAlign = TextAlign.Center,
        )
        Text(
            label,
            style = suite(FontWeight.Bold, 12),
            color = world.text2,
            textAlign = TextAlign.Center,
        )
    }
}

// MARK: 최근 정확도 추이 (프로필 화면에서 옮겨 옴)

@Composable
private fun AccuracyTrendCard(recentAccuracy: List<Int>) {
    val world = LocalWorld.current
    // 눈금 글(100·50·0)이 큰 글꼴에서 겹치지 않게 글 크기를 따라 그래프 높이를 늘린다(iOS @ScaledMetric 대응)
    val chartHeight = with(LocalDensity.current) { 64.sp.toDp() }.coerceAtLeast(64.dp)
    val trendLabel = stringResource(R.string.recent_accuracy_2, recentAccuracy.joinToString(", ") { "$it%" })

    Column(
        Modifier.fillMaxWidth().worldCard().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            CardTitle(
                title = stringResource(R.string.recent_accuracy),
                detail = pluralStringResource(
                    R.plurals.last_rounds_dashed_line_50,
                    recentAccuracy.size,
                    recentAccuracy.size,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${recentAccuracy.last()}%",
                style = suite(FontWeight.ExtraBold, 24).copy(fontFeatureSettings = "tnum"),
                color = world.text,
            )
        }
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = trendLabel },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.widthIn(min = 24.dp).height(chartHeight),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                listOf("100", "50", "0").forEach { tick ->
                    Text(
                        tick,
                        style = suite(FontWeight.Bold, 9).copy(fontFeatureSettings = "tnum"),
                        color = world.text2,
                    )
                }
            }
            Sparkline(
                data = recentAccuracy,
                modifier = Modifier.weight(1f).height(chartHeight),
                lowerBound = 0f,
                upperBound = 100f,
                baseline = 50f,
                markLast = true,
            )
        }
    }
}
