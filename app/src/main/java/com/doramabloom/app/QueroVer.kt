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

/** Cartão de um "quero ver": igual ao da Estante em riqueza — capa, nome, favorito,
 *  subtítulo, pílulas de gênero (principal + extras), nota em corações, onde assistir
 *  e progresso. O selo do gênero usa o mesmo acabamento da Estante (ícone, borda
 *  branca e sombra), para aparecer bem em qualquer cor de gênero. */
private fun Context.queroCard(d: Drama, onClick: () -> Unit): View {
    val g = Genres.byKey(d.genre)
    val st = Statuses.byKey(d.status)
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

    // título + coração de favorito
    val trow = LinearLayout(this)
    trow.orientation = LinearLayout.HORIZONTAL
    trow.gravity = Gravity.CENTER_VERTICAL
    val tt = label(d.title, 15f, Palette.text, true)
    tt.maxLines = 2
    tt.ellipsize = TextUtils.TruncateAt.END
    trow.addView(tt, lin(0, WRAP, 1f))
    if (d.favorite) trow.addView(IconView(this, "heart", g.primary, 20), lin(WRAP, WRAP, l = 6))
    mid.addView(trow, lin(MATCH, WRAP))

    // subtítulo: país · ano · temporadas · episódios (igual ao da Estante)
    val sub = subtitle(d)
    if (sub.isNotBlank()) {
        val s = label(sub, 11.5f, Palette.muted)
        s.maxLines = 1
        s.ellipsize = TextUtils.TruncateAt.END
        mid.addView(s, lin(MATCH, WRAP, t = 2))
    }

    // pílulas de gênero: principal com ícone + extras escolhidos (igual ao da Estante)
    val flow = FlowLayout(this)
    flow.hGap = dp(5)
    flow.vGap = dp(5)
    val gc = pill(g.label, g.primary, Color.WHITE, 10.5f, g.icon)
    gc.background = roundRect(g.primary, gc.dp(14).toFloat(), Color.WHITE, gc.dp(1))
    gc.setTextColor(Color.WHITE)
    gc.setShadowLayer(gc.dp(2).toFloat(), 0f, gc.dp(1).toFloat(), Color.argb(130, 0, 0, 0))
    flow.addView(gc)
    for (tk in shelfPick(d)) {
        val tp = if (OtherGenres.exists(tk)) {
            otherPill(OtherGenres.byKey(tk), 10.5f)
        } else {
            val tg = Genres.byKey(tk)
            vividPill(tg.label, tg.icon, listOf(tg.primary), 10.5f)
        }
        tp.setPadding(dp(9), dp(4), dp(9), dp(4))
        flow.addView(tp)
    }
    mid.addView(flow, lin(MATCH, WRAP, t = 7))

    // nota em corações + "8/10" ou "Sem nota"
    val rrow = LinearLayout(this)
    rrow.orientation = LinearLayout.HORIZONTAL
    rrow.gravity = Gravity.CENTER_VERTICAL
    val rating = RatingView(this, 13, false)
    rating.score = d.score
    rating.color = g.primary
    rrow.addView(rating, lin(WRAP, WRAP))
    val note = label(if (d.score > 0) d.score.toString() + "/10" else "Sem nota", 11.5f, if (d.score > 0) g.dark else Palette.muted, true)
    rrow.addView(note, lin(WRAP, WRAP, l = 8))
    mid.addView(rrow, lin(MATCH, WRAP, t = 7))

    // onde assistir: selo do status primeiro, depois o streaming (igual ao da Estante)
    val plat = FlowLayout(this)
    plat.hGap = dp(6)
    plat.vGap = dp(6)
    plat.addView(pill(st.label, st.color, Color.WHITE, 11f, st.icon))
    for (sm in Streamings.parse(d.platform).take(1)) plat.addView(streamChip(sm, 11f))
    mid.addView(plat, lin(MATCH, WRAP, t = 6))

    // progresso: quantos episódios tem (e a barrinha, quando já assistiu algo)
    val total = totalEps(d)
    val seen = watchedEps(d)
    if (total > 0 || d.kind == "filme") {
        val prow = LinearLayout(this)
        prow.orientation = LinearLayout.HORIZONTAL
        prow.gravity = Gravity.CENTER_VERTICAL
        val prog = label(progressText(d), 11.5f, Palette.text, true)
        prog.maxLines = 1
        prog.ellipsize = TextUtils.TruncateAt.END
        prow.addView(prog, lin(0, WRAP, 1f, r = 6))
        if (total > 0 && seen > 0) {
            val pct = label((progressOf(d) * 100).toInt().toString() + "%", 11.5f, Palette.pinkDark, true)
            prow.addView(pct, lin(WRAP, WRAP))
        }
        mid.addView(prow, lin(MATCH, WRAP, t = 8))
        if (total > 0 && seen > 0) {
            val bar = SoftBar(this)
            bar.barColor = g.primary
            bar.progress = progressOf(d)
            mid.addView(bar, lin(MATCH, dp(8), t = 4))
        }
    }
    row.addView(mid, lin(0, WRAP, 1f))

    row.setOnClickListener { onClick() }
    row.pressable(0.97f)
    return row
}
