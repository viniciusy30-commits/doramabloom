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

/** Sorteio em tela cheia, feito com as cenas, selos, capas e brilhos do próprio app. */
fun Context.showQueroRoleta(items: List<Drama>, onOpen: (Drama, List<Drama>) -> Unit) {
    if (items.isEmpty()) return
    val dialog = android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar)
    val root = FrameLayout(this)
    root.fitsSystemWindows = true
    // cena animada de fundo: vira a cena do gênero do sorteado
    val scene = ShelfBanner(this)
    root.addView(scene, FrameLayout.LayoutParams(MATCH, MATCH))
    val sv = android.widget.ScrollView(this)
    sv.isVerticalScrollBarEnabled = false
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.gravity = Gravity.CENTER_HORIZONTAL
    col.clipChildren = false
    col.setPadding(dp(16), dp(12), dp(16), dp(30))
    sv.addView(col)
    root.addView(sv)

    val close = pill("Fechar", Palette.card, Palette.pinkDark, 12f, "close")
    close.setOnClickListener { dialog.dismiss() }
    col.addView(close, lin(WRAP, WRAP).apply { gravity = Gravity.END })
    val seal = SealView(this)
    col.addView(seal, lin(dp(78), dp(78)).apply { gravity = Gravity.CENTER })
    val head = label("Roleta do destino", 26f, Color.WHITE, true, true)
    head.gravity = Gravity.CENTER
    head.setShadowLayer(dp(5).toFloat(), 0f, dp(2).toFloat(), Color.argb(170, 0, 0, 0))
    col.addView(head, lin(MATCH, WRAP, t = 4))

    val stage = QueroStage(this, items)
    col.addView(stage, lin(MATCH, dp(310), t = 8))

    // placa com o nome inteiro, sem cortar
    val gold = Metal.tone(1)
    val name = label("Quem vai ser o próximo?", 21f, Palette.text, true, true)
    name.gravity = Gravity.CENTER
    name.minHeight = dp(72)
    name.setPadding(dp(16), dp(12), dp(16), dp(12))
    name.background = roundRect(Palette.card, dp(22).toFloat(), gold.mid, dp(3))
    name.elevation = dp(6).toFloat()
    col.addView(name, lin(MATCH, WRAP, t = 8))

    val button = bigPill("Sortear meu dorama", Palette.pink, Color.WHITE, 16f, "heart")
    button.background = gradient(Palette.pink, QUERO_TINT, dp(28).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT)
    button.gravity = Gravity.CENTER
    button.elevation = dp(6).toFloat()
    button.pressable(0.95f)
    col.addView(button, lin(MATCH, WRAP, t = 14))
    val result = LinearLayout(this)
    result.orientation = LinearLayout.VERTICAL
    col.addView(result, lin(MATCH, WRAP, t = 16))

    fun start() {
        if (stage.isSpinning) return
        result.removeAllViews()
        result.background = null
        result.setPadding(0, 0, 0, 0)
        button.isEnabled = false
        button.alpha = 0.6f
        sv.smoothScrollTo(0, 0)
        stage.spin()
    }
    button.setOnClickListener { start() }
    stage.setOnClickListener { start() }
    stage.onPass = { name.text = it.title }
    stage.onWinner = { picked ->
        val g = Genres.byKey(picked.genre)
        button.isEnabled = true
        button.alpha = 1f
        name.text = picked.title
        name.pop(1.12f)
        seal.set(g)
        seal.pop(1.4f)
        scene.setKey(picked.genre, g.primary, true)
        result.setPadding(dp(12), dp(14), dp(12), dp(14))
        result.background = roundRect(Palette.card, dp(26).toFloat(), gold.mid, dp(2))
        result.addView(buildQueroWinnerResult(picked, items, { d, l -> dialog.dismiss(); onOpen(d, l) }) { start() }, lin(MATCH, WRAP))
        result.riseIn(150L, 18, 450L)
    }
    dialog.setContentView(root)
    dialog.show()
}

/** Pôsteres em moldura dourada passando em perspectiva; só 5 existem, então cabe qualquer quantidade. */
private class QueroStage(ctx: Context, private val items: List<Drama>) : FrameLayout(ctx) {
    var isSpinning = false
        private set
    var onPass: ((Drama) -> Unit)? = null
    var onWinner: ((Drama) -> Unit)? = null
    private val deck = items.shuffled().toMutableList()
    private val frames = ArrayList<FrameLayout>()
    private val covers = ArrayList<CoverView>()
    private val bound = LongArray(5) { Long.MIN_VALUE }
    private var pos = 0f
    private var from = 0
    private var last = 0
    private var startTime = 0L

