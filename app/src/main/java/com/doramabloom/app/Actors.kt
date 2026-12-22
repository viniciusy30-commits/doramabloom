package com.doramabloom.app

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.zip.CRC32

/**
 * Uma pessoa do elenco, juntando todos os doramas em que o nome aparece
 * (o mesmo ator com fotos diferentes em elencos diferentes vira UMA pessoa só).
 */
class Actor(
    val key: String,
    val name: String,
    /** "m" = ator, "f" = atriz, vazio = ainda sem classificar. */
    val gender: String,
    /** Doramas em que aparece, os mais recentes primeiro. */
    val dramas: List<Drama>,
    /** Foto a mostrar (a escolhida no perfil ou, sem escolha, uma do elenco); vazio = sem foto. */
    val photo: String,
    val info: PersonInfo?
) {
    val count: Int get() = dramas.size

    /** Média das notas (0 a 10) dos doramas avaliados; 0 se nenhum tem nota. */
    val avg: Double
        get() {
            val r = dramas.filter { it.score > 0 }
            return if (r.isEmpty()) 0.0 else r.map { it.score }.sum().toDouble() / r.size
        }

    /** Em quantos dos doramas dele(a) você deu nota. */
    val ratedCount: Int get() = dramas.count { it.score > 0 }

    /** Horas de tela somadas de todos os doramas dele(a) (episódios que você assistiu x duração). */
    val hours: Double
        get() {
            var h = 0.0
            for (d in dramas) h += hoursWatched(d)
            return h
        }

    /** A nota que você mesmo deu à pessoa (0 a 10); 0 = sem nota. */
    val manual: Double get() = info?.rating ?: 0.0

    val favorite: Boolean get() = info?.favorite == true
}

object Actors {
    private val FEM = Color.parseColor("#FF6B9D")
    private val MASC = Color.parseColor("#5B9BFF")
    private val NEUTRAL = Color.parseColor("#A78BFA")
    val NEUTRAL_COLOR: Int = NEUTRAL
    val GOLD: Int = Color.parseColor("#F5B83D")
    val SILVER: Int = Color.parseColor("#A9B4C4")
    val BRONZE: Int = Color.parseColor("#D48B5C")

    fun accent(g: String): Int = when (g) {
        "f" -> FEM
        "m" -> MASC
        else -> NEUTRAL
    }

    /** Fundo suave da cor da pessoa (claro no modo claro, escuro com um toque da cor no escuro). */
    fun soft(g: String): Int = mixColor(Palette.card, accent(g), if (Palette.dark) 0.24f else 0.16f)

    /** Cor para texto sobre o fundo suave. */
    fun deep(g: String): Int =
        if (Palette.dark) mixColor(accent(g), Color.WHITE, 0.45f) else mixColor(accent(g), Color.BLACK, 0.38f)

    fun genderLabel(g: String): String = when (g) {
        "f" -> "Atriz"
        "m" -> "Ator"
        else -> "Sem classificar"
    }

    fun genderIcon(g: String): String = when (g) {
        "f" -> "heart"
        "m" -> "star"
        else -> "person"
    }

    fun medal(rank: Int): Int = when (rank) {
        1 -> GOLD
        2 -> SILVER
        3 -> BRONZE
        else -> NEUTRAL
    }

    /**
     * O número usado para ordenar no critério escolhido. As notas e horas são arredondadas como aparecem na tela
     * (uma casa), então o que você vê é exatamente o que decide a posição.
     */
    fun metric(a: Actor, mode: String): Double = when (mode) {
        "avg" -> Math.round(a.avg * 10.0) / 10.0
        "hours" -> Math.round(a.hours * 10.0) / 10.0
        "manual" -> Math.round(a.manual * 10.0) / 10.0
        else -> a.count.toDouble()
    }

    fun modeIcon(mode: String): String = when (mode) {
        "avg" -> "heart"
        "hours" -> "clock"
        "manual" -> "star"
        "custom" -> "sort"
        else -> "person"
    }

    private fun scoreText(v: Double): String = "%.1f".format(v)

    /** O valor do critério escolhido, em texto curto (o que está em destaque no cartão). */
    fun primaryText(a: Actor, mode: String, short: Boolean = false): String = when (mode) {
        "avg" -> if (a.avg > 0.0) "nota " + scoreText(a.avg) else "sem nota"
        "hours" -> if (a.hours >= 0.5) "%.0f h".format(a.hours) else "0 h"
        "manual" -> if (a.manual > 0.0) (if (short) "minha " else "minha nota ") + scoreText(a.manual) else "sem nota"
        else -> dramasWord(a.count)
    }

    fun modeLabel(mode: String): String = when (mode) {
        "avg" -> "Nota média"
        "hours" -> "Horas de tela"
        "manual" -> "Minha nota"
        "custom" -> "Ordem manual"
        else -> "Mais doramas"
    }

    /** Os outros números da pessoa (sempre aparecem juntos, para a ordem nunca parecer sem sentido). */
    fun detailText(a: Actor, mode: String): String {
        val parts = ArrayList<String>()
        if (mode == "avg" || mode == "hours" || mode == "manual") parts.add(dramasWord(a.count))
        if (mode != "avg" && a.avg > 0.0) {
            var t = "média " + scoreText(a.avg)
            if (a.ratedCount < a.count) t += " (" + a.ratedCount + "/" + a.count + ")"
            parts.add(t)
        } else if (mode == "avg" && a.ratedCount < a.count) {
            parts.add(a.ratedCount.toString() + " de " + a.count + " com nota")
        }
        if (mode == "manual" && a.avg > 0.0 && parts.none { it.startsWith("média") }) parts.add("média " + scoreText(a.avg))
        return parts.joinToString(" · ")
    }

    fun dramasWord(n: Int): String = if (n == 1) "1 dorama" else "$n doramas"

    /**
     * Ordem automática. O critério escolhido (Mais doramas, Nota média, Horas de tela ou Minha nota) vem primeiro;
     * os outros entram em seguida só para desempatar, e por último a ordem alfabética.
     */
    val order: Comparator<Actor>
        get() {
            val mode = Store.podiumSort
            val first = if (mode == "custom") "count" else mode
            val chain = listOf(first, "count", "avg", "manual", "hours").distinct()
            return Comparator { a, b ->
                var c = 0
                for (m in chain) {
                    c = metric(b, m).compareTo(metric(a, m))
                    if (c != 0) break
                }
                if (c != 0) c else a.name.compareTo(b.name, true)
            }
        }

