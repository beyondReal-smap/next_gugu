package site.smap.gugudan.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import site.smap.gugudan.R
import site.smap.gugudan.core.Achievements
import site.smap.gugudan.core.Level
import kotlin.random.Random

// 피드백 오버레이 — Confetti / LevelUpOverlay / AchievementToast (iOS Feedback.swift 이식)

// 업적 아이콘 키 → Material 아이콘
fun achievementIcon(key: String): ImageVector = when (key) {
    "Check" -> Icons.Filled.Check
    "Target" -> Icons.Filled.TrackChanges
    "Award" -> Icons.Filled.EmojiEvents
    "Zap" -> Icons.Filled.Bolt
    "Flame" -> Icons.Filled.LocalFireDepartment
    "CalendarCheck", "CalendarHeart" -> Icons.Filled.Event
    "Crown" -> Icons.Filled.EmojiEvents
    "Star" -> Icons.Filled.Star
    "GraduationCap" -> Icons.Filled.School
    "Sparkles" -> Icons.Filled.AutoAwesome
    "Trophy" -> Icons.Filled.EmojiEvents
    "TrendingUp" -> Icons.Filled.TrendingUp
    "Rocket" -> Icons.Filled.RocketLaunch
    "Timer" -> Icons.Filled.Timer
    "HeartPulse" -> Icons.Filled.Favorite
    "Compass" -> Icons.Filled.Explore
    else -> Icons.Filled.Star
}

/**
 * 동그란 배지 메달 — 받은 것은 sun 원 + 업적 기호 + 4dp 아래 그림자, 못 받은 것은 점선 원 + 회색 기호
 * (iOS BadgeMedal 대응). 기호는 그림이라 글꼴 크기를 따라 커지지 않는다. 보물 탭·배지 목록·업적 상세·업적 알림이 같이 쓴다.
 */
@Composable
fun BadgeMedal(
    icon: String,
    earned: Boolean,
    diameter: Dp,
    modifier: Modifier = Modifier,
) {
    val world = LocalWorld.current
    val lineColor = world.line
    val sunColor = world.sun
    val paper2 = world.paper2

    Box(
        modifier
            .size(diameter)
            .drawBehind {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                if (earned) {
                    val stroke = 3.dp.toPx()
                    drawCircle(color = lineColor, radius = radius, center = Offset(center.x, center.y + 4.dp.toPx()))
                    drawCircle(color = sunColor, radius = radius, center = center)
                    drawCircle(
                        color = lineColor,
                        radius = radius - stroke / 2f,
                        center = center,
                        style = Stroke(width = stroke),
                    )
                } else {
                    val stroke = 2.5.dp.toPx()
                    drawCircle(color = paper2, radius = radius, center = center)
                    drawCircle(
                        color = lineColor.copy(alpha = 0.7f),
                        radius = radius - stroke / 2f,
                        center = center,
                        style = Stroke(
                            width = stroke,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                        ),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            achievementIcon(icon),
            contentDescription = null,
            tint = if (earned) world.ink else world.text3,
            modifier = Modifier.size(diameter * 0.4f),
        )
    }
}

// MARK: Confetti

private data class ConfettiPiece(
    val x: Float, val color: Color, val delay: Float, val rotation: Float, val size: Float)

@Composable
fun ConfettiView(trigger: Int, modifier: Modifier = Modifier) {
    val colors = listOf(GGColors.indigo, GGColors.amber, GGColors.emerald, GGColors.rose, GGColors.sky, GGColors.violet)
    var pieces by remember { mutableStateOf<List<ConfettiPiece>>(emptyList()) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(trigger) {
        if (trigger <= 0) return@LaunchedEffect
        pieces = List(40) {
            ConfettiPiece(
                x = Random.nextFloat(), color = colors.random(),
                delay = Random.nextFloat() * 0.3f,
                rotation = Random.nextFloat() * 360f,
                size = 6f + Random.nextFloat() * 5f)
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(1800))
        pieces = emptyList()
    }

    if (pieces.isNotEmpty()) {
        Canvas(modifier.fillMaxSize()) {
            val h = size.height
            for (p in pieces) {
                val t = ((progress.value - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
                if (t <= 0f) continue
                val y = -40f + (h + 80f) * t
                val alpha = 1f - t
                rotate(p.rotation + t * 360f, pivot = Offset(p.x * size.width, y)) {
                    drawRect(
                        p.color.copy(alpha = alpha),
                        topLeft = Offset(p.x * size.width - p.size / 2, y - p.size),
                        size = Size(p.size.dp.toPx() / 2.5f, p.size.dp.toPx() / 1.6f),
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.rotate(
    degrees: Float, pivot: Offset, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) = drawContext.transform.let { tf ->
    tf.rotate(degrees, pivot); block(); tf.rotate(-degrees, pivot)
}

// MARK: LevelUpOverlay

@Composable
fun LevelUpOverlay(show: Boolean, level: Int, onClose: () -> Unit) {
    if (!show) return
    // 월드 창(잠김 카드·게임 시작 창)과 같은 남색 막 + paper 젤리 판 + 월드 글색 (iOS LevelUpOverlay 대응)
    val world = LocalWorld.current
    LaunchedEffect(Unit) { site.smap.gugudan.services.Haptics.success() }
    Box(
        Modifier.fillMaxSize().background(Color(27, 29, 70).copy(alpha = 0.55f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 5.dp).worldCard(radius = 30.dp)
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.AutoAwesome, null, tint = world.sun, modifier = Modifier.size(44.dp))
            PhraseText(stringResource(R.string.level_up), style = suite(FontWeight.Black, 28), color = world.text, textAlign = TextAlign.Center)
            Text("Lv.$level", style = suite(FontWeight.Black, 48), color = world.text)
            PhraseText(stringResource(Level.titleRes(level)), style = suite(FontWeight.Bold, 15), color = world.text2, textAlign = TextAlign.Center)
        }
    }
}

// MARK: AchievementToast

@Composable
fun AchievementToast(ids: List<String>, modifier: Modifier = Modifier) {
    var visible by remember(ids) { mutableStateOf(ids) }
    // 월드 젤리 판 + 보물 탭과 같은 sun 메달 (U14 — 옛 보라 카드 대신)
    val world = LocalWorld.current

    LaunchedEffect(ids) {
        if (ids.isEmpty()) return@LaunchedEffect
        site.smap.gugudan.services.Haptics.success()
        delay(2800)
        visible = emptyList()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visible.forEach { id ->
            // 정의된 업적만 — 옛 저장본에 남은 어드벤처 업적 id(adv_*)는 null(알림을 띄우지 않는다)
            Achievements.get(id)?.let { def ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 5.dp).worldCard(radius = 20.dp).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BadgeMedal(icon = def.icon, earned = true, diameter = 40.dp)
                    Column {
                        Text(stringResource(R.string.you_got_a_badge), style = suite(FontWeight.Bold, 11), color = world.text2)
                        Text(stringResource(def.nameRes), style = suite(FontWeight.ExtraBold, 15), color = world.text)
                    }
                }
            }
        }
    }
}
