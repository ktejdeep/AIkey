package com.aikey.keyboard.ui.keyboard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.SystemClock
import android.widget.TextView
import androidx.core.graphics.PathParser
import androidx.core.graphics.toColorInt
import kotlin.math.min
import kotlin.math.roundToInt

internal class GlassTone(top: String, bottom: String, text: String) {
    val top = top.toColorInt()
    val bottom = bottom.toColorInt()
    val ink = text.toColorInt()
}

internal class KeyboardPalette private constructor(
    val dark: Boolean,
    val letter: GlassTone,
    val function: GlassTone,
    val space: GlassTone,
    val accent: GlassTone,
    val chip: GlassTone
) {
    val toolbarText = letter.ink
    val emphasis = if (dark) 0xFF95E9FF.toInt() else 0xFF085470.toInt()

    // A few broad washes on the keyboard itself provide depth without sampling
    // app content or creating a blur layer on each button.
    fun backdrop(width: Int): LayerDrawable {
        val base = if (dark) intArrayOf(0xF9142034.toInt(), 0xFA0A101F.toInt(), 0xF917172C.toInt())
            else intArrayOf(0xF5D1E4F1.toInt(), 0xFAE2E8F3.toInt(), 0xF5DBDCF4.toInt())
        fun glow(x: Float, y: Float, color: Int) = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = width * 0.68f
            setGradientCenter(x, y)
            colors = intArrayOf(color, Color.TRANSPARENT)
        }
        return LayerDrawable(arrayOf(
            GradientDrawable(GradientDrawable.Orientation.TL_BR, base),
            glow(0.04f, 0.18f, if (dark) 0x463099B7 else 0x50AAEDFF),
            glow(0.94f, 0.8f, if (dark) 0x445E54CB else 0x40C1B5F4)
        ))
    }

    fun toolbar() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        if (dark) intArrayOf(0x18FFFFFF, 0x04121C37) else intArrayOf(0x44FFFFFF, 0x11FFFFFF)
    )

    companion object {
        val Dark = KeyboardPalette(
            true,
            letter = GlassTone("#C744526B", "#BC283347", "#F8FBFF"),
            function = GlassTone("#CB30415B", "#D3192339", "#CBEAFF"),
            space = GlassTone("#C43F536E", "#BA25354D", "#D5E8FF"),
            accent = GlassTone("#FFAAEDFF", "#FF72BFF8", "#081E37"),
            chip = GlassTone("#614E6A89", "#51253B5D", "#EEF6FF")
        )
        val Light = KeyboardPalette(
            false,
            letter = GlassTone("#FAFFFFFF", "#C9ECF2FC", "#132039"),
            function = GlassTone("#DBE5F2FF", "#C1B2C9E6", "#143453"),
            space = GlassTone("#E8F5FAFF", "#C5D0E4F5", "#203A58"),
            accent = GlassTone("#FF176293", "#FF123D78", "#FFFFFF"),
            chip = GlassTone("#92FFFFFF", "#77D6E9FA", "#152D48")
        )
    }
}

// Keep icons monochrome across OEM fonts, including Shift and the emoji switch.
internal enum class KeyIcon(pathData: String, val description: String) {
    SHIFT("M3 12L12 3L21 12H16V20H8V12Z", "Shift"),
    LOCK("M3 11L12 2L21 11H16V17H8V11Z M8 21H16", "Caps lock"),
    DELETE("M2 12L8 4.5H20Q22 4.5 22 6.5V17.5Q22 19.5 20 19.5H8Z M11 9L17 15 M17 9L11 15", "Backspace"),
    RETURN("M20 5V12Q20 14 18 14H4 M9 9L4 14L9 19", "Enter"),
    SMILE("M21.5 12A9.5 9.5 0 1 1 2.5 12A9.5 9.5 0 1 1 21.5 12 M8.5 9V10 M15.5 9V10 M8 14Q12 19 16 14", "Emoji"),
    GLOBE("M21.5 12A9.5 9.5 0 1 1 2.5 12A9.5 9.5 0 1 1 21.5 12 M12 2.5C6.5 7 6.5 17 12 21.5C17.5 17 17.5 7 12 2.5 M3 12H21", "Switch keyboard"),
    SETTINGS("M3 7H6 M12 7H21 M3 17H12 M18 17H21 M12 7A3 3 0 1 1 6 7A3 3 0 1 1 12 7 M18 17A3 3 0 1 1 12 17A3 3 0 1 1 18 17", "Settings"),
    CLOSE("M6 6L18 18 M18 6L6 18", "Dismiss");

    val path: Path = PathParser.createPathFromPathData(pathData)
}

/** Scales only the painted surface, leaving hit testing and row measurement unchanged. */
@SuppressLint("ViewConstructor")
internal open class GlassButton(context: Context, private val key: Boolean = false) : TextView(context) {
    private val density = resources.displayMetrics.density
    private val paintLayer = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = RectF()
    private var palette: KeyboardPalette? = null
    private var tone: GlassTone? = null
    private var icon: KeyIcon? = null
    private var body: Shader? = null
    private var rim: Shader? = null
    private var reflection: Shader? = null
    private var releasedAt = 0L