    /** Todas as pessoas que aparecem em algum elenco. */
    fun all(): List<Actor> {
        // junta os perfis das variações do mesmo nome antes de montar a lista
        PeopleIdentity.consolidate()
        val dramas = Store.all().sortedByDescending { it.addedAt }
        val byKey = LinkedHashMap<String, ArrayList<Drama>>()
        val spell = HashMap<String, LinkedHashMap<String, Int>>()
        val photoOf = HashMap<String, String>()
        for (d in dramas) {
            val seenHere = HashSet<String>()
            for (p in d.castPeople) {
                val nm = p.name.trim()
                if (nm.isEmpty()) continue
                // chave oficial: "Kim Soo-hyun", "Kim Soohyun" e "Soo Hyun Kim" são UMA pessoa só
                val k = PeopleIdentity.canonOfName(nm)
                if (k.isEmpty()) continue
                val m = spell.getOrPut(k) { LinkedHashMap() }
                m[nm] = (m[nm] ?: 0) + 1
                if (!photoOf.containsKey(k) && p.photo.isNotEmpty() && File(p.photo).exists()) photoOf[k] = p.photo
                if (seenHere.add(k)) byKey.getOrPut(k) { ArrayList() }.add(d)
            }
        }
        val out = ArrayList<Actor>()
        for ((k, ds) in byKey) {
            val info = Store.personInfo(k)
            val shown = if (info != null && info.name.isNotBlank()) info.name else (spell[k]?.maxByOrNull { it.value }?.key ?: k)
            val own = info?.photo ?: ""
            val photo = if (own.isNotEmpty() && File(own).exists()) own else (photoOf[k] ?: "")
            out.add(Actor(k, shown, info?.gender ?: "", ds, photo, info))
        }
        return out
    }

    fun find(key: String): Actor? = all().firstOrNull { it.key == key }

    /** Ordem automática (mais doramas, nota, nome). */
    fun autoRanked(list: List<Actor>, gender: String): List<Actor> = list.filter { it.gender == gender }.sortedWith(order)

    /** Quem você arrastou para uma posição fica nela; o resto vem depois, na ordem automática. */
    fun ranked(list: List<Actor>, gender: String): List<Actor> {
        val auto = autoRanked(list, gender)
        // a ordem arrastada só vale quando você escolhe "Ordem manual"; nos outros critérios o pódio segue o critério
        if (Store.podiumSort != "custom") return auto
        val pinned = Store.actorOrder(gender).map { PeopleIdentity.canon(it) }.distinct()
        if (pinned.isEmpty()) return auto
        val byKey = auto.associateBy { it.key }
        val head = pinned.mapNotNull { byKey[it] }
        val used = head.map { it.key }.toHashSet()
        return head + auto.filter { it.key !in used }
    }

    /** Posição (1, 2, 3...) entre quem tem o mesmo tipo; 0 se ainda não foi classificada. */
    fun rankOf(a: Actor, everyone: List<Actor>): Int {
        if (a.gender.isEmpty()) return 0
        val i = ranked(everyone, a.gender).indexOfFirst { it.key == a.key }
        return if (i < 0) 0 else i + 1
    }

    /** Assinatura barata de uma imagem (tamanho + soma dos primeiros bytes): fotos iguais têm a mesma. */
    fun sig(path: String): String {
        return try {
            val f = File(path)
            val crc = CRC32()
            f.inputStream().use { s ->
                val buf = ByteArray(16384)
                var left = 65536
                while (left > 0) {
                    val n = s.read(buf, 0, minOf(buf.size, left))
                    if (n <= 0) break
                    crc.update(buf, 0, n)
                    left -= n
                }
            }
            f.length().toString() + ":" + crc.value
        } catch (e: Exception) {
            path
        }
    }

    /** Uma foto que a pessoa já tem em algum elenco (ou a que está escolhida). */
    class PhotoOpt(val path: String, val from: String, val sig: String, val own: Boolean)

    /** Todas as fotos diferentes dessa pessoa; a escolhida (se houver) vem primeiro. */
    fun photoOptions(a: Actor): List<PhotoOpt> {
        val out = ArrayList<PhotoOpt>()
        val seen = HashSet<String>()
        val own = a.info?.photo ?: ""
        if (own.isNotEmpty() && File(own).exists()) {
            val s = sig(own)
            seen.add(s)
            out.add(PhotoOpt(own, "Escolhida", s, true))
        }
        for (d in a.dramas) {
            for (p in d.castPeople) {
                if (PeopleIdentity.canonOfName(p.name) != a.key) continue
                if (p.photo.isEmpty() || !File(p.photo).exists()) continue
                val s = sig(p.photo)
                if (seen.add(s)) out.add(PhotoOpt(p.photo, d.title, s, false))
            }
        }
        return out
    }

    /** Quem mais aparece junto: pessoa e em quantos doramas dividiram o elenco. */
    fun costars(a: Actor, everyone: List<Actor>, max: Int): List<Pair<Actor, Int>> {
        val byKey = HashMap<String, Actor>()
        for (x in everyone) byKey[x.key] = x
        val together = HashMap<String, Int>()
        for (d in a.dramas) {
            val seenHere = HashSet<String>()
            for (p in d.castPeople) {
                val k = PeopleIdentity.canonOfName(p.name)
                if (k.isEmpty() || k == a.key) continue
                if (seenHere.add(k)) together[k] = (together[k] ?: 0) + 1
            }
        }
        val r = ArrayList<Pair<Actor, Int>>()
        for ((k, n) in together) {
            val x = byKey[k] ?: continue
            if (n >= 2) r.add(Pair(x, n))
        }
        r.sortWith(Comparator<Pair<Actor, Int>> { p, q ->
            if (p.second != q.second) q.second - p.second else p.first.name.compareTo(q.first.name, true)
        })
        return r.take(max)
    }
}

private fun dramasText(n: Int): String = if (n == 1) "1 dorama" else "$n doramas"

// ===================================================================== NÚMEROS: TOP 10

/** Coloca na aba Números o aviso para classificar (se precisar) e os dois Top 10: atores e atrizes. */
fun Context.addActorSections(col: LinearLayout, onOpen: (Actor) -> Unit, onClassify: () -> Unit, onReordered: () -> Unit = {}) {
    val everyone = Actors.all()
    if (everyone.isEmpty()) {
        val e = card(16, 22)
        e.addView(label("Top 10 de atores e atrizes", 16f, Palette.text, true, true))
        e.addView(
            label("Quando você colocar o elenco nos doramas, quem mais aparece ganha um lugar aqui.", 13f, Palette.muted),
            lin(WRAP, WRAP, t = 4)
        )
        col.addView(e, lin(MATCH, WRAP, t = 16))
        return
    }
    val unknown = everyone.filter { it.gender.isEmpty() }
    // o app classifica sozinho em segundo plano; o aviso só aparece para quem ele não conseguiu confirmar
    if (unknown.isNotEmpty() && !ActorAuto.running && ActorAuto.pendingCount() == 0) {
        col.addView(classifyBanner(unknown.size, onClassify), lin(MATCH, WRAP, t = 14))
    }
    val st = sectionTitle("Top 10 do elenco", "crown", Actors.GOLD)
    st.setPadding(dp(4), dp(20), 0, dp(10))
    col.addView(st, lin(MATCH, WRAP))
    col.addView(tieBreakCard(onReordered), lin(MATCH, WRAP, b = 12))
    val both = LinearLayout(this)
    both.orientation = LinearLayout.HORIZONTAL
    both.isBaselineAligned = false
    both.addView(actorColumn("m", Actors.ranked(everyone, "m"), onOpen, onReordered), lin(0, MATCH, 1f, r = 5))
    both.addView(actorColumn("f", Actors.ranked(everyone, "f"), onOpen, onReordered), lin(0, MATCH, 1f, l = 5))
    col.addView(both, lin(MATCH, WRAP))
}

