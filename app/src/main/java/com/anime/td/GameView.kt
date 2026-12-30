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

    init { holder.addCallback(this) }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val w = width.toFloat()
        val h = height.toFloat()
        waypoints.apply {
            clear()
            add(PointF(0f, h * 0.32f)); add(PointF(w * 0.28f, h * 0.32f))
            add(PointF(w * 0.28f, h * 0.72f)); add(PointF(w * 0.72f, h * 0.72f))
            add(PointF(w * 0.72f, h * 0.32f)); add(PointF(w, h * 0.32f))
        }
        sakuraTrees.apply {
            clear()
            add(PointF(w * 0.12f, h * 0.56f)); add(PointF(w * 0.50f, h * 0.45f)); add(PointF(w * 0.86f, h * 0.58f))
        }
        val tabW = 175f
        tabBattleRect.set(w - tabW * 3 - 55f, 18f, w - tabW * 2 - 42f, 86f)
        tabUnitsRect.set(w - tabW * 2 - 32f, 18f, w - tabW - 19f, 86f)
        tabBannerRect.set(w - tabW - 9f, 18f, w - 12f, 86f)
        codeBtnRect.set(tabBattleRect.left - 170f, 18f, tabBattleRect.left - 12f, 86f)

        isPlaying = true
        thread = Thread(this).also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) { isPlaying = false; thread?.join() }

    override fun run() {
        while (isPlaying) {
            val now = System.nanoTime()
            val dt = ((now - lastFrameTime) / 1_000_000_000.0).coerceAtMost(0.05).toFloat()
            lastFrameTime = now
            update(dt)
            drawScreen()
        }
    }

    private fun showToast(msg: String) { toastText = msg; toastTimer = 3.5f }

    private fun spawnExplosion(x: Float, y: Float, color: Int, count: Int = 14) {
        repeat(count) {
            val ang = Random.nextDouble(0.0, Math.PI * 2)
            val spd = Random.nextFloat() * 230f + 60f
            particles.add(Particle(x, y, (cos(ang) * spd).toFloat(), (sin(ang) * spd).toFloat(), color, 1f))
        }
    }
    private fun update(dt: Float) {
        if (toastTimer > 0) toastTimer -= dt
        particles.removeAll { it.x += it.vx * dt; it.y += it.vy * dt; it.life -= dt * 1.8f; it.life <= 0 }
        floatingTexts.removeAll { it.y -= 55f * dt; it.life -= dt * 1.3f; it.life <= 0 }

        if (enemiesToSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0) {
                val isBoss = (enemiesToSpawn == 1 && wave % 5 == 0)
                val hp = (120.0 * Math.pow(1.38, wave.toDouble())) * (if (isBoss) 6.0 else 1.0)
                enemies.add(Enemy(waypoints[0].x, waypoints[0].y, hp, hp, if (isBoss) 80f else 130f, 1, isBoss))
                enemiesToSpawn--; spawnTimer = 0.95
            }
        } else if (enemies.isEmpty()) {
            player.claimWaveReward(wave)
            showToast("WAVE $wave CONCLUÍDA! +Ouro, +Gemas e +${wave * 60} Fogos 2027!")
            wave++; enemiesToSpawn = 6 + wave
        }

        val eIter = enemies.iterator()
        while (eIter.hasNext()) {
            val e = eIter.next()
            if (e.pathIndex >= waypoints.size) {
                player.baseHp = (player.baseHp - (if (e.isBoss) 25 else 5)).coerceAtLeast(0)
                eIter.remove(); continue
            }
            val t = waypoints[e.pathIndex]
            val dist = hypot(t.x - e.x, t.y - e.y)
            if (dist < 12f) e.pathIndex++ else {
                e.x += ((t.x - e.x) / dist) * e.speed * dt
                e.y += ((t.y - e.y) / dist) * e.speed * dt
            }
        }

        for (t in towers) {
            if (t.attackAnimTimer > 0) t.attackAnimTimer -= dt
            if (t.skillCooldown > 0) t.skillCooldown -= dt
            if (t.cooldown > 0) t.cooldown -= dt
            if (t.cooldown <= 0) {
                val target = enemies.firstOrNull { hypot(it.x - t.x, it.y - t.y) <= t.unit.range }
                if (target != null) {
                    target.hp -= t.currentDmg
                    t.cooldown = t.unit.spa; t.attackAnimTimer = 0.22f
                    t.lastTargetX = target.x; t.lastTargetY = target.y
                    spawnExplosion(target.x, target.y, t.unit.rarity.color, 7)
                    floatingTexts.add(FloatingText(target.x, target.y - 30f, "-${t.currentDmg.toInt()}", t.unit.rarity.color))
                    if (target.hp <= 0) {
                        spawnExplosion(target.x, target.y, Color.YELLOW, 18)
                        enemies.remove(target); player.gold += if (target.isBoss) 240 else 30
                    }
                }
            }
        }
    }

    private fun drawScreen() {
        val canvas = holder.lockCanvas() ?: return
        try {
            val w = width.toFloat(); val h = height.toFloat()
            canvas.drawColor(Color.parseColor("#0D1321"))
            when (currentTab) {
                ScreenTab.BATTLE -> MapRenderer.drawBattle(canvas, w, h, player, waypoints, sakuraTrees, towers, enemies, floatingTexts, selectedUnitIndex, selectedPlacedTower, actionBtn1, actionBtn2)
                ScreenTab.UNITS -> MapRenderer.drawUnits(canvas, w, h, player, selectedUnitIndex, actionBtn1, actionBtn2)
                ScreenTab.BANNER -> MapRenderer.drawBanner(canvas, w, h, lastSummonedList, actionBtn1, actionBtn2)
            }
            paint.style = Paint.Style.FILL
            for (p in particles) {
                paint.color = p.color; paint.alpha = (p.life * 255).toInt().coerceIn(0, 255)
                val sz = 8f * p.life
                canvas.drawRect(p.x - sz, p.y - sz, p.x + sz, p.y + sz, paint)
            }
            paint.alpha = 255
            MapRenderer.drawTopBar(canvas, w, player, wave, currentTab, codeBtnRect, tabBattleRect, tabUnitsRect, tabBannerRect)

            if (toastTimer > 0) {
                paint.color = Color.argb(230, 15, 23, 42)
                val tw = paint.measureText(toastText)
                canvas.drawRect(w / 2f - tw / 2f - 25f, 114f, w / 2f + tw / 2f + 25f, 160f, paint)
                paint.color = Color.WHITE; paint.textSize = 25f
                canvas.drawText(toastText, w / 2f - tw / 2f, 145f, paint)
            }
        } finally { holder.unlockCanvasAndPost(canvas) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_DOWN) return true
        val x = event.x; val y = event.y

        if (codeBtnRect.contains(x, y)) {
            if (!player.codeRedeemed) {
                player.codeRedeemed = true; player.fireworkTokens += 1000; player.traitTokens += 5; player.evoShards += 10
                spawnExplosion(codeBtnRect.centerX(), codeBtnRect.centerY(), Color.GREEN, 25)
                showToast("CÓDIGO 2027 RESGATADO! +1000 Fogos, +5 Tokens, +10 Shards!")
            } else showToast("Código 2027 já resgatado!")
            return true
        }
        if (tabBattleRect.contains(x, y)) { currentTab = ScreenTab.BATTLE; return true }
        if (tabUnitsRect.contains(x, y)) { currentTab = ScreenTab.UNITS; return true }
        if (tabBannerRect.contains(x, y)) { currentTab = ScreenTab.BANNER; return true }

        when (currentTab) {
            ScreenTab.BATTLE -> {
                val sel = selectedPlacedTower
                if (sel != null) {
                    if (actionBtn1.contains(x, y)) {
                        if (player.gold >= sel.upgradeCost) {
                            player.gold -= sel.upgradeCost; sel.matchLevel++
                            spawnExplosion(sel.x, sel.y, Color.GREEN, 18)
                            showToast("${sel.unit.name} subiu para Lv.${sel.matchLevel}!")
                        } else showToast("Ouro insuficiente!")
                        return true
                    }
                    if (actionBtn2.contains(x, y)) {
                        if (sel.skillCooldown <= 0) {
                            sel.skillCooldown = 12.0
                            val dmg = sel.currentDmg * 4.5
                            enemies.filter { hypot(it.x - sel.x, it.y - sel.y) <= sel.unit.range * 1.4f }.forEach { e ->
                                e.hp -= dmg; spawnExplosion(e.x, e.y, sel.unit.rarity.color, 16)
                                floatingTexts.add(FloatingText(e.x, e.y - 35f, "SKILL -${dmg.toInt()}!", Color.CYAN))
                            }
                            enemies.removeAll { if (it.hp <= 0) { player.gold += 35; true } else false }
                            showToast("${sel.unit.skillName.uppercase()}!")
                        } else showToast("Skill recarregando (${sel.skillCooldown.toInt()}s)!")
                        return true
                    }
                }
                if (y > height - 120f) {
                    val vis = player.inventory.takeLast(4)
                    val slot = ((x - 20f) / 215f).toInt()
                    if (slot in vis.indices) { selectedUnitIndex = (player.inventory.size - vis.size).coerceAtLeast(0) + slot; selectedPlacedTower = null }
                    return true
                }
                if (y in 108f..(height - 125f)) {
                    val ex = towers.firstOrNull { hypot(it.x - x, it.y - y) < 48f }
                    if (ex != null) { selectedPlacedTower = ex; showToast("Selecionado: ${ex.unit.name} (Lv.${ex.matchLevel})") }
                    else if (player.gold >= 200) {
                        val u = player.inventory[selectedUnitIndex]; player.gold -= 200
                        PlacedTower(u, x, y).also { towers.add(it); selectedPlacedTower = it; spawnExplosion(x, y, u.rarity.color, 14) }
                    } else showToast("Precisa de 200 Ouro!")
                }
            }
            ScreenTab.UNITS -> {
                val u = player.inventory[selectedUnitIndex]
                if (x < width * 0.48f && y > 190f) {
                    val vis = player.inventory.takeLast(5)
                    val idx = ((y - 190f) / 95f).toInt()
                    if (idx in vis.indices) selectedUnitIndex = (player.inventory.size - vis.size).coerceAtLeast(0) + idx
                } else if (actionBtn1.contains(x, y)) {
                    if (u.evolve(player)) { spawnExplosion(width * 0.74f, 235f, Color.YELLOW, 28); showToast("EVOLUIU PARA ${u.name.uppercase()}!") }
                    else showToast("Sem Ouro/Shards ou já no máximo!")
                } else if (actionBtn2.contains(x, y)) {
                    if (u.rerollTrait(player)) { spawnExplosion(width * 0.74f, 235f, u.trait.color, 22); showToast("Novo Traço: ${u.trait.title}!") }
                    else showToast("Sem Trait Tokens!")
                }
            }
            ScreenTab.BANNER -> {
                if (actionBtn1.contains(x, y)) {
                    EventManager.summonOne(player)?.let {
                        lastSummonedList = listOf(it); selectedUnitIndex = player.inventory.lastIndex
                        spawnExplosion(width / 2f, 350f, it.rarity.color, 35); showToast("INVOCOU: ${it.name}!")
                    } ?: showToast("Precisa de 150 Fogos 2027!")
                } else if (actionBtn2.contains(x, y)) {
                    EventManager.summonFive(player)?.let {
                        lastSummonedList = it; selectedUnitIndex = player.inventory.lastIndex
                        spawnExplosion(width / 2f, 350f, Color.CYAN, 55); showToast("MULTI 5x CONCLUÍDO!")
                    } ?: showToast("Precisa de 700 Fogos 2027!")
                }
            }
        }
        return true
    }
}
