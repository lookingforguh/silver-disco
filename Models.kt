package com.animetd.game

import android.content.Context
import android.graphics.Color
import kotlin.random.Random

enum class Rarity(val title: String, val color: Int, val chance: Double) {
    RARE("Raro", Color.parseColor("#3B82F6"), 60.0),
    EPIC("Épico", Color.parseColor("#A855F7"), 28.0),
    LEGENDARY("Lendário", Color.parseColor("#F59E0B"), 10.0),
    MYTHIC("Mítico", Color.parseColor("#EC4899"), 2.0)
}

enum class Trait(val title: String, val desc: String, val dmgMult: Float, val spdMult: Float, val rngMult: Float, val color: Int, val chance: Double) {
    NONE("Nenhum", "Sem bônus", 1.0f, 1.0f, 1.0f, Color.GRAY, 0.0),
    SWIFT("Swift", "+20% Vel. Ataque", 1.0f, 1.20f, 1.0f, Color.CYAN, 40.0),
    RANGE("Range", "+25% Alcance", 1.0f, 1.0f, 1.25f, Color.GREEN, 35.0),
    GODSPEED("Godspeed", "+35% Vel. / +15% Dano", 1.15f, 1.35f, 1.05f, Color.YELLOW, 20.0),
    MONARCH("Monarch", "+100% Dano / +20% Alcance", 2.0f, 1.15f, 1.20f, Color.MAGENTA, 5.0)
}

data class UnitTemplate(
    val id: String,
    val baseName: String,
    val evoName: String,
    val rarity: Rarity,
    val baseDamage: Float,
    val baseRange: Float,
    val baseCooldown: Float,
    val deployCost: Int,
    val isAoE: Boolean,
    val primaryColor: Int,
    val hairColor: Int
)

data class OwnedUnit(
    val uid: String,
    val templateId: String,
    var trait: Trait = Trait.NONE,
    var evolved: Boolean = false
) {
    fun getTemplate(): UnitTemplate = GameDatabase.templates.first { it.id == templateId }
    fun getDisplayName(): String = if (evolved) getTemplate().evoName else getTemplate().baseName
    fun getEvoMultiplier(): Float = if (evolved) 1.5f else 1.0f
}

object GameDatabase {
    val templates = listOf(
        UnitTemplate("swordsman", "Espadachim", "Mestre das Lâminas", Rarity.RARE, 28f, 170f, 0.75f, 100, false, Color.parseColor("#2563EB"), Color.WHITE),
        UnitTemplate("flame_mage", "Mago das Chamas", "Imperador do Fogo", Rarity.EPIC, 45f, 210f, 1.35f, 200, true, Color.parseColor("#EA580C"), Color.parseColor("#FACC15")),
        UnitTemplate("thunder_shinobi", "Shinobi do Trovão", "Deus do Relâmpago", Rarity.LEGENDARY, 85f, 250f, 0.65f, 350, false, Color.parseColor("#EAB308"), Color.parseColor("#FEF08A")),
        UnitTemplate("shadow_monarch", "Monarca das Sombras", "Rei dos Mortos", Rarity.MYTHIC, 190f, 290f, 0.90f, 600, true, Color.parseColor("#9333EA"), Color.parseColor("#1E1B4B"))
    )

    fun rollBanner(): UnitTemplate {
        val roll = Random.nextDouble(100.0)
        val rarity = when {
            roll < Rarity.MYTHIC.chance -> Rarity.MYTHIC
            roll < Rarity.MYTHIC.chance + Rarity.LEGENDARY.chance -> Rarity.LEGENDARY
            roll < Rarity.MYTHIC.chance + Rarity.LEGENDARY.chance + Rarity.EPIC.chance -> Rarity.EPIC
            else -> Rarity.RARE
        }
        return templates.filter { it.rarity == rarity }.random()
    }

    fun rollTrait(): Trait {
        val roll = Random.nextDouble(100.0)
        var acc = 0.0
        for (t in Trait.values().filter { it != Trait.NONE }) {
            acc += t.chance
            if (roll <= acc) return t
        }
        return Trait.SWIFT
    }
}

class PlayerData(context: Context) {
    private val prefs = context.getSharedPreferences("anime_td_save", Context.MODE_PRIVATE)
    var gems: Int = 1500 // Recompensa inicial generosa
    var rerollTokens: Int = 5
    var evoShards: Int = 3
    var codeRedeemed: Boolean = false
    val inventory = mutableListOf<OwnedUnit>()

    init {
        load()
        if (inventory.isEmpty()) {
            // Unidade inicial gratuita
            inventory.add(OwnedUnit("starter_1", "swordsman", Trait.SWIFT, false))
            save()
        }
    }

    fun save() {
        val serialized = inventory.joinToString(";") { "${it.uid},${it.templateId},${it.trait.name},${it.evolved}" }
        prefs.edit()
            .putInt("gems", gems)
            .putInt("tokens", rerollTokens)
            .putInt("shards", evoShards)
            .putBoolean("code_redeemed", codeRedeemed)
            .putString("inventory", serialized)
            .apply()
    }

    private fun load() {
        gems = prefs.getInt("gems", 1500)
        rerollTokens = prefs.getInt("tokens", 5)
        evoShards = prefs.getInt("shards", 3)
        codeRedeemed = prefs.getBoolean("code_redeemed", false)
        val raw = prefs.getString("inventory", "") ?: ""
        inventory.clear()
        if (raw.isNotEmpty()) {
            raw.split(";").forEach { entry ->
                val parts = entry.split(",")
                if (parts.size == 4) {
                    inventory.add(OwnedUnit(parts[0], parts[1], Trait.valueOf(parts[2]), parts[3].toBoolean()))
                }
            }
        }
    }
}
