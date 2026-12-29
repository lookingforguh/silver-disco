package com.animetd.game

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.hypot
import kotlin.random.Random

class GameView(context: Context) : SurfaceView(context), Runnable {
    private var thread: Thread? = null
    private var isPlaying = false
    private val surfaceHolder: SurfaceHolder = holder
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val player = PlayerData(context)

    private enum class ScreenState { LOBBY, BANNER, UNITS, BATTLE }
    private var state = ScreenState.LOBBY

    private var lastSummonResults = listOf<UnitTemplate>()
    private var selectedUnitIndex = 0
    private var toastMessage = "Bem-vindo! +1500 Gemas & 5 Tokens iniciais!"
    private var toastTimer = 4.0f

    private var yen = 250
    private var baseHp = 100
    private var wave = 1
    private var enemiesToSpawn = 0
    private var spawnTimer = 0f
    private var waveActive = false
    private var selectedSlotToPlace = 0
    private var selectedPlacedTower: PlacedTower? = null

    private data class Enemy(var x: Float, var y: Float, var hp: Float, val maxHp: Float, val speed: Float, var waypointIdx: Int, val isBoss: Boolean)
    private data class PlacedTower(val unit: OwnedUnit, val x: Float, val y: Float, var level: Int = 1, var cooldownTimer: Float = 0f)
    private data class VisualEffect(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val color: Int, var life: Float, val isAoE: Boolean)

    private val enemies = mutableListOf<Enemy>()
    private val towers = mutableListOf<PlacedTower>()
    private val effects = mutableListOf<VisualEffect>()
    private var waypoints = listOf<PointF>()

    private val btnBattle = RectF()
    private val btnBanner = RectF()
    private val btnUnits = RectF()
    private val btnCode = RectF()
    private val btnSummon1 = RectF()
    private val btnSummon10 = RectF()
    private val btnRerollTrait = RectF()
    private val btnEvolveUnit = RectF()
    private val btnNextUnit = RectF()
    private val btnBack = RectF()
    private val btnUpgradeTower = RectF()
    private val btnStartWave = RectF()

    override fun run() {
        var lastTime = System.nanoTime()
        while (isPlaying) {
            val now = System.nanoTime()
            val dt = ((now - lastTime) / 1_000_000_000.0).toFloat().coerceAtMost(0.05f)
            lastTime = now

            update(dt)
            draw()
        }
    }

    private fun update(dt: Float) {
        if (toastTimer > 0f) toastTimer -= dt
        if (state != ScreenState.BATTLE) return

        if (waveActive && enemiesToSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                val isBoss = (wave % 5 == 0 && enemiesToSpawn == 1)
                val hp = (60f + wave * 38f) * (if (isBoss) 5.5f else 1f)
                val spd = if (isBoss) 65f else (105f + wave * 3f)
                enemies.add(Enemy(waypoints[0].x, waypoints[0].y, hp, hp, spd, 1, isBoss))
                enemiesToSpawn--
                spawnTimer = if (isBoss) 1.5f else 0.75f
            }
        } else if (waveActive && enemiesToSpawn == 0 && enemies.isEmpty()) {
            waveActive = false
            val gemReward = 60 + (wave * 15)
            player.gems += gemReward
            if (wave % 3 == 0) player.evoShards += 1
            if (wave % 5 == 0) player.rerollTokens += 1
            player.save()
            showToast("Onda $wave concluída! +$gemReward Gemas!")
            wave++
        }

