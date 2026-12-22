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

/** Roleta da aba Quero ver: uma fatia por título, com seleção uniforme e animação de parada. */
fun Context.buildQueroRoleta(
    items: List<Drama>,
    onOpen: (Drama, List<Drama>) -> Unit
): View {
    val panel = LinearLayout(this)
    panel.orientation = LinearLayout.VERTICAL
    panel.setPadding(dp(14), dp(16), dp(14), dp(14))
    panel.background = roundRect(
        Palette.card,
        dp(30).toFloat(),
        mixColor(Palette.line, QUERO_TINT, 0.30f),
        dp(1)
    )
    panel.elevation = dp(3).toFloat()

    val heading = LinearLayout(this)
    heading.orientation = LinearLayout.HORIZONTAL
    heading.gravity = Gravity.CENTER
    heading.addView(IconView(this, "sparkle", QUERO_TINT, 18), lin(WRAP, WRAP, r = 7))
    heading.addView(label("Roleta do destino", 18f, Palette.text, true, true), lin(WRAP, WRAP, r = 7))
    heading.addView(IconView(this, "heart", Palette.pink, 16), lin(WRAP, WRAP))
    panel.addView(heading, lin(MATCH, WRAP))

    val count = label("${items.size} DORAMAS  ·  CHANCES IGUAIS", 9.5f, QUERO_TINT, true)
    count.gravity = Gravity.CENTER
    count.setPadding(dp(11), dp(6), dp(11), dp(6))
    count.background = roundRect(mixColor(QUERO_TINT, Palette.card, 0.84f), dp(20).toFloat())
    panel.addView(count, lin(WRAP, WRAP, t = 9).apply { gravity = Gravity.CENTER })

    val sub = label("Cada fatia traz um título da sua lista. Boa sorte!", 11.5f, Palette.muted)
    sub.gravity = Gravity.CENTER
    panel.addView(sub, lin(MATCH, WRAP, t = 5))

    val wheelSize = min(dp(276), resources.displayMetrics.widthPixels - dp(64)).coerceAtLeast(dp(220))
    val stage = FrameLayout(this)
    val halo = View(this)
    halo.background = ovalGradient(
        mixColor(QUERO_TINT, Palette.card, 0.78f),
        mixColor(Palette.pink, Palette.card, 0.86f)
    )
    stage.addView(halo, FrameLayout.LayoutParams(wheelSize + dp(16), wheelSize + dp(16), Gravity.CENTER))
    val wheel = QueroWheelView(this, items)
    wheel.contentDescription = "Roleta com ${items.size} doramas; toque para girar"
    stage.addView(wheel, FrameLayout.LayoutParams(wheelSize, wheelSize, Gravity.CENTER))
    panel.addView(stage, lin(MATCH, dp(296), t = 5))

    val spinButton = bigPill("Girar e descobrir", QUERO_TINT, Color.WHITE, 14f, "sparkle")
    spinButton.background = gradient(Palette.pink, QUERO_TINT, dp(24).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT)
    spinButton.elevation = dp(2).toFloat()
    panel.addView(spinButton, lin(MATCH, WRAP, t = 5))

    val fair = label("Todos os títulos têm a mesma chance", 10f, Palette.muted)
    fair.gravity = Gravity.CENTER
    panel.addView(fair, lin(MATCH, WRAP, t = 8))

    val resultBox = LinearLayout(this)
    resultBox.orientation = LinearLayout.VERTICAL
    resultBox.setPadding(dp(10), dp(12), dp(10), dp(12))
    resultBox.background = roundRect(
        mixColor(Palette.card, QUERO_TINT, 0.035f),
        dp(24).toFloat(),
        mixColor(Palette.line, QUERO_TINT, 0.22f),
        dp(1)
    )
    panel.addView(resultBox, lin(MATCH, WRAP, t = 14))
    showQueroResultPlaceholder(resultBox, items.size)

    fun startSpin() {
        if (wheel.isSpinning) return
        spinButton.isEnabled = false
        spinButton.alpha = 0.72f
        wheel.spin()
    }
    spinButton.setOnClickListener { startSpin() }
    wheel.setOnClickListener { startSpin() }
    wheel.onWinner = { picked ->
        spinButton.isEnabled = true
        spinButton.alpha = 1f
        resultBox.removeAllViews()
        resultBox.addView(
            buildQueroWinnerResult(picked, items, onOpen) { startSpin() },
            lin(MATCH, WRAP)
        )
        resultBox.riseIn(0L, 12, 420L)
    }
    return panel
}