    init {
        background = null
        val pad = (2 * density).roundToInt()
        setPadding(pad, 0, pad, 0)
        includeFontPadding = false
        maxLines = 1
    }

    fun style(colors: KeyboardPalette, surface: GlassTone?, symbol: KeyIcon? = null) {
        if (colors === palette && surface === tone && icon == symbol) return
        palette = colors
        tone = surface
        icon = symbol
        contentDescription = symbol?.description
        setTextColor(surface?.ink ?: colors.toolbarText)
        prepareFace()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        prepareFace()
    }

    private fun prepareFace() {
        val colors = palette ?: return
        if (width == 0 || height == 0) return
        val x = density * if (key) 2f else 2.5f
        val y = density * if (key) 2.5f else 4f
        face.set(x, y, width - x, height - y - density)
        if (face.isEmpty) return
        val tint = tone ?: colors.chip
        val shine = if (colors.dark) 0x53FFFFFF else 0x70FFFFFF
        body = LinearGradient(0f, face.top, 0f, face.bottom, tint.top, tint.bottom, Shader.TileMode.CLAMP)
        rim = LinearGradient(0f, face.top, 0f, face.bottom,
            intArrayOf(if (colors.dark) 0x6AFFFFFF else 0xDFFFFFFF.toInt(), 0x1AFFFFFF, 0x08FFFFFF, 0x22FFFFFF),
            floatArrayOf(0f, 0.18f, 0.8f, 1f), Shader.TileMode.CLAMP)
        reflection = LinearGradient(face.left, face.top, face.width() * 0.36f, face.bottom,
            intArrayOf(shine, 0x3FFFFFFF, 0x05FFFFFF, 0x00FFFFFF, 0x16FFFFFF),
            floatArrayOf(0f, 0.22f, 0.48f, 0.66f, 1f), Shader.TileMode.CLAMP)
    }

    override fun setPressed(pressed: Boolean) {
        if (isPressed == pressed) return
        super.setPressed(pressed)
        releasedAt = if (!pressed && ValueAnimator.areAnimatorsEnabled()) SystemClock.uptimeMillis() else 0L
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val colors = palette
        if (colors == null || face.isEmpty) {
            super.onDraw(canvas)
            return
        }
        val pressure = when {
            isPressed -> 1f
            releasedAt == 0L -> 0f
            else -> {
                val remaining = (1f - (SystemClock.uptimeMillis() - releasedAt) / 96f).coerceIn(0f, 1f)
                if (remaining > 0f) postInvalidateOnAnimation() else releasedAt = 0L
                remaining * remaining
            }
        }
        canvas.save()
        if (pressure > 0f) {
            canvas.translate(0f, density * 0.85f * pressure)
            val sx = 1f - pressure * min(0.048f, density * 3.2f / width)
            canvas.scale(sx, 1f - 0.055f * pressure, width / 2f, height / 2f)
        }
        if (tone != null || pressure > 0f) drawGlass(canvas, colors, pressure)
        val symbol = icon
        if (symbol == null) {
            super.onDraw(canvas)
        } else {
            val size = min(density * (if (key) 23f else 20f), min(face.width(), face.height()) * 0.8f)
            canvas.translate((width - size) / 2f, (height - size) / 2f)
            canvas.scale(size / 24f, size / 24f)
            paintLayer.shader = null
            paintLayer.color = currentTextColor
            paintLayer.style = Paint.Style.STROKE
            paintLayer.strokeWidth = 1.8f
            paintLayer.strokeCap = Paint.Cap.ROUND
            paintLayer.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(symbol.path, paintLayer)
        }
        canvas.restore()
    }

    private fun drawGlass(canvas: Canvas, colors: KeyboardPalette, pressure: Float) {
        val radius = min(density * if (key) 10f else 12f, min(face.width(), face.height()) * 0.42f)
        val opacity = if (tone == null) pressure else 1f
        val p = paintLayer
        p.style = Paint.Style.FILL
        p.shader = null
        if (key) {
            val depth = density * (1.65f - pressure)
            p.color = if (colors.dark) 0x99040A14.toInt() else 0x4523365A
            canvas.drawRoundRect(face.left, face.top + depth, face.right, face.bottom + depth, radius, radius, p)
        }
        p.shader = body
        p.alpha = (255 * opacity).toInt()
        canvas.drawRoundRect(face, radius, radius, p)
        if (pressure > 0f) {
            p.shader = reflection
            p.alpha = (pressure * 220).toInt()
            canvas.drawRoundRect(face, radius, radius, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = density * (0.85f + pressure * 0.45f)
        p.shader = rim
        p.alpha = ((195 + 60 * pressure) * opacity).toInt()
        canvas.drawRoundRect(face, radius, radius, p)
    }
}