        val iter = enemies.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (e.waypointIdx >= waypoints.size) {
                baseHp -= if (e.isBoss) 35 else 10
                iter.remove()
                if (baseHp <= 0) {
                    showToast("Derrota na Onda $wave! Voltando ao Lobby...")
                    state = ScreenState.LOBBY
                    return
                }
                continue
            }
            val target = waypoints[e.waypointIdx]
            val dx = target.x - e.x
            val dy = target.y - e.y
            val dist = hypot(dx, dy)
            if (dist < 10f) {
                e.waypointIdx++
            } else {
                e.x += (dx / dist) * e.speed * dt
                e.y += (dy / dist) * e.speed * dt
            }
        }

        for (t in towers) {
            val tpl = t.unit.getTemplate()
            val trait = t.unit.trait
            val lvlMult = 1f + (t.level - 1) * 0.45f
            val dmg = tpl.baseDamage * lvlMult * trait.dmgMult * t.unit.getEvoMultiplier()
            val range = tpl.baseRange * (1f + (t.level - 1) * 0.08f) * trait.rngMult
            val cd = tpl.baseCooldown / trait.spdMult

            t.cooldownTimer -= dt
            if (t.cooldownTimer <= 0f) {
                val target = enemies.firstOrNull { hypot(it.x - t.x, it.y - t.y) <= range }
                if (target != null) {
                    t.cooldownTimer = cd
                    if (tpl.isAoE) {
                        effects.add(VisualEffect(t.x, t.y, target.x, target.y, tpl.primaryColor, 0.22f, true))
                        enemies.filter { hypot(it.x - target.x, it.y - target.y) <= 115f }.forEach { it.hp -= dmg }
                    } else {
                        effects.add(VisualEffect(t.x, t.y, target.x, target.y, tpl.primaryColor, 0.16f, false))
                        target.hp -= dmg
                    }
                }
            }
        }

        val deadIter = enemies.iterator()
        while (deadIter.hasNext()) {
            val e = deadIter.next()
            if (e.hp <= 0f) {
                yen += if (e.isBoss) 180 else (25 + wave * 3)
                deadIter.remove()
            }
        }

        val fxIter = effects.iterator()
        while (fxIter.hasNext()) {
            val fx = fxIter.next()
            fx.life -= dt
            if (fx.life <= 0f) fxIter.remove()
        }
    }

    private fun draw() {
        if (!surfaceHolder.surface.isValid) return
        val canvas = surfaceHolder.lockCanvas() ?: return
        val w = width.toFloat()
        val h = height.toFloat()

        canvas.drawColor(Color.parseColor("#0F172A"))

        when (state) {
            ScreenState.LOBBY -> drawLobby(canvas, w, h)
            ScreenState.BANNER -> drawBanner(canvas, w, h)
            ScreenState.UNITS -> drawUnits(canvas, w, h)
            ScreenState.BATTLE -> drawBattle(canvas, w, h)
        }

        drawTopBar(canvas, w)

        if (toastTimer > 0f) {
            paint.color = Color.parseColor("#CC1E293B")
            canvas.drawRoundRect(w * 0.2f, h - 110f, w * 0.8f, h - 45f, 20f, 20f, paint)
            paint.color = Color.parseColor("#38BDF8")
            paint.textSize = 30f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(toastMessage, w * 0.5f, h - 68f, paint)
        }

        surfaceHolder.unlockCanvasAndPost(canvas)
    }

    private fun drawTopBar(canvas: Canvas, w: Float) {
        paint.color = Color.parseColor("#1E293B")
        canvas.drawRect(0f, 0f, w, 85f, paint)
        paint.textSize = 32f
        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.parseColor("#38BDF8")
        canvas.drawText("💎 Gemas: ${player.gems}", 40f, 55f, paint)
        paint.color = Color.parseColor("#F472B6")
        canvas.drawText("🎲 Tokens Traço: ${player.rerollTokens}", 360f, 55f, paint)
        paint.color = Color.parseColor("#FACC15")
        canvas.drawText("✨ Frag. Evolução: ${player.evoShards}", 730f, 55f, paint)
    }

    private fun drawLobby(canvas: Canvas, w: Float, h: Float) {
        paint.color = Color.WHITE
        paint.textSize = 64f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("ANIME DEFENDERS TD", w * 0.5f, h * 0.28f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 30f
        canvas.drawText("Invoque heróis, rolete traços míticos e evolua seus poderes!", w * 0.5f, h * 0.36f, paint)

        btnBattle.set(w * 0.15f, h * 0.46f, w * 0.37f, h * 0.68f)
        btnBanner.set(w * 0.39f, h * 0.46f, w * 0.61f, h * 0.68f)
        btnUnits.set(w * 0.63f, h * 0.46f, w * 0.85f, h * 0.68f)
        btnCode.set(w * 0.35f, h * 0.73f, w * 0.65f, h * 0.83f)

        drawButton(canvas, btnBattle, "⚔️ JOGAR", Color.parseColor("#16A34A"))
        drawButton(canvas, btnBanner, "🌟 BANNER", Color.parseColor("#9333EA"))
        drawButton(canvas, btnUnits, "🔥 HERÓIS (${player.inventory.size})", Color.parseColor("#EA580C"))

        val codeText = if (player.codeRedeemed) "✅ Código RELEASE2027 Resgatado" else "🎁 Resgatar Código: RELEASE2027"
        drawButton(canvas, btnCode, codeText, if (player.codeRedeemed) Color.DKGRAY else Color.parseColor("#0284C7"))
    }

    private fun drawBanner(canvas: Canvas, w: Float, h: Float) {
        btnBack.set(40f, 110f, 220f, 180f)
        drawButton(canvas, btnBack, "⬅ VOLTAR", Color.parseColor("#475569"))

        paint.color = Color.WHITE
        paint.textSize = 46f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("BANNER DE INVOCAÇÃO (GACHA)", w * 0.5f, 165f, paint)

        paint.textSize = 26f
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawText("Chances: Raro 60% | Épico 28% | Lendário 10% | Mítico 2%", w * 0.5f, 215f, paint)

        btnSummon1.set(w * 0.22f, h * 0.65f, w * 0.47f, h * 0.80f)
        btnSummon10.set(w * 0.53f, h * 0.65f, w * 0.78f, h * 0.80f)
        drawButton(canvas, btnSummon1, "Invocar x1 (150 💎)", Color.parseColor("#2563EB"))
        drawButton(canvas, btnSummon10, "Invocar x10 (1350 💎)", Color.parseColor("#D97706"))

        if (lastSummonResults.isNotEmpty()) {
            val cols = 5
            val cardW = 240f
            val cardH = 120f
            val startX = (w - (cols * cardW + (cols - 1) * 20f)) / 2f
lastSummonResults.forEachIndexed { idx, tpl ->
val r = idx / cols
val c = idx % cols
val cx = startX + c * (cardW + 20f)
val cy = 260f + r * (cardH + 20f)
paint.color = tpl.rarity.color
canvas.drawRoundRect(cx, cy, cx + cardW, cy + cardH, 16f, 16f, paint)
paint.color = Color.WHITE
paint.textSize = 24f
canvas.drawText(tpl.baseName, cx + cardW / 2f, cy + 52f, paint)
paint.textSize = 20f
canvas.drawText(tpl.rarity.title.uppercase(), cx + cardW / 2f, cy + 90f, paint)
}
}
}
private fun drawUnits(canvas: Canvas, w: Float, h: Float) {
btnBack.set(40f, 110f, 220f, 180f)
drawButton(canvas, btnBack, "⬅ VOLTAR", Color.parseColor("#475569"))
if (player.inventory.isEmpty()) return
if (selectedUnitIndex >= player.inventory.size) selectedUnitIndex = 0
val unit = player.inventory[selectedUnitIndex]
val tpl = unit.getTemplate()
val cardRect = RectF(w * 0.15f, 220f, w * 0.48f, h * 0.82f)
paint.color = Color.parseColor("#1E293B")
canvas.drawRoundRect(cardRect, 24f, 24f, paint)
paint.style = Paint.Style.STROKE
paint.strokeWidth = 6f
paint.color = tpl.rarity.color
canvas.drawRoundRect(cardRect, 24f, 24f, paint)
paint.style = Paint.Style.FILL
drawAnimeCharacter(canvas, cardRect.centerX(), cardRect.top + 150f, 65f, tpl, if (unit.evolved) 6 else 1)
paint.color = Color.WHITE
paint.textSize = 36f
paint.textAlign = Paint.Align.CENTER
canvas.drawText(unit.getDisplayName(), cardRect.centerX(), cardRect.top + 270f, paint)
paint.color = tpl.rarity.color
paint.textSize = 28f
canvas.drawText("${tpl.rarity.title} ${if (unit.evolved) "★ EVOLUÍDO" else ""}", cardRect.centerX(), cardRect.top + 315f, paint)
paint.color = unit.trait.color
canvas.drawText("Traço: ${unit.trait.title} (${unit.trait.desc})", cardRect.centerX(), cardRect.top + 365f, paint)
btnNextUnit.set(w * 0.53f, 220f, w * 0.85f, 320f)
btnRerollTrait.set(w * 0.53f, 350f, w * 0.85f, 460f)
btnEvolveUnit.set(w * 0.53f, 490f, w * 0.85f, 600f)
drawButton(canvas, btnNextUnit, "Próximo Herói (${selectedUnitIndex + 1}/${player.inventory.size}) ➡", Color.parseColor("#334155"))
drawButton(canvas, btnRerollTrait, "🎲 Roletar Traço (1 Token)", Color.parseColor("#DB2777"))
val evoLabel = if (unit.evolved) "✅ Evolução Máxima" else "✨ Evoluir Herói (2 Frag.)"
drawButton(canvas, btnEvolveUnit, evoLabel, if (unit.evolved) Color.DKGRAY else Color.parseColor("#D97706"))
}
private fun drawBattle(canvas: Canvas, w: Float, h: Float) {
paint.color = Color.parseColor("#334155")
paint.strokeWidth = 65f
paint.strokeCap = Paint.Cap.ROUND
for (i in 0 until waypoints.size - 1) {
canvas.drawLine(waypoints[i].x, waypoints[i].y, waypoints[i + 1].x, waypoints[i + 1].y, paint)
}
for (t in towers) {
val tpl = t.unit.getTemplate()
if (selectedPlacedTower == t) {
val rng = tpl.baseRange * (1f + (t.level - 1) * 0.08f) * t.unit.trait.rngMult
paint.color = Color.parseColor("#3338BDF8")
canvas.drawCircle(t.x, t.y, rng, paint)
}
drawAnimeCharacter(canvas, t.x, t.y, 32f, tpl, t.level)
paint.color = Color.WHITE
paint.textSize = 22f
paint.textAlign = Paint.Align.CENTER
canvas.drawText("Nv.${t.level}", t.x, t.y + 48f, paint)
}
for (e in enemies) {
val radius = if (e.isBoss) 38f else 22f
paint.color = if (e.isBoss) Color.parseColor("#DC2626") else Color.parseColor("#F87171")
canvas.drawCircle(e.x, e.y, radius, paint)
val hpPct = (e.hp / e.maxHp).coerceIn(0f, 1f)
paint.color = Color.BLACK
canvas.drawRect(e.x - 28f, e.y - radius - 16f, e.x + 28f, e.y - radius - 8f, paint)
paint.color = Color.GREEN
canvas.drawRect(e.x - 28f, e.y - radius - 16f, e.x - 28f + 56f * hpPct, e.y - radius - 8f, paint)
}
for (fx in effects) {
paint.color = fx.color
paint.strokeWidth = if (fx.isAoE) 10f else 6f
canvas.drawLine(fx.x1, fx.y1, fx.x2, fx.y2, paint)
if (fx.isAoE) {
paint.alpha = 110
canvas.drawCircle(fx.x2, fx.y2, 115f, paint)
paint.alpha = 255
}
}
paint.color = Color.parseColor("#1E293B")
canvas.drawRect(0f, h - 135f, w, h, paint)
paint.color = Color.parseColor("#FACC15")
paint.textSize = 32f
paint.textAlign = Paint.Align.LEFT
canvas.drawText("💴 Yen: $yen   ❤️ Base: $baseHp   🌊 Onda: $wave", 30f, 130f, paint)
btnBack.set(w - 200f, 100f, w - 30f, 160f)
drawButton(canvas, btnBack, "Sair", Color.parseColor("#B91C1C"))
if (!waveActive) {
btnStartWave.set(w * 0.4f, 95f, w * 0.6f, 160f)
drawButton(canvas, btnStartWave, "▶ Iniciar Onda $wave", Color.parseColor("#16A34A"))
}
val team = player.inventory.take(4)
team.forEachIndexed { idx, u ->
val slotRect = RectF(30f + idx * 230f, h - 120f, 240f + idx * 230f, h - 15f)
val color = if (selectedSlotToPlace == idx) Color.parseColor("#0284C7") else Color.parseColor("#334155")
drawButton(canvas, slotRect, "${u.getDisplayName()}\n(${u.getTemplate().deployCost}¥)", color)
}
selectedPlacedTower?.let { t ->
val cost = t.level * 150
btnUpgradeTower.set(w - 340f, h - 120f, w - 30f, h - 15f)
val label = if (t.level >= 6) "NÍVEL MÁXIMO (6)" else "⬆ Evoluir Nv.${t.level + 1} ($cost¥)"
drawButton(canvas, btnUpgradeTower, label, if (t.level >= 6) Color.DKGRAY else Color.parseColor("#D97706"))
}
}
private fun drawAnimeCharacter(canvas: Canvas, cx: Float, cy: Float, r: Float, tpl: UnitTemplate, level: Int) {
if (level >= 2) {
paint.color = tpl.primaryColor
paint.alpha = (60 + level * 20).coerceAtMost(180)
canvas.drawCircle(cx, cy, r * (1.25f + level * 0.08f), paint)
paint.alpha = 255
}
paint.color = tpl.primaryColor
canvas.drawCircle(cx, cy, r, paint)
paint.color = Color.parseColor("#FDE68A")
canvas.drawCircle(cx, cy - r * 0.15f, r * 0.55f, paint)
paint.color = tpl.hairColor
val hairPath = Path().apply {
moveTo(cx - r * 0.6f, cy - r * 0.25f)
lineTo(cx - r * 0.35f, cy - r * 0.95f)
lineTo(cx, cy - r * 0.65f)
lineTo(cx + r * 0.35f, cy - r * 0.95f)
lineTo(cx + r * 0.6f, cy - r * 0.25f)
close()
}
canvas.drawPath(hairPath, paint)
}
private fun drawButton(canvas: Canvas, rect: RectF, text: String, bgColor: Int) {
paint.color = bgColor
canvas.drawRoundRect(rect, 18f, 18f, paint)
paint.color = Color.WHITE
paint.textSize = 26f
paint.textAlign = Paint.Align.CENTER
val lines = text.split("\n")
if (lines.size == 1) {
canvas.drawText(text, rect.centerX(), rect.centerY() + 10f, paint)
} else {
canvas.drawText(lines[0], rect.centerX(), rect.centerY() - 5f, paint)
canvas.drawText(lines[1], rect.centerX(), rect.centerY() + 28f, paint)
}
}
override fun onTouchEvent(event: MotionEvent): Boolean {
if (event.action != MotionEvent.ACTION_DOWN) return true
val x = event.x
val y = event.y
when (state) {
ScreenState.LOBBY -> {
if (btnBattle.contains(x, y)) startBattle()
else if (btnBanner.contains(x, y)) state = ScreenState.BANNER
else if (btnUnits.contains(x, y)) state = ScreenState.UNITS
else if (btnCode.contains(x, y) && !player.codeRedeemed) {
player.codeRedeemed = true
player.gems += 1000
player.rerollTokens += 3
player.save()
showToast("Código resgatado! +1000 Gemas e +3 Tokens!")
}
}
ScreenState.BANNER -> {
if (btnBack.contains(x, y)) state = ScreenState.LOBBY
else if (btnSummon1.contains(x, y)) summon(1, 150)
else if (btnSummon10.contains(x, y)) summon(10, 1350)
}
ScreenState.UNITS -> {
if (btnBack.contains(x, y)) state = ScreenState.LOBBY
else if (btnNextUnit.contains(x, y)) {
selectedUnitIndex = (selectedUnitIndex + 1) % player.inventory.size
} else if (btnRerollTrait.contains(x, y)) {
if (player.rerollTokens > 0) {
player.rerollTokens--
val unit = player.inventory[selectedUnitIndex]
unit.trait = GameDatabase.rollTrait()
player.save()
showToast("Novo Traço: ${unit.trait.title}!")
} else showToast("Tokens insuficientes! Vença ondas para ganhar.")
} else if (btnEvolveUnit.contains(x, y)) {
val unit = player.inventory[selectedUnitIndex]
if (!unit.evolved && player.evoShards >= 2) {
player.evoShards -= 2
unit.evolved = true
player.save()
showToast("${unit.getDisplayName()} EVOLUIU (+50% Poder)!")
} else if (!unit.evolved) showToast("Precisa de 2 Fragmentos de Evolução!")
}
}
ScreenState.BATTLE -> {
if (btnBack.contains(x, y)) {
state = ScreenState.LOBBY
return true
}
if (!waveActive && btnStartWave.contains(x, y)) {
waveActive = true
enemiesToSpawn = 5 + wave * 2
spawnTimer = 0.2f
return true
}
val team = player.inventory.take(4)
team.forEachIndexed { idx, _ ->
val slotRect = RectF(30f + idx * 230f, height - 120f, 240f + idx * 230f, height - 15f)
if (slotRect.contains(x, y)) {
selectedSlotToPlace = idx
selectedPlacedTower = null
return true
}
}
selectedPlacedTower?.let { t ->
if (btnUpgradeTower.contains(x, y) && t.level < 6) {
val cost = t.level * 150
if (yen >= cost) {
yen -= cost
t.level++
showToast("${t.unit.getDisplayName()} subiu para Nível ${t.level}!")
} else showToast("Yen insuficiente ($cost¥)!")
return true
}
}
val clickedTower = towers.firstOrNull { hypot(it.x - x, it.y - y) <= 45f }
if (clickedTower != null) {
selectedPlacedTower = clickedTower
return true
}
if (y > 170f && y < height - 150f && selectedSlotToPlace < team.size) {
val unitToPlace = team[selectedSlotToPlace]
val cost = unitToPlace.getTemplate().deployCost
if (yen >= cost) {
yen -= cost
val placed = PlacedTower(unitToPlace, x, y)
towers.add(placed)
selectedPlacedTower = placed
} else showToast("Precisa de $cost¥ para invocar!")
}
}
}
return true
}
private fun summon(count: Int, cost: Int) {
if (player.gems < cost) {
showToast("Gemas insuficientes!")
return
}
player.gems -= cost
val results = mutableListOf()
repeat(count) {
val tpl = GameDatabase.rollBanner()
results.add(tpl)
player.inventory.add(OwnedUnit("u_${System.nanoTime()}_${Random.nextInt(999)}", tpl.id))
}
lastSummonResults = results
player.save()
showToast("Invocação concluída! Verifique seus Heróis.")
}
private fun startBattle() {
val w = width.toFloat()
val h = height.toFloat()
waypoints = listOf(
PointF(0f, h * 0.30f),
PointF(w * 0.30f, h * 0.30f),
PointF(w * 0.30f, h * 0.65f),
PointF(w * 0.70f, h * 0.65f),
PointF(w * 0.70f, h * 0.32f),
PointF(w, h * 0.32f)
)
yen = 250
baseHp = 100
wave = 1
waveActive = false
enemies.clear()
towers.clear()
effects.clear()
selectedPlacedTower = null
state = ScreenState.BATTLE
}
private fun showToast(msg: String) {
toastMessage = msg
toastTimer = 3.5f
}
fun resume() {
isPlaying = true
thread = Thread(this).apply { start() }
}
fun pause() {
isPlaying = false
thread?.join()
}
}