/** Escolha de como o Top 10 é ordenado, escondida como os filtros da Estante: toque no cartão para abrir. */
private fun Context.tieBreakCard(onChanged: () -> Unit): View {
    val mode = Store.podiumSort
    val c = card(14, 20)
    val head = LinearLayout(this)
    head.orientation = LinearLayout.HORIZONTAL
    head.gravity = Gravity.CENTER_VERTICAL
    head.addView(label("Classificar por", 14.5f, Palette.text, true, true), lin(0, WRAP, 1f))
    val cur = pill(Actors.modeLabel(mode), Palette.card, Actors.accent("f"), 12f, "filter")
    head.addView(cur, lin(WRAP, WRAP))
    c.addView(head, lin(MATCH, WRAP))

    val panel = LinearLayout(this)
    panel.orientation = LinearLayout.VERTICAL
    panel.visibility = View.GONE
    val hint = when (mode) {
        "avg" -> "Fica na frente quem tem a maior nota média nos doramas em que aparece. Empate: mais doramas, depois minha nota e horas de tela."
        "hours" -> "Fica na frente quem tem mais horas de tela somadas (episódios que você assistiu). Empate: mais doramas e maior nota média."
        "manual" -> "Fica na frente quem tem a maior nota que você deu à pessoa (em \"Editar informações\" no perfil). Empate: mais doramas e maior nota média."
        "custom" -> "Vale a ordem que você arrastou em Reordenar. Quem não está nela vem depois, por número de doramas."
        else -> "Fica na frente quem aparece em mais doramas. Empate: maior nota média, depois minha nota e horas de tela."
    }
    panel.addView(label(hint, 11.5f, Palette.muted), lin(MATCH, WRAP, t = 8, b = 8))
    val opts = listOf(
        Opt("count", "Mais doramas", Actors.accent("m"), "person"),
        Opt("avg", "Nota média", Actors.accent("f"), "heart"),
        Opt("hours", "Horas de tela", Actors.NEUTRAL_COLOR, "clock"),
        Opt("manual", "Minha nota", Actors.GOLD, "star"),
        Opt("custom", "Ordem manual", Actors.SILVER, "sort")
    )
    panel.addView(chipFlow(opts, mode) {
        Store.podiumSort = it
        onChanged()
    }, lin(MATCH, WRAP))
    c.addView(panel, lin(MATCH, WRAP))

    var open = false
    val toggle = View.OnClickListener {
        open = !open
        val on = open
        cur.background = roundRect(if (on) Actors.accent("f") else Palette.card, dp(20).toFloat())
        cur.setTextColor(if (on) Color.WHITE else Actors.accent("f"))
        cur.setCompoundDrawables(iconDrawable("filter", if (on) Color.WHITE else Actors.accent("f"), dp(16)), null, null, null)
        panel.animate().cancel()
        val from: Int
        val to: Int
        if (on) {
            panel.visibility = View.VISIBLE
            panel.measure(
                View.MeasureSpec.makeMeasureSpec(maxOf(1, c.width - c.paddingLeft - c.paddingRight), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            from = 0
            to = panel.measuredHeight
            panel.alpha = 0f
            panel.animate().alpha(1f).setDuration(260).start()
        } else {
            from = panel.height
            to = 0
            panel.animate().alpha(0f).setDuration(160).start()
        }
        val an = android.animation.ValueAnimator.ofInt(from, to)
        an.duration = 260
        an.interpolator = android.view.animation.DecelerateInterpolator()
        an.addUpdateListener {
            panel.layoutParams.height = it.animatedValue as Int
            panel.requestLayout()
        }
        an.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                panel.layoutParams.height = WRAP
                if (!open) {
                    panel.visibility = View.GONE
                    panel.alpha = 1f
                }
                panel.requestLayout()
            }
        })
        an.start()
    }
    cur.setOnClickListener(toggle)
    head.setOnClickListener(toggle)
    return c
}

private fun Context.classifyBanner(n: Int, onClick: () -> Unit): View {
    val acc = Actors.accent("")
    val c = LinearLayout(this)
    c.orientation = LinearLayout.HORIZONTAL
    c.gravity = Gravity.CENTER_VERTICAL
    c.setPadding(dp(14), dp(12), dp(14), dp(12))
    val bg = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Actors.soft(""), Actors.soft("f")))
    bg.cornerRadius = dp(22).toFloat()
    bg.setStroke(dp(1), mixColor(acc, Palette.card, 0.5f))
    c.background = bg
    val dot = FrameLayout(this)
    dot.background = ovalGradient(acc, mixColor(acc, Actors.accent("f"), 0.5f))
    dot.addView(IconView(this, "sparkle", Color.WHITE, 20), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    c.addView(dot, lin(dp(42), dp(42), r = 12))
    val t = LinearLayout(this)
    t.orientation = LinearLayout.VERTICAL
    t.addView(label(if (n == 1) "1 pessoa que o app não conseguiu confirmar" else "$n pessoas que o app não conseguiu confirmar", 14.5f, Actors.deep(""), true, true))
    t.addView(label("Só essas precisam de você: toque e escolha ator ou atriz.", 11.5f, Palette.muted), lin(WRAP, WRAP, t = 2))
    c.addView(t, lin(0, WRAP, 1f))
    c.addView(pill("Classificar", acc, Color.WHITE, 12.5f, "check"), lin(WRAP, WRAP, l = 8))
    c.setOnClickListener { onClick() }
    c.pressable(0.97f)
    return c
}

/**
 * Fundo de brilhinhos e coraçõezinhos do Top 10. Tudo fica dentro de uma margem de segurança,
 * então nenhum símbolo é cortado nas bordas do cartão.
 */
private class SparkleBackdrop(ctx: Context, private val tint: Int, seed: Int) : View(ctx) {
    private class Spec(val fx: Float, val fy: Float, val size: Float, val heart: Boolean, val phase: Float, val speed: Float)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val star = Path()
    private val heart = Path()
    private val specs = ArrayList<Spec>()

