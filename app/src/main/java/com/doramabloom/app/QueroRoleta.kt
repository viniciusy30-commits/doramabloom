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
    col.setPadding(dp(14), dp(10), dp(14), dp(16))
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
    val name = label("Toque em girar", 19f, Palette.text, true, true)
    name.gravity = Gravity.CENTER
    name.minHeight = dp(66)
    name.setPadding(dp(16), dp(8), dp(16), dp(8))
    name.background = roundRect(Palette.card, dp(22).toFloat(), gold.mid, dp(3))
    col.addView(name, lin(MATCH, WRAP))
    val button = bigPill("Girar a roleta", Palette.pink, Color.WHITE, 17f, "heart")
    button.background = gradient(Palette.pink, QUERO_TINT, dp(28).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT)
    button.gravity = Gravity.CENTER
    button.pressable(0.95f)
    col.addView(button, lin(MATCH, WRAP, t = 12))

    fun start() {
        if (wheel.isSpinning) return
        button.isEnabled = false
        button.alpha = 0.6f
        wheel.spin()
    }
    button.setOnClickListener { start() }
    wheel.setOnClickListener { start() }
    wheel.onPass = { name.text = it.title }
    wheel.onWinner = { d ->
        button.isEnabled = true
        button.alpha = 1f
        name.text = d.title
        name.pop(1.12f)
        val a = Atmosphere.ofDrama(d)
        petals.setTheme(a.icons, a.tints)
        root.postDelayed({
            if (dialog.isShowing) showQueroPrize(root, d, { dialog.dismiss(); onOpen(d, items) }) { start() }
        }, 700L)
    }
    dialog.setContentView(root)
    dialog.show()
}

