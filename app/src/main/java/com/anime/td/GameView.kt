package com.anime.td

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class ScreenTab { BATTLE, UNITS, BANNER }

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private var thread: Thread? = null
    private var isPlaying = false
    private val paint = Paint()
    private val pixelPaint = Paint().apply {
        isFilterBitmap = false // Mantém os pixels quadradinhos e nítidos!
        isAntiAlias = false
    }

    private val player = PlayerData()
    private val towers = mutableListOf<PlacedTower>()
    private val enemies = mutableListOf<Enemy>()
    private val waypoints = mutableListOf<PointF>()
    private val particles = mutableListOf<Particle>()
    private val floatingTexts = mutableListOf<FloatingText>()
    private val sakuraTrees = mutableListOf<PointF>()

    private var currentTab = ScreenTab.BATTLE
    private var selectedUnitIndex = 0
    private var selectedPlacedTower: PlacedTower? = null
    private var lastSummonedList: List<AnimeUnit> = emptyList()

    private var wave = 1
    private var enemiesToSpawn = 6
    private var spawnTimer = 0.0
    private var lastFrameTime = System.nanoTime()
    private var toastText = "Toque no mapa para colocar um herói! (200 Ouro)"
    private var toastTimer = 4.5f

    private val tabBattleRect = RectF()
    private val tabUnitsRect = RectF()
    private val tabBannerRect = RectF()
    private val codeBtnRect = RectF()

    private val actionBtn1 = RectF()
    private val actionBtn2 = RectF()

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val w = width.toFloat()
        val h = height.toFloat()

        waypoints.clear()
        waypoints.add(PointF(0f, h * 0.32f))
        waypoints.add(PointF(w * 0.28f, h * 0.32f))
        waypoints.add(PointF(w * 0.28f, h * 0.72f))
        waypoints.add(PointF(w * 0.72f, h * 0.72f))
        waypoints.add(PointF(w * 0.72f, h * 0.32f))
        waypoints.add(PointF(w, h * 0.32f))

        sakuraTrees.clear()
        sakuraTrees.add(PointF(w * 0.12f, h * 0.56f))
        sakuraTrees.add(PointF(w * 0.50f, h * 0.45f))
        sakuraTrees.add(PointF(w * 0.86f, h * 0.58f))

        val tabW = 175f
        tabBattleRect.set(w - tabW * 3 - 55f, 18f, w - tabW * 2 - 42f, 86f)
        tabUnitsRect.set(w - tabW * 2 - 32f, 18f, w - tabW - 19f, 86f)
        tabBannerRect.set(w - tabW - 9f, 18f, w - 12f, 86f)
        codeBtnRect.set(tabBattleRect.left - 170f, 18f, tabBattleRect.left - 12f, 86f)

        isPlaying = true
        thread = Thread(this)
        thread?.start()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        isPlaying = false
        thread?.join()
    }

    override fun run() {
        while (isPlaying) {
            val now = System.nanoTime()
            val dt = ((now - lastFrameTime) / 1_000_000_000.0).coerceAtMost(0.05)
            lastFrameTime = now

            update(dt.toFloat())
            drawScreen()
        }
    }

    private fun showToast(msg: String) {
        toastText = msg
        toastTimer = 3.5f
    }

    private fun spawnExplosion(x: Float, y: Float, color: Int, count: Int = 14) {
        repeat(count) {
            val angle = Random.nextDouble(0.0, Math.PI * 2)
            val spd = Random.nextFloat() * 230f + 60f
            particles.add(Particle(x, y, (cos(angle) * spd).toFloat(), (sin(angle) * spd).toFloat(), color, 1f))
        }
    }

    private fun update(dt: Float) {
        if (toastTimer > 0) toastTimer -= dt

        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= dt * 1.8f
            if (p.life <= 0) pIter.remove()
        }

        val tIter = floatingTexts.iterator()
        while (tIter.hasNext()) {
            val ft = tIter.next()
            ft.y -= 55f * dt
            ft.life -= dt * 1.3f
            if (ft.life <= 0) tIter.remove()
        }

        if (enemiesToSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0) {
                val isBoss = (enemiesToSpawn == 1 && wave % 5 == 0)
                val hp = (120.0 * Math.pow(1.38, wave.toDouble())) * (if (isBoss) 6.0 else 1.0)
                enemies.add(Enemy(waypoints[0].x, waypoints[0].y, hp, hp, if (isBoss) 80f else 130f, 1, isBoss))
                enemiesToSpawn--
                spawnTimer = 0.95
            }
        } else if (enemies.isEmpty()) {
            player.claimWaveReward(wave)
            showToast("WAVE $wave CONCLUÍDA! +Ouro, +Gemas e +${wave * 60} Fogos 2027!")
            wave++
            enemiesToSpawn = 6 + wave
        }

        val enemyIter = enemies.iterator()
        while (enemyIter.hasNext()) {
            val e = enemyIter.next()
            if (e.pathIndex >= waypoints.size) {
                player.baseHp = (player.baseHp - (if (e.isBoss) 25 else 5)).coerceAtLeast(0)
                enemyIter.remove()
                continue
            }
            val target = waypoints[e.pathIndex]
            val dx = target.x - e.x
            val dy = target.y - e.y
            val dist = hypot(dx, dy)
            if (dist < 12f) {
                e.pathIndex++
            } else {
                e.x += (dx / dist) * e.speed * dt
                e.y += (dy / dist) * e.speed * dt
            }
        }

        for (t in towers) {
            if (t.attackAnimTimer > 0) t.attackAnimTimer -= dt
            if (t.skillCooldown > 0) t.skillCooldown -= dt
            if (t.cooldown > 0) t.cooldown -= dt
            if (t.cooldown <= 0) {
                val target = enemies.firstOrNull { hypot(it.x - t.x, it.y - t.y) <= t.unit.range }
                if (target != null) {
                    val dmg = t.currentDmg
                    target.hp -= dmg
                    t.cooldown = t.unit.spa
                    t.attackAnimTimer = 0.22f
                    t.lastTargetX = target.x
                    t.lastTargetY = target.y

                    spawnExplosion(target.x, target.y, t.unit.rarity.color, 7)
                    floatingTexts.add(FloatingText(target.x, target.y - 30f, "-${dmg.toInt()}", t.unit.rarity.color))

                    if (target.hp <= 0) {
                        spawnExplosion(target.x, target.y, Color.YELLOW, 18)
                        enemies.remove(target)
                        player.gold += if (target.isBoss) 240 else 30
                    }
                }
            }
        }
    }

    private fun drawScreen() {
        val canvas = holder.lockCanvas() ?: return
        try {
            canvas.drawColor(Color.parseColor("#0D1321"))

            when (currentTab) {
                ScreenTab.BATTLE -> drawBattleMap(canvas)
                ScreenTab.UNITS -> drawUnitsScreen(canvas)
                ScreenTab.BANNER -> drawBannerScreen(canvas)
            }

            // Partículas quadradas estilo Pixel Art
            paint.style = Paint.Style.FILL
            for (p in particles) {
                paint.color = p.color
                paint.alpha = (p.life * 255).toInt().coerceIn(0, 255)
                val sz = 8f * p.life
                canvas.drawRect(p.x - sz, p.y - sz, p.x + sz, p.y + sz, paint)
            }
            paint.alpha = 255

            drawTopBar(canvas)

            if (toastTimer > 0) {
                paint.color = Color.argb(230, 15, 23, 42)
                val tw = paint.measureText(toastText)
                canvas.drawRect(width / 2f - tw / 2f - 25f, 114f, width / 2f + tw / 2f + 25f, 160f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                paint.color = Color.parseColor("#38BDF8")
                canvas.drawRect(width / 2f - tw / 2f - 25f, 114f, width / 2f + tw / 2f + 25f, 160f, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.textSize = 25f
                canvas.drawText(toastText, width / 2f - tw / 2f, 145f, paint)
            }
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    private fun drawTopBar(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111827")
        canvas.drawRect(0f, 0f, width.toFloat(), 104f, paint)

        paint.color = Color.parseColor("#F59E0B")
        canvas.drawRect(0f, 100f, width.toFloat(), 104f, paint)

        paint.color = Color.WHITE
        paint.textSize = 25f
        canvas.drawText("WAVE $wave  |  BASE: ${player.baseHp}%", 20f, 40f, paint)

        paint.color = Color.parseColor("#FACC15")
        canvas.drawText("Ouro: ${player.gold}   Gemas: ${player.gems}", 20f, 80f, paint)

        paint.color = Color.parseColor("#38BDF8")
        canvas.drawText("Fogos 2027: ${player.fireworkTokens}   Shards: ${player.evoShards}   Tokens: ${player.traitTokens}", 380f, 80f, paint)

        // Botão de Código Grátis estilo Roblox
        drawPixelButton(canvas, codeBtnRect, if (player.codeRedeemed) "CODE OK" else "CODE: 2027", Color.parseColor("#059669"), false)
        drawPixelButton(canvas, tabBattleRect, "BATALHA", Color.parseColor("#2563EB"), currentTab == ScreenTab.BATTLE)
        drawPixelButton(canvas, tabUnitsRect, "HERÓIS", Color.parseColor("#2563EB"), currentTab == ScreenTab.UNITS)
        drawPixelButton(canvas, tabBannerRect, "BANNER 2027", Color.parseColor("#E11D48"), currentTab == ScreenTab.BANNER)
    }

    private fun drawPixelButton(canvas: Canvas, rect: RectF, label: String, color: Int, active: Boolean) {
}
}
showToast("${sel.unit.skillName.uppercase()}! Acertou $hitCount inimigos!")
} else {
showToast("Habilidade recarregando (${sel.skillCooldown.toInt()}s)!")
}
return true
}
}
if (y > height - 120f) {
val visible = player.inventory.takeLast(4)
val startIdx = (player.inventory.size - visible.size).coerceAtLeast(0)
val slot = ((x - 20f) / 215f).toInt()
if (slot in visible.indices) {
selectedUnitIndex = startIdx + slot
selectedPlacedTower = null
}
return true
}
if (y > 108f && y < height - 125f) {
val existing = towers.firstOrNull { hypot(it.x - x, it.y - y) < 48f }
if (existing != null) {
selectedPlacedTower = existing
showToast("Selecionado: ${existing.unit.name} (Lv.${existing.matchLevel})")
} else if (player.gold >= 200) {
val u = player.inventory[selectedUnitIndex]
player.gold -= 200
val placed = PlacedTower(u, x, y)
towers.add(placed)
selectedPlacedTower = placed
spawnExplosion(x, y, u.rarity.color, 14)
} else {
showToast("Precisa de 200 Ouro para colocar um herói!")
}
}
}
ScreenTab.UNITS -> {
val unit = player.inventory[selectedUnitIndex]
if (x < width * 0.48f && y > 190f) {
val visible = player.inventory.takeLast(5)
val startIdx = (player.inventory.size - visible.size).coerceAtLeast(0)
val idx = ((y - 190f) / 95f).toInt()
if (idx in visible.indices) selectedUnitIndex = startIdx + idx
} else if (actionBtn1.contains(x, y)) {
if (unit.evolve(player)) {
spawnExplosion(width * 0.74f, 235f, Color.YELLOW, 28)
showToast("EVOLUIU PARA ${unit.name.uppercase()}!")
} else {
showToast("Sem Ouro/Shards ou já na forma máxima!")
}
} else if (actionBtn2.contains(x, y)) {
if (unit.rerollTrait(player)) {
spawnExplosion(width * 0.74f, 235f, unit.trait.color, 22)
showToast("Novo Traço: ${unit.trait.title}!")
} else {
showToast("Sem Trait Tokens!")
}
}
}
ScreenTab.BANNER -> {
if (actionBtn1.contains(x, y)) {
val res = EventManager.summonOne(player)
if (res != null) {
lastSummonedList = listOf(res)
selectedUnitIndex = player.inventory.lastIndex
spawnExplosion(width / 2f, 350f, res.rarity.color, 35)
showToast("INVOCOU: ${res.name} (${res.rarity.title})!")
} else {
showToast("Precisa de 150 Fogos 2027!")
}
} else if (actionBtn2.contains(x, y)) {
val resList = EventManager.summonFive(player)
if (resList != null) {
lastSummonedList = resList
selectedUnitIndex = player.inventory.lastIndex
spawnExplosion(width / 2f, 350f, Color.CYAN, 55)
showToast("MULTI 5x CONCLUÍDO!")
} else {
showToast("Precisa de 700 Fogos 2027!")
}
}
}
}
return true
}
}
