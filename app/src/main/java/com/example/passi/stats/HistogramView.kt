package com.example.passi.stats

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.passi.R
import com.example.passi.core.data.StepRepository
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

class HistogramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var data: List<Int> = emptyList()
    private var goal: Int = StepRepository.default_goal
    private var animProgress: Float = 1f
    private var animator: ValueAnimator? = null
    private var selectedIndex: Int = -1
    private val todayIndex: Int
        get() = LocalDate.now().dayOfWeek.value - 1

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())
    private val rect = RectF()
    private val boldTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    private var primaryGradient: LinearGradient? = null
    private var successGradient: LinearGradient? = null
    private var gradientTop = -1f
    private var gradientBottom = -1f
    private var cachedPrimary = 0
    private var cachedSuccess = 0

    private fun dp(valore: Float) = valore * resources.displayMetrics.density
    private fun sp(valore: Float) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        valore,
        resources.displayMetrics
    )

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return value.data
    }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val goalLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(4f)), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(12f)
        textAlign = Paint.Align.CENTER
    }
    private val todayPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }
    private val tooltipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tooltipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(12f)
        textAlign = Paint.Align.CENTER
        typeface = boldTypeface
    }

    fun setData(passi: List<Int>, obiettivo: Int) {
        data = passi.toList()
        goal = if (obiettivo > 0) obiettivo else StepRepository.default_goal
        selectedIndex = -1

        animator?.cancel()
        if (data.any { it > 0 }) {
            animProgress = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 550L
                interpolator = DecelerateInterpolator(2f)
                addUpdateListener {
                    animProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            animProgress = 1f
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (data.isEmpty() || width == 0) return super.onTouchEvent(event)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val passoX = (width - paddingLeft - paddingRight).toFloat() / data.size
                val relativeX = event.x - paddingLeft
                val idx = (relativeX / passoX).toInt().coerceIn(0, data.lastIndex)
                val centroX = paddingLeft + passoX * (idx + 0.5f)
                if (abs(event.x - centroX) <= passoX * 0.5f) {
                    selectedIndex = if (selectedIndex == idx) -1 else idx
                    performClick()
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun ensureGradients(topY: Float, bottomY: Float, colorPrimary: Int, colorSuccess: Int) {
        if (gradientTop == topY && gradientBottom == bottomY &&
            cachedPrimary == colorPrimary && cachedSuccess == colorSuccess
        ) {
            return
        }
        gradientTop = topY
        gradientBottom = bottomY
        cachedPrimary = colorPrimary
        cachedSuccess = colorSuccess
        primaryGradient = LinearGradient(
            0f, topY, 0f, bottomY,
            colorPrimary,
            ColorUtils.setAlphaComponent(colorPrimary, 175),
            Shader.TileMode.CLAMP
        )
        successGradient = LinearGradient(
            0f, topY, 0f, bottomY,
            colorSuccess,
            ColorUtils.setAlphaComponent(colorSuccess, 175),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty() || width == 0 || height == 0) return

        val left = paddingLeft.toFloat()
        val right = (width - paddingRight).toFloat()
        val top = paddingTop.toFloat()
        val bottom = (height - paddingBottom).toFloat()
        val usableWidth = right - left
        val usableHeight = bottom - top
        if (usableWidth <= 0f || usableHeight <= 0f) return

        val colorPrimary = themeColor(com.google.android.material.R.attr.colorPrimary)
        val colorPrimaryContainer = themeColor(com.google.android.material.R.attr.colorPrimaryContainer)
        val colorOnPrimaryContainer = themeColor(com.google.android.material.R.attr.colorOnPrimaryContainer)
        val colorSurfaceHighest = themeColor(com.google.android.material.R.attr.colorSurfaceContainerHighest)
        val colorOnSurface = themeColor(com.google.android.material.R.attr.colorOnSurface)
        val colorOnSurfaceVariant = themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
        val colorOutlineVariant = themeColor(com.google.android.material.R.attr.colorOutlineVariant)
        val colorInverseSurface = themeColor(com.google.android.material.R.attr.colorSurfaceInverse)
        val colorInverseOnSurface = themeColor(com.google.android.material.R.attr.colorOnSurfaceInverse)
        val colorSuccess = ContextCompat.getColor(context, R.color.app_success)

        trackPaint.color = ColorUtils.setAlphaComponent(colorSurfaceHighest, 170)
        gridPaint.color = ColorUtils.setAlphaComponent(colorOutlineVariant, 100)
        goalLinePaint.color = ColorUtils.setAlphaComponent(colorSuccess, 200)
        todayPillPaint.color = colorPrimaryContainer
        tooltipBgPaint.color = colorInverseSurface
        tooltipTextPaint.color = colorInverseOnSurface

        val labelMetrics = labelPaint.fontMetrics
        val labelHeight = labelMetrics.descent - labelMetrics.ascent
        val pillVerticalPad = dp(4f)
        val spazioSotto = labelHeight + pillVerticalPad * 2 + dp(8f)

        val tooltipMetrics = tooltipTextPaint.fontMetrics
        val tooltipHeight = (tooltipMetrics.descent - tooltipMetrics.ascent) + dp(10f)
        val spazioSopra = tooltipHeight + dp(10f)

        val asseY = bottom - spazioSotto
        val areaTop = top + spazioSopra
        val altezzaMax = asseY - areaTop
        if (altezzaMax <= 0f) return

        ensureGradients(areaTop, asseY, colorPrimary, colorSuccess)

        val goalEffettivo = if (goal > 0) goal else StepRepository.default_goal
        val fondoScala = maxOf(goalEffettivo * 1.35f, (data.maxOrNull() ?: 0) * 1.15f)

        val slotWidth = usableWidth / data.size
        val larghezzaBarra = (slotWidth * 0.52f).coerceAtMost(dp(34f))
        val cornerRadius = larghezzaBarra / 2f

        // Linee guida orizzontali leggere (50% e base)
        val halfY = asseY - altezzaMax * 0.5f
        canvas.drawLine(left, halfY, right, halfY, gridPaint)
        canvas.drawLine(left, asseY, right, asseY, gridPaint)

        // Track di sfondo + barre arrotondate
        val oggi = todayIndex
        for (i in data.indices) {
            val centroX = left + slotWidth * (i + 0.5f)
            val sinistra = centroX - larghezzaBarra / 2f
            val destra = centroX + larghezzaBarra / 2f

            // Corsia di sfondo a pillola per tutti i giorni
            rect.set(sinistra, areaTop, destra, asseY)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, trackPaint)

            val valore = data[i]
            val targetAltezza = (valore / fondoScala * altezzaMax).coerceIn(0f, altezzaMax)
            val altezzaBarra = if (valore > 0) {
                (targetAltezza * animProgress).coerceAtLeast(dp(6f).coerceAtMost(altezzaMax))
            } else {
                0f
            }

            if (altezzaBarra > 0f) {
                val cima = asseY - altezzaBarra
                val goalRaggiunto = valore >= goalEffettivo
                barPaint.shader = if (goalRaggiunto) successGradient else primaryGradient
                barPaint.alpha = if (selectedIndex != -1 && selectedIndex != i) 130 else 255
                rect.set(sinistra, cima, destra, asseY)
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, barPaint)
            }

            // Etichetta compatta sopra la barra (se non c'e' il tooltip su questa barra)
            if (valore > 0 && selectedIndex != i) {
                val cima = asseY - altezzaBarra
                valuePaint.color = if (selectedIndex != -1) {
                    ColorUtils.setAlphaComponent(colorOnSurfaceVariant, 140)
                } else {
                    colorOnSurfaceVariant
                }
                val valoreY = (cima - dp(6f)).coerceAtLeast(top + (-valuePaint.fontMetrics.ascent))
                canvas.drawText(formatCompact(valore), centroX, valoreY, valuePaint)
            }

            // Etichetta giorno asse X con pillola sul giorno corrente
            val labelText = getWeekday(i)
            val labelCenterY = asseY + dp(8f) + pillVerticalPad - labelMetrics.ascent
            if (i == oggi) {
                val textW = labelPaint.measureText(labelText)
                val pillHalfW = (textW / 2f + dp(8f)).coerceAtMost(slotWidth * 0.48f)
                val pillTop = asseY + dp(8f)
                val pillBottom = pillTop + labelHeight + pillVerticalPad * 2
                rect.set(centroX - pillHalfW, pillTop, centroX + pillHalfW, pillBottom)
                canvas.drawRoundRect(rect, dp(10f), dp(10f), todayPillPaint)

                labelPaint.color = colorOnPrimaryContainer
                labelPaint.typeface = boldTypeface
            } else {
                labelPaint.color = if (i == selectedIndex) colorOnSurface else colorOnSurfaceVariant
                labelPaint.typeface = if (i == selectedIndex) boldTypeface else Typeface.DEFAULT
            }
            canvas.drawText(labelText, centroX, labelCenterY, labelPaint)
        }

        // Linea tratteggiata dell'obiettivo
        val goalY = asseY - (goalEffettivo / fondoScala * altezzaMax)
        canvas.drawLine(left, goalY, right, goalY, goalLinePaint)

        // Tooltip interattivo sopra la barra selezionata
        if (selectedIndex in data.indices) {
            val idx = selectedIndex
            val centroX = left + slotWidth * (idx + 0.5f)
            val valore = data[idx]
            val targetAltezza = (valore / fondoScala * altezzaMax).coerceIn(0f, altezzaMax)
            val cima = asseY - targetAltezza * animProgress

            val testoTooltip = context.getString(
                R.string.grafico_passi_tooltip,
                numberFormat.format(valore)
            )
            val textWidth = tooltipTextPaint.measureText(testoTooltip)
            val pillW = textWidth + dp(16f)
            val pillBottom = (cima - dp(8f)).coerceAtLeast(top + tooltipHeight)
            val pillTop = pillBottom - tooltipHeight
            val pillLeft = (centroX - pillW / 2f).coerceIn(left, right - pillW)
            val pillRight = pillLeft + pillW

            rect.set(pillLeft, pillTop, pillRight, pillBottom)
            canvas.drawRoundRect(rect, tooltipHeight / 2f, tooltipHeight / 2f, tooltipBgPaint)

            val textY = pillTop +
                (tooltipHeight - (tooltipMetrics.descent - tooltipMetrics.ascent)) / 2f -
                tooltipMetrics.ascent
            canvas.drawText(testoTooltip, (pillLeft + pillRight) / 2f, textY, tooltipTextPaint)
        }
    }

    private fun formatCompact(steps: Int): String = if (steps >= 1_000) {
        String.format(Locale.getDefault(), "%.1fk", steps / 1000f)
            .replace(",0k", "k")
            .replace(".0k", "k")
    } else {
        steps.toString()
    }

    private fun getWeekday(index: Int): String {
        val day = DayOfWeek.of(index + 1)
        val raw = day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).trimEnd('.')
        return raw.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }
}
