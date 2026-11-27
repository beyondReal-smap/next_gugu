package site.smap.gugudan.features.treasure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.AchievementDef
import site.smap.gugudan.core.Achievements
import site.smap.gugudan.designsystem.BadgeMedal
import site.smap.gugudan.designsystem.GaugeBar
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.WorldChip
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.store.LocalGame

// 업적 상세 — 무엇을 하면 얻는지, 지금 어디까지 왔는지 보여 준다 (계획서 redesign-v1 3-5, iOS AchievementDetailSheet.swift 대응).
// 잠긴 업적도 목표가 보여야 아이가 다음 목표로 삼을 수 있다.
// 보물 탭 메달·배지 목록에서 연다. 시트 높이는 내용 높이를 따르고, 큰 글꼴에서 화면보다 크면 안에서 스크롤한다.
// 월드 모양(U14): 섬 시트와 같은 paper 바탕, 보물 탭과 같은 메달(BadgeMedal), 진행 막대는 track + ok.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementDetailSheet(
    def: AchievementDef,
    onDismiss: () -> Unit,
) {
    val world = LocalWorld.current
    val game = LocalGame.current
    val unlocked = def.id in game.state.unlockedAchievements
    val progress = Achievements.progress(def, game.state)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = world.paper,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 28.dp)
                .padding(top = 8.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            BadgeMedal(icon = def.icon, earned = unlocked, diameter = 72.dp)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(def.nameRes),
                    style = suite(FontWeight.ExtraBold, 22),
                    color = world.text,
                    textAlign = TextAlign.Center,
                )
                PhraseText(
                    stringResource(def.descriptionRes),
                    style = suite(FontWeight.Medium, 15),
                    color = world.text2,
                    textAlign = TextAlign.Center,
                )
            }
            if (unlocked) {
                WorldChip(stringResource(R.string.unlocked)) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = world.ok, modifier = Modifier.size(18.dp))
                }
            } else {
                val progressLabel = stringResource(R.string.progress_of, progress.target, progress.current)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clearAndSetSemantics { contentDescription = progressLabel },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GaugeBar(progress.fraction, height = 12.dp)
                    Text(
                        "${progress.current} / ${progress.target}",
                        style = suite(FontWeight.Bold, 14).copy(fontFeatureSettings = "tnum"),
                        color = world.text2,
                    )
                }
            }
        }
    }
}
