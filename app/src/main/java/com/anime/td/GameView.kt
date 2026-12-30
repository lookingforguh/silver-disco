package com.anime.td

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.hypot
import kotlin.random.Random

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private var thread: Thread? = null
    private var isPlaying = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val player = PlayerData()
    private val towers = mutableListOf<PlacedTower>()
    private val enemies = mutableListOf<Enemy>()
    private val waypoints = mutableListOf<PointF>()
    private val fireworksBg = mutableListOf<Triple<Float, Float, Int>>()

    private var selectedUnitIndex = 0
    private var wave = 1
    private var enemiesToSpawn = 5
    private var spawnTimer = 0.0
    private var lastFrameTime = System.nanoTime()
    private var statusMessage = "Toque no mapa para posicionar (200 Ouro)"

    private val btnNextUnitRect = RectF()
    private val btnEvolveRect = RectF()
    private val btnTraitRect = RectF()
    private val btnSummonRect = RectF()

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val w = width.toFloat()
        val h = height.toFloat()

        waypoints.clear()
        waypoints.add(PointF(0f, h * 0.35f))
        waypoints.add(PointF(w * 0.3f, h * 0.35f))
        waypoints.add(PointF(w * 0.3f, h * 0.72f))
        waypoints.add(PointF(w * 0.7f, h * 0.72f))
        waypoints.add(PointF(w * 0.7f, h * 0.35f))
        waypoints.add(PointF(w, h * 0.35f))

        // Brilhos de fogos no fundo do mapa
        fireworksBg.clear()
        val colors = listOf(Color.YELLOW, Color.CYAN, Color.MAGENTA, Color.GREEN)
        repeat(25) {
            fireworksBg.add(Triple(Random.nextFloat() * w, Random.nextFloat() * h, colors.random()))
        }

        val btnW = w / 4.4f
        val btnTop = h - 125f
        val btnBot = h - 20f
        btnNextUnitRect.set(20f, btnTop, 20f + btnW, btnBot)
        btnEvolveRect.set(40f + btnW, btnTop, 40f + btnW * 2, btnBot)
        btnTraitRect.set(60f + btnW * 2, btnTop, 60f + btnW * 3, btnBot)
        btnSummonRect.set(80f + btnW * 3, btnTop, w - 20f, btnBot)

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
            val dt = (now - lastFrameTime) / 1_000_000_000.0
            lastFrameTime = now

            update(dt)
            drawGame()
        }
    }

    private fun update(dt: Double) {
        if (enemiesToSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0) {
                val isBoss = (enemiesToSpawn == 1 && wave % 5 == 0)
                val hp = (110.0 * Math.pow(1.35, wave.toDouble())) * (if (isBoss) 5.5 else 1.0)
                enemies.add(Enemy(waypoints[0].x, waypoints[0].y, hp, hp, if (isBoss) 75f else 125f, 1, isBoss))
                enemiesToSpawn--
                spawnTimer = 1.0
            }
        } else if (enemies.isEmpty()) {
            player.claimWaveReward(wave, isNewYearEventMap = true)
            statusMessage = "Wave $wave vencida! Ganhou Ouro, Gemas e Fogos!"
            wave++
            enemiesToSpawn = 5 + wave
        }

        val enemyIter = enemies.iterator()
        while (enemyIter.hasNext()) {
            val e = enemyIter.next()
            if (e.pathIndex >= waypoints.size) {
                enemyIter.remove()
                continue
            }
            val target = waypoints[e.pathIndex]
            val dx = target.x - e.x
            val dy = target.y - e.y
            val dist = hypot(dx, dy)
            if (dist < 10f) {
                e.pathIndex++
            } else {
                e.x += (dx / dist) * e.speed * dt.toFloat()
                e.y += (dy / dist) * e.speed * dt.toFloat()
            }
        }

        for (t in towers) {
            if (t.cooldown > 0) t.cooldown -= dt
            if (t.cooldown <= 0) {
                val target = enemies.firstOrNull { hypot(it.x - t.x, it.y - t.y) <= t.unit.range }
                if (target != null) {
                    target.hp -= t.unit.damage
                    t.cooldown = t.unit.spa
                    if (target.hp <= 0) {
                        enemies.remove(target)
                        player.gold += if (target.isBoss) 180 else 25
                    }
                }
            }
        }
    }

    private fun drawGame() {
        val canvas = holder.lockCanvas() ?: return
        try {
            canvas.drawColor(Color.parseColor("#0A0E17"))

            // Partículas de Ano Novo
            paint.style = Paint.Style.FILL
            for ((fx, fy, fColor) in fireworksBg) {
                paint.color = fColor
                paint.alpha = 90
                canvas.drawCircle(fx, fy, 4f, paint)
            }
            paint.alpha = 255

            // Caminho 2D
            paint.color = Color.parseColor("#1F2937")
            paint.strokeWidth = 65f
            paint.style = Paint.Style.STROKE
            val path = Path()
            if (waypoints.isNotEmpty()) {
                path.moveTo(waypoints[0].x, waypoints[0].y)
                for (i in 1 until waypoints.size) path.lineTo(waypoints[i].x, waypoints[i].y)
            }
            canvas.drawPath(path, paint)

            // Torres
            paint.style = Paint.Style.FILL
            for (t in towers) {
                paint.color = Color.argb(28, 255, 255, 255)
                canvas.drawCircle(t.x, t.y, t.unit.range, paint)

                if (t.unit.evoStage > 0) {
                    paint.color = if (t.unit.evoStage == 2) Color.CYAN else Color.YELLOW
                    canvas.drawCircle(t.x, t.y, 38f + (t.unit.evoStage * 6), paint)
                }

                paint.color = t.unit.rarity.color
                canvas.drawCircle(t.x, t.y, 30f, paint)

                paint.color = Color.WHITE
                paint.textSize = 23f
                canvas.drawText("${t.unit.name} [PWR ${t.unit.power}]", t.x - 75f, t.y - 45f, paint)
            }

            // Inimigos
            for (e in enemies) {
                paint.color = if (e.isBoss) Color.MAGENTA else Color.RED
                val radius = if (e.isBoss) 38f else 22f
                canvas.drawCircle(e.x, e.y, radius, paint)

                paint.color = Color.GREEN
                val hpRatio = (e.hp / e.maxHp).toFloat().coerceIn(0f, 1f)
                canvas.drawRect(e.x - 30f, e.y - radius - 15f, e.x - 30f + (60f * hpRatio), e.y - radius - 7f, paint)
            }

            // HUD Superior
            paint.color = Color.parseColor("#111827")
            canvas.drawRect(0f, 0f, width.toFloat(), 110f, paint)

            paint.color = Color.WHITE
            paint.textSize = 28f
            canvas.drawText(
                "Wave: $wave | Ouro: ${player.gold} | Gemas: ${player.gems} | Fogos 2027: ${player.fireworkTokens} | Shards: ${player.evoShards} | Tokens: ${player.traitTokens}",
                25f, 44f, paint
            )

            val currentUnit = player.inventory[selectedUnitIndex]
            paint.color = currentUnit.rarity.color
            canvas.drawText(
                "Selecionado: ${currentUnit.name} | PWR: ${currentUnit.power} | Traço: ${currentUnit.trait.title} | $statusMessage",
                25f, 88f, paint
            )

            // Botões
            drawButton(canvas, btnNextUnitRect, "Trocar (${selectedUnitIndex + 1}/${player.inventory.size})", Color.parseColor("#374151"))
            drawButton(canvas, btnEvolveRect, "Evoluir (${currentUnit.getEvoCost().first}G/${currentUnit.getEvoCost().second}S)", Color.parseColor("#D97706"))
            drawButton(canvas, btnTraitRect, "Roletar Traço (1 Token)", Color.parseColor("#7C3AED"))
            drawButton(canvas, btnSummonRect, "Banner 2027 (150 Fogos)", Color.parseColor("#0891B2"))

        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    private fun drawButton(canvas: Canvas, rect: RectF, text: String, bgColor: Int) {
        paint.color = bgColor
        canvas.drawRoundRect(rect, 16f, 16f, paint)
        paint.color = Color.WHITE
        paint.textSize = 24f
        canvas.drawText(text, rect.left + 16f, rect.centerY() + 8f, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val x = event.x
            val y = event.y
            val currentUnit = player.inventory[selectedUnitIndex]

            when {
                btnNextUnitRect.contains(x, y) -> {
                    selectedUnitIndex = (selectedUnitIndex + 1) % player.inventory.size
                }
                btnEvolveRect.contains(x, y) -> {
                    if (currentUnit.evolve(player)) {
                        statusMessage = "EVOLUIU! Novo Power: ${currentUnit.power}!"
                    } else {
                        statusMessage = "Precisa de mais Ouro/Shards ou já é ULTRA!"
                    }
                }
                btnTraitRect.contains(x, y) -> {
                    if (currentUnit.rerollTrait(player)) {
                        statusMessage = "Novo Traço: ${currentUnit.trait.title} (PWR ${currentUnit.power})"
                    } else {
                        statusMessage = "Sem Trait Tokens!"
                    }
                }
                btnSummonRect.contains(x, y) -> {
                    val summoned = EventManager.summonNewYear(player)
                    if (summoned != null) {
                        selectedUnitIndex = player.inventory.lastIndex
statusMessage = "INVOCOU: ${summoned.name} (${summoned.rarity.title})!"
} else {
statusMessage = "Precisa de 150 Fogos 2027!"
}
}
y > 120f && y < height - 145f -> {
if (player.gold >= 200) {
player.gold -= 200
towers.add(PlacedTower(currentUnit, x, y))
statusMessage = "${currentUnit.name} posicionado!"
} else {
statusMessage = "Precisa de 200 Ouro para posicionar!"
}
}
}
}
return true
}
}
