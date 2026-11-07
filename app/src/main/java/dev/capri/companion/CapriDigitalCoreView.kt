package dev.capri.companion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Relic 1's native animated 3D core.
 *
 * Drawn procedurally on Canvas (no bitmap, SVG, video, or network dependency):
 * organic energy ribbons gather into a folded geometric form, resolve into a
 * layered cylinder, expand into an exploded assembly, then reverse seamlessly.
 * Rotation-vector input supplies a restrained perspective response to device tilt.
 */
internal class CapriDigitalCoreView(context: Context) : View(context), SensorEventListener {
    private data class P3(val x: Float, val y: Float, val z: Float)
    private data class P2(val x: Float, val y: Float, val depth: Float)

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val matrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var sensorActive = false
    private var tiltX = 0f
    private var tiltY = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var startNanos = System.nanoTime()

    private val red = Color.rgb(255, 69, 107)
    private val redHot = Color.rgb(255, 105, 132)
    private val green = Color.rgb(36, 232, 121)
    private val greenHot = Color.rgb(128, 255, 177)
    private val white = Color.rgb(235, 255, 242)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val randomSeeds = IntArray(72) { i -> (i * 7919 + 104729) % 65521 }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startNanos = System.nanoTime()
        registerSensor()
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        unregisterSensor()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) {
            registerSensor()
            postInvalidateOnAnimation()
        } else unregisterSensor()
    }

    private fun registerSensor() {
        if (!sensorActive && isShown && rotationSensor != null) {
            sensorActive = sensors.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun unregisterSensor() {
        if (sensorActive) sensors.unregisterListener(this)
        sensorActive = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        SensorManager.getOrientation(matrix, orientation)
        targetY = orientation[1].coerceIn(-0.38f, 0.38f)
        targetX = orientation[2].coerceIn(-0.38f, 0.38f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (visibility != VISIBLE || width <= 0 || height <= 0) return
        tiltX += (targetX - tiltX) * 0.075f
        tiltY += (targetY - tiltY) * 0.075f

        val t = (System.nanoTime() - startNanos) / 1_000_000_000f
        val phase = (t % LOOP_SECONDS) / LOOP_SECONDS
        // Smoothly travel from mist -> formed cylinder -> exploded cylinder -> mist.
        val form = when {
            phase < 0.34f -> smooth(phase / 0.34f)
            phase < 0.58f -> 1f
            phase < 0.80f -> 1f
            else -> 1f - smooth((phase - 0.80f) / 0.20f)
        }
        val explode = when {
            phase < 0.48f -> 0f
            phase < 0.70f -> smooth((phase - 0.48f) / 0.22f)
            phase < 0.80f -> 1f
            else -> 1f - smooth((phase - 0.80f) / 0.20f)
        }
        val cx = width * 0.5f
        val cy = height * 0.485f
        val scale = min(width * 0.34f, height * 0.205f).coerceAtLeast(1f)
        val spin = t * 0.34f

        drawAtmosphere(canvas, cx, cy, scale, t)
        drawMistStructure(canvas, cx, cy, scale, spin, 1f - form)
        drawFoldedGeometry(canvas, cx, cy, scale, spin, 1f - smooth((form - 0.12f).coerceIn(0f, 1f)))
        drawCylinder(canvas, cx, cy, scale, spin, form, explode)
        drawEnergyFilaments(canvas, cx, cy, scale, spin, t, form, explode)
        drawParticles(canvas, cx, cy, scale, t, form)
        postInvalidateOnAnimation()
    }

    private fun drawAtmosphere(c: Canvas, cx: Float, cy: Float, s: Float, t: Float) {
        glowPaint.shader = RadialGradient(
            cx, cy, s * 1.48f,
            intArrayOf(Color.argb(35, 255, 28, 72), Color.argb(13, 20, 220, 110), Color.TRANSPARENT),
            floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, s * 1.48f, glowPaint)
        glowPaint.shader = null
        val pulse = 0.92f + 0.08f * sin(t * 1.7f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.color = alpha(green, 38)
        c.drawCircle(cx, cy, s * 1.28f * pulse, paint)
    }

    /** Layered turbulent ribbons create a volumetric, living mist silhouette. */
    private fun drawMistStructure(c: Canvas, cx: Float, cy: Float, s: Float, spin: Float, amount: Float) {
        if (amount < 0.015f) return
        for (ribbon in 0 until 13) {
            val points = 84
            val offset = ribbon * 0.47f
            path.reset()
            for (i in 0..points) {
                val u = i.toFloat() / points
                val a = u * PI.toFloat() * 2f + offset + spin * (if (ribbon % 2 == 0) 1f else -0.72f)
                val swell = 0.48f + 0.26f * sin(a * 2.1f + ribbon) + 0.10f * cos(a * 4.0f - offset)
                val x = cos(a) * s * swell * (1.0f + 0.18f * sin(a * 1.5f + offset))
                val y = sin(a * 1.35f + offset * 0.25f) * s * (0.58f + 0.16f * cos(a * 2f + ribbon))
                val z = sin(a * 2f + offset) * s * 0.42f
                val p = project(P3(x, y, z), cx, cy, s)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            val col = if (ribbon % 5 == 0) green else if (ribbon % 3 == 0) redHot else red
            paint.style = Paint.Style.STROKE
            paint.color = alpha(col, (amount * if (ribbon % 3 == 0) 105 else 72).toInt())
            paint.strokeWidth = (if (ribbon % 4 == 0) 5.2f else 2.1f) * amount
            c.drawPath(path, paint)
            paint.color = alpha(col, (amount * 36).toInt())
            paint.strokeWidth = 12f * amount
            c.drawPath(path, paint)
        }
    }

    /** Interwoven angular loops are the transition between mist and machinery. */
    private fun drawFoldedGeometry(c: Canvas, cx: Float, cy: Float, s: Float, spin: Float, amount: Float) {
        if (amount < 0.015f) return
        for (strand in 0 until 7) {
            path.reset()
            val steps = 72
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val a = u * PI.toFloat() * 2f + strand * 0.88f + spin
                val fold = 0.52f + 0.20f * cos(a * 3f + strand * 0.7f)
                val x = cos(a) * s * fold
                val y = sin(a * 2f + strand * 0.4f) * s * 0.68f
                val z = sin(a * 1.5f + strand) * s * 0.50f
                val p = project(P3(x, y, z), cx, cy, s)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            paint.style = Paint.Style.STROKE
            paint.color = alpha(if (strand % 3 == 0) greenHot else redHot, (amount * 190).toInt())
            paint.strokeWidth = if (strand % 2 == 0) 2.5f else 1.25f
            c.drawPath(path, paint)
        }
    }

    /** Three independently moving coaxial shells, ribs, rings and inner spindle. */
    private fun drawCylinder(c: Canvas, cx: Float, cy: Float, s: Float, spin: Float, form: Float, explode: Float) {
        if (form < 0.015f) return
        val layers = 5
        for (layer in 0 until layers) {
            val normalized = layer - 2f
            val spread = explode * s * (0.20f + absf(normalized) * 0.12f)
            val zCenter = normalized * s * 0.24f + sign(normalized) * spread
            val radius = s * (0.43f - layer * 0.035f)
            val height = s * (0.72f - layer * 0.035f)
            val rotation = spin * (if (layer % 2 == 0) 1f else -0.66f) + layer * 0.19f
            drawEllipseRing(c, cx, cy, s, radius, height * 0.5f, zCenter - height * 0.5f, rotation, if (layer % 2 == 0) red else green, form)
            drawEllipseRing(c, cx, cy, s, radius, height * 0.5f, zCenter + height * 0.5f, rotation, if (layer % 2 == 0) redHot else greenHot, form)
            // Curved longitudinal ribs make the cylindrical shell read as 3D.
            for (rib in 0 until 10) {
                val a = rib * (2f * PI.toFloat() / 10f) + rotation
                val top = project(P3(cos(a) * radius, -height * 0.5f, zCenter + sin(a) * radius * 0.48f), cx, cy, s)
                val bottom = project(P3(cos(a) * radius, height * 0.5f, zCenter + sin(a) * radius * 0.48f), cx, cy, s)
                paint.style = Paint.Style.STROKE
                paint.color = alpha(if (rib % 4 == 0) greenHot else redHot, (form * 180).toInt())
                paint.strokeWidth = if (rib % 3 == 0) 2.1f else 1.0f
                c.drawLine(top.x, top.y, bottom.x, bottom.y, paint)
            }
        }
        // Central bio-mechanical spindle and its floating end caps.
        val coreSpread = explode * s * 0.46f
        drawEllipseRing(c, cx, cy, s, s * 0.17f, s * 0.62f, -coreSpread, spin * 1.4f, greenHot, form)
        drawEllipseRing(c, cx, cy, s, s * 0.17f, s * 0.62f, coreSpread, spin * 1.4f, redHot, form)
        for (i in 0 until 12) {
            val a = i * (2f * PI.toFloat() / 12f) + spin
            val p = project(P3(cos(a) * s * 0.24f, sin(a) * s * 0.18f, sin(a * 2f) * s * 0.16f), cx, cy, s)
            paint.style = Paint.Style.FILL
            paint.color = alpha(if (i % 3 == 0) greenHot else redHot, (form * 220).toInt())
            c.drawCircle(p.x, p.y, 2.2f, paint)
        }
    }

    private fun drawEllipseRing(c: Canvas, cX: Float, cY: Float, s: Float, rx: Float, ry: Float, z: Float, rotation: Float, color: Int, amount: Float) {
        path.reset()
        val steps = 96
        for (i in 0..steps) {
            val a = i * (2f * PI.toFloat() / steps)
            val x0 = cos(a) * rx
            val y0 = sin(a) * ry
            val x = x0 * cos(rotation) - y0 * sin(rotation) * 0.16f
            val y = y0 * cos(rotation) + x0 * sin(rotation) * 0.16f
            val p = project(P3(x, y, z + sin(a) * rx * 0.28f), cX, cY, s)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        paint.style = Paint.Style.STROKE
        paint.color = alpha(color, (amount * 45).toInt())
        paint.strokeWidth = 7f
        c.drawPath(path, paint)
        paint.color = alpha(color, (amount * 205).toInt())
        paint.strokeWidth = 1.65f
        c.drawPath(path, paint)
    }

    /** Energy tendrils bridge separated exploded components without flattening them. */
    private fun drawEnergyFilaments(c: Canvas, cx: Float, cy: Float, s: Float, spin: Float, t: Float, form: Float, explode: Float) {
        if (form < 0.04f) return
        for (i in 0 until 18) {
            val a = i * (2f * PI.toFloat() / 18f) + spin * (if (i % 2 == 0) 1f else -1f)
            val z = sin(a * 2f + t) * s * 0.18f
            val inner = project(P3(cos(a) * s * 0.16f, sin(a) * s * 0.14f, z), cx, cy, s)
            val outer = project(P3(cos(a) * s * (0.50f + explode * 0.20f), sin(a) * s * (0.60f + explode * 0.25f), z + sin(a) * explode * s * 0.48f), cx, cy, s)
            paint.style = Paint.Style.STROKE
            paint.color = alpha(if (i % 4 == 0) greenHot else red, (form * (70f + 95f * explode)).toInt())
            paint.strokeWidth = if (i % 4 == 0) 1.8f else 0.9f
            c.drawLine(inner.x, inner.y, outer.x, outer.y, paint)
        }
    }

    private fun drawParticles(c: Canvas, cx: Float, cy: Float, s: Float, t: Float, form: Float) {
        for (i in randomSeeds.indices) {
            val seed = randomSeeds[i]
            val a = seed / 65521f * (2f * PI.toFloat()) + t * (0.10f + (i % 5) * 0.018f)
            val radius = s * (0.72f + (seed % 1000) / 1000f * 0.62f)
            val p = project(P3(cos(a) * radius, sin(a * 1.31f) * radius * 0.76f, sin(a * 2f) * s * 0.66f), cx, cy, s)
            val flicker = 0.45f + 0.55f * sin(t * (1.2f + i % 4) + i)
            paint.style = Paint.Style.FILL
            paint.color = alpha(if (i % 6 == 0) greenHot else redHot, (flicker * (45f + form * 75f)).toInt())
            c.drawCircle(p.x, p.y, if (i % 7 == 0) 2.0f else 1.0f, paint)
        }
    }

    private fun project(p: P3, cx: Float, cy: Float, focal: Float): P2 {
        val cyaw = cos(tiltY); val syaw = sin(tiltY)
        val cp = cos(tiltX); val sp = sin(tiltX)
        val x1 = p.x * cyaw + p.z * syaw
        val z1 = -p.x * syaw + p.z * cyaw
        val y2 = p.y * cp - z1 * sp
        val z2 = p.y * sp + z1 * cp
        val perspective = (focal * 3.0f / (focal * 3.0f + z2)).coerceIn(0.62f, 1.48f)
        return P2(cx + x1 * perspective, cy + y2 * perspective, z2)
    }

    private fun smooth(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
    private fun alpha(color: Int, a: Int): Int = (color and 0x00ffffff) or (a.coerceIn(0, 255) shl 24)
    private fun absf(v: Float) = kotlin.math.abs(v)
    private fun sign(v: Float) = if (v < 0f) -1f else if (v > 0f) 1f else 0f

    companion object { private const val LOOP_SECONDS = 18f }
}
