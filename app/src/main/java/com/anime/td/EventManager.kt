package com.anime.td

import kotlin.random.Random

object EventManager {
    const val SUMMON_COST = 150

    private val newYearUnits = listOf(
        AnimeUnit("ny_1", "Ninja dos Fogos", Rarity.EPIC, 80.0, 0.85, 195f, isEvent = true),
        AnimeUnit("ny_2", "Mago Astral 2027", Rarity.LEGENDARY, 195.0, 1.15, 245f, isEvent = true),
        AnimeUnit("ny_3", "Imperador do Tempo", Rarity.LIMITED_NY, 580.0, 0.95, 310f, isEvent = true)
    )

    fun summonNewYear(player: PlayerData): AnimeUnit? {
        if (player.fireworkTokens < SUMMON_COST) return null
        player.fireworkTokens -= SUMMON_COST

        val roll = Random.nextDouble(0.0, 100.0)
        val picked = when {
            roll <= 3.0 -> newYearUnits[2]  // 3% Limitado 2027
            roll <= 22.0 -> newYearUnits[1] // 19% Lendário
            else -> newYearUnits[0]         // 78% Épico
        }

        val newUnit = picked.copy(id = "ny_${System.currentTimeMillis()}_${Random.nextInt(999)}")
        player.inventory.add(newUnit)
        return newUnit
    }
}