    init {
        star.moveTo(0f, -1f)
        star.lineTo(0.18f, -0.18f)
        star.lineTo(1f, 0f)
        star.lineTo(0.18f, 0.18f)
        star.lineTo(0f, 1f)
        star.lineTo(-0.18f, 0.18f)
        star.lineTo(-1f, 0f)
        star.lineTo(-0.18f, -0.18f)
        star.close()
        heart.moveTo(0f, 0.85f)
        heart.cubicTo(-1.4f, -0.1f, -0.85f, -1.0f, 0f, -0.35f)
        heart.cubicTo(0.85f, -1.0f, 1.4f, -0.1f, 0f, 0.85f)
        heart.close()
        val r = java.util.Random(seed.toLong())
        for (i in 0 until 18) {
            specs.add(
                Spec(
                    r.nextFloat(), r.nextFloat(),
                    dp(3) + r.nextInt(dp(4)).toFloat(),
                    i % 3 == 0, r.nextFloat() * 6.28f, 0.9f + r.nextFloat() * 1.4f
                )
            )
        }
    }

    override fun onDraw(c: Canvas) {
        val m = dp(16).toFloat()
        val w = width - 2 * m
        val h = height - 2 * m
        if (w <= 0f || h <= 0f) return
        val time = SystemClock.uptimeMillis() / 1000f
        p.style = Paint.Style.FILL
        val starCol = mixColor(tint, Color.WHITE, if (Palette.dark) 0.55f else 0.2f)
        for (sp in specs) {
            val tw = 0.5f + 0.5f * Math.sin((time * sp.speed + sp.phase).toDouble()).toFloat()
            val a = 45 + (150 * tw).toInt()
            val sz = sp.size * (0.7f + 0.3f * tw)
            c.save()
            c.translate(m + w * sp.fx, m + h * sp.fy)
            c.scale(sz, sz)
            p.color = if (sp.heart) tint else starCol
            p.alpha = if (sp.heart) (a * 0.75f).toInt() else a
            c.drawPath(if (sp.heart) heart else star, p)
            c.restore()
        }
        if (isAttachedToWindow) postInvalidateDelayed(60)
    }
}

/** Pódio do Top 10 em tela cheia: o pódio grande e, embaixo, o resto da lista. Tocar numa pessoa abre o perfil. */
fun Activity.showPodiumFull(gender: String, top: List<Actor>, maxVal: Double, onOpen: (Actor) -> Unit) {
    val acc = Actors.accent(gender)
    val dlg = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
    val root = FrameLayout(this)
    root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Palette.bgTop, Palette.bgBottom))
    root.addView(SparkleBackdrop(this, acc, if (gender == "f") 7 else 3), FrameLayout.LayoutParams(MATCH, MATCH))
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.setPadding(dp(14), dp(40), dp(14), dp(28))
    root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))

    val head = LinearLayout(this)
    head.orientation = LinearLayout.HORIZONTAL
    head.gravity = Gravity.CENTER_VERTICAL
    head.addView(IconView(this, "crown", acc, 22), lin(WRAP, WRAP, r = 8))
    head.addView(label((if (gender == "f") "Atrizes" else "Atores") + " (" + top.size + ")", 20f, Actors.deep(gender), true, true), lin(0, WRAP, 1f))
    val close = pill("Fechar", acc, Color.WHITE, 12.5f, "close")
    close.setOnClickListener { dlg.dismiss() }
    head.addView(close, lin(WRAP, WRAP))
    col.addView(head, lin(MATCH, WRAP))

    val open: (Actor) -> Unit = { a ->
        dlg.dismiss()
        onOpen(a)
    }
    class FullPodiumHolder(val frame: FrameLayout) : RecyclerView.ViewHolder(frame)
    val podium = top.take(3)
    val remaining = top.drop(3)
    val list = RecyclerView(this)
    list.layoutManager = LinearLayoutManager(this)
    list.isVerticalScrollBarEnabled = false
    list.clipToPadding = false
    list.setPadding(0, dp(14), 0, dp(14))
    list.itemAnimator = null
    list.adapter = object : RecyclerView.Adapter<FullPodiumHolder>() {
        override fun getItemCount(): Int = 1 + remaining.size

        override fun getItemViewType(position: Int): Int = if (position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FullPodiumHolder {
            val frame = FrameLayout(this@showPodiumFull)
            frame.layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
            return FullPodiumHolder(frame)
        }

        override fun onBindViewHolder(holder: FullPodiumHolder, position: Int) {
            holder.frame.removeAllViews()
            val item = if (position == 0) {
                podiumView(podium, open, 1.7f)
            } else {
                actorRow(remaining[position - 1], position + 3, maxVal, open)
            }
            val lp = FrameLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = dp(if (position == 0) 4 else 6)
            holder.frame.addView(item, lp)
        }
    }
    col.addView(list, lin(MATCH, 0, 1f))
    dlg.setContentView(root)
    dlg.show()
    dlg.window?.setLayout(MATCH, MATCH)
}

