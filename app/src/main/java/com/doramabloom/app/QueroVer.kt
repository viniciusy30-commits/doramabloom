package com.doramabloom.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Lilás do status Quero ver: a cor da lista de desejos. */
val QUERO_TINT: Int = Color.parseColor("#C38BD8")

/** Marcadores subindo devagar, balançando de leve. */
private class QueroBackdrop(ctx: Context) : View(ctx) {
    private class Mark(val fx: Float, val speed: Float, val phase: Float, val size: Float, val sway: Float, val rot: Float)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val marks: List<Mark>

    init {
        val r = java.util.Random(23L)
        marks = List(14) {
            Mark(
                r.nextFloat(), 0.02f + r.nextFloat() * 0.035f, r.nextFloat(),
                dp(9) + r.nextInt(dp(9)).toFloat(), 0.02f + r.nextFloat() * 0.04f, 18f + r.nextFloat() * 44f
            )
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val t = SystemClock.uptimeMillis() / 1000f
        c.drawColor(Color.TRANSPARENT)
        val top = if (Palette.dark) Color.parseColor("#241A2E") else Color.parseColor("#F5EEF9")
        val bottom = if (Palette.dark) Color.parseColor("#150F1C") else Color.parseColor("#E9DDF2")
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h, top, bottom, android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.style = Paint.Style.FILL
        for (m in marks) {
            val prog = (m.phase + t * m.speed) % 1f
            val x = w * (m.fx + m.sway * Math.sin((t * 0.6f + m.phase * 6f).toDouble()).toFloat())
            val y = h + m.size * 2 - (h + m.size * 4) * prog
            val edge = minOf(prog, 1f - prog)
            p.color = if (Palette.dark) Color.parseColor("#C9A6E0") else Color.parseColor("#A87FC4")
            p.alpha = (100 * minOf(1f, edge * 6f)).toInt()
            val s = m.size
            val path = Path()
            path.moveTo(0f, 0f)
            path.lineTo(s, 0f)
            path.lineTo(s, s * 1.4f)
            path.lineTo(s * 0.5f, s * 1.05f)
            path.lineTo(0f, s * 1.4f)
            path.close()
            c.save()
            c.translate(x - s / 2f, y - s * 0.7f)
            c.rotate(t * m.rot * 0.2f + m.phase * 360f, s / 2f, s * 0.7f)
            c.drawPath(path, p)
            c.restore()
        }
        if (isAttachedToWindow) postInvalidateDelayed(40)
    }
}

/** Aba Quero ver: os doramas que você quer assistir, mais recentes primeiro. */
fun Context.buildQueroVerTab(all: List<Drama>, onOpen: (Drama, List<Drama>) -> Unit): View {
    val root = FrameLayout(this)
    root.addView(QueroBackdrop(this), FrameLayout.LayoutParams(MATCH, MATCH))

    val sv = ScrollView(this)
    sv.isVerticalScrollBarEnabled = false
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.setPadding(dp(16), dp(10), dp(16), dp(28))
    sv.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
    root.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))

    // cabeçalho
    val head = LinearLayout(this)
    head.orientation = LinearLayout.HORIZONTAL
    head.gravity = Gravity.CENTER_VERTICAL
    head.setPadding(dp(16), dp(14), dp(16), dp(14))
    val hb = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(mixColor(QUERO_TINT, Color.WHITE, 0.12f), mixColor(QUERO_TINT, Color.parseColor("#4A3566"), 0.55f))
    )
    hb.cornerRadius = dp(26).toFloat()
    head.background = hb
    val bubble = FrameLayout(this)
    val bg = GradientDrawable()
    bg.shape = GradientDrawable.OVAL
    bg.setColor(Color.argb(70, 255, 255, 255))
    bubble.background = bg
    bubble.addView(IconView(this, "bookmark", Color.WHITE, 26), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    head.addView(bubble, lin(dp(50), dp(50), r = 12))
    val tt = LinearLayout(this)
    tt.orientation = LinearLayout.VERTICAL
    val title = label("Quero ver", 22f, Color.WHITE, true, true)
    title.setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), Color.argb(110, 0, 0, 0))
    tt.addView(title)
    val subText = when (all.size) {
        0 -> "Sua lista de desejos está vazia"
        1 -> "1 dorama na lista"
        else -> all.size.toString() + " doramas na lista"
    }
    tt.addView(label(subText, 12f, Color.argb(225, 255, 255, 255), true), lin(WRAP, WRAP, t = 1))
    head.addView(tt, lin(0, WRAP, 1f))
    col.addView(head, lin(MATCH, WRAP))
    head.riseIn(0L, 12, 360L)

    if (all.isEmpty()) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(dp(22), dp(34), dp(22), dp(30))
        box.background = roundRect(mixColor(Palette.card, QUERO_TINT, 0.08f), dp(26).toFloat(), mixColor(Palette.line, QUERO_TINT, 0.4f), dp(1))
        box.addView(IconView(this, "bookmark", QUERO_TINT, 48))
        box.addView(label("Nenhum dorama na lista", 16f, Palette.text, true, true), lin(WRAP, WRAP, t = 10))
        val m = label("Quando você marcar um dorama como Quero ver na edição, ele aparece aqui — e continua na Estante também.", 12.5f, Palette.muted)
        m.gravity = Gravity.CENTER
        box.addView(m, lin(MATCH, WRAP, t = 6))
        col.addView(box, lin(MATCH, WRAP, t = 16))
        box.riseIn(120L)
        return root
    }

    val shown = all.sortedByDescending { it.addedAt }
    val listBox = LinearLayout(this)
    listBox.orientation = LinearLayout.VERTICAL
    var idx = 0
    for (d in shown) {
        val card = queroCard(d) { onOpen(d, shown) }
        listBox.addView(card, lin(MATCH, WRAP, t = if (idx == 0) 8 else 0, b = 10))
        card.riseIn(minOf(idx, 8) * 45L, 16, 320L)
        idx++
    }
    col.addView(listBox, lin(MATCH, WRAP, t = 8))
    return root
}

