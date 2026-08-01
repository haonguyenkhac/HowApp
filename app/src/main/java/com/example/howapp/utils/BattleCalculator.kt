package com.example.howapp.utils

import com.example.howapp.data.map.MonsterDefinition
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

    data class SkillResult(
        val damageToMonster: Float = 0f,
        val healToSelf: Float = 0f,
        val setsDefenseBuff: Boolean = false,
        val crit: Boolean = false
    )

    fun resolveSkill(skill: BattleSkill, stats: PlayerBattleStats): SkillResult = when (skill) {
        BattleSkill.TRAM_TIEN_KIEM ->
            SkillResult(damageToMonster = 10f + stats.str * 1.2f + stats.level * 0.5f)

        BattleSkill.CUU_THIEN_LOI_DINH ->
            SkillResult(damageToMonster = 20f + stats.int * 1.5f + stats.wil * 0.8f)

        BattleSkill.HO_THE_TU_KHI ->
            SkillResult(healToSelf = 15f + stats.con + stats.wil * 0.5f, setsDefenseBuff = true)

        BattleSkill.TRAM_SAT_THAN_THONG -> {
            val critChance = ((stats.luk + stats.per) / 200f).coerceIn(0f, 0.9f)
            val crit = Random.nextFloat() < critChance
            val base = 35f + stats.str * 0.8f + stats.per * 1.0f
            SkillResult(damageToMonster = if (crit) base * 2f else base, crit = crit)
        }
    }

    fun monsterCounterDamage(monster: MonsterDefinition, stats: PlayerBattleStats, defenseBuffActive: Boolean): Float {
        val raw = monsterAtk(monster) * (0.8f + Random.nextFloat() * 0.4f)
        val mitigated = raw * (1f - (stats.res / 300f).coerceIn(0f, 0.6f))
        return if (defenseBuffActive) mitigated * 0.5f else mitigated
    }

    data class VictoryReward(val exp: Float, val linhThach: Int, val yeuDanWon: Boolean)

    fun victoryReward(monster: MonsterDefinition, stats: PlayerBattleStats): VictoryReward {
        val exp = 20f * monster.battleTier * (1f + stats.level * 0.05f)
        val linhThach = 5 * monster.battleTier
        val yeuDan = Random.nextFloat() < 0.25f
        return VictoryReward(exp, linhThach, yeuDan)
    }
}