/** Uma coluna do Top 10 (atores OU atrizes): título em faixa, destaque do 1º lugar e as linhas dos outros. */
private fun Context.actorColumn(gender: String, list: List<Actor>, onOpen: (Actor) -> Unit, onReordered: () -> Unit): View {
    val acc = Actors.accent(gender)
    val plural = if (gender == "f") "atrizes" else "atores"
    val root = FrameLayout(this)
    val bg = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Actors.soft(gender), mixColor(Palette.card, acc, if (Palette.dark) 0.08f else 0.04f))
    )
    bg.cornerRadius = dp(26).toFloat()
    bg.setStroke(dp(1), mixColor(acc, Palette.card, 0.55f))
    root.background = bg
    root.addView(SparkleBackdrop(this, acc, if (gender == "f") 7 else 3), FrameLayout.LayoutParams(MATCH, MATCH))

    val c = LinearLayout(this)
    c.orientation = LinearLayout.VERTICAL
    c.setPadding(dp(8), dp(8), dp(8), dp(12))
    root.addView(c, FrameLayout.LayoutParams(MATCH, WRAP))

    // faixa do título
    val head = LinearLayout(this)
    head.orientation = LinearLayout.HORIZONTAL
    head.gravity = Gravity.CENTER_VERTICAL
    head.setPadding(dp(7), dp(7), dp(12), dp(7))
    val hb = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(acc, mixColor(acc, Color.WHITE, 0.38f)))
    hb.cornerRadius = dp(20).toFloat()
    head.background = hb
    val bubble = FrameLayout(this)
    val bb0 = GradientDrawable()
    bb0.shape = GradientDrawable.OVAL
    bb0.setColor(Color.argb(80, 255, 255, 255))
    bubble.background = bb0
    bubble.addView(IconView(this, "crown", Color.WHITE, 15), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    head.addView(bubble, lin(dp(28), dp(28), r = 8))
    val tt = LinearLayout(this)
    tt.orientation = LinearLayout.VERTICAL
    val title = label(if (gender == "f") "Atrizes" else "Atores", 15.5f, Color.WHITE, true, true)
    title.setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), Color.argb(110, 0, 0, 0))
    tt.addView(title)
    val sub = label("top 10", 10f, Color.argb(220, 255, 255, 255), true)
    tt.addView(sub, lin(WRAP, WRAP, t = -1))
    head.addView(tt, lin(0, WRAP, 1f))
    head.addView(IconView(this, Actors.genderIcon(gender), Color.WHITE, 15), lin(WRAP, WRAP))
    c.addView(head, lin(MATCH, WRAP))
    head.riseIn(0L, 10, 320L)

    if (list.isEmpty()) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(dp(6), dp(22), dp(6), dp(14))
        box.addView(IconView(this, "crown", acc, 30))
        box.addView(label("Ainda sem $plural", 13.5f, Actors.deep(gender), true, true), lin(WRAP, WRAP, t = 8))
        val m = label("Marque quem é quem em Classificar, ou abra uma pessoa no elenco de um dorama.", 11f, Palette.muted)
        m.gravity = Gravity.CENTER
        box.addView(m, lin(MATCH, WRAP, t = 4))
        c.addView(box, lin(MATCH, WRAP))
        return root
    }

    val top = list.take(10)
    val sortMode = Store.podiumSort
    val maxVal = maxOf(0.0001, list.maxOf { Actors.metric(it, sortMode) })

    // botão para escolher a ordem arrastando
    val act = this as? Activity
    if (act != null && list.size > 1) {
        val reorder = pill("Reordenar", acc, Color.WHITE, 11.5f, "sort")
        reorder.setOnClickListener { act.showReorderDialog(gender, onReordered) }
        val rr = LinearLayout(this)
        rr.gravity = Gravity.CENTER_HORIZONTAL
        rr.addView(reorder, lin(WRAP, WRAP))
        // só um símbolo pequeno: abre o pódio com todo mundo em tela cheia
        val full = FrameLayout(this)
        full.background = roundRect(Color.WHITE, dp(17).toFloat(), acc, dp(2))
        full.addView(IconView(this, "expand", acc, 16), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        full.contentDescription = "Ver todos em tela cheia"
        full.setOnClickListener { act.showPodiumFull(gender, list, maxVal, onOpen) }
        full.pressable(0.9f)
        rr.addView(full, lin(dp(34), dp(34), l = 8))
        c.addView(rr, lin(MATCH, WRAP, t = 8))
    }

    // pódio: três plataformas coladas (prata | ouro | bronze); só o 1º lugar usa coroa
    c.addView(podiumView(top, onOpen), lin(MATCH, WRAP, t = 8))

    if (top.size > 3) {
        val rows = LinearLayout(this)
        rows.orientation = LinearLayout.VERTICAL
        for (i in 3 until top.size) {
            val r = actorRow(top[i], i + 1, maxVal, onOpen)
            rows.addView(r, lin(MATCH, WRAP, t = if (i == 3) 0 else 6))
            r.riseIn(320L + (i - 3) * 45L)
        }
        c.addView(rows, lin(MATCH, WRAP, t = 12))
    }

    if (list.size > 10) {
        val extra = LinearLayout(this)
        extra.orientation = LinearLayout.VERTICAL
        c.addView(extra, lin(MATCH, WRAP, t = 6))
        val more = pill("Ver todos (" + list.size + ")", acc, Color.WHITE, 11.5f, "list")
        more.setOnClickListener {
            for (i in 10 until minOf(list.size, 60)) extra.addView(actorRow(list[i], i + 1, maxVal, onOpen), lin(MATCH, WRAP, t = 6))
            more.visibility = View.GONE
        }
        val mr = LinearLayout(this)
        mr.gravity = Gravity.CENTER_HORIZONTAL
        mr.addView(more, lin(WRAP, WRAP))
        c.addView(mr, lin(MATCH, WRAP, t = 10))
    }
    return root
}

/**
 * Pódio do Top 10: três plataformas coladas, na ordem 2º, 1º, 3º. Cada foto tem o anel da cor da
 * sua plataforma (prata, ouro, bronze) e só o 1º lugar usa coroa. O nome fica embaixo, alinhado.
 */
private fun Context.podiumView(top: List<Actor>, onOpen: (Actor) -> Unit, sc: Float = 1f): View {
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    row.isBaselineAligned = false
    row.clipChildren = false
    row.setPadding(dp(2), 0, dp(2), 0)
    val order = intArrayOf(2, 1, 3)
    for (rank in order) {
        val w = if (rank == 1) 1.2f else 1f
        val a = top.getOrNull(rank - 1)
        if (a == null) {
            row.addView(View(this), lin(0, 1, w))
        } else {
            val col = podiumColumn(a, rank, onOpen, sc)
            row.addView(col, lin(0, WRAP, w))
            col.riseIn(if (rank == 1) 80L else if (rank == 2) 180L else 260L)
        }
    }
    return row
}

