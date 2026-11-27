package site.smap.gugudan.features.games.wardrobe

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.features.games.shared.GameArt

// 옷 입은 구구 — 구구 그림 위에 쓰고 있는 장신구를 얹는다. 옷장 미리 보기·보물 탭 나 판·홈 마당이 같이 쓴다
// (계획서 redesign-v1 5-1, iOS DressedGugu.swift 대응).
// 장신구 자리는 GameArt.accessoryPlacement(게임 속 구구·고도계와 같은 계산). 모자는 그림 위로 삐져나올 수 있어 잘라 내지 않는다.

@Composable
fun DressedGugu(
    pose: GameArt.GuguPose,
    wearing: Accessory?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(pose.res),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
        if (wearing != null) {
            val place = GameArt.accessoryPlacement(wearing, pose)
            Image(
                painter = painterResource(GameArt.res(wearing)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset(x = size * place.center.x, y = -size * place.center.y)
                    .size(width = size * place.size.width, height = size * place.size.height),
            )
        }
    }
}
