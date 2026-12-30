package com.anime.td

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.random.Random

enum class Rarity(val title: String, val mult: Double, val color: Int, val bgDark: Int) {
    EPIC("ÉPICO", 1.5, Color.parseColor("#C084FC"), Color.parseColor("#3B0764")),
    LEGENDARY("LENDÁRIO", 2.6, Color.parseColor("#FACC15"), Color.parseColor("#422006")),
    MYTHIC("MÍTICO", 4.8, Color.parseColor("#FB7185"), Color.parseColor("#4C0519")),
    LIMITED_NY("LIMITADO 2027", 8.5, Color.parseColor("#38BDF8"), Color.parseColor("#082F49"))
}

enum class HeroId { TANJIRO, NARUTO, LUFFY, GOKU, GOJO_NY }

enum class Trait(
    val title: String,
    val dmgMult: Double,
    val spaMult: Double,
    val rangeMult: Double,
    val chance: Double,
    val color: Int
) {
    NONE("Sem Traço", 1.0, 1.0, 1.0, 40.0, Color.LTGRAY),
    STRONG("Força I", 1.25, 1.0, 1.0, 25.0, Color.parseColor("#60A5FA")),
    SWIFT("Relâmpago", 1.0, 0.78, 1.0, 18.0, Color.parseColor("#34D399")),
    SNIPER("Olho de Águia", 1.15, 1.0, 1.35, 11.0, Color.parseColor("#FBBF24")),
    MONARCH("Monarca", 1.85, 0.75, 1.20, 4.5, Color.parseColor("#F43F5E")),
    NEW_YEAR_2027("Bênção 2027", 2.30, 0.65, 1.25, 1.5, Color.parseColor("#22D3EE"))
}