/** Cartão de um "quero ver": capa, nome, gênero, ano e plataforma. */
private fun Context.queroCard(d: Drama, onClick: () -> Unit): View {
    val g = Genres.byKey(d.genre)
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    row.setPadding(dp(10), dp(10), dp(14), dp(10))
    row.background = roundRect(mixColor(Palette.card, QUERO_TINT, 0.07f), dp(22).toFloat(), mixColor(Palette.line, QUERO_TINT, 0.45f), dp(1))

    val cv = CoverView(this, 16)
    cv.elevation = 0f
    cv.bind(d, 220)
    row.addView(cv, lin(dp(66), dp(96), r = 12))

    val mid = LinearLayout(this)
    mid.orientation = LinearLayout.VERTICAL
    val tt = label(d.title, 15f, Palette.text, true)
    tt.maxLines = 2
    tt.ellipsize = TextUtils.TruncateAt.END
    mid.addView(tt, lin(MATCH, WRAP))

    val badge = label(g.label, 10.5f, Color.WHITE, true)
    badge.setPadding(dp(9), dp(3), dp(10), dp(3))
    badge.background = roundRect(g.primary, dp(12).toFloat())
    mid.addView(badge, lin(WRAP, WRAP, t = 5))

    val bits = ArrayList<String>()
    if (d.kind == "filme") bits.add("Filme")
    if (d.year.isNotBlank()) bits.add(d.year)
    if (d.country.isNotBlank()) bits.add(d.country)
    mid.addView(label(bits.joinToString("  ·  "), 11f, Palette.muted), lin(MATCH, WRAP, t = 5))

    if (d.platform.isNotBlank()) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.addView(IconView(this, "tv", QUERO_TINT, 12), lin(WRAP, WRAP, r = 5))
        r.addView(label(d.platform, 12f, Palette.text, true), lin(WRAP, WRAP))
        mid.addView(r, lin(MATCH, WRAP, t = 5))
    }
    row.addView(mid, lin(0, WRAP, 1f))

    row.setOnClickListener { onClick() }
    row.pressable(0.97f)
    return row
}
