package site.smap.gugudan.features.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.smap.gugudan.R
import site.smap.gugudan.core.guardian.GuardianEvent
import site.smap.gugudan.designsystem.LocalWorld
import site.smap.gugudan.designsystem.PhraseText
import site.smap.gugudan.designsystem.PressableCard
import site.smap.gugudan.designsystem.WorldArt
import site.smap.gugudan.designsystem.suite
import site.smap.gugudan.store.LocalRouter

// 보호자 열쇠 단추 — 탭 머리 오른쪽 위(계획서 redesign-v1 3-0, iOS GuardianKeyButton.swift 대응).
// 한 번 누르면 3초 문 카드가 뜬다(GuardianEvent.TapKey).
// 열쇠 그림 + "보호자", paper2 알약, 최소 높이 44dp. 글이 길면(큰 글꼴·긴 언어) 줄을 바꿔 감싼다.

@Composable
fun GuardianKeyButton(
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
) {
    val router = LocalRouter.current
    val world = LocalWorld.current
    val label = stringResource(R.string.grown_ups)

    PressableCard(
        modifier = modifier
            .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
            .semantics { role = Role.Button },
        onClickLabel = stringResource(R.string.opens_the_grown_ups_door),
        onClick = { router.send(GuardianEvent.TapKey) },
    ) {
        Row(
            Modifier
                .heightIn(min = 44.dp)
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .clip(CircleShape)
                .background(world.paper2)
                .border(2.dp, world.text3, CircleShape)
                .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                .clearAndSetSemantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = WorldArt.image("icon_key"),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(24.dp),
            )
            PhraseText(
                label,
                style = suite(FontWeight.Black, 15),
                color = world.text,
                textAlign = TextAlign.Start,
            )
        }
    }
}
