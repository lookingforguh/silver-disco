package com.anime.td

import android.graphics.Color
import kotlin.random.Random

enum class Rarity(val title: String, val mult: Double, val color: Int) {
    EPIC("Épico", 1.5, Color.parseColor("#9B59B6")),
    LEGENDARY("Lendário", 2.5, Color.parseColor("#F1C40F")),
    MYTHIC("Mítico", 4.5, Color.parseColor("#E74C3C")),
    LIMITED_NY("Limitado 2027", 7.5, Color.parseColor("#00FFFF"))
}

enum class Trait(
    val title: String,
    val dmgMult: Double,
    val spaMult: Double,
    val rangeMult: Double,
    val chance: Double
) {
    NONE("Sem Traço", 1.0, 1.0, 1.0, 45.0),
    STRONG("Força I", 1.25, 1.0, 1.0, 25.0),
    SWIFT("Relâmpago", 1.0, 0.78, 1.0, 18.0),
    SNIPER("Olho de Águia", 1.15, 1.0, 1.35, 8.0),
    OVERLORD("Soberano", 1.65, 0.75, 1.20, 3.0),
    NEW_YEAR_2027("Bênção 2027", 2.10, 0.68, 1.25, 1.0)
}

data class AnimeUnit(
    val id: String,
    var name: String,
    val rarity: Rarity,
    val baseDmg: Double,
    val baseSpa: Double,
    val baseRange: Float,
    var level: Int = 1,
    var evoStage: Int = 0, // 0 = Base, 1 = Super, 2 = Ultra
    var trait: Trait = Trait.NONE,
    val isEvent: Boolean = false
) {
    val damage: Double
        get() = baseDmg * rarity.mult * (1.0 + (level - 1) * 0.12) * (1.0 + evoStage * 0.80) * trait.dmgMult

    val spa: Double
        get() = (baseSpa * trait.spaMult).coerceAtLeast(0.18)

    val range: Float
        get() = (baseRange * trait.rangeMult).toFloat()

    val power: Int
        get() = (((damage / spa) * 15) + (range * 1.5) + (evoStage * 1000)).toInt()

    fun getEvoCost(): Pair<Int, Int> { // Ouro, Fragmentos
        return Pair((evoStage + 1) * 500, (evoStage + 1) * 5)
    }

    fun evolve(player: PlayerData): Boolean {
        if (evoStage >= 2) return false
        val (goldCost, shardCost) = getEvoCost()
        if (player.gold < goldCost || player.evoShards < shardCost) return false

        player.gold -= goldCost
        player.evoShards -= shardCost
        evoStage++
        name = when (evoStage) {
            1 -> "$name [Super]"
            2 -> "$name [ULTRA]"
            else -> name
        }
        return true
    }

    fun rerollTrait(player: PlayerData): Boolean {
        if (player.traitTokens <= 0) return false
        player.traitTokens--
        val roll = Random.nextDouble(0.0, 100.0)
        var acc = 0.0
        for (t in Trait.values()) {
            acc += t.chance
            if (roll <= acc) {
                trait = t
                return true
            }
        }
        return true
    }
}

data class PlayerData(
    var gold: Int = 1200,
    var gems: Int = 500,
    var fireworkTokens: Int = 450, // Moeda Exclusiva do Evento de Ano Novo
    var evoShards: Int = 10,
    var traitTokens: Int = 5,
    val inventory: MutableList<AnimeUnit> = mutableListOf()
) {
    init {
        inventory.add(AnimeUnit("start_1", "Espadachim", Rarity.EPIC, 50.0, 1.0, 185f))
    }

    fun claimWaveReward(wave: Int, isNewYearEventMap: Boolean) {
        gold += wave * 90
        gems += wave * 12
        if (wave % 2 == 0) evoShards += 2
        if (wave % 3 == 0) traitTokens += 1
        if (isNewYearEventMap) {
            fireworkTokens += wave * 40
        }
    }
}

data class PlacedTower(
    val unit: AnimeUnit,
    val x: Float,
    val y: Float,
    var cooldown: Double = 0.0
)

data class Enemy(
    var x: Float,
    var y: Float,
    var hp: Double,
    val maxHp: Double,
    val speed: Float,
    var pathIndex: Int = 0,
    val isBoss: Boolean = false
)
