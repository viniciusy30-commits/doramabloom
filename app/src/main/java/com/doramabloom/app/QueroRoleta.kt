package com.doramabloom.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Roleta em tela cheia: tudo cabe sem rolar; o resultado aparece por cima, com festa. */
fun Context.showQueroRoleta(items: List<Drama>, onOpen: (Drama, List<Drama>) -> Unit) {
    if (items.isEmpty()) return
    val dialog = android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar)
    val root = FrameLayout(this)
    root.fitsSystemWindows = true
    // mesmo fundo das outras telas: degradê claro/escuro do tema com pétalas
    root.background = gradient(Palette.bgTop, Palette.bgBottom, 0f)
    val petals = PetalsView(this, listOf("petal", "blossom", "sparkle"), Palette.pink, 16)
    root.addView(petals, FrameLayout.LayoutParams(MATCH, MATCH))
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.gravity = Gravity.CENTER_HORIZONTAL
    col.setPadding(dp(4), dp(10), dp(4), dp(18))
    root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))

    val close = pill("Fechar", Palette.card, Palette.pinkDark, 12f, "close")
    close.setOnClickListener { dialog.dismiss() }
    col.addView(close, lin(WRAP, WRAP).apply { gravity = Gravity.END })
    val title = label("Roleta do destino", 27f, Palette.pinkDark, true, true)
    title.gravity = Gravity.CENTER
    col.addView(title, lin(MATCH, WRAP))

    val wheel = QueroWheel(this, items)
    col.addView(wheel, lin(MATCH, 0, 1f))

    val gold = Metal.tone(1)
    val name = label("Deslize o dedo na roleta", 19f, Palette.text, true, true)
    name.gravity = Gravity.CENTER
    name.minHeight = dp(72)
    name.setPadding(dp(16), dp(10), dp(16), dp(10))
    name.background = roundRect(Palette.card, dp(24).toFloat(), gold.mid, dp(3))
    col.addView(name, lin(MATCH, WRAP, l = 8, r = 8))

    wheel.onPass = { name.text = it.title }
    wheel.onWinner = { d ->
        name.text = d.title
        name.pop(1.12f)
        val a = Atmosphere.ofDrama(d)
        petals.setTheme(a.icons, a.tints)
        root.postDelayed({
            if (dialog.isShowing) showQueroPrize(root, d, { dialog.dismiss(); onOpen(d, items) }) { wheel.locked = false }
        }, 700L)
    }
    dialog.setContentView(root)
    dialog.show()
}

/** Botão com ícone e texto juntos, bem no meio. */
private fun Context.queroButton(text: String, icon: String, bg: android.graphics.drawable.Drawable, fg: Int, onClick: () -> Unit): View {
    val b = LinearLayout(this)
    b.gravity = Gravity.CENTER
    b.background = bg
    b.setPadding(dp(16), dp(13), dp(16), dp(13))
    b.addView(IconView(this, icon, fg, 20), lin(WRAP, WRAP, r = 8))
    b.addView(label(text, 15f, fg, true), lin(WRAP, WRAP))
    b.setOnClickListener { onClick() }
    b.pressable(0.96f)
    return b
}