private fun Context.podiumColumn(a: Actor, rank: Int, onOpen: (Actor) -> Unit, sc: Float = 1f): View {
    val acc = Actors.accent(a.gender)
    val tone = Metal.tone(rank)
    val first = rank == 1
    val avSize = ((if (first) 50 else 40) * sc).toInt()
    val crownRoom = ((if (first) 18 else 0) * sc).toInt()
    val platH = (when (rank) {
        1 -> 56
        2 -> 42
        else -> 30
    } * sc).toInt()
    val overlap = (7 * sc).toInt()

    val cell = LinearLayout(this)
    cell.orientation = LinearLayout.VERTICAL
    cell.gravity = Gravity.CENTER_HORIZONTAL
    cell.clipChildren = false

    // palco de altura fixa: a foto e a plataforma ficam no chão, então as três bases se alinham
    val stage = LinearLayout(this)
    stage.orientation = LinearLayout.VERTICAL
    stage.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
    stage.clipChildren = false

    val photo = FrameLayout(this)
    photo.clipChildren = false
    photo.elevation = dp(3).toFloat()
    photo.addView(
        avatarView(a.photo, avSize, tone.mid, Actors.soft(a.gender), acc, zoomable = true, caption = a.name),
        FrameLayout.LayoutParams(dp(avSize), dp(avSize), Gravity.TOP or Gravity.CENTER_HORIZONTAL).also { it.topMargin = dp(crownRoom) }
    )
    if (first) {
        // a base da coroa entra uns dp na foto: ela fica "usada", não solta no ar
        val crown = CrownView(this, 1, acc)
        crown.elevation = dp(4).toFloat()
        photo.addView(crown, FrameLayout.LayoutParams(dp((30 * sc).toInt()), dp((24 * sc).toInt()), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
    }
    stage.addView(photo, lin(dp(avSize + 6), dp(crownRoom + avSize)))
    stage.addView(PedestalView(this, rank), lin(MATCH, dp(platH), t = -overlap))
    cell.addView(stage, lin(MATCH, dp((130 * sc).toInt())))

    val nm = label(a.name, 10.5f * sc, Palette.text, true, true)
    nm.gravity = Gravity.CENTER
    nm.maxLines = 2
    nm.ellipsize = TextUtils.TruncateAt.END
    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(nm, (8 * sc).toInt(), (11 * sc).toInt(), 1, TypedValue.COMPLEX_UNIT_SP)
    cell.addView(nm, lin(MATCH, WRAP, t = 6))
    val mode = Store.podiumSort
    val pt = label(Actors.primaryText(a, mode, true), 10f * sc, Actors.deep(a.gender), true)
    pt.gravity = Gravity.CENTER
    pt.maxLines = 1
    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(pt, (7 * sc).toInt(), (10 * sc).toInt(), 1, TypedValue.COMPLEX_UNIT_SP)
    cell.addView(pt, lin(MATCH, WRAP, t = 2))
    val extra = Actors.detailText(a, mode)
    if (extra.isNotEmpty()) {
        val dr = label(extra, 8.5f * sc, Palette.muted)
        dr.gravity = Gravity.CENTER
        dr.maxLines = 2
        cell.addView(dr, lin(MATCH, WRAP, t = 1))
    }

    cell.setOnClickListener { onOpen(a) }
    cell.pressable(0.95f)
    return cell
}

/** Da 2ª posição em diante: linha compacta com foto, medalhinha, nome, doramas e barrinha. */
private fun Context.actorRow(a: Actor, rank: Int, maxVal: Double, onOpen: (Actor) -> Unit): View {
    val acc = Actors.accent(a.gender)
    val podium = rank <= 3
    val ring = if (podium) Actors.medal(rank) else acc
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.CENTER_VERTICAL
    row.setPadding(dp(6), dp(6), dp(8), dp(6))
    val fillC = if (podium) mixColor(Palette.card, ring, if (Palette.dark) 0.20f else 0.14f) else Palette.card
    val strokeC = if (podium) mixColor(Palette.line, ring, 0.75f) else mixColor(Palette.line, acc, 0.3f)
    row.background = roundRect(fillC, dp(18).toFloat(), strokeC, dp(1))

    val wrap = FrameLayout(this)
    wrap.clipChildren = false
    wrap.addView(
        avatarView(a.photo, 40, ring, Actors.soft(a.gender), acc, zoomable = true, caption = a.name),
        FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP or Gravity.START)
    )
    val badge = FrameLayout(this)
    val bb = GradientDrawable()
    bb.shape = GradientDrawable.OVAL
    bb.setColor(if (podium) ring else mixColor(acc, Palette.card, 0.15f))
    bb.setStroke(dp(1), Color.WHITE)
    badge.background = bb
    badge.elevation = dp(5).toFloat()
    val rk = label(rank.toString(), if (rank >= 10) 8f else 9.5f, Color.WHITE, true)
    rk.gravity = Gravity.CENTER
    badge.addView(rk, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    wrap.addView(badge, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.BOTTOM or Gravity.END))
    row.addView(wrap, lin(dp(46), dp(46), r = 6))

    val mid = LinearLayout(this)
    mid.orientation = LinearLayout.VERTICAL
    val nl = LinearLayout(this)
    nl.orientation = LinearLayout.HORIZONTAL
    nl.gravity = Gravity.CENTER_VERTICAL
    val nm = label(a.name, 12.5f, Palette.text, true)
    nm.maxLines = 1
    nm.ellipsize = TextUtils.TruncateAt.END
    nl.addView(nm, lin(0, WRAP, 1f))
    if (a.favorite) nl.addView(IconView(this, "heart", acc, 11), lin(WRAP, WRAP, l = 3))
    mid.addView(nl, lin(MATCH, WRAP))
    val subRow = LinearLayout(this)
    subRow.orientation = LinearLayout.HORIZONTAL
    subRow.gravity = Gravity.CENTER_VERTICAL
    val mode = Store.podiumSort
    subRow.addView(IconView(this, Actors.modeIcon(mode), acc, 9), lin(WRAP, WRAP, r = 3))
    val subL = label(Actors.primaryText(a, mode), 10.5f, Actors.deep(a.gender), true)
    subL.maxLines = 1
    subRow.addView(subL, lin(WRAP, WRAP))
    mid.addView(subRow, lin(MATCH, WRAP, t = 1))
    val more = Actors.detailText(a, mode)
    if (more.isNotEmpty()) {
        val md = label(more, 10f, Palette.muted)
        md.maxLines = 1
        md.ellipsize = TextUtils.TruncateAt.END
        mid.addView(md, lin(MATCH, WRAP, t = 1))
    }
    val bar = SoftBar(this)
    bar.barColor = ring
    bar.animateTo((Actors.metric(a, mode) / maxVal).toFloat().coerceIn(0f, 1f), 0f, 300L + rank * 50L, 700L)
    mid.addView(bar, lin(MATCH, dp(4), t = 5))
    row.addView(mid, lin(0, WRAP, 1f))

    row.setOnClickListener { onOpen(a) }
    row.pressable(0.97f)
    return row
}

// ===================================================================== CLASSIFICAR (ator ou atriz)

/**
 * Passa pessoa por pessoa. Para cada uma o app acha o nome no elenco oficial dos doramas (Wikidata), confere se é
 * ator ou atriz e grava sozinho. Só quem ele não consegue confirmar fica para você escolher.
 */
fun Activity.showClassifyDialog(onDone: () -> Unit) {
    var todo = Actors.all().filter { it.gender.isEmpty() }.sortedWith(Actors.order)
    if (todo.isEmpty()) {
        onDone()
        return
    }
    var idx = 0
    var token = 0
    var closed = false
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.gravity = Gravity.CENTER_HORIZONTAL
    box.setPadding(dp(20), dp(20), dp(20), dp(16))
    box.background = roundRect(Palette.card, dp(28).toFloat())
    val dialog = AlertDialog.Builder(this).setView(box).create()

    fun saveGender(a: Actor, g: String) {
        val info = Store.personInfo(a.key) ?: PersonInfo(a.key, a.name)
        info.gender = g
        Store.savePersonInfo(info)
    }

    fun spinner(color: Int, size: Int): android.widget.ProgressBar {
        val pb = android.widget.ProgressBar(this)
        pb.isIndeterminate = true
        pb.indeterminateTintList = android.content.res.ColorStateList.valueOf(color)
        pb.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        return pb
    }

    fun genderWord(g: String) = if (g == "f") "atriz" else "ator"

    lateinit var render: () -> Unit

    // ---------- classificar todo mundo sozinho
    fun runAuto() {
        val list = todo.drop(idx)
        val my = ++token
        box.removeAllViews()
        val neutral = Actors.accent("")
        box.addView(label("Classificando sozinho", 17f, Palette.text, true, true))
        box.addView(label("Pesquisando cada pessoa no Wikidata", 12f, Palette.muted), lin(WRAP, WRAP, t = 2))
        val bar = SoftBar(this)
        bar.barColor = neutral
        box.addView(bar, lin(MATCH, dp(6), t = 14))
        val counter = label("0 de " + list.size, 12f, Palette.muted, true)
        box.addView(counter, lin(WRAP, WRAP, t = 6))
        val cur = LinearLayout(this)
        cur.orientation = LinearLayout.HORIZONTAL
        cur.gravity = Gravity.CENTER_VERTICAL
        cur.addView(spinner(neutral, 22))
        val curName = label("", 14f, Palette.text, true)
        curName.maxLines = 1
        curName.ellipsize = TextUtils.TruncateAt.END
        cur.addView(curName, lin(0, WRAP, 1f, l = 10))
        box.addView(cur, lin(MATCH, WRAP, t = 14))
        val step = label("", 11.5f, Palette.muted)
        box.addView(step, lin(MATCH, WRAP, t = 4))
        val logBox = LinearLayout(this)
        logBox.orientation = LinearLayout.VERTICAL
        box.addView(logBox, lin(MATCH, WRAP, t = 12))
        val stop = pill("Parar", Palette.pinkSoft, Palette.pinkDark, 12.5f, "close")
        box.addView(stop, lin(WRAP, WRAP, t = 14))
        stop.setOnClickListener { token++ ; render() }

        var okCount = 0
        var failCount = 0
        // as grafias de cada pessoa são lidas aqui (thread principal) para a pesquisa em segundo plano
        val namesOf = HashMap<String, List<String>>()
        for (x in list) namesOf[x.key] = listOf(x.name) + PeopleIdentity.membersOf(x.key)
        Thread {
            for ((i, a) in list.withIndex()) {
                if (my != token || closed) return@Thread
                runOnUiThread {
                    if (my == token && !closed) {
                        counter.text = (i + 1).toString() + " de " + list.size
                        bar.progress = i.toFloat() / list.size
                        curName.text = a.name
                        step.text = "Começando…"
                    }
                }
                val r = GenderLookup.lookupInDramas(namesOf[a.key] ?: listOf(a.name), a.dramas) { st ->
                    runOnUiThread { if (my == token && !closed) step.text = st }
                }
                runOnUiThread {
                    if (my != token || closed) return@runOnUiThread
                    ActorAuto.rememberGroup(a.key, r)
                    val line = LinearLayout(this)
                    line.orientation = LinearLayout.HORIZONTAL
                    line.gravity = Gravity.CENTER_VERTICAL
                    if (r.gender.isNotEmpty() && r.exact) {
                        saveGender(a, r.gender)
                        okCount++
                        line.addView(IconView(this, if (r.gender == "f") "heart" else "star", Actors.accent(r.gender), 14))
                        val t = label(a.name + "  →  " + genderWord(r.gender), 12f, Palette.text)
                        t.maxLines = 1
                        t.ellipsize = TextUtils.TruncateAt.END
                        line.addView(t, lin(0, WRAP, 1f, l = 8))
                    } else {
                        failCount++
                        line.addView(IconView(this, "forward", Palette.muted, 14))
                        val t = label(a.name + "  →  não achei", 12f, Palette.muted)
                        t.maxLines = 1
                        t.ellipsize = TextUtils.TruncateAt.END
                        line.addView(t, lin(0, WRAP, 1f, l = 8))
                    }
                    logBox.addView(line, 0, lin(MATCH, WRAP, t = 3))
                    while (logBox.childCount > 4) logBox.removeViewAt(logBox.childCount - 1)
                }
                try { Thread.sleep(120) } catch (e: Exception) {}
            }
            runOnUiThread {
                if (my != token || closed) return@runOnUiThread
                bar.progress = 1f
                box.removeAllViews()
                box.addView(label("Pronto!", 20f, Palette.text, true, true))
                box.addView(
                    label(okCount.toString() + " classificados sozinhos" + (if (failCount > 0) "\n" + failCount + " para você decidir" else ""), 13f, Palette.muted)
                        .also { it.gravity = Gravity.CENTER },
                    lin(MATCH, WRAP, t = 8)
                )
                val go = bigPill(if (failCount > 0) "Revisar o resto" else "Concluir", Actors.accent("f"), Color.WHITE, 15f, "heart")
                go.setOnClickListener {
                    todo = Actors.all().filter { it.gender.isEmpty() }.sortedWith(Actors.order)
                    idx = 0
                    if (todo.isEmpty()) dialog.dismiss() else render()
                }
                box.addView(go, lin(MATCH, WRAP, t = 16))
            }
        }.start()
    }

    // ---------- uma pessoa por vez, com sugestão automática
    render = fun() {
        box.removeAllViews()
        if (idx >= todo.size) {
            dialog.dismiss()
            return
        }
        val a = todo[idx]
        val neutral = Actors.accent("")
        box.addView(label((idx + 1).toString() + " de " + todo.size, 12f, Palette.muted, true))
        val bar = SoftBar(this)
        bar.barColor = neutral
        bar.progress = idx.toFloat() / todo.size
        box.addView(bar, lin(MATCH, dp(6), t = 6))
        box.addView(avatarView(a.photo, 112, neutral, Actors.soft(""), neutral), lin(dp(112), dp(112), t = 16))
        val nm = label(a.name, 22f, Palette.text, true, true)
        nm.gravity = Gravity.CENTER
        nm.maxLines = 2
        nm.ellipsize = TextUtils.TruncateAt.END
        box.addView(nm, lin(MATCH, WRAP, t = 10))
        val titles = a.dramas.take(2).joinToString("  ·  ") { it.title }
        val sub = label(dramasText(a.count) + (if (titles.isNotEmpty()) "\n" + titles else ""), 12f, Palette.muted)
        sub.gravity = Gravity.CENTER
        box.addView(sub, lin(MATCH, WRAP, t = 4))

        val note = label("O app já tentou descobrir pelo elenco dos doramas e não conseguiu confirmar.", 11.5f, Palette.muted)
        note.gravity = Gravity.CENTER
        box.addView(note, lin(MATCH, WRAP, t = 12))

        val btns = LinearLayout(this)
        btns.orientation = LinearLayout.HORIZONTAL
        val bf = bigPill("Atriz", Actors.accent("f"), Color.WHITE, 15f, "heart")
        bf.setOnClickListener {
            token++
            saveGender(a, "f")
            idx++
            render()
        }
        val bm = bigPill("Ator", Actors.accent("m"), Color.WHITE, 15f, "star")
        bm.setOnClickListener {
            token++
            saveGender(a, "m")
            idx++
            render()
        }
        btns.addView(bf, lin(0, WRAP, 1f, r = 6))
        btns.addView(bm, lin(0, WRAP, 1f, l = 6))
        box.addView(btns, lin(MATCH, WRAP, t = 14))

        val foot = LinearLayout(this)
        foot.orientation = LinearLayout.HORIZONTAL
        foot.gravity = Gravity.CENTER_HORIZONTAL
        val skip = pill("Pular", Palette.pinkSoft, Palette.pinkDark, 12.5f, "forward")
        skip.setOnClickListener {
            token++
            idx++
            render()
        }
        val close = pill("Fechar", Palette.pinkSoft, Palette.pinkDark, 12.5f, "close")
        close.setOnClickListener { dialog.dismiss() }
        foot.addView(skip, lin(WRAP, WRAP, r = 8))
        foot.addView(close, lin(WRAP, WRAP))
        box.addView(foot, lin(MATCH, WRAP, t = 12))
        box.riseIn(0L, 10, 260L)

    }

    dialog.setOnDismissListener {
        closed = true
        token++
        onDone()
    }
    render()
    dialog.show()
}

// ===================================================================== REORDENAR O TOP 10 ARRASTANDO

/**
 * Lista de todas as pessoas do tipo (atores ou atrizes). Segure e arraste para escolher quem fica
 * em 1º, 2º, 3º... mesmo com empate. "Automático" volta para a ordem por doramas e nota.
 */
fun Activity.showReorderDialog(gender: String, onDone: () -> Unit) {
    val everyone = Actors.all()
    val items = ArrayList(Actors.ranked(everyone, gender).take(60))
    if (items.size < 2) return
    val acc = Actors.accent(gender)

    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.setPadding(dp(12), dp(12), dp(12), dp(4))
    box.addView(
        label("Segure e arraste para escolher a posição de cada " + (if (gender == "f") "atriz" else "ator") + ".", 12.5f, Palette.muted),
        lin(MATCH, WRAP, l = 6, r = 6, b = 8)
    )
    val rv = androidx.recyclerview.widget.RecyclerView(this)
    rv.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
    rv.overScrollMode = View.OVER_SCROLL_NEVER
    val maxH = (resources.displayMetrics.heightPixels * 0.6f).toInt()
    box.addView(rv, lin(MATCH, maxH))

    lateinit var helper: androidx.recyclerview.widget.ItemTouchHelper

    class VH(val row: LinearLayout, val num: TextView, val photoBox: FrameLayout, val name: TextView, val sub: TextView, val handle: View) :
        androidx.recyclerview.widget.RecyclerView.ViewHolder(row)

    val adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<VH>() {
        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): VH {
            val row = LinearLayout(this@showReorderDialog)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(8), dp(6), dp(10), dp(6))
            row.layoutParams = android.view.ViewGroup.LayoutParams(MATCH, WRAP)
            val num = label("1", 13f, acc, true, true)
            num.gravity = Gravity.CENTER
            row.addView(num, lin(dp(26), WRAP))
            val pb = FrameLayout(this@showReorderDialog)
            row.addView(pb, lin(dp(40), dp(40), l = 4, r = 10))
            val mid = LinearLayout(this@showReorderDialog)
            mid.orientation = LinearLayout.VERTICAL
            val nm = label("", 13.5f, Palette.text, true)
            nm.maxLines = 1
            nm.ellipsize = TextUtils.TruncateAt.END
            val sb = label("", 10.5f, Palette.muted)
            mid.addView(nm)
            mid.addView(sb)
            row.addView(mid, lin(0, WRAP, 1f))
            val h = IconView(this@showReorderDialog, "sort", acc, 22)
            row.addView(h, lin(dp(34), dp(34), l = 6))
            return VH(row, num, pb, nm, sb, h)
        }

        override fun onBindViewHolder(h: VH, pos: Int) {
            val a = items[pos]
            h.num.text = (pos + 1).toString()
            val medal = if (pos < 3) Actors.medal(pos + 1) else acc
            h.photoBox.removeAllViews()
            h.photoBox.addView(
                avatarView(a.photo, 40, medal, Actors.soft(a.gender), acc),
                FrameLayout.LayoutParams(dp(40), dp(40))
            )
            h.name.text = a.name
            h.sub.text = Actors.dramasWord(a.count) + (if (a.avg > 0.0) " · média " + "%.1f".format(a.avg) else "")
            h.row.background = roundRect(
                if (pos < 3) mixColor(Palette.card, medal, if (Palette.dark) 0.20f else 0.14f) else Palette.card,
                dp(16).toFloat(), Palette.line, dp(1)
            )
            h.handle.setOnTouchListener { _, ev ->
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) helper.startDrag(h)
                false
            }
        }
    }

    helper = androidx.recyclerview.widget.ItemTouchHelper(object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
        androidx.recyclerview.widget.ItemTouchHelper.UP or androidx.recyclerview.widget.ItemTouchHelper.DOWN, 0
    ) {
        override fun onMove(
            r: androidx.recyclerview.widget.RecyclerView,
            from: androidx.recyclerview.widget.RecyclerView.ViewHolder,
            to: androidx.recyclerview.widget.RecyclerView.ViewHolder
        ): Boolean {
            val a = from.bindingAdapterPosition
            val b = to.bindingAdapterPosition
            if (a < 0 || b < 0) return false
            val moved = items.removeAt(a)
            items.add(b, moved)
            adapter.notifyItemMoved(a, b)
            return true
        }

        override fun onSwiped(vh: androidx.recyclerview.widget.RecyclerView.ViewHolder, direction: Int) {}

        override fun clearView(r: androidx.recyclerview.widget.RecyclerView, vh: androidx.recyclerview.widget.RecyclerView.ViewHolder) {
            super.clearView(r, vh)
            vh.itemView.alpha = 1f
            // atualiza os números e as cores do pódio depois de soltar
            r.post { adapter.notifyDataSetChanged() }
        }

        override fun onSelectedChanged(vh: androidx.recyclerview.widget.RecyclerView.ViewHolder?, state: Int) {
            super.onSelectedChanged(vh, state)
            if (state == androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG) vh?.itemView?.alpha = 0.85f
        }
    })
    rv.adapter = adapter
    rv.addItemDecoration(object : androidx.recyclerview.widget.RecyclerView.ItemDecoration() {
        override fun getItemOffsets(out: android.graphics.Rect, v: View, p: androidx.recyclerview.widget.RecyclerView, st: androidx.recyclerview.widget.RecyclerView.State) {
            out.set(0, 0, 0, dp(6))
        }
    })
    helper.attachToRecyclerView(rv)

    val dlg = AlertDialog.Builder(this)
        .setTitle(if (gender == "f") "Ordem das atrizes" else "Ordem dos atores")
        .setView(box)
        .setPositiveButton("Salvar") { _, _ ->
            Store.setActorOrder(gender, items.map { it.key })
            Store.podiumSort = "custom"
            onDone()
        }
        .setNegativeButton("Cancelar", null)
        .setNeutralButton("Automático") { _, _ ->
            Store.setActorOrder(gender, emptyList())
            if (Store.podiumSort == "custom") Store.podiumSort = "count"
            onDone()
        }
        .create()
    dlg.show()
}
