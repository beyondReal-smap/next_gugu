package site.smap.gugudan.core.games

import kotlin.math.max

// 구구 꾸미기(옷장): 모은 별로 사는 머리 장신구 (Unity 시험판 Core/Wardrobe.cs 이식, iOS Wardrobe.swift 와 1:1)
// 옷장 화면에서 사고 하나를 골라 쓰면 A 게임 속 구구가 쓰고 나온다.
// 값은 A 한 판 별 20~40개 기준 — 첫 장신구는 한 판, 왕관은 열 판 남짓. 아이 관찰 전 초안이다.
// 표시 이름은 UI 층에서 현지화한다(Core 에는 문자열을 두지 않음).

/** 옷장 분류 탭 — 전체 / 귀요미 / 모험 / 스페셜 / 가방 / 망토·날개 */
enum class WardrobeCategory {
    ALL, CUTE, ADVENTURE, SPECIAL, BAG, CAPE_WING;

    /** 머리 장신구만 (기존 API 호환) */
    val items: List<Accessory>
        get() {
            val filtered = when (this) {
                ALL -> Accessory.entries
                CUTE, ADVENTURE, SPECIAL -> Accessory.entries.filter { it.category == this }
                BAG, CAPE_WING -> emptyList()
            }
            return filtered.sortedWith(compareBy<Accessory> { it.price }.thenBy { it.ordinal })
        }

    /** 머리 + 가방·날개 통합 목록 (가격순) */
    val allItems: List<WardrobeItem>
        get() {
            val head = items.map { WardrobeItem.Head(it) }
            val body = when (this) {
                ALL -> BodyAccessory.entries.map { WardrobeItem.Body(it) }
                BAG -> BodyAccessory.entries.filter { it.category == BAG }.map { WardrobeItem.Body(it) }
                CAPE_WING -> BodyAccessory.entries.filter { it.category == CAPE_WING }.map { WardrobeItem.Body(it) }
                CUTE, ADVENTURE, SPECIAL -> emptyList()
            }
            return (head + body).sortedWith(compareBy<WardrobeItem> { it.price }.thenBy { it.sortOrder })
        }
}

/** 몸·등 장신구(가방·망토·날개) — 머리 장신구(Accessory)와 별도 슬롯으로 동시 착용. 순서는 저장 비트 위치(0~9) */
enum class BodyAccessory(val price: Int, val category: WardrobeCategory, val layer: Layer) {
    STAR_BAG(35, WardrobeCategory.BAG, Layer.FRONT),
    STRAWBERRY_BAG(55, WardrobeCategory.BAG, Layer.FRONT),
    BEAR_BAG(75, WardrobeCategory.BAG, Layer.FRONT),
    CLOUD_BAG(95, WardrobeCategory.BAG, Layer.FRONT),
    SCHOOL_BAG(110, WardrobeCategory.BAG, Layer.BEHIND),
    EXPLORER_PACK(140, WardrobeCategory.BAG, Layer.BEHIND),
    STAR_CAPE(170, WardrobeCategory.CAPE_WING, Layer.BEHIND),
    ANGEL_WINGS(220, WardrobeCategory.CAPE_WING, Layer.BEHIND),
    BUTTERFLY_WINGS(280, WardrobeCategory.CAPE_WING, Layer.BEHIND),
    DRAGON_WINGS(360, WardrobeCategory.CAPE_WING, Layer.BEHIND);

    enum class Layer { BEHIND, FRONT }

    val bit: Int get() = 1 shl ordinal
}

/** 옷장 통합 아이템(머리 또는 가방·날개) — 두 슬롯을 한 그리드에서 고르고 동시 코디 */
sealed class WardrobeItem {
    data class Head(val item: Accessory) : WardrobeItem()
    data class Body(val item: BodyAccessory) : WardrobeItem()

    val sortOrder: Int get() = when (this) {
        is Head -> item.ordinal
        is Body -> 100 + item.ordinal
    }

    val price: Int get() = when (this) {
        is Head -> item.price
        is Body -> item.price
    }

    val colorIndex: Int get() = when (this) {
        is Head -> item.ordinal
        is Body -> item.ordinal + 3
    }
}