private fun Context.showQueroPrize(root: FrameLayout, d: Drama, onOpen: () -> Unit, onAgain: () -> Unit) {
    val g = Genres.byKey(d.genre)
    val gold = Metal.tone(1)
    val veil = FrameLayout(this)
    veil.setBackgroundColor(Color.argb(190, 30, 10, 35))
    veil.isClickable = true
    val card = LinearLayout(this)
    card.orientation = LinearLayout.VERTICAL
    card.gravity = Gravity.CENTER_HORIZONTAL
    card.setPadding(dp(16), dp(10), dp(16), dp(16))
    card.background = roundRect(Palette.card, dp(30).toFloat(), gold.mid, dp(4))
    card.addView(CrownView(this, 1, g.primary), lin(dp(72), dp(48)))
    card.addView(label("O destino escolheu", 13f, g.primary, true), lin(WRAP, WRAP, t = 2))

    // capa: ocupa um terço da altura, para tudo caber sem rolar
    val h = (resources.displayMetrics.heightPixels * 0.33f).toInt()
    val frame = FrameLayout(this)
    frame.background = gradient(gold.hi, gold.lo, dp(22).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.TL_BR)
    frame.setPadding(dp(5), dp(5), dp(5), dp(5))
    val cover = CoverView(this, 18)
    cover.bind(d, h * 2 / 3)
    frame.addView(cover, FrameLayout.LayoutParams(MATCH, MATCH))
    frame.addView(ShineOverlay(this, 0f), FrameLayout.LayoutParams(MATCH, MATCH))
    card.addView(frame, lin(h * 2 / 3, h, t = 8))

    val title = label(d.title, 21f, Palette.text, true, true)
    title.gravity = Gravity.CENTER
    card.addView(title, lin(MATCH, WRAP, t = 10))
    val tags = FlowLayout(this)
    tags.center = true
    tags.hGap = dp(6)
    tags.vGap = dp(6)
    tags.addView(vividPill(g.label, g.icon, g.colors, 11f))
    for (sm in Streamings.parse(d.platform).take(2)) tags.addView(streamChip(sm, 11f))
    card.addView(tags, lin(MATCH, WRAP, t = 8))
    val eps = totalEps(d)
    val meta = LinearLayout(this)
    meta.addView(queroMetaCell("PAÍS", d.country.ifBlank { "?" }), lin(0, WRAP, 1f, r = 3))
    meta.addView(queroMetaCell("ANO", normalizeYears(d.year).ifBlank { "?" }), lin(0, WRAP, 1f, l = 3, r = 3))
    meta.addView(queroMetaCell("EPISÓDIOS", if (d.kind == "filme") "Filme" else if (eps > 0) eps.toString() else "?"), lin(0, WRAP, 1f, l = 3))
    card.addView(meta, lin(MATCH, WRAP, t = 10))

    val open = bigPill("Abrir ficha", g.primary, Color.WHITE, 14f, "bookmark")
    open.gravity = Gravity.CENTER
    open.setOnClickListener { onOpen() }
    card.addView(open, lin(MATCH, WRAP, t = 12))
    val again = pill("Girar de novo", Palette.pinkSoft, Palette.pinkDark, 13f, "replay")
    again.setOnClickListener { root.removeView(veil); onAgain() }
    card.addView(again, lin(WRAP, WRAP, t = 8))

    veil.addView(card, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER).apply { setMargins(dp(22), 0, dp(22), 0) })
    veil.addView(QueroConfetti(this, g.primary), FrameLayout.LayoutParams(MATCH, MATCH))
    root.addView(veil, FrameLayout.LayoutParams(MATCH, MATCH))
    veil.alpha = 0f
    veil.animate().alpha(1f).setDuration(250).start()
    card.pop(1.08f)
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
    private val n = min(items.size, 12).coerceAtLeast(1)
    private val step = 360f / n
    private var slots = items.shuffled().take(n).toMutableList()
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
    private var winner = 0
    private var last = -1

    private fun under() = (((360f - angle % 360f) % 360f) / step).toInt() % n

    private val tick = object : Runnable {
        override fun run() {
            val t = ((android.os.SystemClock.uptimeMillis() - startTime) / 5800f).coerceAtMost(1f)
            angle = from + (to - from) * (1f - (1f - t) * (1f - t) * (1f - t))
            val u = under()
            if (u != last) {
                last = u
                onPass?.invoke(slots[u])
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            }
            if (t < 1f) postOnAnimation(this) else {
                isSpinning = false
                onWinner?.invoke(slots[winner])
            }
        }
    }

    fun spin() {
        if (isSpinning) return
        // escolhe na lista inteira e monta as fatias com o sorteado dentro
        val chosen = items.random()
        winner = java.util.Random().nextInt(n)
        slots = items.filter { it.id != chosen.id }.shuffled().take(n - 1).toMutableList()
        slots.add(winner, chosen)
        from = angle
        to = -(winner + 0.5f) * step + 360f * ceil((angle + 2160f + (winner + 0.5f) * step) / 360f)
        startTime = android.os.SystemClock.uptimeMillis()
        isSpinning = true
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
        val outer = min(width, height) / 2f - dp(16)
        val r = outer - dp(20)
        val gold = Metal.tone(1)
        val time = (android.os.SystemClock.uptimeMillis() % 100000L) / 1000f
        // halo, aro dourado e aro rosa
        p.shader = android.graphics.RadialGradient(cx, cy, outer + dp(16), intArrayOf(Color.WHITE, Color.argb(150, 255, 180, 215), Color.TRANSPARENT), floatArrayOf(0.7f, 0.88f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, outer + dp(16), p)
        p.shader = LinearGradient(cx - outer, cy - outer, cx + outer, cy + outer, intArrayOf(gold.hi, gold.mid, gold.lo, gold.hi, gold.mid), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, outer, p)
        p.shader = null
        p.color = Palette.pinkDark
        c.drawCircle(cx, cy, outer - dp(4), p)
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
            if (n == 1) wedge.addCircle(cx, cy, r, Path.Direction.CW) else {
                wedge.moveTo(cx, cy)
                wedge.arcTo(oval, -90f - step / 2f, step)
                wedge.close()
            }
            c.clipPath(wedge)
            p.color = mixColor(g.primary, Color.WHITE, if (i % 2 == 0) 0.72f else 0.84f)
            c.drawPaint(p)
            val half = if (n < 3) r else r * sin(Math.toRadians((step / 2f).toDouble())).toFloat()
            val bmp = if (d.cover.isNotEmpty()) Covers.load(d.cover, dp(150)) else null
            if (bmp != null) {
                dst.set(cx - half, cy - r, cx + half, cy)
                val w = min(bmp.width, (bmp.height * dst.width() / dst.height()).toInt()).coerceAtLeast(1)
                val h = min(bmp.height, (w * dst.height() / dst.width()).toInt()).coerceAtLeast(1)
                src.set((bmp.width - w) / 2, (bmp.height - h) / 2, (bmp.width + w) / 2, (bmp.height + h) / 2)
                c.drawBitmap(bmp, src, dst, p)
            } else {
                c.rotate(-90f, cx, cy)
                p.color = Color.parseColor("#6B2E48")
                p.textAlign = Paint.Align.RIGHT
                p.typeface = android.graphics.Typeface.DEFAULT_BOLD
                p.textSize = r * 0.075f
                val text = TextUtils.ellipsize(d.title, android.text.TextPaint(p), r * 0.67f, TextUtils.TruncateAt.END).toString()
                c.drawText(text, cx + r - dp(10), cy + p.textSize * 0.35f, p)
            }
            c.restore()
        }
        // divisórias douradas com pedrinhas
        for (i in 0 until n) {
            val a = Math.toRadians((i * step - 90f).toDouble())
            val x = cx + cos(a).toFloat() * r
            val y = cy + sin(a).toFloat() * r
            p.color = gold.mid
            p.strokeWidth = dp(3).toFloat()
            c.drawLine(cx, cy, x, y, p)
            p.color = Color.WHITE
            c.drawCircle(x, y, dp(5).toFloat(), p)
            p.color = Palette.pink
            c.drawCircle(x, y, dp(3).toFloat(), p)
        }
        c.restore()

        // lâmpadas correndo pelo aro
        val phase = (time * if (isSpinning) 14f else 3f).toInt()
        for (i in 0 until 32) {
            val a = Math.toRadians(i * 11.25)
            val x = cx + cos(a).toFloat() * (outer - dp(12))
            val y = cy + sin(a).toFloat() * (outer - dp(12))
            val on = (i + phase) % 4 < 2
            p.color = Color.argb(if (on) 90 else 0, 255, 240, 170)
            c.drawCircle(x, y, dp(8).toFloat(), p)
            p.color = if (on) Color.WHITE else gold.mid
            c.drawCircle(x, y, dp(4).toFloat(), p)
        }
        // miolo com coração batendo
        p.color = gold.mid
        c.drawCircle(cx, cy, r * 0.22f, p)
        p.color = Color.WHITE
        c.drawCircle(cx, cy, r * 0.19f, p)
        p.color = Palette.pink
        c.drawCircle(cx, cy, r * 0.155f, p)
        kit.icon(c, "heart", Color.WHITE, cx, cy, r * 0.19f * (1f + 0.08f * sin(time * 4f)), 0f)
        // ponteiro
        val top = cy - outer - dp(12)
        wedge.rewind()
        wedge.moveTo(cx, top + dp(52))
        wedge.cubicTo(cx - dp(34), top + dp(20), cx - dp(20), top - dp(6), cx, top + dp(8))
        wedge.cubicTo(cx + dp(20), top - dp(6), cx + dp(34), top + dp(20), cx, top + dp(52))
        p.color = Palette.pinkDark
        c.drawPath(wedge, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp(3).toFloat()
        p.color = gold.hi
        c.drawPath(wedge, p)
        p.style = Paint.Style.FILL
        kit.icon(c, "sparkle", Color.WHITE, cx, top + dp(20), dp(18).toFloat(), time * 40f)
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
