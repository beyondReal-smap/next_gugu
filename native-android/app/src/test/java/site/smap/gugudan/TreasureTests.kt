package site.smap.gugudan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import site.smap.gugudan.core.Achievements
import site.smap.gugudan.core.games.Accessory
import site.smap.gugudan.core.games.Wardrobe
import site.smap.gugudan.core.games.WardrobeSlot
import site.smap.gugudan.features.treasure.chunkRows

/** 보물 탭(재디자인 V1 U5) — 옷장 칸 모습, 배지 판 메달 순서, 줄 묶기 (iOS TreasureTests.swift 대응) */
class TreasureTests {

    /** 쓰는 중이 가장 먼저, 그다음 가짐 / 값이 잔고 이하면 살 수 있음 / 모자라면 못 삼(값과 잔고가 같으면 살 수 있음) */
    @Test
    fun wardrobeSlotLook() {
        val owned = Accessory.RIBBON.bit or Accessory.PARTY_HAT.bit
        fun look(item: Accessory, balance: Int = 80): WardrobeSlot =
            Wardrobe.slot(item, ownedMask = owned, equipped = Accessory.PARTY_HAT, balance = balance)

        assertEquals(WardrobeSlot.WEARING, look(Accessory.PARTY_HAT))
        assertEquals(WardrobeSlot.OWNED, look(Accessory.RIBBON))
        assertEquals(WardrobeSlot.AFFORDABLE, look(Accessory.FLOWER_CROWN))      // 30 <= 80
        assertEquals(WardrobeSlot.AFFORDABLE, look(Accessory.PIRATE_HAT))        // 80 == 80
        assertEquals(WardrobeSlot.TOO_PRICEY, look(Accessory.WIZARD_HAT))        // 120 > 80
        assertEquals(WardrobeSlot.TOO_PRICEY, look(Accessory.PIRATE_HAT, balance = 79))
        assertEquals(
            WardrobeSlot.TOO_PRICEY,
            Wardrobe.slot(Accessory.CROWN, ownedMask = 0, equipped = null, balance = 0),
        )
    }

    /** 받은 배지가 먼저(정의 순서), 모자라면 못 받은 배지로 채운다(정의 순서). 배지가 없으면 앞 5개가 모두 못 받은 것 */
    @Test
    fun badgeShowcaseOrder() {
        val all = Achievements.all.map { it.id }
        val earned = setOf(all[9], all[2])
        assertEquals(
            listOf(all[2], all[9], all[0], all[1], all[3]),
            Achievements.showcase(unlocked = earned, limit = 5).map { it.id },
        )

        assertEquals(all.take(5), Achievements.showcase(unlocked = emptySet(), limit = 5).map { it.id })
        val everything = all.toSet()
        assertEquals(all.take(5), Achievements.showcase(unlocked = everything, limit = 5).map { it.id })
        assertEquals(all.size, Achievements.showcase(unlocked = earned, limit = 40).size)
        assertEquals(emptyList<String>(), Achievements.showcase(unlocked = earned, limit = 0).map { it.id })
        assertThrows(IllegalArgumentException::class.java) {
            Achievements.showcase(unlocked = earned, limit = -1)
        }
    }

    /** 한 줄 칸 수로 나누기 — 경계값과 잘못된 칸 수 */
    @Test
    fun treasureChunkRows() {
        val six = listOf(1, 2, 3, 4, 5, 6)
        assertEquals(listOf(six), chunkRows(six, 6))
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5, 6)), chunkRows(six, 3))
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5, 6)), chunkRows(six, 2))
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5)), chunkRows(listOf(1, 2, 3, 4, 5), 3))
        assertEquals(emptyList<List<Int>>(), chunkRows(emptyList<Int>(), 3))
        assertThrows(IllegalArgumentException::class.java) {
            chunkRows(six, 0)
        }
    }
}