/** 장신구 — 기존 0~5 순서는 저장 비트 위치라 바꾸지 말 것. 신규 장신구는 6~23 으로 이어 붙인다. price = 값(별) */
enum class Accessory(val price: Int, val category: WardrobeCategory) {
    // 기존 6종 (0~5)
    RIBBON(15, WardrobeCategory.CUTE),
    FLOWER_CROWN(30, WardrobeCategory.CUTE),
    PARTY_HAT(50, WardrobeCategory.CUTE),
    PIRATE_HAT(80, WardrobeCategory.ADVENTURE),
    WIZARD_HAT(120, WardrobeCategory.SPECIAL),
    CROWN(200, WardrobeCategory.SPECIAL),
    // 귀요미 6종 (6~11)
    SPROUT(20, WardrobeCategory.CUTE),
    CAP(25, WardrobeCategory.CUTE),
    BERET(40, WardrobeCategory.CUTE),
    BEANIE(45, WardrobeCategory.CUTE),
    BUNNY_EARS(60, WardrobeCategory.CUTE),
    CAT_EARS(65, WardrobeCategory.CUTE),
    // 모험 6종 (12~17)
    CHEF_HAT(90, WardrobeCategory.ADVENTURE),
    EXPLORER_HAT(100, WardrobeCategory.ADVENTURE),
    SAILOR_HAT(110, WardrobeCategory.ADVENTURE),
    GRADUATION_CAP(140, WardrobeCategory.ADVENTURE),
    KNIGHT_HELMET(160, WardrobeCategory.ADVENTURE),
    ASTRONAUT_HELMET(180, WardrobeCategory.ADVENTURE),
    // 스페셜 6종 (18~23)
    HALO(150, WardrobeCategory.SPECIAL),
    WITCH_HAT(170, WardrobeCategory.SPECIAL),
    DINO_HOOD(220, WardrobeCategory.SPECIAL),
    UNICORN_HORN(250, WardrobeCategory.SPECIAL),
    STAR_TIARA(300, WardrobeCategory.SPECIAL),
    RAINBOW_CROWN(400, WardrobeCategory.SPECIAL);

    /** 가진 목록 비트 */
    val bit: Int get() = 1 shl ordinal
}

/** 사기가 막힌 이유 — 화면이 먼저 막아야 하는 상황(연타 등)이라 조용히 넘기지 않고 던진다 */
sealed class WardrobeError(message: String) : Exception(message) {
    data class AlreadyOwned(val item: Accessory) : WardrobeError("이미 가진 장신구: $item")  // i18n:skip
    data class NotEnoughStars(val item: Accessory, val lack: Int) : WardrobeError("별 $lack 개 모자람: $item")  // i18n:skip
    data class BodyAlreadyOwned(val item: BodyAccessory) : WardrobeError("이미 가진 가방·소품: $item")  // i18n:skip
    data class BodyNotEnoughStars(val item: BodyAccessory, val lack: Int) : WardrobeError("별 $lack 개 모자람: $item")  // i18n:skip
}

/** buy 결과 (Swift 는 튜플) — 새 잔고와 가진 목록 */
data class WardrobePurchase(val balance: Int, val ownedMask: Int)

/** 보물 탭 옷장 칸 모습 — 쓰는 중 → 가짐 → 살 수 있음 → 별 모자람 (iOS WardrobeSlot 대응) */
enum class WardrobeSlot {
    WEARING,
    OWNED,
    AFFORDABLE,
    TOO_PRICEY,
}

object Wardrobe {
    val COUNT = Accessory.entries.size
    val BODY_COUNT = BodyAccessory.entries.size
    val TOTAL_COUNT = COUNT + BODY_COUNT

    fun owns(item: Accessory, ownedMask: Int): Boolean = (ownedMask and item.bit) != 0
    fun owns(item: BodyAccessory, ownedBodyMask: Int): Boolean = (ownedBodyMask and item.bit) != 0

    /** 보물 탭 옷장 칸 상태: 쓰는 중이면 WEARING, 가졌으면 OWNED, 못 가졌으면 잔고로 살 수 있는지 판정 */
    fun slot(item: Accessory, ownedMask: Int, equipped: Accessory?, balance: Int): WardrobeSlot {
        if (equipped == item) return WardrobeSlot.WEARING
        if (owns(item, ownedMask)) return WardrobeSlot.OWNED
        return if (shortfall(item, balance) == 0) WardrobeSlot.AFFORDABLE else WardrobeSlot.TOO_PRICEY
    }