    init {
        clipChildren = false
        val gold = Metal.tone(1)
        for (i in 0 until 5) {
            val frame = FrameLayout(ctx)
            frame.background = gradient(gold.hi, gold.lo, ctx.dp(24).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.TL_BR)
            frame.setPadding(ctx.dp(5), ctx.dp(5), ctx.dp(5), ctx.dp(5))
            val cover = CoverView(ctx, 20)
            frame.addView(cover, LayoutParams(MATCH, MATCH))
            frame.addView(ShineOverlay(ctx, i * 0.19f), LayoutParams(MATCH, MATCH))
            addView(frame, LayoutParams(ctx.dp(188), ctx.dp(278), Gravity.CENTER))
            frames.add(frame)
            covers.add(cover)
        }
        place()
    }

    private fun place() {
        val middle = Math.round(pos)
        for (offset in -2..2) {
            val index = middle + offset
            val slot = Math.floorMod(index, 5)
            val drama = deck[Math.floorMod(index, deck.size)]
            if (bound[slot] != drama.id) {
                bound[slot] = drama.id
                covers[slot].bind(drama, context.dp(188))
            }
            val d = index - pos
            val far = kotlin.math.abs(d)
            val frame = frames[slot]
            frame.translationX = d * context.dp(108)
            frame.scaleX = (1f - far * 0.2f).coerceAtLeast(0.4f)
            frame.scaleY = frame.scaleX
            frame.rotationY = d.coerceIn(-1f, 1f) * -34f
            frame.alpha = (1.6f - far * 0.6f).coerceIn(0f, 1f)
            frame.elevation = context.dp(20) - far * context.dp(8)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val t = ((android.os.SystemClock.uptimeMillis() - startTime) / 5600f).coerceAtMost(1f)
            val eased = 1f - (1f - t) * (1f - t) * (1f - t) * (1f - t)
            pos = from + STEPS * eased
            place()
            val middle = Math.round(pos)
            if (middle != last) {
                last = middle
                onPass?.invoke(deck[Math.floorMod(middle, deck.size)])
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            }
            if (t < 1f) postOnAnimation(this) else {
                isSpinning = false
                onWinner?.invoke(deck[Math.floorMod(middle, deck.size)])
            }
        }
    }

