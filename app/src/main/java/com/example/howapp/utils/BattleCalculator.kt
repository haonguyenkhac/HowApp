package com.example.howapp.utils

import com.example.howapp.data.BuffType
import com.example.howapp.data.QiType
import com.example.howapp.data.map.MonsterDefinition
import com.example.howapp.data.map.Rarity
import com.example.howapp.viewmodel.BattleSkill
import com.example.howapp.viewmodel.PlayerBattleStats
import kotlin.random.Random

/**
 * Pure turn-based combat math, kept separate from MapViewModel so it can be
 * reasoned about (and adjusted for balance) independently of state orchestration.
 */
object BattleCalculator {

    fun battleMaxHp(stats: PlayerBattleStats): Float = 80f + stats.con * 4f + stats.level * 8f
    fun battleMaxMp(stats: PlayerBattleStats): Float = 40f + stats.int * 2f + stats.wil * 2f
    fun monsterMaxHp(monster: MonsterDefinition): Float = 50f * monster.battleTier
    private fun monsterAtk(monster: MonsterDefinition): Float = 8f * monster.battleTier

    /**
     * Mọi thứ ngoài chỉ số thuần ảnh hưởng tới một trận đánh: ngũ hành bản thân,
     * thiên thời đang có và các buff từ sức khỏe/thời tiết.
     */
    data class CombatContext(
        val playerElement: QiType = QiType.EARTH,
        val weatherQi: QiType? = null,
        val buffs: Set<BuffType> = emptySet()
    )

    /** Thiên thời tương hợp với ngũ hành bản thân thì trợ lực, bị khắc thì suy giảm. */
    private fun weatherMultiplier(context: CombatContext): Float {
        val weatherQi = context.weatherQi ?: return 1f
        return when (ElementSystem.relationOf(weatherQi, context.playerElement)) {
            ElementSystem.Relation.SINH -> 1.15f      // Thiên thời sinh ra ngũ hành của ta
            ElementSystem.Relation.KHAC -> 0.90f      // Thiên thời áp chế ta
            ElementSystem.Relation.HON_DON -> 1.10f
            else -> if (weatherQi == context.playerElement) 1.12f else 1f
        }
    }

    /** Buff làm tăng sát thương gây ra. */
    private fun buffOffenseMultiplier(buffs: Set<BuffType>): Float {
        var mult = 1f
        if (BuffType.THIEN_LOI_THI_LUYEN in buffs) mult *= 1.20f // Lôi Kiếp: đánh mạnh hơn
        if (BuffType.CHIEN_Y in buffs) mult *= 1.10f
        if (BuffType.LINH_KHI_DOI_DAO in buffs) mult *= 1.08f
        if (BuffType.TAM_MA in buffs) mult *= 0.88f              // Tâm ma quấy nhiễu, đạo tâm bất ổn
        return mult
    }

    /** Buff làm giảm (hoặc tăng) sát thương phải chịu. */
    private fun buffDefenseMultiplier(buffs: Set<BuffType>): Float {
        var mult = 1f
        if (BuffType.TUYET_LUYEN_THE in buffs) mult *= 0.85f     // Tuyết Luyện: thân thể rắn chắc
        if (BuffType.MEO_VU in buffs) mult *= 0.80f              // Mê Vụ: đối phương khó nhắm trúng
        if (BuffType.LINH_THAN in buffs) mult *= 0.92f
        if (BuffType.THIEN_LOI_THI_LUYEN in buffs) mult *= 1.10f // Đổi lại phải chịu đòn nặng hơn
        if (BuffType.TAM_MA in buffs) mult *= 1.10f
        return mult
    }

    private fun buffCritBonus(buffs: Set<BuffType>): Float {
        var bonus = 0f
        if (BuffType.CUONG_PHONG in buffs) bonus += 0.10f        // Cuồng Phong: thân pháp linh hoạt
        if (BuffType.TAM_NHU in buffs) bonus += 0.05f
        return bonus
    }

    data class SkillResult(
        val damageToMonster: Float = 0f,
        val healToSelf: Float = 0f,
        val setsDefenseBuff: Boolean = false,
        val crit: Boolean = false,
        /** Dòng mô tả ngũ hành để ghi vào battle log, null nếu quan hệ trung tính. */
        val elementNote: String? = null
    )

