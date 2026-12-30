package com.anime.td

import android.graphics.*

object MapRenderer {
    private val paint = Paint()
    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
    }

    fun drawTopBar(
        canvas: Canvas, w: Float, player: PlayerData, wave: Int, currentTab: ScreenTab,
        codeBtn: RectF, battleBtn: RectF, unitsBtn: RectF, bannerBtn: RectF
    ) {
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111827")
        canvas.drawRect(0f, 0f, w, 104f, paint)

        paint.color = Color.parseColor("#F59E0B")
        canvas.drawRect(0f, 100f, w, 104f, paint)

        paint.color = Color.WHITE
        paint.textSize = 24f
        canvas.drawText("WAVE $wave  |  BASE: ${player.baseHp}%", 20f, 40f, paint)

        paint.color = Color.parseColor("#FACC15")
        canvas.drawText("Ouro: ${player.gold}   Gemas: ${player.gems}", 20f, 80f, paint)

        paint.color = Color.parseColor("#38BDF8")
        canvas.drawText("Fogos 2027: ${player.fireworkTokens}   Shards: ${player.evoShards}   Tokens: ${player.traitTokens}", 360f, 80f, paint)

        drawButton(canvas, codeBtn, if (player.codeRedeemed) "CODE OK" else "CODE: 2027", Color.parseColor("#059669"), false)
        drawButton(canvas, battleBtn, "BATALHA", Color.parseColor("#2563EB"), currentTab == ScreenTab.BATTLE)
        drawButton(canvas, unitsBtn, "HERÓIS", Color.parseColor("#2563EB"), currentTab == ScreenTab.UNITS)
        drawButton(canvas, bannerBtn, "BANNER 2027", Color.parseColor("#E11D48"), currentTab == ScreenTab.BANNER)
    }

    fun drawButton(canvas: Canvas, rect: RectF, label: String, color: Int, active: Boolean) {
        paint.style = Paint.Style.FILL
        paint.color = if (active) color else Color.parseColor("#1F2937")
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = if (active) Color.WHITE else color
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = 21f
        canvas.drawText(label, rect.centerX() - paint.measureText(label) / 2f, rect.centerY() + 7f, paint)
    }

    fun drawHero(canvas: Canvas, unit: AnimeUnit, cx: Float, cy: Float, size: Float) {
        if (unit.evoStage > 0) {
            paint.style = Paint.Style.FILL
            paint.color = if (unit.evoStage == 2) Color.CYAN else Color.YELLOW
            paint.alpha = 85
            canvas.drawCircle(cx, cy + size * 0.25f, size * 0.48f, paint)
            paint.alpha = 255
        }
        val bmp = PixelArtFactory.getHeroSprite(unit.heroId, unit.evoStage)
        canvas.drawBitmap(bmp, null, RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f), pixelPaint)
    }

    fun drawBattle(
        canvas: Canvas, w: Float, h: Float, player: PlayerData,
        waypoints: List<PointF>, trees: List<PointF>, towers: List<PlacedTower>,
        enemies: List<Enemy>, texts: List<FloatingText>,
        selectedIdx: Int, selectedTower: PlacedTower?, btnUpg: RectF, btnSkill: RectF
    ) {
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#064E3B")
        canvas.drawRect(0f, 104f, w, h - 120f, paint)

        paint.color = Color.parseColor("#047857")
        for (gx in 0..w.toInt() step 90) {
            for (gy in 120..(h - 140).toInt() step 90) {
                canvas.drawRect(gx.toFloat(), gy.toFloat(), gx + 32f, gy + 16f, paint)
            }
        }

        for (t in trees) {
            paint.color = Color.parseColor("#78350F")
            canvas.drawRect(t.x - 10f, t.y, t.x + 10f, t.y + 45f, paint)
            paint.color = Color.parseColor("#F472B6")
            canvas.drawRect(t.x - 45f, t.y - 45f, t.x + 45f, t.y + 5f, paint)
            paint.color = Color.parseColor("#FBCFE8")
            canvas.drawRect(t.x - 30f, t.y - 55f, t.x + 30f, t.y - 15f, paint)
        }

        val path = Path().apply {
            moveTo(waypoints[0].x, waypoints[0].y)
            for (i in 1 until waypoints.size) lineTo(waypoints[i].x, waypoints[i].y)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.MITER
        paint.strokeWidth = 76f
        paint.color = Color.parseColor("#78350F")
        canvas.drawPath(path, paint)

        paint.strokeWidth = 60f
        paint.color = Color.parseColor("#B45309")
        canvas.drawPath(path, paint)

        val endPt = waypoints.last()
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#DC2626")
        canvas.drawRect(endPt.x - 32f, endPt.y - 55f, endPt.x, endPt.y + 55f, paint)

        for (t in towers) {
            if (t == selectedTower) {
                paint.color = Color.argb(45, 56, 189, 248)
                canvas.drawCircle(t.x, t.y, t.unit.range, paint)
            }
            if (t.attackAnimTimer > 0) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.color = t.unit.rarity.color
                canvas.drawLine(t.x, t.y, t.lastTargetX, t.lastTargetY, paint)
                paint.style = Paint.Style.FILL
            }
            drawHero(canvas, t.unit, t.x, t.y, 76f)
            paint.color = Color.WHITE
            paint.textSize = 20f
            val tag = "Lv.${t.matchLevel} ${t.unit.name}"
            canvas.drawText(tag, t.x - paint.measureText(tag) / 2f, t.y - 46f, paint)
        }

        for (e in enemies) {
            val sz = if (e.isBoss) 88f else 56f
            canvas.drawBitmap(PixelArtFactory.getEnemySprite(e.isBoss), null, RectF(e.x - sz / 2f, e.y - sz / 2f, e.x + sz / 2f, e.y + sz / 2f), pixelPaint)
            paint.color = Color.BLACK
            canvas.drawRect(e.x - 32f, e.y - sz / 2f - 14f, e.x + 32f, e.y - sz / 2f - 4f, paint)
            paint.color = Color.parseColor("#22C55E")
            val r = (e.hp / e.maxHp).toFloat().coerceIn(0f, 1f)
            canvas.drawRect(e.x - 30f, e.y - sz / 2f - 12f, e.x - 30f + 60f * r, e.y - sz / 2f - 6f, paint)
        }

        for (ft in texts) {
            paint.color = ft.color
            paint.alpha = (ft.life * 255).toInt().coerceIn(0, 255)
            paint.textSize = 24f
            canvas.drawText(ft.text, ft.x - 20f, ft.y, paint)
        }
        paint.alpha = 255

        paint.color = Color.parseColor("#111827")
        canvas.drawRect(0f, h - 120f, w, h, paint)

        val visible = player.inventory.takeLast(4)
        val startIdx = (player.inventory.size - visible.size).coerceAtLeast(0)
        for (i in visible.indices) {
            val realIdx = startIdx + i
            val u = visible[i]
            val rect = RectF(20f + i * 215f, h - 108f, 220f + i * 215f, h - 12f)
            paint.color = if (realIdx == selectedIdx) u.rarity.bgDark else Color.parseColor("#1F2937")
            canvas.drawRect(rect, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = u.rarity.color
            canvas.drawRect(rect, paint)
            paint.style = Paint.Style.FILL

            drawHero(canvas, u, rect.left + 35f, rect.centerY(), 54f)
            paint.color = Color.WHITE
            paint.textSize = 19f
            canvas.drawText(u.name.take(11), rect.left + 70f, rect.top + 34f, paint)
            paint.color = Color.parseColor("#FACC15")
            canvas.drawText("PWR ${u.power}", rect.left + 70f, rect.top + 68f, paint)
        }

        if (selectedTower != null) {
            btnUpg.set(w - 490f, h - 108f, w - 260f, h - 12f)
            btnSkill.set(w - 245f, h - 108f, w - 15f, h - 12f)
            drawButton(canvas, btnUpg, "UPGRADE (${selectedTower.upgradeCost}G)", Color.parseColor("#16A34A"), true)
            val sk = if (selectedTower.skillCooldown <= 0) "SKILL ATIVA!" else "CD: ${selectedTower.skillCooldown.toInt()}s"
            drawButton(canvas, btnSkill, sk, Color.parseColor("#9333EA"), selectedTower.skillCooldown <= 0)
        }
    }

    fun drawUnits(canvas: Canvas, w: Float, h: Float, player: PlayerData, selectedIdx: Int, btnEvo: RectF, btnTrait: RectF) {
        val unit = player.inventory[selectedIdx]
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111827")
        canvas.drawRect(25f, 125f, w * 0.48f, h - 25f, paint)
        canvas.drawRect(w * 0.51f, 125f, w - 25f, h - 25f, paint)

        paint.color = Color.WHITE
        paint.textSize = 26f
        canvas.drawText("SEUS HERÓIS (${player.inventory.size})", 45f, 168f, paint)

        val visible = player.inventory.takeLast(5)
        val startIdx = (player.inventory.size - visible.size).coerceAtLeast(0)
        for (i in visible.indices) {
            val realIdx = startIdx + i
            val u = visible[i]
            val card = RectF(45f, 190f + i * 95f, w * 0.46f, 274f + i * 95f)
            paint.color = if (realIdx == selectedIdx) u.rarity.bgDark else Color.parseColor("#1F2937")
            canvas.drawRect(card, paint)
            drawHero(canvas, u, card.left + 42f, card.centerY(), 64f)
            paint.color = u.rarity.color
            paint.textSize = 23f
            canvas.drawText("${u.name} [${u.rarity.title}]", card.left + 85f, card.top + 34f, paint)
            paint.color = Color.WHITE
            paint.textSize = 20f
            canvas.drawText("POWER: ${u.power}  |  Traço: ${u.trait.title}", card.left + 85f, card.top + 66f, paint)
        }

        drawHero(canvas, unit, w * 0.74f, 235f, 145f)
        paint.color = unit.rarity.color
        paint.textSize = 30f
        val title = "${unit.name} [Evo ${unit.evoStage}/2]"
        canvas.drawText(title, w * 0.74f - paint.measureText(title) / 2f, 335f, paint)

        paint.color = Color.WHITE
        paint.textSize = 23f
        val sx = w * 0.54f
canvas.drawText("POWER: ${unit.power}  |  Skill: ${unit.skillName}", sx, 380f, paint)
canvas.drawText("Dano: ${unit.damage.toInt()}  |  Vel. Ataque: ${String.format("%.2f", unit.spa)}s", sx, 418f, paint)
paint.color = unit.trait.color
canvas.drawText("Traço Atual: ${unit.trait.title}", sx, 456f, paint)
val (gCost, sCost) = unit.getEvoCost()
btnEvo.set(w * 0.54f, h - 180f, w - 45f, h - 110f)
btnTrait.set(w * 0.54f, h - 98f, w - 45f, h - 32f)
drawButton(canvas, btnEvo, if (unit.evoStage < 2) "EVOLUIR ($gCost Ouro + $sCost Shards)" else "FORMA MÁXIMA DESPERTA", Color.parseColor("#D97706"), true)
drawButton(canvas, btnTrait, "ROLETAR TRAÇO (1 Trait Token)", Color.parseColor("#7C3AED"), true)
}
fun drawBanner(canvas: Canvas, w: Float, h: Float, summoned: List<AnimeUnit>, btn1: RectF, btn5: RectF) {
paint.style = Paint.Style.FILL
paint.color = Color.parseColor("#1E1B4B")
canvas.drawRect(35f, 125f, w - 35f, h - 25f, paint)
paint.style = Paint.Style.STROKE
paint.strokeWidth = 4f
paint.color = Color.parseColor("#38BDF8")
canvas.drawRect(35f, 125f, w - 35f, h - 25f, paint)
paint.style = Paint.Style.FILL
paint.color = Color.parseColor("#FACC15")
paint.textSize = 34f
val title = "BANNER DE ANO NOVO 2027 - GOJO SATORU LIMITADO!"
canvas.drawText(title, w / 2f - paint.measureText(title) / 2f, 185f, paint)
paint.color = Color.WHITE
paint.textSize = 22f
val rates = "Gojo [5%]  |  Goku [13%]  |  Luffy [27%]  |  Naruto [55%]"
canvas.drawText(rates, w / 2f - paint.measureText(rates) / 2f, 225f, paint)
if (summoned.isNotEmpty()) {
val cardW = 200f
var startX = w / 2f - (summoned.size * (cardW + 18f)) / 2f + 9f
for (item in summoned) {
    val u = item as AnimeUnit
val r = RectF(startX, 255f, startX + cardW, 465f)
paint.color = u.rarity.bgDark
canvas.drawRect(r, paint)
paint.style = Paint.Style.STROKE
paint.strokeWidth = 3f
paint.color = u.rarity.color
canvas.drawRect(r, paint)
paint.style = Paint.Style.FILL
drawHero(canvas, u, r.centerX(), r.top + 85f, 110f)
paint.color = u.rarity.color
paint.textSize = 19f
canvas.drawText(u.rarity.title, r.left + 12f, r.bottom - 48f, paint)
paint.color = Color.WHITE
canvas.drawText(u.name.take(15), r.left + 12f, r.bottom - 18f, paint)
startX += cardW + 18f
}
}
btn1.set(w * 0.22f, h - 125f, w * 0.48f, h - 45f)
btn5.set(w * 0.52f, h - 125f, w * 0.78f, h - 45f)
drawButton(canvas, btn1, "INVOCAR 1x (150 Fogos)", Color.parseColor("#0891B2"), true)
drawButton(canvas, btn5, "INVOCAR 5x (700 Fogos)", Color.parseColor("#E11D48"), true)
}
}