    fun slot(item: BodyAccessory, ownedBodyMask: Int, equippedBody: BodyAccessory?, balance: Int): WardrobeSlot {
        if (equippedBody == item) return WardrobeSlot.WEARING
        if (owns(item, ownedBodyMask)) return WardrobeSlot.OWNED
        return if (shortfall(item, balance) == 0) WardrobeSlot.AFFORDABLE else WardrobeSlot.TOO_PRICEY
    }

    /** 사려면 별이 몇 개 더 필요한지(0 = 살 수 있음) */
    fun shortfall(item: Accessory, balance: Int): Int {
        require(balance >= 0) { "잔고는 0 이상이어야 함: $balance" }
        return max(0, item.price - balance)
    }

    fun shortfall(item: BodyAccessory, balance: Int): Int {
        require(balance >= 0) { "잔고는 0 이상이어야 함: $balance" }
        return max(0, item.price - balance)
    }

    /** 보물 탭 옷장 카드 미리보기 6칸 — 쓰는 중 우선 → 살 수 있는 것 → 가진 것 → 다음 목표(값 순) */
    fun showcase(ownedMask: Int, equipped: Accessory?, balance: Int, limit: Int = 6): List<Accessory> {
        val sorted = WardrobeCategory.ALL.items
        val picked = ArrayList<Accessory>(limit)
        fun add(item: Accessory) {
            if (picked.size < limit && item !in picked) picked.add(item)
        }
        if (equipped != null) add(equipped)
        for (item in sorted) if (!owns(item, ownedMask) && shortfall(item, balance) == 0) add(item)
        for (item in sorted) if (owns(item, ownedMask)) add(item)
        for (item in sorted) add(item)
        return picked
    }

    /** 보물 탭 통합 미리보기 6칸(머리 + 가방·날개) */
    fun showcaseAll(
        ownedMask: Int,
        equipped: Accessory?,
        ownedBodyMask: Int,
        equippedBody: BodyAccessory?,
        balance: Int,
        limit: Int = 6,
    ): List<WardrobeItem> {
        val sorted = WardrobeCategory.ALL.allItems
        val picked = ArrayList<WardrobeItem>(limit)
        fun add(item: WardrobeItem) {
            if (picked.size < limit && item !in picked) picked.add(item)
        }
        fun isOwned(item: WardrobeItem): Boolean = when (item) {
            is WardrobeItem.Head -> owns(item.item, ownedMask)
            is WardrobeItem.Body -> owns(item.item, ownedBodyMask)
        }
        fun canAfford(item: WardrobeItem): Boolean = when (item) {
            is WardrobeItem.Head -> shortfall(item.item, balance) == 0
            is WardrobeItem.Body -> shortfall(item.item, balance) == 0
        }
        if (equipped != null) add(WardrobeItem.Head(equipped))
        if (equippedBody != null) add(WardrobeItem.Body(equippedBody))
        for (item in sorted) if (!isOwned(item) && canAfford(item)) add(item)
        for (item in sorted) if (isOwned(item)) add(item)
        for (item in sorted) add(item)
        return picked
    }

    /** 사기: 새 잔고와 가진 목록. 이미 가졌거나 별이 모자라면 WardrobeError */
    fun buy(item: Accessory, balance: Int, ownedMask: Int): WardrobePurchase {
        if (owns(item, ownedMask)) throw WardrobeError.AlreadyOwned(item)
        val lack = shortfall(item, balance)
        if (lack > 0) throw WardrobeError.NotEnoughStars(item, lack)
        return WardrobePurchase(balance - item.price, ownedMask or item.bit)
    }

    fun buy(item: BodyAccessory, balance: Int, ownedBodyMask: Int): WardrobePurchase {
        if (owns(item, ownedBodyMask)) throw WardrobeError.BodyAlreadyOwned(item)
        val lack = shortfall(item, balance)
        if (lack > 0) throw WardrobeError.BodyNotEnoughStars(item, lack)
        return WardrobePurchase(balance - item.price, ownedBodyMask or item.bit)
    }
}
