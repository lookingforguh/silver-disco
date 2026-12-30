package com.anime.td

import kotlin.random.Random

object EventManager {
    const val SINGLE_COST = 150
    const val MULTI_COST = 700

    private val eventPool = listOf(
        AnimeUnit("ny_1", "Naruto", HeroId.NARUTO, Rarity.EPIC, "Rasenshuriken", 95.0, 0.85, 210f),
        AnimeUnit("ny_2", "Luffy", HeroId.LUFFY, Rarity.LEGENDARY, "Gomu Gomu Gatling", 210.0, 1.05, 240f),
        AnimeUnit("ny_3", "Goku", HeroId.GOKU, Rarity.MYTHIC, "Super Kamehameha", 420.0, 0.95, 285f),
        AnimeUnit("ny_4", "Gojo Satoru [Ano Novo]", HeroId.GOJO_NY, Rarity.LIMITED_NY, "Expansão: Vazio Roxo", 780.0, 0.85, 340f)
    )

    fun summonOne(player: PlayerData, free: Boolean = false): AnimeUnit? {
        if (!free) {
            if (player.fireworkTokens < SINGLE_COST) return null
            player.fireworkTokens -= SINGLE_COST
        }
        val roll = Random.nextDouble(0.0, 100.0)
        val template = when {
            roll <= 5.0 -> eventPool[3]  // 5% Gojo Limitado Ano Novo 2027!
            roll <= 18.0 -> eventPool[2] // 13% Goku Mítico!
            roll <= 45.0 -> eventPool[1] // 27% Luffy Lendário!
            else -> eventPool[0]         // 55% Naruto Épico!
        }
        val copy = template.copy(id = "unit_${System.currentTimeMillis()}_${Random.nextInt(9999)}")
        player.inventory.add(copy)
        return copy
    }

    fun summonFive(player: PlayerData): List<AnimeUnit>? {
        if (player.fireworkTokens < MULTI_COST) return null
        player.fireworkTokens -= MULTI_COST
        return List(5) { summonOne(player, free = true)!! }
    }
}