    fun resolveSkill(
        skill: BattleSkill,
        stats: PlayerBattleStats,
        monster: MonsterDefinition,
        context: CombatContext
    ): SkillResult {
        val raw = when (skill) {
            BattleSkill.TRAM_TIEN_KIEM ->
                SkillResult(damageToMonster = 10f + stats.str * 1.2f + stats.level * 0.5f)

            BattleSkill.CUU_THIEN_LOI_DINH ->
                SkillResult(damageToMonster = 20f + stats.int * 1.5f + stats.wil * 0.8f)

            BattleSkill.HO_THE_TU_KHI ->
                SkillResult(
                    healToSelf = 15f + stats.con + stats.wil * 0.5f,
                    setsDefenseBuff = true
                )

            BattleSkill.TRAM_SAT_THAN_THONG -> {
                val critChance = ((stats.luk + stats.per) / 200f + buffCritBonus(context.buffs))
                    .coerceIn(0f, 0.9f)
                val crit = Random.nextFloat() < critChance
                val base = 35f + stats.str * 0.8f + stats.per * 1.0f
                SkillResult(damageToMonster = if (crit) base * 2f else base, crit = crit)
            }
        }

        // Kỹ năng phòng thủ/hồi phục không chịu ảnh hưởng ngũ hành tấn công.
        if (raw.damageToMonster <= 0f) return raw

        val elementMult = ElementSystem.attackMultiplier(context.playerElement, monster.element)
        val total = raw.damageToMonster *
            elementMult *
            weatherMultiplier(context) *
            buffOffenseMultiplier(context.buffs)

        return raw.copy(
            damageToMonster = total,
            elementNote = ElementSystem.logLine(context.playerElement, monster.element)
        )
    }

    // --- Linh thú tham chiến ---

    private fun rarityPower(rarity: Rarity): Float = when (rarity) {
        Rarity.COMMON -> 1.0f
        Rarity.UNCOMMON -> 1.2f
        Rarity.RARE -> 1.5f
        Rarity.EPIC -> 1.9f
        Rarity.LEGENDARY -> 2.4f
    }

    data class PetStrike(val petName: String, val emoji: String, val damage: Float, val elementNote: String?)

    /**
     * Linh thú đang trang bị đánh kèm mỗi lượt. Sát thương nhỏ hơn kỹ năng của người chơi
     * nhưng cộng dồn theo số pet, nên trang bị nhiều pet mạnh là một hướng build thật sự.
     */
    fun petStrikes(
        pets: List<MonsterDefinition>,
        monster: MonsterDefinition,
        stats: PlayerBattleStats
    ): List<PetStrike> = pets.map { pet ->
        val base = (6f + stats.level * 0.4f + pet.statBonusAmount * 1.5f) * rarityPower(pet.rarity)
        val elementMult = ElementSystem.attackMultiplier(pet.element, monster.element)
        PetStrike(
            petName = pet.displayName,
            emoji = pet.emoji,
            damage = base * elementMult,
            elementNote = if (elementMult > 1.1f) "(khắc chế)" else if (elementMult < 0.9f) "(bị áp chế)" else null
        )
    }

    fun monsterCounterDamage(
        monster: MonsterDefinition,
        stats: PlayerBattleStats,
        defenseBuffActive: Boolean,
        context: CombatContext
    ): Float {
        val raw = monsterAtk(monster) * (0.8f + Random.nextFloat() * 0.4f)
        val elementMult = ElementSystem.attackMultiplier(monster.element, context.playerElement)
        val mitigated = raw * elementMult * (1f - (stats.res / 300f).coerceIn(0f, 0.6f))
        val afterBuffs = mitigated * buffDefenseMultiplier(context.buffs)
        return if (defenseBuffActive) afterBuffs * 0.5f else afterBuffs
    }

    data class VictoryReward(val exp: Float, val linhThach: Int, val yeuDanWon: Boolean)

    fun victoryReward(monster: MonsterDefinition, stats: PlayerBattleStats): VictoryReward {
        val exp = 20f * monster.battleTier * (1f + stats.level * 0.05f)
        val linhThach = 5 * monster.battleTier
        val yeuDan = Random.nextFloat() < 0.25f
        return VictoryReward(exp, linhThach, yeuDan)
    }
}