private fun Context.showQueroPrize(root: FrameLayout, d: Drama, onOpen: () -> Unit, onBack: () -> Unit) {
    val g = Genres.byKey(d.genre)
    val veil = FrameLayout(this)
    veil.background = gradient(g.soft, Palette.bgBottom, 0f)
    veil.isClickable = true
    veil.addView(PetalsView(this, g.petals, g.primary, 18), FrameLayout.LayoutParams(MATCH, MATCH))
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.gravity = Gravity.CENTER_HORIZONTAL
    col.setPadding(dp(14), dp(10), dp(14), dp(14))
    veil.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))

    col.addView(CrownView(this, 1, g.primary), lin(dp(66), dp(44)))
    col.addView(label("O destino escolheu", 15f, g.dark, true, true), lin(WRAP, WRAP))

    // a mesma capa viva da Estante: cena animada do gênero em volta
    val hero = FrameLayout(this)
    val radius = dp(30).toFloat()
    hero.outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: View, o: android.graphics.Outline) {
            o.setRoundRect(0, 0, v.width, v.height, radius)
        }
    }
    hero.clipToOutline = true
    hero.background = roundRect(g.soft, radius)
    val cover = CoverView(this, 0, true)
    cover.bind(d, resources.displayMetrics.widthPixels)
    hero.addView(cover, FrameLayout.LayoutParams(MATCH, MATCH))
    val aura = AuraView(this, cover)
    aura.setGenre(g)
    hero.addView(aura, FrameLayout.LayoutParams(MATCH, MATCH))
    col.addView(hero, lin(MATCH, 0, 1f, t = 8))

    val seal = SealView(this)
    seal.set(g)
    col.addView(seal, lin(dp(58), dp(58), t = 6))
    val title = label(d.title, 24f, Palette.text, true, true)
    title.gravity = Gravity.CENTER
    col.addView(title, lin(MATCH, WRAP, t = 2))

    val tags = FlowLayout(this)
    tags.center = true
    tags.hGap = dp(6)
    tags.vGap = dp(6)
    tags.addView(vividPill(g.label, g.icon, g.colors, 11f))
    for (key in shelfPick(d).filter { it != d.genre }.take(3)) {
        if (OtherGenres.exists(key)) tags.addView(otherPill(OtherGenres.byKey(key), 11f))
        else Genres.byKey(key).let { tags.addView(vividPill(it.label, it.icon, it.colors, 11f)) }
    }
    for (sm in Streamings.parse(d.platform).take(2)) tags.addView(streamChip(sm, 11f))
    col.addView(tags, lin(MATCH, WRAP, t = 6))

    val eps = totalEps(d)
    val meta = LinearLayout(this)
    meta.addView(queroMetaCell("PAÍS", d.country.ifBlank { "Não informado" }), lin(0, WRAP, 1f, r = 3))
    meta.addView(queroMetaCell("ANO", normalizeYears(d.year).ifBlank { "Não informado" }), lin(0, WRAP, 1f, l = 3, r = 3))
    meta.addView(queroMetaCell("EPISÓDIOS", if (d.kind == "filme") "Filme" else if (eps > 0) eps.toString() else "Não informado"), lin(0, WRAP, 1f, l = 3))
    col.addView(meta, lin(MATCH, WRAP, t = 8))
    if (d.synopsis.isNotBlank()) {
        val syn = label(d.synopsis.trim(), 12f, Palette.muted)
        syn.gravity = Gravity.CENTER
        syn.maxLines = 2
        syn.ellipsize = TextUtils.TruncateAt.END
        col.addView(syn, lin(MATCH, WRAP, t = 6))
    }

    val main = gradient(g.primary, g.deep, dp(26).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT)
    col.addView(queroButton("Abrir ficha", "bookmark", main, Color.WHITE, onOpen), lin(MATCH, WRAP, t = 10))
    val soft = roundRect(Palette.card, dp(26).toFloat(), g.primary, dp(2))
    col.addView(queroButton("Voltar para a roleta", "replay", soft, g.dark) { root.removeView(veil); onBack() }, lin(MATCH, WRAP, t = 8))

    veil.addView(QueroConfetti(this, g.primary), FrameLayout.LayoutParams(MATCH, MATCH))
    root.addView(veil, FrameLayout.LayoutParams(MATCH, MATCH))
    veil.alpha = 0f
    veil.animate().alpha(1f).setDuration(350).start()
    hero.pop(1.06f)
}

/** Explosão de corações, flores e brilhos, seguida de uma chuva que continua. */
private class QueroConfetti(ctx: Context, private val tint: Int) : View(ctx) {
    private val kit = SceneKit(resources.displayMetrics.density)
    private val start = android.os.SystemClock.uptimeMillis()
    private val icons = listOf("heart", "sparkle", "blossom", "star", "petal")

