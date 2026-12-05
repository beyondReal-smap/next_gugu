package site.smap.gugudan.features.games

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import site.smap.gugudan.R
import site.smap.gugudan.core.games.MonsterKind
import site.smap.gugudan.features.games.monster.MonsterArt
import site.smap.gugudan.features.games.shared.GameArt
import site.smap.gugudan.store.Minigame

// 게임(구구 계단·구구 몬스터)의 이름·소개·썸네일 (iOS GameStyle.swift 대응) — 홈 게임 문과 지도 섬 시트·보물 탭이
// 같은 순서(Minigame 선언 순)·정의를 쓴다. (2.9.0 에서 놀이 4종 정의를 이 두 게임으로 바꾸고 features/home/Minigames.kt 에서 옮겼다)

object Minigames {
    @StringRes
    fun nameRes(game: Minigame): Int = when (game) {
        Minigame.STAIRS -> R.string.stairs_title
        Minigame.MONSTER -> R.string.monster_title
        Minigame.BINGO -> R.string.bingo_title
        Minigame.TRAIN -> R.string.train_title
    }

    /** 카드 한 줄 소개 */
    @StringRes
    fun descRes(game: Minigame): Int = when (game) {
        Minigame.STAIRS -> R.string.stairs_card_desc
        Minigame.MONSTER -> R.string.monster_card_desc
        Minigame.BINGO -> R.string.bingo_card_desc
        Minigame.TRAIN -> R.string.train_card_desc
    }

    /** 카드 썸네일 — 게임 그림. 계단은 점프하는 구구, 몬스터는 초록 몬스터, 빙고는 빙고 아이콘, 기차는 기차 아이콘 */
    @DrawableRes
    fun thumbnail(game: Minigame): Int = when (game) {
        Minigame.STAIRS -> GameArt.GuguPose.JUMP.res
        Minigame.MONSTER -> MonsterArt.res(MonsterKind.GREEN)
        Minigame.BINGO -> R.drawable.game_icon_bingo
        Minigame.TRAIN -> R.drawable.game_icon_train
    }
}