    fun spin() {
        if (isSpinning) return
        from = Math.round(pos)
        // sorteio uniforme: o escolhido vai para a posição onde o giro termina
        val target = Math.floorMod(from + STEPS, deck.size)
        java.util.Collections.swap(deck, target, java.util.Random().nextInt(deck.size))
        startTime = android.os.SystemClock.uptimeMillis()
        isSpinning = true
        postOnAnimation(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        isSpinning = false
        super.onDetachedFromWindow()
    }

    private companion object {
        const val STEPS = 40
    }
}

/** Ficha detalhada exibida após a roleta parar. */
private fun Context.buildQueroWinnerResult(
    drama: Drama,
    all: List<Drama>,
    onOpen: (Drama, List<Drama>) -> Unit,
    onSpinAgain: () -> Unit
): View {
    val result = LinearLayout(this)
    result.orientation = LinearLayout.VERTICAL
    result.gravity = Gravity.CENTER_HORIZONTAL

    val eyebrow = LinearLayout(this)
    eyebrow.orientation = LinearLayout.HORIZONTAL
    eyebrow.gravity = Gravity.CENTER
    eyebrow.addView(IconView(this, "sparkle", QUERO_TINT, 13), lin(WRAP, WRAP, r = 5))
    eyebrow.addView(label("RESULTADO DO GIRO", 9f, QUERO_TINT, true), lin(WRAP, WRAP, r = 5))
    eyebrow.addView(IconView(this, "sparkle", QUERO_TINT, 13), lin(WRAP, WRAP))
    result.addView(eyebrow, lin(MATCH, WRAP))

    val cover = CoverView(this, 18, true)
    cover.bind(drama, dp(230))
    cover.elevation = dp(3).toFloat()
    result.addView(cover, lin(dp(112), dp(140), t = 10))

    val title = label(drama.title, 19f, Palette.text, true, true)
    title.gravity = Gravity.CENTER
    result.addView(title, lin(MATCH, WRAP, t = 9))
    val original = drama.original.trim()
    if (original.isNotEmpty() && !original.equals(drama.title.trim(), ignoreCase = true)) {
        val originalTitle = label(original, 10.5f, Palette.muted)
        originalTitle.gravity = Gravity.CENTER
        originalTitle.maxLines = 1
        originalTitle.ellipsize = TextUtils.TruncateAt.END
        result.addView(originalTitle, lin(MATCH, WRAP, t = 2))
    }

    val tags = FlowLayout(this)
    tags.center = true
    tags.hGap = dp(6)
    tags.vGap = dp(6)
    val tagKeys = (listOf(drama.genre) + shelfPick(drama)).distinct().take(4)
    for (key in tagKeys) {
        if (OtherGenres.exists(key)) {
            tags.addView(otherPill(OtherGenres.byKey(key), 9.5f))
        } else {
            val genre = Genres.byKey(key)
            tags.addView(vividPill(genre.label, genre.icon, genre.colors, 9.5f))
        }
    }
    result.addView(tags, lin(MATCH, WRAP, t = 9))

    val episodes = totalEps(drama)
    val episodeText = when {
        drama.kind == "filme" -> "Filme"
        episodes > 0 -> "$episodes episódios"
        seasonCount(drama) > 1 -> "${seasonCount(drama)} temporadas"
        else -> "Série"
    }
    val metadata = LinearLayout(this)
    metadata.orientation = LinearLayout.HORIZONTAL
    metadata.addView(queroMetaCell("PAÍS", drama.country.ifBlank { "Não informado" }), lin(0, WRAP, 1f, l = 3, r = 3))
    metadata.addView(queroMetaCell("ANO", normalizeYears(drama.year).ifBlank { "Não informado" }), lin(0, WRAP, 1f, l = 3, r = 3))
    metadata.addView(queroMetaCell("EPISÓDIOS", episodeText), lin(0, WRAP, 1f, l = 3, r = 3))
    result.addView(metadata, lin(MATCH, WRAP, t = 12))

    val streamingHeader = label("ONDE ASSISTIR", 8.5f, Palette.muted, true)
    streamingHeader.gravity = Gravity.CENTER
    result.addView(streamingHeader, lin(MATCH, WRAP, t = 11))
    val streamingRow = FlowLayout(this)
    streamingRow.center = true
    streamingRow.hGap = dp(6)
    streamingRow.vGap = dp(5)
    val streams = Streamings.parse(drama.platform)
    if (streams.isEmpty()) {
        streamingRow.addView(pill("Não informado", mixColor(QUERO_TINT, Palette.card, 0.82f), QUERO_TINT, 9.5f))
    } else {
        for (stream in streams.take(4)) streamingRow.addView(streamChip(stream, 9.5f))
    }
    result.addView(streamingRow, lin(MATCH, WRAP, t = 5))

    val synopsis = drama.synopsis.trim()
    if (synopsis.isNotEmpty()) {
        val synopsisHeader = label("SINOPSE", 8.5f, Palette.muted, true)
        synopsisHeader.gravity = Gravity.CENTER
        result.addView(synopsisHeader, lin(MATCH, WRAP, t = 11))
        val summary = label(synopsis, 11f, Palette.muted)
        summary.gravity = Gravity.CENTER
        summary.maxLines = 4
        summary.ellipsize = TextUtils.TruncateAt.END
        result.addView(summary, lin(MATCH, WRAP, t = 4))
    }

    val actions = LinearLayout(this)
    actions.orientation = LinearLayout.HORIZONTAL
    val open = bigPill("Abrir ficha", QUERO_TINT, Color.WHITE, 10.5f, "bookmark")
    open.background = gradient(Palette.pink, QUERO_TINT, dp(22).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT)
    open.gravity = Gravity.CENTER
    open.setPadding(dp(8), dp(12), dp(8), dp(12))
    open.setOnClickListener { onOpen(drama, all) }
    actions.addView(open, lin(0, WRAP, 1f, r = 5))

    val again = bigPill("Girar de novo", mixColor(QUERO_TINT, Palette.card, 0.82f), QUERO_TINT, 10.5f, "replay")
    again.background = roundRect(mixColor(QUERO_TINT, Palette.card, 0.84f), dp(22).toFloat(), mixColor(QUERO_TINT, Palette.card, 0.58f), dp(1))
    again.gravity = Gravity.CENTER
    again.setPadding(dp(8), dp(12), dp(8), dp(12))
    again.setOnClickListener { onSpinAgain() }
    actions.addView(again, lin(0, WRAP, 1f, l = 5))
    result.addView(actions, lin(MATCH, WRAP, t = 14))
    return result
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