    override fun onDraw(c: Canvas) {
        val t = (android.os.SystemClock.uptimeMillis() - start) / 1000f
        val colors = intArrayOf(tint, Palette.pink, Color.WHITE, Metal.tone(1).mid, QUERO_TINT)
        for (i in 0 until 70) {
            val a = i * 2.39996f
            val burst = 1f - 1f / (1f + t * 3f)
            val reach = width * (0.25f + (i % 9) * 0.05f)
            val x = width / 2f + cos(a) * reach * burst * 1.4f
            val y = height * 0.38f + sin(a) * reach * burst * 1.6f + t * t * dp(14) * (1 + i % 4)
            val fallY = if (y > height) (y % height) else y
            kit.icon(c, icons[i % icons.size], colors[i % colors.size], x, fallY, dp(9 + i % 4 * 4).toFloat(), t * 90f + i * 37f)
        }
        if (t < 7f) postInvalidateOnAnimation()
    }
}

/** Roleta com as capas nas fatias. Mostra até 12 por vez; o sorteio vale para a lista inteira. */
private class QueroWheel(ctx: Context, private val items: List<Drama>) : View(ctx) {
    var isSpinning = false
        private set
    var onPass: ((Drama) -> Unit)? = null
    var onWinner: ((Drama) -> Unit)? = null
    /** Com poucos doramas, eles se repetem para a roleta ficar cheia. */
    private val n = if (items.size >= 8) min(items.size, 12) else items.size * ((7 + items.size) / items.size)
    private val step = 360f / n
    private var slots: List<Drama> = items.shuffled().let { list -> List(n) { list[it % list.size] } }
    var locked = false
    private val kit = SceneKit(resources.displayMetrics.density)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val oval = RectF()
    private val wedge = Path()
    private val src = android.graphics.Rect()
    private val dst = RectF()
    private var angle = 0f
    private var from = 0f
    private var to = 0f
    private var startTime = 0L
    private var duration = 5800f
    private var winner = 0
    private var last = -1
    private var touchAngle = 0f
    private var touchTime = 0L
    private var speed = 0f

    init {
        contentDescription = "Roleta: deslize o dedo para girar"
        // usado só pelo leitor de tela; o toque normal gira deslizando
        setOnClickListener { spin(1f, 0f) }
    }

    private fun under() = (((360f - angle % 360f) % 360f) / step).toInt() % n