/** A roleta fica visível antes do primeiro giro, sem fingir que já houve um resultado. */
private fun Context.showQueroResultPlaceholder(box: LinearLayout, count: Int) {
    val eyebrow = label("RESULTADO DO GIRO", 9f, QUERO_TINT, true)
    eyebrow.gravity = Gravity.CENTER
    box.addView(eyebrow, lin(MATCH, WRAP))

    val badge = FrameLayout(this)
    badge.background = ovalGradient(
        mixColor(QUERO_TINT, Palette.card, 0.76f),
        mixColor(Palette.pink, Palette.card, 0.83f)
    )
    badge.addView(IconView(this, "sparkle", QUERO_TINT, 30), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    box.addView(badge, lin(dp(70), dp(70), t = 10).apply { gravity = Gravity.CENTER })

    val title = label("Seu escolhido aparece aqui", 14f, Palette.text, true, true)
    title.gravity = Gravity.CENTER
    box.addView(title, lin(MATCH, WRAP, t = 8))
    val message = label("Gire a roleta para sortear 1 entre $count doramas e ver todos os detalhes.", 10.5f, Palette.muted)
    message.gravity = Gravity.CENTER
    message.maxLines = 2
    box.addView(message, lin(MATCH, WRAP, t = 4))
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
    title.maxLines = 2
    title.ellipsize = TextUtils.TruncateAt.END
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

/** Canvas da roleta. O texto de cada fatia usa o mesmo raio e fica centrado no seu setor. */
private class QueroWheelView(ctx: Context, private val items: List<Drama>) : View(ctx) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val arc = RectF()
    private val icon = IconDrawable("sparkle", Color.WHITE)
    private var rotation = 0f
    private var animator: ValueAnimator? = null
    var isSpinning: Boolean = false
        private set
    var onWinner: ((Drama) -> Unit)? = null

    init {
        isClickable = true
        isFocusable = true
        elevation = dp(5).toFloat()
    }

    private fun px(v: Float): Float = v * density

    fun spin() {
        if (isSpinning || items.isEmpty()) return
        val winnerIndex = java.util.Random().nextInt(items.size)
        val sweep = 360f / items.size
        val stopAt = -(winnerIndex + 0.5f) * sweep
        val minimumStop = rotation + 5f * 360f
        val target = stopAt + 360f * ceil((minimumStop - stopAt) / 360f)
        isSpinning = true
        animator = ValueAnimator.ofFloat(rotation, target).apply {
            duration = 4600L
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener {
                rotation = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    isSpinning = false
                    if (!cancelled) onWinner?.invoke(items[winnerIndex])
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = dp(276)
        val width = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(widthMeasureSpec)
            MeasureSpec.AT_MOST -> min(desired, MeasureSpec.getSize(widthMeasureSpec))
            else -> desired
        }
        val height = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            MeasureSpec.AT_MOST -> min(desired, MeasureSpec.getSize(heightMeasureSpec))
            else -> desired
        }
        val size = min(width, height)
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return
        val cx = width / 2f
        val cy = height / 2f
        val outer = min(width, height) / 2f - px(2f)

        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            cx - outer, cy - outer, cx + outer, cy + outer,
            intArrayOf(Color.parseColor("#F8D98F"), Color.WHITE, QUERO_TINT, Color.WHITE, Color.parseColor("#F8D98F")),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, outer, paint)
        paint.shader = null
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, outer - px(5f), paint)

        val radius = outer - px(11f)
        arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val step = 360f / items.size
        canvas.save()
        canvas.rotate(rotation, cx, cy)
        for (i in items.indices) {
            paint.style = Paint.Style.FILL
            paint.color = segmentColor(items[i], i)
            canvas.drawArc(arc, -90f + i * step, step, true, paint)
        }

        paint.color = Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = px(2f)
        for (i in items.indices) {
            val a = Math.toRadians((-90f + i * step).toDouble())
            canvas.drawLine(cx, cy, cx + cos(a).toFloat() * radius, cy + sin(a).toFloat() * radius, paint)
        }

        for (i in items.indices) {
            val drama = items[i]
            val middle = -90f + (i + 0.5f) * step
            val radians = Math.toRadians(middle.toDouble())
            val iconRadius = radius * 0.77f
            val iconX = cx + cos(radians).toFloat() * iconRadius
            val iconY = cy + sin(radians).toFloat() * iconRadius
            val iconSize = px(when {
                items.size <= 9 -> 16f
                items.size <= 16 -> 12f
                else -> 9f
            })
            drawSymbol(canvas, Genres.byKey(drama.genre).icon, Color.WHITE, iconX, iconY, iconSize)

            val labelRadius = radius * 0.54f
            val labelX = cx + cos(radians).toFloat() * labelRadius
            val labelY = cy + sin(radians).toFloat() * labelRadius
            drawCenteredTitle(canvas, drama.title, labelX, labelY, radius, step)
        }
        canvas.restore()

        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, px(31f), paint)
        paint.shader = LinearGradient(
            cx - px(25f), cy - px(25f), cx + px(25f), cy + px(25f),
            intArrayOf(Palette.pink, QUERO_TINT), null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, px(27f), paint)
        paint.shader = null
        drawSymbol(canvas, "sparkle", Color.WHITE, cx, cy - px(6f), px(16f))
        paint.color = Color.WHITE
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = px(7f)
        canvas.drawText("GIRAR", cx, cy + px(17f), paint)

        drawPointer(canvas, cx, cy - radius - px(4f))
        drawRimSparkles(canvas, cx, cy, outer)
    }

    private fun segmentColor(drama: Drama, index: Int): Int {
        val base = Genres.byKey(drama.genre).primary
        return when (index % 3) {
            0 -> mixColor(base, Color.BLACK, 0.07f)
            1 -> mixColor(base, Color.WHITE, 0.06f)
            else -> mixColor(base, Color.BLACK, 0.13f)
        }
    }

    private fun drawCenteredTitle(canvas: Canvas, raw: String, x: Float, y: Float, radius: Float, step: Float) {
        val n = items.size
        titlePaint.textAlign = Paint.Align.CENTER
        titlePaint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        titlePaint.textSize = px(when {
            n <= 6 -> 9f
            n <= 9 -> 8f
            n <= 13 -> 6.8f
            n <= 20 -> 5.8f
            else -> 4.8f
        })
        titlePaint.color = Color.WHITE
        titlePaint.setShadowLayer(px(1.4f), 0f, px(1f), Color.argb(210, 50, 28, 54))
        val labelRadius = radius * 0.54f
        val width = (2f * labelRadius * sin(Math.toRadians((step / 2f).toDouble())).toFloat() * 0.90f).coerceAtLeast(px(18f))
        val lines = titleLines(raw, width)
        val lineHeight = titlePaint.textSize * 1.05f
        val firstBaseline = y - ((lines.size - 1) * lineHeight / 2f) - (titlePaint.ascent() + titlePaint.descent()) / 2f
        for ((index, line) in lines.withIndex()) {
            canvas.drawText(line, x, firstBaseline + index * lineHeight, titlePaint)
        }
        titlePaint.clearShadowLayer()
    }

    private fun titleLines(raw: String, maxWidth: Float): List<String> {
        val words = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return listOf("")
        val first = StringBuilder()
        val second = StringBuilder()
        for (word in words) {
            val target = if (first.isEmpty()) first else if (second.isEmpty()) second else second
            val candidate = if (target.isEmpty()) word else target.toString() + " " + word
            if (target === second && second.isNotEmpty() && titlePaint.measureText(candidate) > maxWidth) {
                second.append(" ").append(word)
            } else if (titlePaint.measureText(candidate) <= maxWidth || target.isEmpty()) {
                if (target.isNotEmpty()) target.append(' ')
                target.append(word)
            } else if (second.isEmpty()) {
                second.append(word)
            } else {
                second.append(' ').append(word)
            }
        }
        val lines = mutableListOf<String>()
        if (first.isNotEmpty()) lines.add(TextUtils.ellipsize(first, titlePaint, maxWidth, TextUtils.TruncateAt.END).toString())
        if (second.isNotEmpty()) lines.add(TextUtils.ellipsize(second, titlePaint, maxWidth, TextUtils.TruncateAt.END).toString())
        return lines.take(2).ifEmpty { listOf(TextUtils.ellipsize(raw, titlePaint, maxWidth, TextUtils.TruncateAt.END).toString()) }
    }

    private fun drawSymbol(canvas: Canvas, name: String, color: Int, x: Float, y: Float, size: Float) {
        icon.name = name
        icon.color = color
        val half = (size / 2f).toInt().coerceAtLeast(1)
        icon.setBounds(-half, -half, half, half)
        canvas.save()
        canvas.translate(x, y)
        icon.draw(canvas)
        canvas.restore()
    }

    private fun drawPointer(canvas: Canvas, cx: Float, top: Float) {
        val r = px(15f)
        val path = Path().apply {
            moveTo(cx, top + px(38f))
            cubicTo(cx - px(5f), top + px(31f), cx - r, top + px(20f), cx - r, top + px(13f))
            cubicTo(cx - r, top + px(4f), cx - px(8f), top, cx, top)
            cubicTo(cx + px(8f), top, cx + r, top + px(4f), cx + r, top + px(13f))
            cubicTo(cx + r, top + px(20f), cx + px(5f), top + px(31f), cx, top + px(38f))
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
        paint.color = Palette.pink
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = px(2f)
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(cx, top + px(13f), px(4f), paint)
    }

    private fun drawRimSparkles(canvas: Canvas, cx: Float, cy: Float, outer: Float) {
        val specs = listOf(42f to "star", 138f to "blossom", 222f to "heart", 318f to "sparkle")
        for ((degrees, name) in specs) {
            val angle = Math.toRadians(degrees.toDouble())
            val x = cx + cos(angle).toFloat() * (outer - px(2f))
            val y = cy + sin(angle).toFloat() * (outer - px(2f))
            drawSymbol(canvas, name, if (name == "heart") Palette.pink else QUERO_TINT, x, y, px(9f))
        }
    }
}