data class AnimeUnit(
    val id: String,
    var name: String,
    val heroId: HeroId,
    val rarity: Rarity,
    val skillName: String,
    val baseDmg: Double,
    val baseSpa: Double,
    val baseRange: Float,
    var evoStage: Int = 0, // 0 = Base, 1 = Super/Awakened, 2 = Ultra/Final
    var trait: Trait = Trait.NONE
) {
    val damage: Double
        get() = baseDmg * rarity.mult * (1.0 + evoStage * 0.90) * trait.dmgMult

    val spa: Double
        get() = (baseSpa * trait.spaMult).coerceAtLeast(0.2)

    val range: Float
        get() = (baseRange * trait.rangeMult).toFloat()

    val power: Int
        get() = (((damage / spa) * 16) + (range * 1.5) + (evoStage * 1500)).toInt()

    fun getEvoCost(): Pair<Int, Int> = Pair((evoStage + 1) * 500, (evoStage + 1) * 4)

    fun evolve(player: PlayerData): Boolean {
        if (evoStage >= 2) return false
        val (goldCost, shardCost) = getEvoCost()
        if (player.gold < goldCost || player.evoShards < shardCost) return false
        player.gold -= goldCost
        player.evoShards -= shardCost
        evoStage++
        name = when (heroId) {
            HeroId.GOKU -> if (evoStage == 1) "Goku (SSJ)" else "Goku (Instinto Superior)"
            HeroId.GOJO_NY -> if (evoStage == 1) "Gojo (Seis Olhos)" else "Gojo (Vazio Roxo 2027)"
            HeroId.NARUTO -> if (evoStage == 1) "Naruto (Modo Sábio)" else "Naruto (Kurama)"
            HeroId.LUFFY -> if (evoStage == 1) "Luffy (Gear 4)" else "Luffy (Gear 5)"
            HeroId.TANJIRO -> if (evoStage == 1) "Tanjiro (Hinokami)" else "Tanjiro (Marca)"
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
    var gold: Int = 1600,
    var gems: Int = 800,
    var fireworkTokens: Int = 900, // Moeda Exclusiva Ano Novo (dá pra girar 6x logo de cara!)
    var evoShards: Int = 15,
    var traitTokens: Int = 10,
    var baseHp: Int = 100,
    var codeRedeemed: Boolean = false,
    val inventory: MutableList<AnimeUnit> = mutableListOf()
) {
    init {
        inventory.add(
            AnimeUnit("start_1", "Tanjiro", HeroId.TANJIRO, Rarity.EPIC, "Dança do Deus do Fogo", 60.0, 0.95, 200f)
        )
    }

    fun claimWaveReward(wave: Int) {
        gold += wave * 120
        gems += wave * 15
        evoShards += 2
        if (wave % 2 == 0) traitTokens += 1
        fireworkTokens += wave * 60
    }
}

data class PlacedTower(
    val unit: AnimeUnit,
    val x: Float,
    val y: Float,
    var matchLevel: Int = 1,
    var cooldown: Double = 0.0,
    var skillCooldown: Double = 0.0,
    var attackAnimTimer: Float = 0f,
    var lastTargetX: Float = 0f,
    var lastTargetY: Float = 0f
) {
    val currentDmg: Double get() = unit.damage * (1.0 + (matchLevel - 1) * 0.45)
    val upgradeCost: Int get() = matchLevel * 250
}

data class Enemy(
    var x: Float,
    var y: Float,
    var hp: Double,
    val maxHp: Double,
    val speed: Float,
    var pathIndex: Int = 0,
    val isBoss: Boolean = false
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val color: Int,
    var life: Float = 1.0f
)

data class FloatingText(
    var x: Float,
    var y: Float,
    val text: String,
    val color: Int,
    var life: Float = 1.0f
)

// Gerador de Sprites Pixel Art 16x16 nítidos para cada personagem de Anime!
object PixelArtFactory {
    private val cache = mutableMapOf<String, Bitmap>()

    fun getHeroSprite(heroId: HeroId, evoStage: Int): Bitmap {
        val key = "${heroId.name}_$evoStage"
        cache[key]?.let { return it }

        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val skin = Color.parseColor("#FDBA74")
        val black = Color.parseColor("#0F172A")
        val white = Color.WHITE

        val (hairColor, outfitMain, outfitSec, weaponColor) = when (heroId) {
            HeroId.TANJIRO -> listOf(
                Color.parseColor("#7F1D1D"),
                Color.parseColor("#10B981"),
                black,
                if (evoStage > 0) Color.parseColor("#F97316") else Color.parseColor("#94A3B8")
            )
            HeroId.NARUTO -> listOf(
                Color.parseColor("#FACC15"),
                Color.parseColor("#F97316"),
                black,
                Color.parseColor("#38BDF8") // Rasengan
            )
            HeroId.LUFFY -> listOf(
                if (evoStage == 2) white else black,
                Color.parseColor("#EF4444"),
                Color.parseColor("#2563EB"),
                Color.parseColor("#FDE047") // Chapéu de palha
            )
            HeroId.GOKU -> listOf(
                when (evoStage) {
                    0 -> black
                    1 -> Color.parseColor("#FACC15") // SSJ
                    else -> Color.parseColor("#E2E8F0") // Instinto Superior
                },
                Color.parseColor("#EA580C"),
                Color.parseColor("#1D4ED8"),
                Color.parseColor("#38BDF8") // Kamehameha
            )
            HeroId.GOJO_NY -> listOf(
                white,
                Color.parseColor("#1E1B4B"),
                Color.parseColor("#38BDF8"),
                if (evoStage == 2) Color.parseColor("#C084FC") else Color.parseColor("#22D3EE") // Vazio Roxo / Azul
            )
        }

        // Desenho pixel a pixel (16x16)
        // Cabelo espetado (linhas 1 a 4)
        for (x in 4..11) bmp.setPixel(x, 2, hairColor)
        for (x in 3..12) bmp.setPixel(x, 3, hairColor)
        bmp.setPixel(4, 1, hairColor); bmp.setPixel(8, 1, hairColor); bmp.setPixel(11, 1, hairColor)

        // Chapéu de palha no Luffy
        if (heroId == HeroId.LUFFY) {
            for (x in 2..13) bmp.setPixel(x, 2, weaponColor)
            for (x in 4..11) bmp.setPixel(x, 1, weaponColor)
        }

        // Rosto e Olhos (linhas 4 a 7)
        for (y in 4..7) {
            for (x in 4..11) bmp.setPixel(x, y, skin)
        }
        // Venda nos olhos do Gojo ou olhos anime
        if (heroId == HeroId.GOJO_NY && evoStage == 0) {
            for (x in 4..11) bmp.setPixel(x, 5, black)
        } else {
            val eyeColor = if (heroId == HeroId.GOJO_NY) Color.CYAN else black
            bmp.setPixel(5, 5, eyeColor)
            bmp.setPixel(10, 5, eyeColor)
        }

        // Roupa / Corpo (linhas 8 a 12)
        for (y in 8..12) {
            for (x in 4..11) {
                val col = if (heroId == HeroId.TANJIRO && (x + y) % 2 == 0) outfitSec else outfitMain
                bmp.setPixel(x, y, col)
            }
        }
        // Faixa / Cinto (linha 11)
        for (x in 4..11) bmp.setPixel(x, 11, outfitSec)

        // Pernas e Botas (linhas 13 a 15)
        for (y in 13..15) {
            bmp.setPixel(5, y, outfitSec); bmp.setPixel(6, y, outfitSec)
            bmp.setPixel(9, y, outfitSec); bmp.setPixel(10, y, outfitSec)
        }

        // Arma / Energia na mão direita (colunas 13..15)
        if (heroId == HeroId.TANJIRO) {
            for (y in 4..10) bmp.setPixel(13, y, weaponColor) // Espada Katana
        } else {
            // Esfera de Ki / Rasengan / Vazio Roxo
            bmp.setPixel(13, 8, weaponColor); bmp.setPixel(14, 8, weaponColor)
            bmp.setPixel(13, 9, weaponColor); bmp.setPixel(14, 9, white)
        }

        cache[key] = bmp
        return bmp
    }

    fun getEnemySprite(isBoss: Boolean): Bitmap {
        val key = "enemy_$isBoss"
        cache[key]?.let { return it }

        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val body = if (isBoss) Color.parseColor("#9333EA") else Color.parseColor("#DC2626")
        val horn = Color.parseColor("#FACC15")
        val eye = Color.WHITE

        // Chifres Oni
        bmp.setPixel(4, 1, horn); bmp.setPixel(4, 2, horn)
        bmp.setPixel(11, 1, horn); bmp.setPixel(11, 2, horn)

        // Cabeça e corpo monstruoso
        for (y in 3..13) {
            for (x in 3..12) bmp.setPixel(x, y, body)
        }
        // Olhos brilhantes
        bmp.setPixel(5, 6, eye); bmp.setPixel(6, 6, eye)
        bmp.setPixel(9, 6, eye); bmp.setPixel(10, 6, eye)
        // Boca com presas
        for (x in 5..10) bmp.setPixel(x, 10, Color.BLACK)
        bmp.setPixel(5, 9, horn); bmp.setPixel(10, 9, horn)

        cache[key] = bmp
        return bmp
    }
}