    private fun passed() {
        val u = under()
        if (u != last) {
            last = u
            onPass?.invoke(slots[u])
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val t = ((android.os.SystemClock.uptimeMillis() - startTime) / duration).coerceAtMost(1f)
            angle = from + (to - from) * (1f - (1f - t) * (1f - t) * (1f - t))
            passed()
            invalidate()
            if (t < 1f) postOnAnimation(this) else {
                isSpinning = false
                onWinner?.invoke(slots[winner])
            }
        }
    }

    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (isSpinning || locked) return true
        val a = Math.toDegrees(kotlin.math.atan2(e.y - height / 2f, e.x - width / 2f).toDouble()).toFloat()
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                touchAngle = a
                touchTime = e.eventTime
                speed = 0f
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                var delta = a - touchAngle
                if (delta > 180f) delta -= 360f
                if (delta < -180f) delta += 360f
                val ms = (e.eventTime - touchTime).coerceAtLeast(1L)
                speed = speed * 0.4f + (delta * 1000f / ms) * 0.6f
                angle += delta
                touchAngle = a
                touchTime = e.eventTime
                passed()
                invalidate()
            }
            android.view.MotionEvent.ACTION_UP -> {
                // dedo parado antes de soltar, ou movimento fraco: não sorteia
                if (e.eventTime - touchTime < 120L && kotlin.math.abs(speed) > 90f) {
                    spin(if (speed > 0f) 1f else -1f, kotlin.math.abs(speed))
                }
            }
        }
        return true
    }

    /** Gira para o lado do deslize: [dir] 1 = horário, -1 = anti-horário. */
    private fun spin(dir: Float, force: Float) {
        if (isSpinning || locked) return
        val chosen = items.random()
        if (items.size > n) {
            val list = items.filter { it.id != chosen.id }.shuffled().take(n - 1).toMutableList()
            list.add(java.util.Random().nextInt(n), chosen)
            slots = list
        }
        winner = slots.indices.filter { slots[it].id == chosen.id }.random()
        duration = 5800f
        val distance = (force * duration / 3000f).coerceIn(1440f, 3600f)
        val stop = -(winner + 0.5f) * step
        from = angle
        val turns = (angle + dir * distance - stop) / 360f
        to = stop + 360f * (if (dir > 0f) ceil(turns) else kotlin.math.floor(turns))
        startTime = android.os.SystemClock.uptimeMillis()
        isSpinning = true
        locked = true
        postOnAnimation(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        isSpinning = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val outer = min(width, height) / 2f - dp(10)
        val r = outer - dp(24)
        val gold = Metal.tone(1)
        val time = (android.os.SystemClock.uptimeMillis() % 100000L) / 1000f
        // renda de bolinhas em volta e aros dourados
        for (i in 0 until 36) {
            val a = Math.toRadians(i * 10.0 + time * 4.0)
            p.color = if (i % 2 == 0) Palette.pink else QUERO_TINT
            c.drawCircle(cx + cos(a).toFloat() * (outer - dp(3)), cy + sin(a).toFloat() * (outer - dp(3)), dp(12).toFloat(), p)
        }
        p.shader = LinearGradient(cx - outer, cy - outer, cx + outer, cy + outer, intArrayOf(gold.hi, gold.mid, gold.lo, gold.hi, gold.mid), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, outer - dp(3), p)
        p.shader = null
        p.color = Palette.pinkDark
        c.drawCircle(cx, cy, outer - dp(8), p)
        p.color = gold.hi
        c.drawCircle(cx, cy, r + dp(4), p)

        oval.set(cx - r, cy - r, cx + r, cy + r)
        c.save()
        c.rotate(angle, cx, cy)
        for (i in 0 until n) {
            val d = slots[i]
            val g = Genres.byKey(d.genre)
            c.save()
            c.rotate((i + 0.5f) * step, cx, cy)
            wedge.rewind()
            wedge.moveTo(cx, cy)
            wedge.arcTo(oval, -90f - step / 2f, step)
            wedge.close()
            c.clipPath(wedge)
            val light = mixColor(g.primary, Color.WHITE, if (i % 2 == 0) 0.25f else 0.5f)
            val deep = mixColor(g.primary, Color.BLACK, if (i % 2 == 0) 0.35f else 0.15f)
            p.shader = android.graphics.RadialGradient(cx, cy, r, deep, light, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, p)
            p.shader = null
            val half = r * sin(Math.toRadians((step / 2f).toDouble())).toFloat()
            val bmp = if (d.cover.isNotEmpty()) Covers.load(d.cover, dp(180)) else null
            if (bmp != null) {
                dst.set(cx - half, cy - r, cx + half, cy)
                val w = min(bmp.width, (bmp.height * dst.width() / dst.height()).toInt()).coerceAtLeast(1)
                val h = min(bmp.height, (w * dst.height() / dst.width()).toInt()).coerceAtLeast(1)
                src.set((bmp.width - w) / 2, (bmp.height - h) / 2, (bmp.width + w) / 2, (bmp.height + h) / 2)
                c.drawBitmap(bmp, src, dst, p)
                // sombra para o nome ler bem em cima da capa
                p.color = Color.argb(70, 0, 0, 0)
                c.drawCircle(cx, cy, r, p)
            }
            // símbolo do gênero na borda e nome ao longo da fatia
            kit.icon(c, g.icon, Color.WHITE, cx, cy - r + dp(20), dp(22).toFloat(), 0f)
            c.rotate(-90f, cx, cy)
            p.color = Color.WHITE
            p.textAlign = Paint.Align.CENTER
            p.typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
            p.textSize = r * 0.095f
            p.setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Color.argb(220, 0, 0, 0))
            val text = TextUtils.ellipsize(d.title, android.text.TextPaint(p), r * 0.55f, TextUtils.TruncateAt.END).toString()
            c.drawText(text, cx + r * 0.54f, cy + p.textSize * 0.35f, p)
            p.clearShadowLayer()
            c.restore()
        }
        for (i in 0 until n) {
            val a = Math.toRadians((i * step - 90f).toDouble())
            val x = cx + cos(a).toFloat() * r
            val y = cy + sin(a).toFloat() * r
            p.color = gold.mid
            p.strokeWidth = dp(4).toFloat()
            c.drawLine(cx, cy, x, y, p)
            p.color = Color.WHITE
            c.drawCircle(x, y, dp(7).toFloat(), p)
            p.color = Palette.pink
            c.drawCircle(x, y, dp(4).toFloat(), p)
        }
        // anel de coraçõezinhos perto do miolo
        for (i in 0 until n) {
            val a = Math.toRadians(((i + 0.5f) * step - 90f).toDouble())
            kit.icon(c, "heart", gold.hi, cx + cos(a).toFloat() * r * 0.27f, cy + sin(a).toFloat() * r * 0.27f, dp(10).toFloat(), 0f)
        }
        c.restore()

        val phase = (time * if (isSpinning) 14f else 3f).toInt()
        for (i in 0 until 40) {
            val a = Math.toRadians(i * 9.0)
            val x = cx + cos(a).toFloat() * (outer - dp(16))
            val y = cy + sin(a).toFloat() * (outer - dp(16))
            val on = (i + phase) % 4 < 2
            p.color = Color.argb(if (on) 100 else 0, 255, 240, 170)
            c.drawCircle(x, y, dp(8).toFloat(), p)
            p.color = if (on) Color.WHITE else gold.mid
            c.drawCircle(x, y, dp(4).toFloat(), p)
        }
        // miolo: flor dourada com coração batendo
        kit.icon(c, "blossom", gold.mid, cx, cy, r * 0.46f, time * 20f)
        p.color = gold.hi
        c.drawCircle(cx, cy, r * 0.17f, p)
        p.color = Color.WHITE
        c.drawCircle(cx, cy, r * 0.15f, p)
        p.color = Palette.pink
        c.drawCircle(cx, cy, r * 0.125f, p)
        kit.icon(c, "heart", Color.WHITE, cx, cy, r * 0.16f * (1f + 0.08f * sin(time * 4f)), 0f)
        // ponteiro em coração
        val top = cy - outer - dp(8)
        wedge.rewind()
        wedge.moveTo(cx, top + dp(58))
        wedge.cubicTo(cx - dp(38), top + dp(22), cx - dp(22), top - dp(6), cx, top + dp(9))
        wedge.cubicTo(cx + dp(22), top - dp(6), cx + dp(38), top + dp(22), cx, top + dp(58))
        p.color = Palette.pinkDark
        c.drawPath(wedge, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp(4).toFloat()
        p.color = gold.hi
        c.drawPath(wedge, p)
        p.style = Paint.Style.FILL
        kit.icon(c, "sparkle", Color.WHITE, cx, top + dp(22), dp(20).toFloat(), time * 40f)
        if (isAttachedToWindow) postInvalidateOnAnimation()
    }
}

private fun Context.queroMetaCell(caption: String, value: String): View {
    val cell = LinearLayout(this)
    cell.orientation = LinearLayout.VERTICAL
    cell.gravity = Gravity.CENTER
    cell.setPadding(dp(5), dp(8), dp(5), dp(8))
    cell.background = roundRect(mixColor(Palette.card, QUERO_TINT, 0.075f), dp(14).toFloat())
    val top = label(caption, 7.5f, QUERO_TINT, true)
    top.gravity = Gravity.CENTER
    cell.addView(top, lin(MATCH, WRAP))
    val bottom = label(value, 9.5f, Palette.text, true)
    bottom.gravity = Gravity.CENTER
    bottom.maxLines = 2
    bottom.ellipsize = TextUtils.TruncateAt.END
    cell.addView(bottom, lin(MATCH, WRAP, t = 3))
    return cell
}
